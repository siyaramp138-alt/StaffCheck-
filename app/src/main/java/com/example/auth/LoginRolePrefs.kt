package com.example.auth

import android.content.Context

enum class LoginRole {
    EMPLOYEE,
    ADMIN
}

object LoginRolePrefs {
    private const val PREFS_NAME = "staffcheck_auth_prefs"
    private const val KEY_LOGIN_ROLE = "login_role"

    fun saveRole(context: Context, role: LoginRole) {
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_LOGIN_ROLE, role.name)
            .apply()
    }

    fun getRole(context: Context): LoginRole? {
        val raw = context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_LOGIN_ROLE, null)
            ?: return null
        return LoginRole.entries.firstOrNull { it.name == raw }
    }

    fun clearRole(context: Context) {
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .remove(KEY_LOGIN_ROLE)
            .apply()
    }
}
