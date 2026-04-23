package com.example.myapplication

import android.os.Bundle
import android.text.InputType
import android.widget.EditText
import android.widget.ImageView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.Toolbar
import com.bumptech.glide.Glide
import com.google.android.material.button.MaterialButton
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore

class ProfileActivity : AppCompatActivity() {

    private val auth = FirebaseAuth.getInstance()
    private val db = FirebaseFirestore.getInstance()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_profile)

        val toolbar = findViewById<Toolbar>(R.id.toolbar)
        setSupportActionBar(toolbar)
        supportActionBar?.setDisplayShowTitleEnabled(false)
        toolbar.setNavigationOnClickListener {
            onBackPressedDispatcher.onBackPressed()
        }

        val ivProfile = findViewById<ImageView>(R.id.ivProfileLarge)
        val tvName = findViewById<TextView>(R.id.tvProfileName)
        val tvEmail = findViewById<TextView>(R.id.tvProfileEmail)
        val tvFamilyId = findViewById<TextView>(R.id.tvProfileFamilyId)
        val tvBudget = findViewById<TextView>(R.id.tvProfileBudget)
        val btnEdit = findViewById<MaterialButton>(R.id.btnEditProfile)
        val btnSetBudget = findViewById<MaterialButton>(R.id.btnSetBudget)

        val uid = auth.currentUser?.uid ?: return

        db.collection("users").document(uid).addSnapshotListener { snapshot, _ ->
            if (snapshot != null && snapshot.exists()) {
                val name = snapshot.getString("name") ?: auth.currentUser?.email?.substringBefore("@") ?: "User"
                val email = snapshot.getString("email") ?: auth.currentUser?.email
                val familyId = snapshot.getString("familyId") ?: "Not joined"
                val profileUrl = snapshot.getString("profileImageUrl")
                val budget = snapshot.getDouble("monthlyBudget") ?: 5000.0

                tvName.text = name
                tvEmail.text = email
                tvFamilyId.text = familyId
                tvBudget.text = "₹${String.format("%,.0f", budget)}"
                
                if (!profileUrl.isNullOrEmpty()) {
                    Glide.with(this).load(profileUrl).circleCrop().into(ivProfile)
                }
            }
        }

        btnEdit.setOnClickListener {
            val etName = EditText(this)
            etName.setText(tvName.text)
            
            AlertDialog.Builder(this)
                .setTitle("Update Name")
                .setView(etName)
                .setPositiveButton("Update") { _, _ ->
                    val newName = etName.text.toString().trim()
                    if (newName.isNotEmpty()) {
                        db.collection("users").document(uid).update("name", newName)
                            .addOnSuccessListener { Toast.makeText(this, "Name updated", Toast.LENGTH_SHORT).show() }
                    }
                }
                .setNegativeButton("Cancel", null)
                .show()
        }

        btnSetBudget.setOnClickListener {
            val etBudget = EditText(this)
            etBudget.inputType = InputType.TYPE_CLASS_NUMBER
            etBudget.hint = "Enter monthly limit"
            
            AlertDialog.Builder(this)
                .setTitle("Set Monthly Budget")
                .setMessage("Enter the total amount you want to limit for the month.")
                .setView(etBudget)
                .setPositiveButton("Save") { _, _ ->
                    val newBudget = etBudget.text.toString().toDoubleOrNull()
                    if (newBudget != null) {
                        db.collection("users").document(uid).update("monthlyBudget", newBudget)
                            .addOnSuccessListener { Toast.makeText(this, "Budget updated", Toast.LENGTH_SHORT).show() }
                    }
                }
                .setNegativeButton("Cancel", null)
                .show()
        }
    }
}
