package com.sportsxtreme.app.presentation.auth

import com.sportsxtreme.app.R
import com.sportsxtreme.app.common.Resource
import com.sportsxtreme.app.common.WindowInsetsUtils
import com.sportsxtreme.app.data.di.AuthDependencies
import com.sportsxtreme.app.presentation.tournament.*
import com.sportsxtreme.app.presentation.components.*
import com.sportsxtreme.app.presentation.auth.*
import com.sportsxtreme.app.presentation.scoring.*
import com.sportsxtreme.app.presentation.match.*
import com.sportsxtreme.app.presentation.media.*
import com.sportsxtreme.app.presentation.home.*
import com.sportsxtreme.app.presentation.team.*
import com.sportsxtreme.app.presentation.profile.*
import com.sportsxtreme.app.presentation.store.*
import android.content.Context
import android.util.Log
import android.os.SystemClock
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.text.InputType
import android.text.SpannableString
import android.text.Spanned
import android.text.method.PasswordTransformationMethod
import android.text.style.ForegroundColorSpan
import android.text.style.StyleSpan
import android.util.AttributeSet
import android.util.Patterns
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Space
import android.widget.TextView
import android.widget.ProgressBar
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenParsingException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlin.math.max
import kotlin.math.min

class LoginScreenView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : FrameLayout(context, attrs) {

    private val primaryFixed = Color.rgb(193, 255, 0)
    private val onPrimary = Color.rgb(24, 34, 0)
    private val splashTitleBlue = Color.rgb(0, 127, 255)
    private val panelColor = Color.argb(186, 4, 7, 7)

    private lateinit var emailInput: EditText
    private lateinit var passwordInput: EditText
    private lateinit var errorMessageView: TextView
    private lateinit var loginButton: TextView
    private lateinit var googleLoginButton: LinearLayout
    private val authViewModel = AuthDependencies.authViewModel()
    private val loginScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val credentialManager = CredentialManager.create(context)
    private var isLoginLoading = false

    init {
        isFocusable = true
        isFocusableInTouchMode = true
        setBackgroundColor(Color.BLACK)
        addView(AuthBackgroundView(context), LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        addView(createContent(context), LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
    }

    private fun createContent(context: Context): View {
        val density = resources.displayMetrics.density
        val scrollView = ScrollView(context).apply {
            setFillViewport(true)
            clipToPadding = false
        }

        val content = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(22), dp(34), dp(22), dp(28))
            WindowInsetsUtils.applySystemBarsPadding(this, applyBottom = false)
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        }

        content.addView(LogoMarkView(context), LinearLayout.LayoutParams(dp(98), dp(58)).apply {
            bottomMargin = dp(4)
        })
        content.addView(BrandWordmarkView(context), LinearLayout.LayoutParams(dp(210), dp(28)).apply {
            bottomMargin = dp(34)
        })

        content.addView(titleText("LOGIN", 34f, Color.WHITE).apply {
            setShadowLayer(3.5f * density, 2f * density, 2f * density, splashTitleBlue)
        }, fullWidthParams())

        content.addView(TextView(context).apply {
            text = context.getString(R.string.str_welcome_back_to_the_)
            setTextColor(Color.rgb(218, 229, 210))
            textSize = 12f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
            includeFontPadding = false
        }, fullWidthParams(top = dp(8), bottom = dp(22)))

        emailInput = addField(content, "EMAIL", "ATHLETE@DOMAIN.COM", InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS).apply {
            setText("")
        }
        passwordInput = addField(content, "PASSWORD", "********", InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD).apply {
            transformationMethod = PasswordTransformationMethod.getInstance()
        }

        errorMessageView = errorMessage(context)
        content.addView(errorMessageView, fullWidthParams(bottom = dp(8)))
        content.addView(primaryButton(context), fullWidthParams(bottom = dp(18), height = dp(52)))
        content.addView(divider(context), fullWidthParams(bottom = dp(16), height = dp(18)))
        content.addView(socialRow(context), fullWidthParams(bottom = dp(26), height = dp(44)))
        content.addView(signupPrompt(context), fullWidthParams(bottom = dp(8), height = dp(28)))
        content.addView(privacyPolicyLink(context), fullWidthParams(top = dp(2), bottom = dp(4), height = dp(22)))
        content.addView(Space(context), LinearLayout.LayoutParams(1, dp(8)))

        scrollView.addView(content)
        return scrollView
    }

    private fun addField(parent: LinearLayout, label: String, hint: String, inputType: Int): EditText {
        parent.addView(TextView(context).apply {
            text = label
            setTextColor(primaryFixed)
            textSize = 8.5f
            letterSpacing = 0.04f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD_ITALIC)
            includeFontPadding = false
        }, fullWidthParams(bottom = dp(6)))

        val editText = EditText(context).apply {
            this.hint = hint
            this.inputType = inputType
            setSingleLine(true)
            setTextColor(Color.WHITE)
            setHintTextColor(Color.rgb(76, 86, 88))
            textSize = 13f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD_ITALIC)
            includeFontPadding = false
            setPadding(dp(12), 0, dp(12), 0)
            background = fieldBackground(false)
            setOnFocusChangeListener { view, hasFocus ->
                view.background = fieldBackground(hasFocus)
            }
        }

        parent.addView(editText, fullWidthParams(bottom = dp(14), height = dp(42)))
        return editText
    }

    private fun errorMessage(context: Context): TextView {
        return TextView(context).apply {
            visibility = View.GONE
            setTextColor(Color.rgb(255, 112, 112))
            textSize = 11f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            includeFontPadding = false
        }
    }

    private fun primaryButton(context: Context): View {
        val container = FrameLayout(context)
        val button = TextView(context).apply {
            loginButton = this
            text = context.getString(R.string.str_login)
            gravity = Gravity.CENTER
            setTextColor(onPrimary)
            textSize = 14f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD_ITALIC)
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(7).toFloat()
                setColor(primaryFixed)
            }
            setOnClickListener {
                handleLogin(context)
            }
        }
        container.addView(button, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        container.addView(ProgressBar(context).apply {
            isIndeterminate = true
            visibility = View.GONE
            tag = "auth_loading_spinner"
        }, FrameLayout.LayoutParams(dp(22), dp(22), Gravity.END or Gravity.CENTER_VERTICAL).apply { rightMargin = dp(14) })
        return container
    }

    private fun handleLogin(context: Context) {
        if (isLoginLoading) return

        val email = emailInput.text.toString().trim()
        val password = passwordInput.text.toString()
        Log.d("LoginScreenView", "[AUTH] handleLogin triggered for email: '$email'")
        val validationError = validateLogin(email, password)
        if (validationError != null) {
            Log.w("LoginScreenView", "[AUTH] handleLogin validation error: $validationError")
            showError(validationError)
            return
        }

        setLoading(true)
        loginScope.launch {
            val authStartedAt = SystemClock.elapsedRealtime()
            Log.d("LoginScreenView", "[AUTH] Calling authViewModel.signInWithEmailAndPassword...")
            val result = authViewModel.signInWithEmailAndPassword(email, password)
            Log.i("LoginScreenView", "[AUTH] Email/password Firebase sign-in completed in ${SystemClock.elapsedRealtime() - authStartedAt}ms")
            when (result) {
                is Resource.Success -> {
                    Log.i("LoginScreenView", "[AUTH] handleLogin SUCCESS! User UID: ${result.data?.id}, name: ${result.data?.name}")
                    showError(null)
                    GuestExperiencePreferences.clearPhoneSignupPending(context, result.data?.id)
                    (context as? MainActivity)?.showHomeScreen()
                }
                is Resource.Error -> {
                    Log.e("LoginScreenView", "[AUTH] handleLogin FAILED: ${result.message}")
                    showError(result.message ?: "Login failed")
                }
                is Resource.Loading -> Unit
            }
            setLoading(false)
        }
    }

    private fun validateLogin(email: String, password: String): String? {
        return when {
            email.isBlank() -> "Email is required"
            !Patterns.EMAIL_ADDRESS.matcher(email).matches() -> "Enter a valid email"
            password.isBlank() -> "Password is required"
            password.length < 6 -> "Password must be at least 6 characters"
            else -> null
        }
    }

    private fun setLoading(loading: Boolean) {
        isLoginLoading = loading
        loginButton.isEnabled = !loading
        loginButton.alpha = if (loading) 0.72f else 1f
        loginButton.text = if (loading) "LOGGING IN..." else context.getString(R.string.str_login)
        (loginButton.parent as? ViewGroup)?.findViewWithTag<View>("auth_loading_spinner")?.visibility = if (loading) View.VISIBLE else View.GONE
        googleLoginButton.isEnabled = !loading
        googleLoginButton.alpha = if (loading) 0.72f else 1f
    }

    private fun showError(message: String?) {
        errorMessageView.setTextColor(Color.rgb(255, 112, 112))
        errorMessageView.text = message.orEmpty()
        errorMessageView.visibility = if (message.isNullOrBlank()) View.GONE else View.VISIBLE
    }

    private fun showMessage(message: String) {
        errorMessageView.setTextColor(Color.rgb(255, 210, 96))
        errorMessageView.text = message
        errorMessageView.visibility = View.VISIBLE
    }

    private fun divider(context: Context): View {
        return LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            addView(lineView(context), LinearLayout.LayoutParams(0, dp(1), 1f))
            addView(TextView(context).apply {
                text = context.getString(R.string.str_or_continue_with)
                setTextColor(Color.rgb(108, 118, 101))
                textSize = 8f
                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD_ITALIC)
                includeFontPadding = false
                gravity = Gravity.CENTER
                setPadding(dp(12), 0, dp(12), 0)
            }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.MATCH_PARENT))
            addView(lineView(context), LinearLayout.LayoutParams(0, dp(1), 1f))
        }
    }

    private fun lineView(context: Context): View {
        return View(context).apply {
            setBackgroundColor(Color.argb(66, 193, 255, 0))
        }
    }

    private fun socialRow(context: Context): View {
        return LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            googleLoginButton = socialButton(context, "Sign In With Google", R.drawable.googleicon).apply {
                setOnClickListener {
                    handleGoogleLogin(context)
                }
            }
            addView(googleLoginButton, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.MATCH_PARENT))
        }
    }

    private fun handleGoogleLogin(context: Context) {
        if (isLoginLoading) return

        Log.d("LoginScreenView", "[AUTH] handleGoogleLogin triggered")
        val serverClientId = googleServerClientId(context)
        if (serverClientId.isNullOrBlank()) {
            Log.e("LoginScreenView", "[AUTH] handleGoogleLogin error: serverClientId is null/blank")
            showError("Firebase did not generate a Google web client ID. Check the Google provider setup and app/google-services.json, then rebuild.")
            return
        }

        setLoading(true)
        loginScope.launch {
            try {
                val credentialStartedAt = SystemClock.elapsedRealtime()
                val googleSignInOption = GetSignInWithGoogleOption.Builder(serverClientId)
                    .build()
                val request = GetCredentialRequest.Builder()
                    .addCredentialOption(googleSignInOption)
                    .build()
                val result = credentialManager.getCredential(context, request)
                Log.i("LoginScreenView", "[AUTH] Google credential acquisition completed in ${SystemClock.elapsedRealtime() - credentialStartedAt}ms")
                val credential = result.credential

                if (credential is CustomCredential &&
                    credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
                ) {
                    val googleCredential = GoogleIdTokenCredential.createFrom(credential.data)
                    Log.d("LoginScreenView", "[AUTH] Google ID token received. Calling signInWithGoogle...")
                    val authStartedAt = SystemClock.elapsedRealtime()
                    val authResult = authViewModel.signInWithGoogle(
                        googleCredential.idToken,
                        existingAccountOnly = true
                    )
                    Log.i("LoginScreenView", "[AUTH] Google Firebase sign-in completed in ${SystemClock.elapsedRealtime() - authStartedAt}ms")
                    when (authResult) {
                        is Resource.Success -> {
                            val user = authResult.data?.user
                            Log.i("LoginScreenView", "[AUTH] signInWithGoogle SUCCESS! User UID: ${user?.id}")
                            showError(null)
                            GuestExperiencePreferences.clearPhoneSignupPending(context, user?.id)
                            // Immediately navigate to home screen on success for super fast login/signup
                            (context as? MainActivity)?.showHomeScreen()
                        }
                        is Resource.Error -> {
                            Log.e("LoginScreenView", "[AUTH] signInWithGoogle FAILED: ${authResult.message}")
                            showError(authResult.message ?: "Google login failed")
                        }
                        is Resource.Loading -> Unit
                    }
                } else {
                    Log.e("LoginScreenView", "[AUTH] handleGoogleLogin failed: Credential is not GoogleIdTokenCredential")
                    showError("Google login did not return a valid account.")
                }
            } catch (error: GetCredentialCancellationException) {
                Log.d("LoginScreenView", "[AUTH] handleGoogleLogin cancelled by user")
                showError(null)
            } catch (error: GetCredentialException) {
                Log.e("LoginScreenView", "[AUTH] handleGoogleLogin GetCredentialException: ${error.message}", error)
                showError(error.message ?: "Google login failed")
            } catch (error: GoogleIdTokenParsingException) {
                Log.e("LoginScreenView", "[AUTH] handleGoogleLogin GoogleIdTokenParsingException: ${error.message}", error)
                showError("Google login response could not be read.")
            } finally {
                setLoading(false)
            }
        }
    }

    private fun googleServerClientId(context: Context): String? {
        return runCatching { context.getString(R.string.default_web_client_id) }.getOrNull()?.takeIf { it.isNotBlank() }
    }

    private fun socialButton(context: Context, label: String, iconRes: Int?): LinearLayout {
        return LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(24).toFloat()
                setColor(Color.rgb(26, 26, 26))
            }

            if (iconRes != null) {
                addView(ImageView(context).apply {
                    setImageResource(iconRes)
                    scaleType = ImageView.ScaleType.FIT_CENTER
                    contentDescription = "$label icon"
                }, LinearLayout.LayoutParams(dp(18), dp(18)).apply {
                    rightMargin = dp(10)
                })
            } else {
                addView(TextView(context).apply {
                    text = context.getString(R.string.str_a)
                    gravity = Gravity.CENTER
                    setTextColor(Color.WHITE)
                    textSize = 9f
                    typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD_ITALIC)
                }, LinearLayout.LayoutParams(dp(14), dp(14)).apply {
                    rightMargin = dp(8)
                })
            }

            addView(TextView(context).apply {
                text = label
                gravity = Gravity.CENTER
                setTextColor(Color.WHITE)
                textSize = 13f
                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
                includeFontPadding = false
            }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        }
    }

    private fun signupPrompt(context: Context): TextView {
        val text = SpannableString(context.getString(R.string.str_new_to_sportsxtreme_))
        val start = text.indexOf(context.getString(R.string.str_sign_up))
        text.setSpan(ForegroundColorSpan(primaryFixed), start, text.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        text.setSpan(StyleSpan(Typeface.BOLD_ITALIC), start, text.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        return TextView(context).apply {
            this.text = text
            gravity = Gravity.CENTER
            setTextColor(Color.rgb(242, 244, 215))
            textSize = 11f
            includeFontPadding = false
            setOnClickListener {
                (context as? MainActivity)?.showSignupScreen()
            }
        }
    }

    private fun privacyPolicyLink(context: Context): TextView = TextView(context).apply {
        text = "Privacy Policy"
        gravity = Gravity.CENTER
        setTextColor(Color.rgb(193, 255, 0))
        textSize = 10f
        includeFontPadding = false
        contentDescription = "Open Privacy Policy"
        isClickable = true
        isFocusable = true
        setOnClickListener {
            context.startActivity(WebPageActivity.intent(context, "/app-privacy-policy"))
        }
    }

    private fun titleText(text: String, size: Float, color: Int): TextView {
        return TextView(context).apply {
            this.text = text
            setTextColor(color)
            textSize = size
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD_ITALIC)
            includeFontPadding = false
        }
    }

    private fun fullWidthParams(top: Int = 0, bottom: Int = 0, height: Int = LinearLayout.LayoutParams.WRAP_CONTENT): LinearLayout.LayoutParams {
        return LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, height).apply {
            topMargin = top
            bottomMargin = bottom
        }
    }

    private fun fieldBackground(focused: Boolean): GradientDrawable {
        return GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dp(5).toFloat()
            setColor(if (focused) Color.argb(222, 7, 13, 13) else panelColor)
            setStroke(dp(1), if (focused) primaryFixed else Color.argb(58, 255, 255, 255))
        }
    }

    private fun dp(value: Int): Int {
        return (value * resources.displayMetrics.density + 0.5f).toInt()
    }

    override fun onDetachedFromWindow() {
        loginScope.cancel()
        super.onDetachedFromWindow()
    }

    private class LogoMarkView(context: Context) : View(context) {
        private val appIcon: Bitmap? = BitmapFactory.decodeResource(resources, R.drawable.appicon)
        private val source = Rect()
        private val bounds = RectF()
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val bitmapPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        private var logoShader: Shader? = null

        init {
            appIcon?.let { bitmap ->
                source.set(
                    (bitmap.width * 0.2f).toInt(),
                    (bitmap.height * 0.34f).toInt(),
                    (bitmap.width * 0.84f).toInt(),
                    (bitmap.height * 0.62f).toInt()
                )
            }
        }

        override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
            super.onSizeChanged(w, h, oldw, oldh)
            val wf = w.toFloat()
            val hf = h.toFloat()
            if (wf > 0 && hf > 0) {
                val cx = wf / 2f
                val cy = hf / 2f
                val density = resources.displayMetrics.density
                logoShader = LinearGradient(
                    cx - 52f * density, cy, cx + 52f * density, cy,
                    intArrayOf(Color.TRANSPARENT, Color.argb(46, 193, 255, 0), Color.argb(88, 193, 255, 0), Color.argb(46, 193, 255, 0), Color.TRANSPARENT),
                    floatArrayOf(0f, 0.24f, 0.5f, 0.76f, 1f), Shader.TileMode.CLAMP
                )
            }
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val density = resources.displayMetrics.density
            val w = width.toFloat()
            val h = height.toFloat()
            val cx = w / 2f
            val cy = h / 2f

            paint.shader = logoShader
            bounds.set(cx - 52f * density, cy - 6f * density, cx + 52f * density, cy + 6f * density)
            canvas.drawRoundRect(bounds, 6f * density, 6f * density, paint)
            paint.shader = null
            paint.color = Color.argb(172, 193, 255, 0)
            bounds.set(cx - 34f * density, cy + 20f * density, cx + 34f * density, cy + 22f * density)
            canvas.drawRoundRect(bounds, 1f * density, 1f * density, paint)

            val bitmap = appIcon ?: return
            if (source.isEmpty) return
            val iconWidth = min(w * 0.86f, 86f * density)
            val iconHeight = iconWidth * source.height() / source.width()
            bounds.set(cx - iconWidth / 2f, cy - iconHeight / 2f, cx + iconWidth / 2f, cy + iconHeight / 2f)
            canvas.drawBitmap(bitmap, source, bounds, bitmapPaint)
        }
    }

    private inner class BrandWordmarkView(context: Context) : View(context) {
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG)

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            paint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD_ITALIC)
            paint.textSize = min(width / 11.2f, 18f * resources.displayMetrics.density)
            paint.letterSpacing = 0.03f
            val sports = "SPORTS"
            val x = "X"
            val treme = "TREME"
            val total = paint.measureText(sports) + paint.measureText(x) + paint.measureText(treme) + 2f
            var left = width / 2f - total / 2f
            val baseline = height * 0.68f

            paint.color = Color.rgb(236, 243, 238)
            canvas.drawText(sports, left, baseline, paint)
            left += paint.measureText(sports) + 1f
            paint.color = splashTitleBlue
            canvas.drawText(x, left, baseline, paint)
            left += paint.measureText(x) * 0.93f
            canvas.drawText(treme, left, baseline, paint)
        }
    }
}
