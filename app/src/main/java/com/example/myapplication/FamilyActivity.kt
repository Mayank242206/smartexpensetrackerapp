package com.example.myapplication

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.Toolbar
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.button.MaterialButton
import com.google.android.material.textfield.TextInputEditText
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import java.util.UUID

class FamilyActivity : AppCompatActivity() {

    private lateinit var rvMembers: RecyclerView
    private lateinit var adapter: FamilyMemberAdapter
    private val membersList = mutableListOf<FamilyMember>()
    private val db = FirebaseFirestore.getInstance()
    private val auth = FirebaseAuth.getInstance()
    private lateinit var tvInviteCode: TextView
    private var familyListener: ListenerRegistration? = null
    private var userDocListener: ListenerRegistration? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_family)

        val toolbar = findViewById<Toolbar>(R.id.toolbar)
        setSupportActionBar(toolbar)
        supportActionBar?.setDisplayShowTitleEnabled(false)
        toolbar.setNavigationOnClickListener {
            onBackPressedDispatcher.onBackPressed()
        }

        tvInviteCode = findViewById(R.id.tvInviteCode)
        rvMembers = findViewById(R.id.rvFamilyMembers)
        rvMembers.layoutManager = LinearLayoutManager(this)
        adapter = FamilyMemberAdapter(membersList)
        rvMembers.adapter = adapter

        // Sexy feature: Tap to copy
        tvInviteCode.setOnClickListener {
            val code = tvInviteCode.text.toString()
            if (code != "------") {
                copyToClipboard(code)
                it.animate().scaleX(1.1f).scaleY(1.1f).setDuration(100).withEndAction {
                    it.animate().scaleX(1f).scaleY(1f).setDuration(100).start()
                }.start()
            }
        }

        findViewById<View>(R.id.btnJoinFamily).setOnClickListener {
            showJoinDialog()
        }

        findViewById<MaterialButton>(R.id.btnLeaveFamily).setOnClickListener {
            leaveFamily()
        }

        loadUserDataAndListen()
    }

    private fun copyToClipboard(text: String) {
        val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        val clip = ClipData.newPlainText("Family Code", text)
        clipboard.setPrimaryClip(clip)
        Toast.makeText(this, "Code copied to clipboard!", Toast.LENGTH_SHORT).show()
    }

    private fun loadUserDataAndListen() {
        val userId = auth.currentUser?.uid ?: return
        userDocListener = db.collection("users").document(userId).addSnapshotListener { snapshot, e ->
            if (e != null || snapshot == null) return@addSnapshotListener
            
            val inviteCode = snapshot.getString("inviteCode") ?: "------"
            val familyId = snapshot.getString("familyId")
            
            tvInviteCode.text = inviteCode
            
            if (familyId != null) {
                listenToFamilyMembers(familyId)
                findViewById<MaterialButton>(R.id.btnLeaveFamily).visibility = View.VISIBLE
            } else {
                membersList.clear()
                adapter.notifyDataSetChanged()
                findViewById<MaterialButton>(R.id.btnLeaveFamily).visibility = View.GONE
            }
        }
    }

    private fun showJoinDialog() {
        val view = LayoutInflater.from(this).inflate(R.layout.dialog_join_family, null)
        val etCode = view.findViewById<TextInputEditText>(R.id.etFamilyCode)

        AlertDialog.Builder(this)
            .setTitle("Join Family")
            .setMessage("Enter the invite code of the person whose family you want to join.")
            .setView(view)
            .setPositiveButton("Join") { _, _ ->
                val code = etCode.text.toString().trim().uppercase()
                if (code.isNotEmpty()) {
                    joinFamily(code)
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun joinFamily(code: String) {
        val userId = auth.currentUser?.uid ?: return
        
        // 1. Find the user with this invite code
        db.collection("users").whereEqualTo("inviteCode", code).get()
            .addOnSuccessListener { snapshots ->
                if (!snapshots.isEmpty) {
                    val targetUserDoc = snapshots.documents[0]
                    val targetUserId = targetUserDoc.id
                    
                    if (targetUserId == userId) {
                        Toast.makeText(this, "You cannot join your own family!", Toast.LENGTH_SHORT).show()
                        return@addOnSuccessListener
                    }

                    var targetFamilyId = targetUserDoc.getString("familyId")
                    val batch = db.batch()

                    // 2. If target has no family, create one using their invite code
                    if (targetFamilyId == null) {
                        targetFamilyId = code
                        batch.update(db.collection("users").document(targetUserId), "familyId", targetFamilyId)
                        
                        // We need to update target user's historical expenses too
                        db.collection("expenses").whereEqualTo("userId", targetUserId).get()
                            .addOnSuccessListener { targetExpenses ->
                                for (doc in targetExpenses) {
                                    batch.update(doc.reference, "familyId", targetFamilyId)
                                }
                                proceedWithJoining(userId, targetFamilyId, batch)
                            }
                    } else {
                        proceedWithJoining(userId, targetFamilyId, batch)
                    }
                } else {
                    Toast.makeText(this, "Invalid Invite Code", Toast.LENGTH_SHORT).show()
                }
            }
    }

    private fun proceedWithJoining(userId: String, familyId: String, batch: com.google.firebase.firestore.WriteBatch) {
        // 3. Update current user's familyId
        batch.update(db.collection("users").document(userId), "familyId", familyId)

        // 4. Update current user's historical expenses
        db.collection("expenses").whereEqualTo("userId", userId).get()
            .addOnSuccessListener { myExpenses ->
                for (doc in myExpenses) {
                    batch.update(doc.reference, "familyId", familyId)
                }
                
                // 5. Commit everything
                batch.commit().addOnSuccessListener {
                    Toast.makeText(this, "Joined family successfully!", Toast.LENGTH_SHORT).show()
                }.addOnFailureListener {
                    Toast.makeText(this, "Failed to join: ${it.message}", Toast.LENGTH_LONG).show()
                }
            }
    }

    private fun leaveFamily() {
        val userId = auth.currentUser?.uid ?: return
        val batch = db.batch()
        
        batch.update(db.collection("users").document(userId), "familyId", null)
        
        db.collection("expenses").whereEqualTo("userId", userId).get()
            .addOnSuccessListener { snapshots ->
                for (doc in snapshots) {
                    batch.update(doc.reference, "familyId", null)
                }
                batch.commit().addOnSuccessListener {
                    Toast.makeText(this, "You have left the family", Toast.LENGTH_SHORT).show()
                }
            }
    }

    private fun listenToFamilyMembers(familyId: String) {
        familyListener?.remove()
        familyListener = db.collection("users")
            .whereEqualTo("familyId", familyId)
            .addSnapshotListener { snapshots, e ->
                if (e != null || snapshots == null) return@addSnapshotListener
                membersList.clear()
                for (doc in snapshots) {
                    val name = doc.getString("name") ?: "Unknown"
                    val email = doc.getString("email") ?: ""
                    val total = doc.getDouble("totalExpenses") ?: 0.0
                    membersList.add(FamilyMember(name, email, total, ""))
                }
                adapter.notifyDataSetChanged()
            }
    }

    override fun onDestroy() {
        super.onDestroy()
        familyListener?.remove()
        userDocListener?.remove()
    }
}
