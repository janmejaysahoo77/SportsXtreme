package com.sportsxtreme.app.presentation.auth

import android.app.Activity
import android.os.Bundle
import android.telephony.PhoneNumberUtils
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import com.sportsxtreme.app.R
import com.sportsxtreme.app.common.Resource
import com.sportsxtreme.app.data.di.AuthDependencies
import kotlinx.coroutines.launch

class PhoneNumberActivity : ComponentActivity() {
    private var otpSmsRetriever: OtpSmsRetriever? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        AuthDependencies.bindPhoneAuthActivity(this)
        otpSmsRetriever = OtpSmsRetriever(this) { message ->
            AuthDependencies.authViewModel().receiveSmsMessage(message)
        }
        WindowCompat.setDecorFitsSystemWindows(window, false)
        window.setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
        window.statusBarColor = ContextCompat.getColor(this, android.R.color.black)
        window.navigationBarColor = ContextCompat.getColor(this, android.R.color.black)
        setContent {
            PhoneNumberScreen(onNext = ::showOtpVerificationScreen)
        }
    }

    private fun showOtpVerificationScreen(phoneNumber: String) {
        startActivity(
            android.content.Intent(this, OtpVerificationActivity::class.java)
                .putExtra(OtpVerificationActivity.EXTRA_PHONE_NUMBER, phoneNumber)
        )
        finish()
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
}

@Composable
fun PhoneNumberScreen(
    onNext: (String) -> Unit = {}
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    var phoneText by remember { mutableStateOf("") }
    var isFocused by remember { mutableStateOf(false) }
    var isSending by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    val authViewModel = remember { AuthDependencies.authViewModel() }

    fun isValidPhone(valStr: String): Boolean {
        val digits = valStr.count { it.isDigit() }
        val checkVal = if (valStr.startsWith("+")) valStr else "+91$valStr"
        return digits in 10..15 && PhoneNumberUtils.isGlobalPhoneNumber(checkVal.filter { it.isDigit() || it == '+' })
    }

    fun submitPhone() {
        if (isSending) return
        val rawInput = phoneText.trim()
        val fullNumber = if (rawInput.startsWith("+")) rawInput else "+91$rawInput"

        if (!isValidPhone(phoneText)) {
            errorMessage = "Enter +91XXXXXXXXXX or a 10 digit phone number"
            return
        }

        val activity = context as? Activity
        if (activity == null) {
            errorMessage = "Phone verification needs an active screen."
            return
        }

        AuthDependencies.bindPhoneAuthActivity(activity)
        isSending = true
        errorMessage = null

        val requestOtp: () -> Unit = {
            coroutineScope.launch {
                when (val result = authViewModel.sendPhoneOtp(fullNumber)) {
                    is Resource.Success -> {
                        errorMessage = null
                        val session = result.data
                        val targetPhone = session?.phoneNumber ?: fullNumber
                        onNext(targetPhone)
                    }
                    is Resource.Error -> {
                        errorMessage = result.message ?: "Could not send OTP"
                        isSending = false
                    }
                    is Resource.Loading -> Unit
                }
            }
        }

        (activity as? PhoneNumberActivity)?.startOtpSmsListening(requestOtp) ?: requestOtp()
    }

    Box(modifier = Modifier.fillMaxSize().background(Color.Black)) {
        // Background Image - UNCHANGED as requested
        Image(
            painter = painterResource(R.drawable.phoneauthbg),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )

        // Gradient overlay for contrast
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        listOf(
                            Color(0x1000030C),
                            Color(0x4200050C),
                            Color(0xA600040A)
                        )
                    )
                )
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding()
        ) {
            // TOP SECTION: Header + Hero + Sports icons
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .padding(horizontal = 22.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                // 1. TOP BRAND RAIL: appicon2 + text
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Image(
                        painter = painterResource(R.drawable.appicon2),
                        contentDescription = "SportsXtreme",
                        modifier = Modifier.size(44.dp)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Column {
                        Text(
                            text = "SportsXtreme",
                            color = Color.White,
                            fontSize = 19.sp,
                            fontWeight = FontWeight.Bold,
                            fontStyle = FontStyle.Italic
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = "EVERY GAME, EVERY GLORY",
                            color = Color(0xFFA0B2C4),
                            fontSize = 8.5.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.6.sp
                        )
                    }
                }

                // 2. HERO HEADLINE SECTION
                Column(modifier = Modifier.padding(vertical = 8.dp)) {
                    Text(
                        text = "Join the",
                        color = Color.White,
                        fontSize = 32.sp,
                        fontWeight = FontWeight.Bold,
                        fontStyle = FontStyle.Italic,
                        lineHeight = 36.sp
                    )
                    Text(
                        text = "SportsXtreme",
                        color = Color.White,
                        fontSize = 32.sp,
                        fontWeight = FontWeight.Bold,
                        fontStyle = FontStyle.Italic,
                        lineHeight = 36.sp
                    )
                    Text(
                        text = "Community",
                        color = Color(0xFFC1FF00), // Bright Neon Green
                        fontSize = 32.sp,
                        fontWeight = FontWeight.Bold,
                        fontStyle = FontStyle.Italic,
                        lineHeight = 36.sp
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = "Create your account to track matches,\njoin teams, tournaments and more.",
                        color = Color(0xFF9AAEC4),
                        fontSize = 12.5.sp,
                        lineHeight = 17.sp,
                        fontWeight = FontWeight.Normal
                    )
                }

                // 3. SPORTS ICONS STRIP
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Start,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val sports = listOf("🏏", "⚽", "🏐", "🏀", "🏸")
                    sports.forEachIndexed { index, icon ->
                        val isSelected = (index == 0)
                        Box(
                            modifier = Modifier
                                .size(42.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (isSelected) Color(0xFF04182B) else Color(0xFF04121F))
                                .border(
                                    width = if (isSelected) 1.5.dp else 1.dp,
                                    color = if (isSelected) Color(0xFF00A3FF) else Color(0x33189BE5),
                                    shape = RoundedCornerShape(12.dp)
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(text = icon, fontSize = 18.sp)
                        }
                        if (index < sports.lastIndex) {
                            Spacer(modifier = Modifier.width(10.dp))
                        }
                    }
                }
            }

            // DOWN CARD (BOTTOM CARD) - Wrap content height (decreased height as requested!)
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .wrapContentHeight()
                    .clip(RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp))
                    .border(
                        width = 1.dp,
                        brush = Brush.verticalGradient(
                            listOf(Color(0x801A3F66), Color(0x221A3F66))
                        ),
                        shape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp)
                    ),
                color = Color.Transparent
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.verticalGradient(
                                listOf(Color(0xFA051322), Color(0xFF020913))
                            )
                        )
                        .padding(horizontal = 22.dp, vertical = 20.dp)
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        // Title: Add Phone
                        Text(
                            text = "Add Phone",
                            color = Color.White,
                            fontSize = 25.sp,
                            fontWeight = FontWeight.Bold,
                            fontStyle = FontStyle.Italic,
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(4.dp))

                        // Subtitle: One more step to secure your Google signup.
                        Text(
                            text = "One more step to secure your Google signup.",
                            color = Color(0xFF90A1B5),
                            fontSize = 12.sp,
                            fontStyle = FontStyle.Italic,
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(14.dp))

                        // Status Pill / Badge
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center,
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(Color(0xFF09192A))
                                .border(1.dp, Color(0x801D3B5C), RoundedCornerShape(50))
                                .padding(horizontal = 16.dp, vertical = 7.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(Color(0xFFC1FF00))
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Phone OTP verification required",
                                color = Color(0xFFE2ECE5),
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                fontStyle = FontStyle.Italic
                            )
                        }
                        Spacer(modifier = Modifier.height(16.dp))

                        // Input Label: Phone Number
                        Text(
                            text = "Phone Number",
                            color = Color(0xFF90A0B2),
                            fontSize = 12.5.sp,
                            fontStyle = FontStyle.Italic,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 6.dp)
                        )

                        // Phone Field Container
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(52.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(Color(0xFF071524))
                                .border(
                                    width = if (isFocused) 1.5.dp else 1.dp,
                                    color = if (isFocused) Color(0xFFC1FF00) else Color(0x661C3858),
                                    shape = RoundedCornerShape(12.dp)
                                )
                                .padding(horizontal = 14.dp)
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.baseline_local_phone_24),
                                contentDescription = null,
                                tint = Color(0xFF8FA3B8),
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                text = "+91",
                                color = Color.White,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Spacer(modifier = Modifier.width(8.dp))

                            BasicTextField(
                                value = phoneText,
                                onValueChange = { newValue ->
                                    if (newValue.length <= 15 && newValue.all { it.isDigit() }) {
                                        phoneText = newValue
                                        errorMessage = null
                                    }
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .onFocusChanged { isFocused = it.isFocused },
                                textStyle = TextStyle(
                                    color = Color.White,
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.Bold,
                                    fontStyle = FontStyle.Italic
                                ),
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                                decorationBox = { innerTextField ->
                                    Box(contentAlignment = Alignment.CenterStart) {
                                        if (phoneText.isEmpty()) {
                                            Text(
                                                text = "Mobile Number",
                                                color = Color(0xFF4D5E70),
                                                fontSize = 16.sp,
                                                fontStyle = FontStyle.Italic
                                            )
                                        }
                                        innerTextField()
                                    }
                                }
                            )
                        }

                        // Error message container
                        Spacer(modifier = Modifier.height(6.dp))
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(18.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            if (!errorMessage.isNullOrEmpty()) {
                                Text(
                                    text = errorMessage!!,
                                    color = Color(0xFFFF5252),
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }

                        // Next Button
                        val isReady = phoneText.length >= 10
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(52.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(
                                    Brush.horizontalGradient(
                                        listOf(Color(0xFFC1FF00), Color(0xFF00D2FF))
                                    )
                                )
                                .alpha(if (isReady && !isSending) 1f else 0.62f)
                                .clickable(enabled = isReady && !isSending) {
                                    submitPhone()
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center
                            ) {
                                Text(
                                    text = if (isSending) "Sending OTP..." else "Next",
                                    color = Color(0xFF0E1A00),
                                    fontSize = 17.sp,
                                    fontWeight = FontWeight.Bold,
                                    fontStyle = FontStyle.Italic
                                )
                                if (!isSending) {
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                                        contentDescription = null,
                                        tint = Color(0xFF0E1A00),
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                        }
                        Spacer(modifier = Modifier.height(14.dp))

                        // Back to Sign Up Link
                        Text(
                            text = "Back to Sign Up",
                            color = Color(0xFF38B6FF),
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.Bold,
                            fontStyle = FontStyle.Italic,
                            textAlign = TextAlign.Center,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    (context as? Activity)?.finish()
                                }
                                .padding(vertical = 4.dp)
                        )
                    }
                }
            }
        }
    }
}
