package com.sportsxtreme.app.presentation.auth

import android.util.Log
import com.sportsxtreme.app.common.Resource
import com.sportsxtreme.app.domain.model.AuthSession
import com.sportsxtreme.app.domain.model.EmailSignupRequest
import com.sportsxtreme.app.domain.model.PendingUserProfile
import com.sportsxtreme.app.domain.model.PhoneAuthSession
import com.sportsxtreme.app.domain.model.User
import com.sportsxtreme.app.domain.usecase.AuthUseCases
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.functions.FirebaseFunctions
import com.google.firebase.functions.FirebaseFunctionsException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.tasks.await

class AuthViewModel(
    private val useCases: AuthUseCases
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val _state = MutableStateFlow(AuthState(authenticatedUser = useCases.getCurrentUser()))
    val state: StateFlow<AuthState> = _state.asStateFlow()

    suspend fun createEmailAccount(name: String, email: String, password: String, phoneNumber: String): Resource<AuthSession> {
        setLoading()
        val result = useCases.createEmailAccount(
            EmailSignupRequest(
                name = name,
                email = email,
                password = password,
                phoneNumber = phoneNumber
            )
        )
        return result.also { updateAuthSession(it) }
    }

    suspend fun resendEmailVerification(): Resource<Unit> {
        _state.value = state.value.copy(
            isLoading = true,
            emailVerificationStatus = EmailVerificationStatus.ResendingEmail,
            errorMessage = null
        )
        val result = useCases.resendEmailVerification()
        return when (result) {
            is Resource.Success -> {
                _state.value = state.value.copy(
                    isLoading = false,
                    emailVerificationStatus = EmailVerificationStatus.ResendSuccess,
                    errorMessage = null
                )
                Resource.Success(Unit)
            }
            is Resource.Error -> {
                val message = result.message ?: "Could not resend verification email"
                _state.value = state.value.copy(
                    isLoading = false,
                    emailVerificationStatus = EmailVerificationStatus.Failure,
                    errorMessage = message
                )
                Resource.Error(message)
            }
            is Resource.Loading -> Resource.Loading()
        }
    }

    suspend fun confirmEmailVerification(): Resource<User> {
        val pendingUser = state.value.pendingAuthSession?.user
            ?: useCases.getCurrentUser()
            ?: return Resource.Error("No authenticated account is waiting for email verification.")
        _state.value = state.value.copy(
            isLoading = true,
            emailVerificationStatus = EmailVerificationStatus.CheckingVerification,
            errorMessage = null
        )

        return when (val result = useCases.checkEmailVerification()) {
            is Resource.Success -> {
                if (result.data == true) {
                    completeAuthentication(pendingUser.copy(isEmailVerified = true))
                } else {
                    val message = "Your email has not been verified yet."
                    _state.value = state.value.copy(
                        isLoading = false,
                        emailVerificationStatus = EmailVerificationStatus.NotVerified,
                        errorMessage = message
                    )
                    Resource.Error(message)
                }
            }
            is Resource.Error -> {
                val message = result.message ?: "Could not check email verification"
                _state.value = state.value.copy(
                    isLoading = false,
                    emailVerificationStatus = EmailVerificationStatus.Failure,
                    errorMessage = message
                )
                Resource.Error(message)
            }
            is Resource.Loading -> Resource.Loading()
        }
    }

    suspend fun signInWithGoogle(idToken: String, existingAccountOnly: Boolean = false): Resource<AuthSession> {
        setLoading()
        val result = useCases.signInWithGoogle(idToken, existingAccountOnly)
        if (result is Resource.Success) {
            val access = assertAccountAccess()
            if (access is Resource.Error) {
                val denied = Resource.Error<AuthSession>(access.message ?: "This account cannot be used.")
                return denied.also { updateAuthSession(it) }
            }
        }
        return result.also { updateAuthSession(it) }
    }

    suspend fun signInWithEmailAndPassword(email: String, password: String): Resource<User> {
        _state.value = state.value.copy(isLoading = true, errorMessage = null)
        return when (val result = useCases.signInWithEmailAndPassword(email, password)) {
            is Resource.Success -> {
                val session = result.data ?: return Resource.Error("Login returned an empty account.")
                val access = assertAccountAccess()
                if (access is Resource.Error) {
                    val denied = Resource.Error<User>(access.message ?: "This account cannot be used.")
                    setError(denied.message ?: "This account cannot be used.")
                    return denied
                }
                completeAuthenticationInBackground(session.user)
            }
            is Resource.Error -> {
                val message = result.message ?: "Login failed"
                _state.value = state.value.copy(isLoading = false, errorMessage = message)
                Resource.Error(message)
            }
            is Resource.Loading -> Resource.Loading()
        }
    }

    suspend fun sendLoginEmailLink(email: String): Resource<Unit> {
        _state.value = state.value.copy(isLoading = true, errorMessage = null)
        return when (val result = useCases.sendLoginEmailLink(email)) {
            is Resource.Success -> {
                _state.value = state.value.copy(isLoading = false, errorMessage = null)
                Resource.Success(Unit)
            }
            is Resource.Error -> {
                val message = result.message ?: "Could not send login link"
                _state.value = state.value.copy(isLoading = false, errorMessage = message)
                Resource.Error(message)
            }
            is Resource.Loading -> Resource.Loading()
        }
    }

    suspend fun completeEmailLinkLogin(email: String, link: String? = null): Resource<User> {
        _state.value = state.value.copy(isLoading = true, errorMessage = null)
        return when (val result = useCases.completeEmailLinkLogin(email, link)) {
            is Resource.Success -> {
                val session = result.data ?: return Resource.Error("Login returned an empty account.")
                completeAuthentication(session.user.copy(isEmailVerified = true))
            }
            is Resource.Error -> {
                val message = result.message ?: "Login failed"
                _state.value = state.value.copy(isLoading = false, errorMessage = message)
                Resource.Error(message)
            }
            is Resource.Loading -> Resource.Loading()
        }
    }

    fun handleIncomingEmailLink(link: String?): Boolean {
        if (link.isNullOrBlank()) return false
        return useCases.handleIncomingEmailLink(link)
    }

    fun hasPendingEmailSignInLink(): Boolean {
        return useCases.getPendingEmailLink.hasPendingLink()
    }

    fun pendingEmailForLink(): String? {
        return useCases.getPendingEmailLink.pendingEmail()
    }

    fun receiveSmsMessage(message: String) {
        _state.value = state.value.copy(smsMessage = message)
    }

    fun clearSmsMessage() {
        _state.value = state.value.copy(smsMessage = null)
    }

    suspend fun completePendingAuthentication(): Resource<User> {
        val authSession = state.value.pendingAuthSession
            ?: return Resource.Error("No authenticated account is waiting to be completed.")
        return completeAuthenticationInBackground(authSession.user)
    }

    private suspend fun completeAuthenticationInBackground(user: User): Resource<User> {
        val access = assertAccountAccess()
        if (access is Resource.Error) {
            setError(access.message ?: "This account cannot be used.")
            return Resource.Error(access.message ?: "This account cannot be used.")
        }
        _state.value = state.value.copy(
            isLoading = false,
            pendingAuthSession = null,
            pendingPhoneSession = null,
            authenticatedUser = user,
            emailVerificationStatus = if (user.isEmailVerified) {
                EmailVerificationStatus.Verified
            } else {
                state.value.emailVerificationStatus
            },
            errorMessage = null
        )
        com.sportsxtreme.app.common.FirebaseInAppMessagingHelper.syncInAppMessagingState(user.id)

        scope.launch {
            val result = withTimeoutOrNull(PROFILE_WRITE_TIMEOUT_MS) {
                useCases.createOrUpdateUserProfile(
                    PendingUserProfile(
                        id = user.id,
                        name = user.name,
                        email = user.email,
                        phoneNumber = user.mobileNumber,
                        profilePhotoUrl = user.profilePhotoUrl,
                        authProvider = user.authProvider,
                        isEmailVerified = user.isEmailVerified,
                        isPhoneVerified = user.isPhoneVerified
                    )
                )
            }
            when (result) {
                is Resource.Success -> Log.d(TAG, "[AUTH] Background profile sync completed for uid=${user.id}")
                is Resource.Error -> Log.w(TAG, "[AUTH] Background profile sync failed for uid=${user.id}: ${result.message}")
                is Resource.Loading, null -> Log.w(TAG, "[AUTH] Background profile sync timed out for uid=${user.id}")
            }
        }
        return Resource.Success(user)
    }

    private suspend fun assertAccountAccess(): Resource<Unit> = try {
        FirebaseFunctions.getInstance()
            .getHttpsCallable("assertAccountAccess")
            .call()
            .await()
        Resource.Success(Unit)
    } catch (error: Exception) {
        val functionsError = error as? FirebaseFunctionsException
        Log.e(
            TAG,
            "[AUTH] assertAccountAccess failed; code=${functionsError?.code}, " +
                "details=${functionsError?.details}, message=${error.localizedMessage}",
            error
        )
        // A failed network request says nothing about whether the account is valid.
        // Keep the locally restored Firebase session so offline launches remain usable.
        val isTransientNetworkFailure = functionsError?.code == FirebaseFunctionsException.Code.UNAVAILABLE ||
            functionsError?.code == FirebaseFunctionsException.Code.DEADLINE_EXCEEDED ||
            functionsError?.code == FirebaseFunctionsException.Code.RESOURCE_EXHAUSTED ||
            error is java.io.IOException
        if (!isTransientNetworkFailure) {
            FirebaseAuth.getInstance().signOut()
            _state.value = state.value.copy(
                isLoading = false,
                authenticatedUser = null,
                pendingAuthSession = null,
                pendingPhoneSession = null,
                errorMessage = error.localizedMessage ?: "This account cannot be used."
            )
        }
        Resource.Error(error.localizedMessage ?: "This account cannot be used.")
    }

    suspend fun restoreCurrentSession(): Resource<User>? {
        val user = state.value.authenticatedUser ?: useCases.getCurrentUser() ?: return null
        val access = assertAccountAccess()
        if (access is Resource.Error) return Resource.Error(access.message ?: "This account cannot be used.")
        _state.value = state.value.copy(
            authenticatedUser = user,
            emailVerificationStatus = if (user.isEmailVerified) EmailVerificationStatus.Verified else state.value.emailVerificationStatus
        )
        com.sportsxtreme.app.common.FirebaseInAppMessagingHelper.syncInAppMessagingState(user.id)
        return Resource.Success(user)
    }

    suspend fun completePhoneSignup(
        name: String,
        email: String,
        password: String,
        phoneNumber: String
    ): Resource<User> {
        val currentUser = useCases.getCurrentUser()
            ?: return Resource.Error("Phone authentication session has expired. Please try again.")
        if (currentUser.mobileNumber != phoneNumber) {
            return Resource.Error("The verified phone number does not match this signup session. Verify your phone again.")
        }
        return when (val linked = useCases.linkEmailPasswordToPhoneUser(name, email, password)) {
            is Resource.Success -> completeAuthentication(linked.data ?: currentUser)
            is Resource.Error -> linked
            is Resource.Loading -> Resource.Loading()
        }
    }

    suspend fun sendPhoneOtp(phoneNumber: String): Resource<PhoneAuthSession> {
        Log.d(TAG, "[OTP_SYSTEM] AuthViewModel.sendPhoneOtp requested for $phoneNumber")
        _state.value = state.value.copy(
            isLoading = true,
            phoneVerificationStatus = PhoneVerificationStatus.SendingOtp,
            errorMessage = null
        )
        val result = useCases.sendPhoneOtp(phoneNumber)
        Log.d(TAG, "[OTP_SYSTEM] AuthViewModel.sendPhoneOtp result: $result")
        return result.also { updatePhoneSession(it) }
    }

    suspend fun isPhoneNumberRegistered(phoneNumber: String): Resource<Boolean> {
        return try {
            val response = FirebaseFunctions.getInstance()
                .getHttpsCallable("isPhoneNumberRegistered")
                .call(mapOf("phoneNumber" to phoneNumber))
                .await()
            val registered = (response.data as? Map<*, *>)?.get("registered") as? Boolean
                ?: return Resource.Error("Could not verify this phone number. Try again.")
            Resource.Success(registered)
        } catch (error: Exception) {
            Log.w(TAG, "Phone registration check failed", error)
            val message = if (error is FirebaseFunctionsException &&
                error.code == FirebaseFunctionsException.Code.UNAUTHENTICATED
            ) {
                "Firebase App Check rejected this app installation. For a debug build, register its App Check debug token in Firebase Console. For a release build, check the Play Integrity setup for this Android app."
            } else {
                error.localizedMessage ?: "Could not verify this phone number. Please try again."
            }
            Resource.Error(message)
        }
    }

    suspend fun resendPhoneOtp(): Resource<PhoneAuthSession> {
        val currentSession = state.value.pendingPhoneSession
        if (currentSession == null) {
            Log.e(TAG, "[OTP_SYSTEM] AuthViewModel.resendPhoneOtp failed: No pendingPhoneSession in state")
            return Resource.Error("No phone verification session is active.")
        }
        Log.d(TAG, "[OTP_SYSTEM] AuthViewModel.resendPhoneOtp requested for verificationId: ${currentSession.verificationId}")
        _state.value = state.value.copy(
            isLoading = true,
            phoneVerificationStatus = PhoneVerificationStatus.SendingOtp,
            errorMessage = null
        )
        val result = useCases.resendPhoneOtp(currentSession)
        Log.d(TAG, "[OTP_SYSTEM] AuthViewModel.resendPhoneOtp result: $result")
        return result.also { updatePhoneSession(it) }
    }

    suspend fun verifyPhoneOtp(otpCode: String): Resource<Boolean> {
        val phoneSession = state.value.pendingPhoneSession
        if (phoneSession == null) {
            Log.e(TAG, "[OTP_SYSTEM] AuthViewModel.verifyPhoneOtp failed: No pendingPhoneSession in state")
            return Resource.Error("No phone verification session is active.")
        }
        Log.d(TAG, "[OTP_SYSTEM] AuthViewModel.verifyPhoneOtp for verificationId: '${phoneSession.verificationId}', isAutoVerified: ${phoneSession.isAutoVerified}, code length: ${otpCode.length}")
        if (phoneSession.isAutoVerified ||
            state.value.phoneVerificationStatus == PhoneVerificationStatus.AutoVerified ||
            state.value.phoneVerificationStatus == PhoneVerificationStatus.VerificationSuccess ||
            state.value.authenticatedUser?.isPhoneVerified == true
        ) {
            Log.i(TAG, "[OTP_SYSTEM] AuthViewModel.verifyPhoneOtp processing auto-verified session")
            return when (val completion = markPhoneVerified(
                phoneSession.phoneNumber,
                PhoneVerificationStatus.AutoVerified,
                phoneSession.isNewUser
            )) {
                is Resource.Success -> Resource.Success(phoneSession.isNewUser)
                is Resource.Error -> Resource.Error(completion.message ?: "Phone verification failed")
                is Resource.Loading -> Resource.Loading()
            }
        }
        _state.value = state.value.copy(
            isLoading = true,
            phoneVerificationStatus = PhoneVerificationStatus.VerifyingOtp,
            errorMessage = null
        )
        val result = useCases.verifyPhoneOtp(phoneSession.verificationId, otpCode)
        Log.d(TAG, "[OTP_SYSTEM] AuthViewModel.verifyPhoneOtp result from useCase: $result")
        return when (result) {
            is Resource.Success -> {
                Log.i(TAG, "[OTP_SYSTEM] AuthViewModel.verifyPhoneOtp SUCCESS! Marking phone verified.")
                when (val completion = markPhoneVerified(
                    phoneSession.phoneNumber,
                    PhoneVerificationStatus.VerificationSuccess,
                    result.data == true
                )) {
                    is Resource.Success -> Resource.Success(result.data == true)
                    is Resource.Error -> Resource.Error(completion.message ?: "Phone verification failed")
                    is Resource.Loading -> Resource.Loading()
                }
            }
            is Resource.Error -> {
                val message = result.message ?: "OTP verification failed"
                Log.e(TAG, "[OTP_SYSTEM] AuthViewModel.verifyPhoneOtp FAILED: $message")
                _state.value = state.value.copy(
                    isLoading = false,
                    phoneVerificationStatus = PhoneVerificationStatus.VerificationFailure,
                    errorMessage = message
                )
                Resource.Error(message)
            }
            is Resource.Loading -> result
        }
    }

    fun completeWithVerifiedPhone(phoneNumber: String): Resource<User> {
        val authSession = state.value.pendingAuthSession
            ?: return Resource.Error("No authenticated account is waiting for phone verification.")
        val user = authSession.user.copy(mobileNumber = phoneNumber, isPhoneVerified = true)
        _state.value = state.value.copy(
            isLoading = false,
            pendingAuthSession = null,
            authenticatedUser = user,
            phoneVerificationStatus = PhoneVerificationStatus.VerificationSuccess,
            errorMessage = null
        )
        return Resource.Success(user)
    }

    private suspend fun completeAuthentication(
        user: User,
        timeoutMs: Long = PROFILE_WRITE_TIMEOUT_MS
    ): Resource<User> {
        _state.value = state.value.copy(isLoading = true, errorMessage = null)
        val result = withTimeoutOrNull(timeoutMs) {
            useCases.createOrUpdateUserProfile(
                PendingUserProfile(
                    id = user.id,
                    name = user.name,
                    email = user.email,
                    phoneNumber = user.mobileNumber,
                    profilePhotoUrl = user.profilePhotoUrl,
                    authProvider = user.authProvider,
                    isEmailVerified = user.isEmailVerified,
                    isPhoneVerified = user.isPhoneVerified
                )
            )
        }

        val authenticatedUser = when (result) {
            is Resource.Success -> result.data ?: user
            is Resource.Error -> {
                Log.w(TAG, "[AUTH] Profile setup failed: ${result.message}. Proceeding with authenticated user.")
                user
            }
            null, is Resource.Loading -> {
                Log.w(TAG, "[AUTH] Profile setup timed out or loading. Proceeding with authenticated user.")
                user
            }
        }

        _state.value = state.value.copy(
            isLoading = false,
            pendingAuthSession = null,
            pendingPhoneSession = null,
            authenticatedUser = authenticatedUser,
            emailVerificationStatus = if (authenticatedUser.isEmailVerified) {
                EmailVerificationStatus.Verified
            } else {
                state.value.emailVerificationStatus
            },
            errorMessage = null
        )
        com.sportsxtreme.app.common.FirebaseInAppMessagingHelper.syncInAppMessagingState(authenticatedUser.id)
        return Resource.Success(authenticatedUser)
    }



    fun clear() {
        scope.cancel()
    }

    private suspend fun markPhoneVerified(
        phoneNumber: String,
        status: PhoneVerificationStatus,
        isNewPhoneUser: Boolean = false
    ): Resource<Unit> {
        val access = assertAccountAccess()
        if (access is Resource.Error) return access
        val verifiedUser = state.value.pendingAuthSession?.user?.copy(
            mobileNumber = phoneNumber,
            isPhoneVerified = true
        )
        if (verifiedUser != null) {
            val profileResult = withTimeoutOrNull(PHONE_PROFILE_WRITE_TIMEOUT_MS) {
                useCases.createOrUpdateUserProfile(
                    PendingUserProfile(
                        id = verifiedUser.id,
                        name = verifiedUser.name,
                        email = verifiedUser.email,
                        phoneNumber = verifiedUser.mobileNumber,
                        profilePhotoUrl = verifiedUser.profilePhotoUrl,
                        authProvider = verifiedUser.authProvider,
                        isEmailVerified = verifiedUser.isEmailVerified,
                        isPhoneVerified = verifiedUser.isPhoneVerified
                    )
                )
            } ?: Resource.Error("Phone verified, but profile update timed out. Try again.")

            if (profileResult is Resource.Error) {
                Log.w(TAG, "[AUTH] Phone verified, but profile update failed: ${profileResult.message}. Proceeding with verified user.")
            }
        }
        if (!isNewPhoneUser && verifiedUser == null) {
            val currentUser = useCases.getCurrentUser()
                ?: return Resource.Error("Phone authentication session has expired. Please try again.")
            return when (completeAuthentication(
                currentUser.copy(mobileNumber = phoneNumber, isPhoneVerified = true),
                timeoutMs = PHONE_PROFILE_WRITE_TIMEOUT_MS
            )) {
                is Resource.Success -> Resource.Success(Unit)
                is Resource.Error -> Resource.Error("Phone profile setup failed")
                is Resource.Loading -> Resource.Loading()
            }
        }
        _state.value = state.value.copy(
            isLoading = false,
            pendingAuthSession = null,
            pendingPhoneSession = null,
            authenticatedUser = verifiedUser ?: state.value.authenticatedUser,
            isNewPhoneUser = isNewPhoneUser,
            phoneVerificationStatus = status,
            errorMessage = null
        )
        return Resource.Success(Unit)
    }

    fun onAutoVerified(session: PhoneAuthSession) {
        Log.i(TAG, "[OTP_SYSTEM] AuthViewModel.onAutoVerified received auto-verified session for ${session.phoneNumber}")
        updatePhoneSession(Resource.Success(session))
    }

    private fun updateAuthSession(result: Resource<AuthSession>) {
        when (result) {
            is Resource.Success -> {
                _state.value = state.value.copy(
                    isLoading = false,
                    pendingAuthSession = result.data,
                    emailVerificationStatus = if (result.data?.user?.isEmailVerified == true) {
                        EmailVerificationStatus.Verified
                    } else {
                        EmailVerificationStatus.Idle
                    },
                    errorMessage = null
                )
            }
            is Resource.Error -> setError(result.message ?: "Authentication failed")
            is Resource.Loading -> setLoading()
        }
    }

    private fun updatePhoneSession(result: Resource<PhoneAuthSession>) {
        when (result) {
            is Resource.Success -> {
                val status = if (result.data?.isAutoVerified == true) {
                    PhoneVerificationStatus.AutoVerified
                } else {
                    PhoneVerificationStatus.OtpSent
                }
                _state.value = state.value.copy(
                    isLoading = false,
                    pendingPhoneSession = result.data,
                    phoneVerificationStatus = status,
                    errorMessage = null
                )
            }
            is Resource.Error -> {
                _state.value = state.value.copy(
                    isLoading = false,
                    phoneVerificationStatus = PhoneVerificationStatus.VerificationFailure,
                    errorMessage = result.message ?: "Phone verification failed"
                )
            }
            is Resource.Loading -> setLoading()
        }
    }

    private fun setLoading() {
        _state.value = state.value.copy(isLoading = true, errorMessage = null)
    }

    private fun setError(message: String) {
        _state.value = state.value.copy(
            isLoading = false,
            phoneVerificationStatus = PhoneVerificationStatus.VerificationFailure,
            errorMessage = message
        )
    }

    private fun String.isFirestoreDatabaseMissing(): Boolean {
        return contains("database (default) does not exist", ignoreCase = true) ||
            contains("Cloud Firestore database", ignoreCase = true)
    }

    private companion object {
        private const val TAG = "AuthViewModel"
        const val PROFILE_WRITE_TIMEOUT_MS = 15_000L
        private const val PHONE_PROFILE_WRITE_TIMEOUT_MS = 5_000L
    }
}
