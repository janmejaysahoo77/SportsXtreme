package com.sportsxtreme.app.presentation.auth

import android.content.Context

internal object GuestExperiencePreferences {
    private const val PREFS = "guest_experience"
    private const val KEY_ONBOARDING_COMPLETE = "onboarding_complete"
    private const val KEY_SELECTED_SPORT = "selected_sport"
    private const val KEY_PHONE_SIGNUP_PENDING_UID = "phone_signup_pending_uid"
    private const val INITIAL_PROFILE_PENDING = "initial_profile_pending_"

    fun setInitialProfilePending(context: Context, userId: String, pending: Boolean) {
        val editor = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
        if (pending) editor.putBoolean(INITIAL_PROFILE_PENDING + userId, true)
        else editor.remove(INITIAL_PROFILE_PENDING + userId)
        editor.apply()
    }

    fun isInitialProfilePending(context: Context, userId: String): Boolean =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getBoolean(INITIAL_PROFILE_PENDING + userId, false)

    fun hasCompletedOnboarding(context: Context): Boolean =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getBoolean(KEY_ONBOARDING_COMPLETE, false)

    fun markOnboardingComplete(context: Context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putBoolean(KEY_ONBOARDING_COMPLETE, true).apply()
    }

    fun selectedSport(context: Context): String? =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY_SELECTED_SPORT, null)

    fun saveSelectedSport(context: Context, sport: String) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putString(KEY_SELECTED_SPORT, sport).apply()
    }

    fun markPhoneSignupPending(context: Context, userId: String) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putString(KEY_PHONE_SIGNUP_PENDING_UID, userId).apply()
    }

    fun isPhoneSignupPending(context: Context, userId: String): Boolean =
        userId.isNotBlank() && context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY_PHONE_SIGNUP_PENDING_UID, null) == userId

    fun clearPhoneSignupPending(context: Context, userId: String? = null) {
        val preferences = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (userId == null || preferences.getString(KEY_PHONE_SIGNUP_PENDING_UID, null) == userId) {
            preferences.edit().remove(KEY_PHONE_SIGNUP_PENDING_UID).apply()
        }
    }
}
