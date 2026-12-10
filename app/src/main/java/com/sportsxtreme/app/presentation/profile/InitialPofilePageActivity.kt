package com.sportsxtreme.app.presentation.profile

import android.app.Application
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.UserProfileChangeRequest
import com.sportsxtreme.app.common.Resource
import com.sportsxtreme.app.data.di.AuthDependencies
import com.sportsxtreme.app.data.remote.cloudinary.CloudinaryProfilePhotoUploader
import com.sportsxtreme.app.presentation.auth.GuestExperiencePreferences
import com.sportsxtreme.app.presentation.auth.MainActivity
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeoutOrNull

class InitialPofilePageActivity : ComponentActivity() {
    private val model by viewModels<InitialProfileViewModel>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val user = AuthDependencies.authUseCases().getCurrentUser()
        if (user == null || !GuestExperiencePreferences.isInitialProfilePending(this, user.id)) {
            finish()
            return
        }
        WindowCompat.setDecorFitsSystemWindows(window, false)
        setContent {
            BackHandler { /* Complete the required first profile before leaving setup. */ }
            LaunchedEffect(model.saved) {
                if (model.saved) {
                    GuestExperiencePreferences.setInitialProfilePending(this@InitialPofilePageActivity, user.id, false)
                    startActivity(
                        Intent(this@InitialPofilePageActivity, MainActivity::class.java)
                            .putExtra(MainActivity.EXTRA_START_DESTINATION, MainActivity.DESTINATION_SPORT_SELECTION)
                            .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                    )
                    finish()
                }
            }
            InitialProfileScreen(
                initialName = user.name,
                saving = model.saving,
                error = model.error,
                onSkip = {
                    GuestExperiencePreferences.setInitialProfilePending(this@InitialPofilePageActivity, user.id, false)
                    startActivity(
                        Intent(this@InitialPofilePageActivity, MainActivity::class.java)
                            .putExtra(MainActivity.EXTRA_START_DESTINATION, MainActivity.DESTINATION_SPORT_SELECTION)
                            .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                    )
                    finish()
                },
                onSave = { name, gender, photo -> model.save(user.id, name, gender, photo) }
            )
        }
    }
}

internal class InitialProfileViewModel(application: Application) : AndroidViewModel(application) {
    var saving by mutableStateOf(false)
        private set
    var saved by mutableStateOf(false)
        private set
    var error by mutableStateOf<String?>(null)
        private set

    fun save(userId: String, name: String, gender: String, photo: Uri?) {
        if (saving || saved) return
        saving = true
        error = null
        viewModelScope.launch {
            try {
                val result = withTimeoutOrNull(45_000L) {
                    saveProfile(userId, name, gender, photo)
                }
                when (result) {
                    is Resource.Success -> saved = true
                    is Resource.Error -> error = result.message
                    else -> error = "Saving took too long. Check your connection and try again."
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                error = "Could not save your profile. Please try again."
            } finally {
                saving = false
            }
        }
    }

    private suspend fun saveProfile(userId: String, name: String, gender: String, photo: Uri?): Resource<Unit> {
        val useCases = AuthDependencies.authUseCases()
        val user = useCases.getCurrentUser()?.takeIf { it.id == userId }
            ?: return Resource.Error("Your session expired. Sign in again.")
        val profile = loadOrCreateProfile(useCases, user).data
            ?: return Resource.Error("Could not load your profile. Please try again.")
        val photoUrl = if (photo == null) profile.profilePhotoUrl else {
            CloudinaryProfilePhotoUploader(getApplication()).upload(photo).getOrElse {
                return Resource.Error("Could not upload this photo. Try again or choose another image.")
            }
        }
        val updated = profile.copy(name = name, gender = gender, profilePhotoUrl = photoUrl)
        if (useCases.updateUserProfile(updated) !is Resource.Success) {
            return Resource.Error("Could not save your profile. Please try again.")
        }
        val account = FirebaseAuth.getInstance().currentUser?.takeIf { it.uid == userId }
            ?: return Resource.Error("Your session expired. Sign in again.")
        account.updateProfile(UserProfileChangeRequest.Builder().setDisplayName(name).build()).await()
        AuthDependencies.authViewModel().onInitialProfileSaved(userId, name, photoUrl)
        return Resource.Success(Unit)
    }
}

@Composable
internal fun InitialProfileScreen(
    initialName: String,
    saving: Boolean,
    error: String?,
    onSkip: () -> Unit,
    onSave: (String, String, Uri?) -> Unit
) {
    var name by rememberSaveable { mutableStateOf(initialName) }
    var gender by rememberSaveable { mutableStateOf("") }
    var photo by rememberSaveable { mutableStateOf<Uri?>(null) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) photo = uri
    }
    val focus = LocalFocusManager.current
    val cleanName = name.trim().replace(Regex("\\s+"), " ")

    Box(Modifier.fillMaxSize()) {
        ProfileBackdrop()
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                Text(
                    text = "Skip",
                    color = Aqua,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier
                        .clickable(enabled = !saving, onClick = onSkip)
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                )
            }
            Text("Create your profile", color = Platinum, fontSize = 28.sp, fontWeight = FontWeight.Black)
            Spacer(Modifier.height(8.dp))
            Text("You can add a photo now or later.", color = SoftText, fontSize = 14.sp)
            Spacer(Modifier.height(28.dp))
            ProfileAvatar(
                photoUrl = null,
                previewUri = photo,
                profilePhotoRefreshKey = 0,
                editEnabled = !saving,
                showUploadProgress = saving && photo != null,
                onEditAvatar = {
                    focus.clearFocus()
                    picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                }
            )
            if (photo != null) {
                TextButton(enabled = !saving, onClick = { photo = null }) {
                    Text("Remove photo", color = Aqua)
                }
            } else {
                Spacer(Modifier.height(24.dp))
            }
            ProfileTextInput(
                label = "Name",
                value = name,
                keyboardType = KeyboardType.Text,
                enabled = !saving,
                onValueChange = { name = it }
            )
            if (cleanName.length > 80) {
                Text("Name must be 80 characters or fewer.", color = Color(0xFFFF9393), fontSize = 13.sp)
            }
            Spacer(Modifier.height(24.dp))
            ProfileChoiceGroup(
                label = "Gender",
                options = ProfileGenderOptions,
                currentValue = gender,
                enabled = !saving,
                onSelect = {
                    focus.clearFocus()
                    gender = it
                }
            )
            Spacer(Modifier.height(24.dp))
            Spacer(Modifier.weight(1f))
            if (error != null) {
                Text(error, color = Color(0xFFFF9393), textAlign = TextAlign.Center, fontSize = 14.sp)
                Spacer(Modifier.height(12.dp))
            }
            SheetActionButton(
                text = if (saving) "Saving…" else "Save and continue",
                enabled = !saving && cleanName.length in 1..80 && gender in ProfileGenderOptions,
                modifier = Modifier.fillMaxWidth(),
                background = Lime,
                foreground = Color.Black,
                onClick = {
                    focus.clearFocus()
                    onSave(cleanName, gender, photo)
                }
            )
        }
    }
}
