package com.example.easyclock

import android.content.Context
import android.content.SharedPreferences

class UserManager(context: Context) {
    private val prefs: SharedPreferences =
        context.getSharedPreferences("user_prefs", Context.MODE_PRIVATE)

    fun saveUser(name: String, email: String, password: String) {
        prefs.edit()
            .putString("name", name)
            .putString("email", email)
            .putString("password", password)
            .apply()
    }

    fun getUser(): Triple<String?, String?, String?> {
        val name = prefs.getString("name", null)
        val email = prefs.getString("email", null)
        val password = prefs.getString("password", null)
        return Triple(name, email, password)
    }

    fun setLoggedIn(loggedIn: Boolean) {
        prefs.edit().putBoolean("logged_in", loggedIn).apply()
    }

    fun isLoggedIn(): Boolean {
        return prefs.getBoolean("logged_in", false)
    }

    fun logout() {
        prefs.edit().putBoolean("logged_in", false).apply()
    }
}
