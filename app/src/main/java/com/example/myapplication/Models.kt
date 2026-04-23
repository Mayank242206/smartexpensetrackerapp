package com.example.myapplication

data class User(
    val uid: String = "",
    val name: String = "",
    val email: String = "",
    val familyId: String? = null,
    val inviteCode: String = "",
    val monthlyBudget: Double = 5000.0,
    val monthlySalary: Double = 0.0,
    val savingsGoal: Double = 0.0,
    val estimatedExpenses: Double = 0.0,
    val onboardingCompleted: Boolean = false
)

data class FamilyMember(
    val name: String = "",
    val email: String = "",
    val totalExpenses: Double = 0.0,
    val recentActivity: String = ""
)

data class DailyTotal(val day: String, val total: Double)
data class MonthlyTotal(val month: String, val total: Double)
