package com.sportsxtreme.app.presentation.auth

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import com.sportsxtreme.app.R
import com.sportsxtreme.app.data.di.AuthDependencies

class OtpVerificationActivity : ComponentActivity() {
    private var otpSmsRetriever: OtpSmsRetriever? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        AuthDependencies.bindPhoneAuthActivity(this)
        otpSmsRetriever = OtpSmsRetriever(this) { message -> AuthDependencies.authViewModel().receiveSmsMessage(message) }
        WindowCompat.setDecorFitsSystemWindows(window, false)
        window.setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
        window.statusBarColor = ContextCompat.getColor(this, android.R.color.black)
        window.navigationBarColor = ContextCompat.getColor(this, android.R.color.black)
        val phoneNumber = intent.getStringExtra(EXTRA_PHONE_NUMBER).orEmpty()
        setContent {
            AndroidView(factory = { context -> OtpVerificationScreenView(context, phoneNumber) })
        }
    }

    fun startOtpSmsListening(onReady: () -> Unit = {}) {
        AuthDependencies.authViewModel().clearSmsMessage()
        otpSmsRetriever?.startListening(onReady) ?: onReady()
    }

    override fun onDestroy() {
        otpSmsRetriever?.close()
        otpSmsRetriever = null
        super.onDestroy()
    }

    override fun finish() {
        super.finish()
        overridePendingTransition(R.anim.slide_in_left, R.anim.slide_out_right)
    }

    companion object {
        const val EXTRA_PHONE_NUMBER = "extra_phone_number"
    }
}
