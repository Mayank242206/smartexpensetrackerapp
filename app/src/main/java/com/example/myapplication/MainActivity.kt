package com.example.myapplication

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.net.Uri
import android.os.Bundle
import android.provider.MediaStore
import android.speech.RecognizerIntent
import android.view.LayoutInflater
import android.view.MenuItem
import android.view.View
import android.widget.EditText
import android.widget.ImageView
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.ActionBarDrawerToggle
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.Toolbar
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.core.view.GravityCompat
import androidx.drawerlayout.widget.DrawerLayout
import androidx.recyclerview.widget.ItemTouchHelper
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.bumptech.glide.Glide
import com.google.android.material.floatingactionbutton.ExtendedFloatingActionButton
import com.google.android.material.floatingactionbutton.FloatingActionButton
import com.google.android.material.navigation.NavigationView
import com.google.android.material.progressindicator.LinearProgressIndicator
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import java.util.UUID

class MainActivity : AppCompatActivity(), NavigationView.OnNavigationItemSelectedListener {

    private lateinit var drawerLayout: DrawerLayout
    private lateinit var recyclerView: RecyclerView
    private lateinit var adapter: ExpenseAdapter
    private val expenseList = mutableListOf<Expense>()

    private lateinit var rvHeatMap: RecyclerView
    private lateinit var heatMapAdapter: HeatMapAdapter

    private lateinit var rvMonthlyChart: RecyclerView
    private lateinit var monthlyChartAdapter: MonthlyChartAdapter

    private lateinit var tvTotalSpent: TextView
    private lateinit var budgetProgress: LinearProgressIndicator
    private lateinit var tvBudgetStatus: TextView
    private lateinit var emptyStateView: View

    private lateinit var auth: FirebaseAuth
    private val db = FirebaseFirestore.getInstance()
    private var userFamilyId: String? = null
    private var userMonthlyBudget: Double = 5000.0
    
    private var expenseListener: ListenerRegistration? = null
    private var userListener: ListenerRegistration? = null

    private lateinit var ivProfileHeader: ImageView
    private lateinit var tvNameHeader: TextView
    private lateinit var tvEmailHeader: TextView

    private val voiceLauncher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val data = result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
            val spokenText = data?.firstOrNull() ?: ""
            processVoiceInput(spokenText)
        }
    }

    private val cameraLauncher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val bitmap = result.data?.extras?.get("data") as? Bitmap
            bitmap?.let { scanBill(it) }
        }
    }

    private val imagePickerLauncher = registerForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        uri?.let { uploadProfilePicture(it) }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        auth = FirebaseAuth.getInstance()
        if (auth.currentUser == null) {
            startActivity(Intent(this, LoginActivity::class.java))
            finish()
            return
        }

        setContentView(R.layout.activity_main)

        val toolbar = findViewById<Toolbar>(R.id.toolbar)
        setSupportActionBar(toolbar)
        supportActionBar?.setDisplayShowTitleEnabled(false)

        drawerLayout = findViewById(R.id.drawerLayout)
        val navView = findViewById<NavigationView>(R.id.navView)
        navView.setNavigationItemSelectedListener(this)

        val toggle = ActionBarDrawerToggle(
            this, drawerLayout, toolbar,
            R.string.navigation_drawer_open, R.string.navigation_drawer_close
        )
        drawerLayout.addDrawerListener(toggle)
        toggle.syncState()

        val header = navView.getHeaderView(0)
        ivProfileHeader = header.findViewById(R.id.ivUserProfile)
        tvNameHeader = header.findViewById(R.id.tvUserName)
        tvEmailHeader = header.findViewById(R.id.tvUserEmail)

        tvEmailHeader.text = auth.currentUser?.email
        tvNameHeader.setOnClickListener { showUpdateNameDialog() }
        ivProfileHeader.setOnClickListener { imagePickerLauncher.launch("image/*") }

        tvTotalSpent = findViewById(R.id.tvTotalSpent)
        budgetProgress = findViewById(R.id.budgetProgress)
        tvBudgetStatus = findViewById(R.id.tvBudgetStatus)
        emptyStateView = findViewById(R.id.emptyStateView)

        recyclerView = findViewById(R.id.recyclerView)
        recyclerView.layoutManager = LinearLayoutManager(this)
        adapter = ExpenseAdapter(expenseList) { expense -> deleteExpense(expense) }
        recyclerView.adapter = adapter

        val swipe = ItemTouchHelper(object : ItemTouchHelper.SimpleCallback(0, ItemTouchHelper.LEFT or ItemTouchHelper.RIGHT) {
            override fun onMove(r: RecyclerView, v: RecyclerView.ViewHolder, t: RecyclerView.ViewHolder): Boolean = false
            override fun onSwiped(vh: RecyclerView.ViewHolder, d: Int) {
                deleteExpense(expenseList[vh.adapterPosition])
            }
        })
        swipe.attachToRecyclerView(recyclerView)

        rvHeatMap = findViewById(R.id.rvHeatMap)
        rvHeatMap.layoutManager = LinearLayoutManager(this, LinearLayoutManager.HORIZONTAL, false)
        heatMapAdapter = HeatMapAdapter(emptyList())
        rvHeatMap.adapter = heatMapAdapter

        rvMonthlyChart = findViewById(R.id.rvMonthlyChart)
        rvMonthlyChart.layoutManager = LinearLayoutManager(this, LinearLayoutManager.HORIZONTAL, false)
        monthlyChartAdapter = MonthlyChartAdapter(emptyList())
        rvMonthlyChart.adapter = monthlyChartAdapter

        fetchUserAndListen()

        findViewById<ExtendedFloatingActionButton>(R.id.fabAddExpense).setOnClickListener { showAddExpenseDialog() }
        findViewById<FloatingActionButton>(R.id.fabVoiceExpense).setOnClickListener { checkPermissionAndStartVoice() }
        findViewById<FloatingActionButton>(R.id.fabScanBill).setOnClickListener { checkCameraPermissionAndScan() }
    }

    private fun fetchUserAndListen() {
        val uid = auth.currentUser?.uid ?: return
        userListener?.remove()
        userListener = db.collection("users").document(uid).addSnapshotListener { snapshot, _ ->
            if (snapshot != null && snapshot.exists()) {
                val newFamilyId = snapshot.getString("familyId")
                val inviteCode = snapshot.getString("inviteCode")
                userMonthlyBudget = snapshot.getDouble("monthlyBudget") ?: 5000.0
                
                if (inviteCode == null) {
                    val newCode = UUID.randomUUID().toString().substring(0, 6).uppercase()
                    db.collection("users").document(uid).update(mapOf("inviteCode" to newCode, "totalExpenses" to 0.0))
                }

                if (newFamilyId != userFamilyId) {
                    userFamilyId = newFamilyId
                    listenToExpenses()
                }

                tvNameHeader.text = snapshot.getString("name") ?: auth.currentUser?.email?.substringBefore("@") ?: "User"
                snapshot.getString("profileImageUrl")?.let { 
                    if (it.isNotEmpty()) Glide.with(this).load(it).circleCrop().into(ivProfileHeader) 
                }
            } else {
                listenToExpenses() // Fallback
            }
        }
    }

    private fun listenToExpenses() {
        expenseListener?.remove()
        val uid = auth.currentUser?.uid ?: return
        
        val query = if (userFamilyId != null) {
            db.collection("expenses").whereEqualTo("familyId", userFamilyId)
        } else {
            db.collection("expenses").whereEqualTo("userId", uid)
        }

        expenseListener = query.addSnapshotListener { snapshots, _ ->
            expenseList.clear()
            var total = 0.0
            snapshots?.forEach { doc ->
                val expense = Expense(
                    id = doc.id,
                    amount = doc.getString("amount") ?: "0",
                    category = doc.getString("category") ?: "Other",
                    date = doc.getString("date") ?: ""
                )
                expenseList.add(expense)
                total += expense.amount.toDoubleOrNull() ?: 0.0
            }
            expenseList.sortByDescending { it.date } 
            adapter.notifyDataSetChanged()
            updateUI(total)
        }
    }

    private fun deleteExpense(expense: Expense) {
        val uid = auth.currentUser?.uid ?: return
        val amount = expense.amount.toDoubleOrNull() ?: 0.0
        db.collection("expenses").document(expense.id).delete().addOnSuccessListener { 
            db.collection("users").document(uid).update("totalExpenses", FieldValue.increment(-amount))
            Toast.makeText(this, "Deleted", Toast.LENGTH_SHORT).show() 
        }
    }

    private fun saveExpense(amount: String, category: String) {
        val uid = auth.currentUser?.uid ?: return
        val amountVal = amount.toDoubleOrNull() ?: 0.0
        val date = SimpleDateFormat("MMM dd", Locale.getDefault()).format(Calendar.getInstance().time)
        db.collection("expenses").add(
            mapOf("amount" to amount, "category" to category, "date" to date, "userId" to uid, "familyId" to userFamilyId)
        ).addOnSuccessListener {
            db.collection("users").document(uid).update("totalExpenses", FieldValue.increment(amountVal))
        }
    }

    private fun updateUI(total: Double) {
        tvTotalSpent.text = "₹${total.toInt()}"
        
        // Update Budget Progress
        val progressPercent = ((total / userMonthlyBudget) * 100).toInt().coerceAtMost(100)
        budgetProgress.setProgress(progressPercent)
        tvBudgetStatus.text = "Spent $progressPercent% of monthly budget (₹${userMonthlyBudget.toInt()})"

        updateHeatMap()
        updateMonthlyChart()
        emptyStateView.visibility = if (expenseList.isEmpty()) View.VISIBLE else View.GONE
        recyclerView.visibility = if (expenseList.isEmpty()) View.GONE else View.VISIBLE
    }

    private fun updateHeatMap() {
        val days = mutableListOf<String>()
        val cal = Calendar.getInstance()
        val sdf = SimpleDateFormat("MMM dd", Locale.getDefault())
        for (i in 0..6) {
            days.add(sdf.format(cal.time))
            cal.add(Calendar.DAY_OF_YEAR, -1)
        }
        days.reverse()
        val data = days.map { d ->
            val total = expenseList.filter { it.date == d }.sumOf { it.amount.toDoubleOrNull() ?: 0.0 }
            DailyTotal(d, total)
        }
        heatMapAdapter.updateData(data)
    }

    private fun updateMonthlyChart() {
        val months = listOf("Jan","Feb","Mar","Apr","May","Jun","Jul","Aug","Sep","Oct","Nov","Dec")
        val data = months.map { m ->
            val total = expenseList.filter { it.date.startsWith(m) }.sumOf { it.amount.toDoubleOrNull() ?: 0.0 }
            MonthlyTotal(m, total)
        }
        monthlyChartAdapter.updateData(data)
    }

    private fun checkPermissionAndStartVoice() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.RECORD_AUDIO), 1)
        } else {
            startVoiceRecognition()
        }
    }

    private fun startVoiceRecognition() {
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.getDefault())
        }
        try { voiceLauncher.launch(intent) } catch (e: Exception) { Toast.makeText(this, "Not supported", Toast.LENGTH_SHORT).show() }
    }

    private fun processVoiceInput(text: String) {
        val lowerText = text.lowercase()
        val amount = "(\\d+)".toRegex().find(lowerText)?.value
        var category = "General"
        if (lowerText.contains("for ")) category = lowerText.substringAfter("for ").trim()
        if (amount != null) {
            saveExpense(amount, category)
            Toast.makeText(this, "Added: ₹$amount", Toast.LENGTH_SHORT).show()
        }
    }

    private fun checkCameraPermissionAndScan() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
            ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.CAMERA), 2)
        } else {
            val intent = Intent(MediaStore.ACTION_IMAGE_CAPTURE)
            cameraLauncher.launch(intent)
        }
    }

    private fun scanBill(bitmap: Bitmap) {
        val image = InputImage.fromBitmap(bitmap, 0)
        TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS).process(image)
            .addOnSuccessListener { visionText -> 
                val amounts = "(\\d+\\.\\d{2}|\\d+)".toRegex().findAll(visionText.text).map { it.value.toDoubleOrNull() ?: 0.0 }.toList()
                val amount = amounts.maxOrNull()?.toString()
                if (amount != null) saveExpense(amount, "Scanned Bill")
            }
    }

    private fun showAddExpenseDialog() {
        val view = LayoutInflater.from(this).inflate(R.layout.dialog_add_expense, null)
        val etAmount = view.findViewById<EditText>(R.id.etAmount)
        val etCategory = view.findViewById<EditText>(R.id.etCategory)
        AlertDialog.Builder(this).setTitle("Add Expense").setView(view)
            .setPositiveButton("Save") { _, _ -> saveExpense(etAmount.text.toString(), etCategory.text.toString()) }
            .setNegativeButton("Cancel", null).show()
    }

    private fun showUpdateNameDialog() {
        val input = EditText(this)
        AlertDialog.Builder(this).setTitle("Update Name").setView(input)
            .setPositiveButton("Update") { _, _ ->
                val uid = auth.currentUser?.uid ?: return@setPositiveButton
                db.collection("users").document(uid).update("name", input.text.toString())
            }.setNegativeButton("Cancel", null).show()
    }

    private fun uploadProfilePicture(uri: Uri) {
        Glide.with(this).load(uri).circleCrop().into(ivProfileHeader)
    }

    override fun onNavigationItemSelected(item: MenuItem): Boolean {
        when (item.itemId) {
            R.id.nav_profile -> startActivity(Intent(this, ProfileActivity::class.java))
            R.id.nav_family -> startActivity(Intent(this, FamilyActivity::class.java))
            R.id.nav_logout -> { auth.signOut(); startActivity(Intent(this, LoginActivity::class.java)); finish() }
        }
        drawerLayout.closeDrawer(GravityCompat.START)
        return true
    }

    override fun onDestroy() {
        super.onDestroy()
        userListener?.remove()
        expenseListener?.remove()
    }

    override fun onBackPressed() {
        if (drawerLayout.isDrawerOpen(GravityCompat.START)) drawerLayout.closeDrawer(GravityCompat.START)
        else super.onBackPressed()
    }
}
