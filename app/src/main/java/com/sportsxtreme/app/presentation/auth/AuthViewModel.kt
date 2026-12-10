package com.sportsxtreme.app.presentation.auth

import android.util.Log
import com.sportsxtreme.app.common.Resource
import com.sportsxtreme.app.domain.model.PendingUserProfile
import com.sportsxtreme.app.domain.model.PhoneAuthSession
import com.sportsxtreme.app.domain.model.User
import com.sportsxtreme.app.domain.usecase.AuthUseCases
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.functions.FirebaseFunctions
import com.google.firebase.functions.FirebaseFunctionsException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.tasks.await

class AuthViewModel(
    private val useCases: AuthUseCases
) {
    private val _state = MutableStateFlow(AuthState(authenticatedUser = useCases.getCurrentUser()))
    val state: StateFlow<AuthState> = _state.asStateFlow()

    fun receiveSmsMessage(message: String) {
        _state.value = state.value.copy(smsMessage = message)
    }

    fun clearSmsMessage() {
        _state.value = state.value.copy(smsMessage = null)
    }

    fun onInitialProfileSaved(userId: String, name: String, photoUrl: String?) {
        val user = state.value.authenticatedUser?.takeIf { it.id == userId } ?: return
        _state.value = state.value.copy(
            authenticatedUser = user.copy(name = name, profilePhotoUrl = photoUrl),
            isNewPhoneUser = false
        )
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

    private suspend fun completeAuthentication(
        user: User,
        timeoutMs: Long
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



    private suspend fun markPhoneVerified(
        phoneNumber: String,
        status: PhoneVerificationStatus,
        isNewPhoneUser: Boolean = false
    ): Resource<Unit> {
        val access = assertAccountAccess()
        if (access is Resource.Error) return access
        val signedInUser = useCases.getCurrentUser()
            ?: return Resource.Error("Phone authentication session has expired. Please try again.")
        val verifiedUser = signedInUser.copy(
            name = signedInUser.name.ifBlank { "SportsXtreme Athlete" },
            mobileNumber = phoneNumber,
            isPhoneVerified = true
        )
        // Phone sign-in has already selected the canonical Firebase UID. Merge the
        // profile at that UID for both first-time users and accounts with a linked phone.
        // Firestore's createOrUpdate path uses merge writes, preserving existing data.
        val completed = completeAuthentication(verifiedUser, timeoutMs = PHONE_PROFILE_WRITE_TIMEOUT_MS)
        if (completed is Resource.Error) return Resource.Error(completed.message ?: "Phone profile setup failed")
        if (completed is Resource.Loading) return Resource.Loading()
        _state.value = state.value.copy(
            isLoading = false,
            pendingPhoneSession = null,
            authenticatedUser = verifiedUser,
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

    private companion object {
        private const val TAG = "AuthViewModel"
        private const val PHONE_PROFILE_WRITE_TIMEOUT_MS = 5_000L
    }
}
