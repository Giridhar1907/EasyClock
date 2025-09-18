package com.example.easyclock.data

data class AttendanceLog(
    val id: Long,
    val action: String,    // still call it action in Kotlin
    val timestamp: Long
)
