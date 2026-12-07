package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.data.model.ThemeMode
import com.example.data.model.UiState
import com.example.data.repository.AuthRepository
import com.example.data.repository.BuddiesRepository
import com.example.data.repository.CallRepository
import com.example.data.repository.authStateFlow
import com.example.ui.components.BuddiesLogoBadge
import com.example.ui.screens.MainHomeScreen
import com.example.ui.screens.OnboardingRegistrationScreen
import com.example.ui.screens.WelcomeAndAuthScreen
import com.example.ui.theme.BuddiesTheme
import com.example.ui.theme.EmeraldPrimary
import com.example.ui.theme.LocalBuddiesColors
import com.example.ui.viewmodel.MainViewModel
import com.example.webrtc.WebRtcCallManager
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            BuddiesAppRoot()
        }
    }
}

@Composable
private fun BuddiesAppRoot() {
    val context = LocalContext.current
    val appContext = context.applicationContext
    val scope = rememberCoroutineScope()

    val db = remember {
        FirebaseFirestore.getInstance(appContext.getString(R.string.firestore_database_id))
    }
    val authRepository = remember(db) { AuthRepository(db) }
    val buddiesRepository = remember(db) { BuddiesRepository(db) }
    val callRepository = remember(db) { CallRepository(db) }
    val credentialManager = remember(context) { CredentialManager.create(context) }

    var skipAutoSignIn by remember { mutableStateOf(false) }

    val performSignOut: () -> Unit = {
        skipAutoSignIn = true
        authRepository.signOut(credentialManager, scope)
    }

    val currentUser by Firebase.auth.authStateFlow()
        .collectAsStateWithLifecycle(initialValue = Firebase.auth.currentUser)

    val signedInUser = currentUser
    if (signedInUser == null) {
        BuddiesTheme(themeMode = ThemeMode.DARK) {
            Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                WelcomeAndAuthScreen(
                    authRepository = authRepository,
                    skipAutoSignIn = skipAutoSignIn,
                    onAuthSuccess = { skipAutoSignIn = false }
                )
            }
        }
    } else {
        key(signedInUser.uid) {
            val viewModel: MainViewModel = viewModel(
                key = signedInUser.uid,
                factory = viewModelFactory {
                    initializer {
                        val callManager = WebRtcCallManager(appContext, callRepository)
                        MainViewModel(
                            currentUserId = signedInUser.uid,
                            authRepository = authRepository,
                            buddiesRepository = buddiesRepository,
                            callRepository = callRepository,
                            callManager = callManager
                        )
                    }
                }
            )

            val profileState by viewModel.userProfileState.collectAsStateWithLifecycle()
            val settingsState by viewModel.userSettingsState.collectAsStateWithLifecycle()

            BuddiesTheme(themeMode = settingsState.parsedThemeMode) {
                Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    when (val state = profileState) {
                        is UiState.Loading -> {
                            BuddiesSplashLoading()
                        }

                        is UiState.Error -> {
                            AuthErrorFallbackScreen(
                                message = state.message,
                                onSignOut = performSignOut
                            )
                        }

                        is UiState.Success -> {
                            val profile = state.data
                            if (profile == null) {
                                OnboardingRegistrationScreen(
                                    firebaseUser = signedInUser,
                                    authRepository = authRepository,
                                    onRegistrationComplete = {
                                        viewModel.refreshPrivateInfo()
                                    },
                                    onSignOutRequested = performSignOut
                                )
                            } else {
                                MainHomeScreen(
                                    currentUser = profile,
                                    viewModel = viewModel,
                                    onSignOut = performSignOut
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun BuddiesSplashLoading() {
    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            BuddiesLogoBadge(size = 64.dp)
            Text(
                text = stringResource(R.string.brand_wordmark),
                style = MaterialTheme.typography.headlineMedium
            )
            CircularProgressIndicator(
                color = EmeraldPrimary,
                modifier = Modifier.size(28.dp),
                strokeWidth = 2.5.dp
            )
        }
    }
}

@Composable
private fun AuthErrorFallbackScreen(
    message: String,
    onSignOut: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            BuddiesLogoBadge(size = 56.dp)
            Text(
                text = "Unable to connect to Buddies",
                style = MaterialTheme.typography.titleLarge,
                textAlign = TextAlign.Center
            )
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
                color = LocalBuddiesColors.current.secondaryText,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(6.dp))
            OutlinedButton(onClick = onSignOut) {
                Text("Sign Out & Retry")
            }
        }
    }
}
