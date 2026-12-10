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
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Check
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
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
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
    val compact = LocalConfiguration.current.screenHeightDp < 760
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
                            Color(0x3000030C),
                            Color(0x7000050C),
                            Color(0xF000040A)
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
                .verticalScroll(rememberScrollState())
                // Give the card the remaining viewport height, but let the form scroll when needed.
                .height(IntrinsicSize.Min)
        ) {
            // Upper Section
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 12.dp, bottom = 16.dp)
            ) {
                // Top Branding Header
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(horizontal = 22.dp, vertical = 12.dp)
                ) {
                    Image(
                        painter = painterResource(R.drawable.appicon2),
                        contentDescription = null,
                        modifier = Modifier
                            .size(if (compact) 48.dp else 58.dp)
                            .clip(RoundedCornerShape(12.dp))
                    )
                    Spacer(modifier = Modifier.width(14.dp))
                    Column {
                        Text(
                            text = "SportsXtreme",
                            color = Color.White,
                            fontSize = if (compact) 22.sp else 26.sp,
                            fontWeight = FontWeight.Black,
                            fontStyle = FontStyle.Italic,
                            letterSpacing = (-0.5).sp
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = "EVERY GAME, EVERY GLORY",
                            color = Color(0xFF00A3FF),
                            fontSize = if (compact) 10.sp else 11.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 1.5.sp
                        )
                    }
                }

                Spacer(modifier = Modifier.height(if (compact) 14.dp else 24.dp))

                // Community Headline
                CommunityHeadline(compact)

                Spacer(modifier = Modifier.height(if (compact) 14.dp else 22.dp))

                // Community Benefits
                CommunityBenefits(compact)

                Spacer(modifier = Modifier.height(if (compact) 16.dp else 24.dp))

                // Sports Icons Row (just upper to card)
                SportsIconsRow()
            }

            // Bottom Phone Verification Card
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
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
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                listOf(Color(0xFA051322), Color(0xFF020913))
                            )
                        )
                        .padding(horizontal = 22.dp, vertical = 20.dp)
                ) {
                    Column(
                        modifier = Modifier.fillMaxSize(),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Spacer(Modifier.weight(0.6f))
                        Text(
                            text = "Verify your phone",
                            color = Color.White,
                            fontSize = 24.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = (-0.4).sp,
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "We’ll text you a code to finish signing up.",
                            color = Color(0xFFB8CBE0),
                            fontSize = 14.sp,
                            lineHeight = 20.sp,
                            textAlign = TextAlign.Center,
                            style = TextStyle(lineBreak = LineBreak.Heading)
                        )
                        Spacer(modifier = Modifier.height(20.dp))
                        Spacer(Modifier.weight(1f))

                        Text(
                            text = "Phone number",
                            color = Color(0xFFD3E1F0),
                            fontSize = 14.sp,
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
                                .heightIn(min = 52.dp)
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
                                    fontWeight = FontWeight.Medium
                                ),
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                                decorationBox = { innerTextField ->
                                    Box(contentAlignment = Alignment.CenterStart) {
                                        if (phoneText.isEmpty()) {
                                            Text(
                                                text = "Enter number",
                                                color = Color(0xFF94A9BF),
                                                fontSize = 16.sp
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
                                .heightIn(min = 18.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            if (!errorMessage.isNullOrEmpty()) {
                                Text(
                                    text = errorMessage!!,
                                    color = Color(0xFFFF9393),
                                    fontSize = 13.sp,
                                    lineHeight = 18.sp,
                                    modifier = Modifier.padding(bottom = 8.dp),
                                    textAlign = TextAlign.Center
                                )
                            }
                        }

                        Spacer(Modifier.weight(1f))

                        // Next Button
                        val isReady = phoneText.length >= 10
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 52.dp)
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
                                    text = if (isSending) "Sending code…" else "Send code",
                                    color = Color(0xFF0E1A00),
                                    fontSize = 17.sp,
                                    fontWeight = FontWeight.Bold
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
                        Spacer(Modifier.weight(0.6f))

                        // Back to Sign Up Link
                        Text(
                            text = "Back to sign up",
                            color = Color(0xFF38B6FF),
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            textAlign = TextAlign.Center,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    (context as? Activity)?.finish()
                                }
                                .padding(vertical = 4.dp)
                        )
                        Spacer(Modifier.weight(0.4f))
                    }
                }
            }
        }
    }
}

@Composable
private fun CommunityHeadline(compact: Boolean) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 22.dp)
    ) {
        // Kicker badge row
        Row(
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(width = 24.dp, height = 4.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(
                        Brush.horizontalGradient(
                            listOf(Color(0xFF00D2FF), Color(0xFFC1FF00))
                        )
                    )
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = "JOIN THE COMMUNITY",
                color = Color(0xFF63D9FF),
                fontSize = if (compact) 11.sp else 12.sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = 2.sp
            )
        }

        Spacer(modifier = Modifier.height(6.dp))

        // Main Headline text with consistent line height and crisp font size
        Text(
            text = buildAnnotatedString {
                append("SportsXtreme\n")
                withStyle(SpanStyle(color = Color(0xFFC1FF00))) {
                    append("Community")
                }
            },
            color = Color.White,
            fontSize = if (compact) 32.sp else 38.sp,
            fontWeight = FontWeight.Black,
            fontStyle = FontStyle.Italic,
            lineHeight = if (compact) 36.sp else 44.sp,
            letterSpacing = (-0.5).sp
        )
    }
}

@Composable
private fun CommunityBenefits(compact: Boolean) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 22.dp),
        verticalArrangement = Arrangement.spacedBy(if (compact) 8.dp else 10.dp)
    ) {
        listOf("Track matches in real-time", "Join local & national teams", "Enter exciting tournaments").forEach { benefit ->
            Row(
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(20.dp)
                        .clip(CircleShape)
                        .background(Color(0x2200A3FF))
                        .border(1.dp, Color(0x6600A3FF), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Check,
                        contentDescription = null,
                        tint = Color(0xFF00A3FF),
                        modifier = Modifier.size(12.dp)
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Text(
                    text = benefit,
                    color = Color(0xFFE2EFFC),
                    fontSize = if (compact) 14.sp else 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 0.2.sp
                )
            }
        }
    }
}

@Composable
private fun SportsIconsRow() {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 22.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        val sports = listOf("🏏", "⚽", "🏐", "🏀", "🏸")
        sports.forEachIndexed { index, icon ->
            val isSelected = (index == 0)
            Box(
                modifier = Modifier
                    .size(46.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(
                        if (isSelected) {
                            Brush.verticalGradient(
                                listOf(Color(0xFF0A2E4E), Color(0xFF04192D))
                            )
                        } else {
                            Brush.verticalGradient(
                                listOf(Color(0xFF0A1C2C), Color(0xFF04101B))
                            )
                        }
                    )
                    .border(
                        width = if (isSelected) 1.5.dp else 1.dp,
                        color = if (isSelected) Color(0xFFC1FF00) else Color(0x3300A3FF),
                        shape = RoundedCornerShape(14.dp)
                    ),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = icon,
                    fontSize = 20.sp
                )
            }
        }
    }
}
