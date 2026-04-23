package com.example.myapplication

data class Expense(
    val id: String = "",   // 🔥 REQUIRED for delete
    val amount: String = "",
    val category: String = "",
    val date: String = ""
)