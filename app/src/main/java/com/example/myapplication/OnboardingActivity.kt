package com.example.myapplication

import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.google.android.material.button.MaterialButton
import com.google.android.material.textfield.TextInputEditText
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore

class OnboardingActivity : AppCompatActivity() {

    private val db = FirebaseFirestore.getInstance()
    private val auth = FirebaseAuth.getInstance()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_onboarding)

        val etSalary = findViewById<TextInputEditText>(R.id.etSalary)
        val etSavings = findViewById<TextInputEditText>(R.id.etSavings)
        val etExpenses = findViewById<TextInputEditText>(R.id.etExpenses)
        val btnComplete = findViewById<MaterialButton>(R.id.btnCompleteOnboarding)

        btnComplete.setOnClickListener {
            val salary = etSalary.text.toString().toDoubleOrNull() ?: 0.0
            val savings = etSavings.text.toString().toDoubleOrNull() ?: 0.0
            val expenses = etExpenses.text.toString().toDoubleOrNull() ?: 0.0

            if (salary <= 0) {
                Toast.makeText(this, "Please enter your monthly income", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }

            val uid = auth.currentUser?.uid ?: return@setOnClickListener
            
            // Calculate a suggested budget: Salary - Savings Goal
            val suggestedBudget = (salary - savings).coerceAtLeast(0.0)

            val onboardingData = mapOf(
                "monthlySalary" to salary,
                "savingsGoal" to savings,
                "estimatedExpenses" to expenses,
                "monthlyBudget" to suggestedBudget,
                "onboardingCompleted" to true
            )

            db.collection("users").document(uid).update(onboardingData)
                .addOnSuccessListener {
                    startActivity(Intent(this, MainActivity::class.java))
                    finish()
                }
                .addOnFailureListener {
                    Toast.makeText(this, "Error saving profile: ${it.message}", Toast.LENGTH_SHORT).show()
                }
        }
    }
}
