package com.example.easyclock

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.*
import androidx.compose.runtime.*
import com.example.easyclock.data.AttendanceDbHelper
import com.example.easyclock.screens.DashboardScreen
import com.example.easyclock.screens.LoginScreen
import com.example.easyclock.screens.SignupScreen
import com.example.easyclock.ui.theme.EasyClockTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val userManager = UserManager(this)
        val dbHelper = AttendanceDbHelper(this)

        setContent {
            EasyClockTheme {
                var loggedIn by remember { mutableStateOf(userManager.isLoggedIn()) }
                var showSignup by remember { mutableStateOf(false) }

                if (!loggedIn) {
                    if (showSignup) {
                        SignupScreen(
                            onSignup = { loggedIn = true },
                            userManager = userManager
                        )
                    } else {
                        // Pass the onGoToSignUp lambda to the LoginScreen
                        LoginScreen(
                            onLogin = { loggedIn = true },
                            userManager = userManager,
                            onGoToSignUp = { showSignup = true } // Correct navigation lambda
                        )
                    }
                } else {
                    DashboardScreen(
                        userManager = userManager,
                        dbHelper = dbHelper,
                        onLogout = { loggedIn = false }
                    )
                }
            }
        }
    }
}
