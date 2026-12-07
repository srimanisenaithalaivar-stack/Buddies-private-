package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.AddAPhoto
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Email
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Phone
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import com.example.R
import com.example.data.model.CountryDialCode
import com.example.data.model.CountryDialCodes
import com.example.data.model.UserProfile
import com.example.data.repository.AuthRepository
import com.example.ui.components.BuddiesAvatar
import com.example.ui.components.BuddiesLogoBadge
import com.example.ui.theme.DarkBg
import com.example.ui.theme.EmeraldPrimary
import com.example.ui.theme.LocalBuddiesColors
import com.example.ui.theme.MintAccent
import com.example.util.BuddiesMediaUtils
import com.google.firebase.auth.FirebaseUser
import kotlinx.coroutines.launch

@Composable
fun WelcomeAndAuthScreen(
    authRepository: AuthRepository,
    skipAutoSignIn: Boolean = false,
    onAuthSuccess: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember { CredentialManager.create(context) }

    var showSignInStep by remember { mutableStateOf(false) }
    var isLoading by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(skipAutoSignIn) {
        if (!skipAutoSignIn) {
            authRepository.attemptAutoSignIn(
                context = context,
                credentialManager = credentialManager,
                scope = scope,
                onAuthSuccess = onAuthSuccess,
                onUnauthenticated = {}
            )
        }
    }

    if (showSignInStep) {
        BackHandler { showSignInStep = false }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        MaterialTheme.colorScheme.background,
                        Color(0xFF0E2419),
                        MaterialTheme.colorScheme.background
                    )
                )
            )
            .statusBarsPadding()
            .navigationBarsPadding(),
        contentAlignment = Alignment.Center
    ) {
        AnimatedContent(
            targetState = showSignInStep,
            label = "welcome_auth_transition"
        ) { inSignIn ->
            if (!inSignIn) {
                Column(
                    modifier = Modifier
                        .widthIn(max = 520.dp)
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 24.dp, vertical = 20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center,
                        modifier = Modifier.padding(top = 12.dp)
                    ) {
                        BuddiesLogoBadge(size = 44.dp)
                        Spacer(modifier = Modifier.width(12.dp))
                        Text(
                            text = stringResource(R.string.brand_wordmark),
                            style = MaterialTheme.typography.headlineMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                    }

                    Spacer(modifier = Modifier.height(20.dp))

                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(260.dp),
                        shape = RoundedCornerShape(28.dp),
                        color = DarkBg,
                        tonalElevation = 6.dp
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.img_welcome_hero),
                            contentDescription = stringResource(R.string.cd_welcome_illustration),
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    }

                    Spacer(modifier = Modifier.height(28.dp))

                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = MaterialTheme.colorScheme.primaryContainer
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Lock,
                                    contentDescription = null,
                                    tint = MintAccent,
                                    modifier = Modifier.size(14.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "Private & Owner-Controlled",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(16.dp))

                        Text(
                            text = stringResource(R.string.brand_tagline),
                            style = MaterialTheme.typography.displaySmall,
                            textAlign = TextAlign.Center,
                            color = MaterialTheme.colorScheme.onBackground
                        )

                        Spacer(modifier = Modifier.height(12.dp))

                        Text(
                            text = "An invitation-gated social space. Chat privately with the Owner and only the friend circles assigned to you.",
                            style = MaterialTheme.typography.bodyLarge,
                            color = LocalBuddiesColors.current.secondaryText,
                            textAlign = TextAlign.Center
                        )
                    }

                    Spacer(modifier = Modifier.height(28.dp))

                    Button(
                        onClick = { showSignInStep = true },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(56.dp)
                            .testTag("get_started_button"),
                        shape = RoundedCornerShape(18.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary)
                    ) {
                        Text(
                            text = stringResource(R.string.get_started),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                            contentDescription = null
                        )
                    }
                }
            } else {
                Column(
                    modifier = Modifier
                        .widthIn(max = 520.dp)
                        .fillMaxSize()
                        .padding(horizontal = 24.dp, vertical = 20.dp),
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = { showSignInStep = false }) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = stringResource(R.string.cd_back)
                            )
                        }
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = "Secure Access",
                            style = MaterialTheme.typography.titleLarge
                        )
                    }

                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(24.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                    ) {
                        Column(
                            modifier = Modifier.padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            BuddiesLogoBadge(size = 64.dp)
                            Spacer(modifier = Modifier.height(18.dp))
                            Text(
                                text = "Verify Your Identity",
                                style = MaterialTheme.typography.headlineSmall,
                                textAlign = TextAlign.Center
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = "Sign in securely to verify your account email, then complete your phone number and Buddies profile setup.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = LocalBuddiesColors.current.secondaryText,
                                textAlign = TextAlign.Center
                            )

                            if (errorMessage != null) {
                                Spacer(modifier = Modifier.height(16.dp))
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = MaterialTheme.colorScheme.error.copy(alpha = 0.14f),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        text = errorMessage!!,
                                        color = MaterialTheme.colorScheme.error,
                                        style = MaterialTheme.typography.bodySmall,
                                        modifier = Modifier.padding(12.dp)
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(24.dp))

                            Button(
                                onClick = {
                                    isLoading = true
                                    errorMessage = null
                                    authRepository.signInWithGoogle(
                                        context = context,
                                        credentialManager = credentialManager,
                                        scope = scope,
                                        onAuthSuccess = {
                                            isLoading = false
                                            onAuthSuccess()
                                        },
                                        onAuthError = { msg ->
                                            isLoading = false
                                            errorMessage = msg
                                        },
                                        onAuthCancelled = {
                                            isLoading = false
                                        }
                                    )
                                },
                                enabled = !isLoading,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(54.dp)
                                    .testTag("google_signin_button"),
                                shape = RoundedCornerShape(16.dp)
                            ) {
                                if (isLoading) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(22.dp),
                                        color = MaterialTheme.colorScheme.onPrimary,
                                        strokeWidth = 2.dp
                                    )
                                } else {
                                    Icon(
                                        imageVector = Icons.Rounded.VerifiedUser,
                                        contentDescription = null
                                    )
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Text(
                                        text = stringResource(R.string.sign_in_with_google),
                                        style = MaterialTheme.typography.titleMedium
                                    )
                                }
                            }
                        }
                    }

                    Text(
                        text = "Your phone number and email remain private and visible only to the Buddies owner.",
                        style = MaterialTheme.typography.bodySmall,
                        color = LocalBuddiesColors.current.secondaryText,
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 12.dp)
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OnboardingRegistrationScreen(
    firebaseUser: FirebaseUser,
    authRepository: AuthRepository,
    onRegistrationComplete: (UserProfile) -> Unit,
    onSignOutRequested: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var step by remember { mutableIntStateOf(0) } // 0 = Phone, 1 = Email, 2 = Profile
    var selectedCountry by remember { mutableStateOf(CountryDialCodes.all.first()) } // Default India (+91)
    var showCountrySheet by remember { mutableStateOf(false) }
    var phoneDigits by remember { mutableStateOf("") }

    var emailInput by remember { mutableStateOf(firebaseUser.email ?: "") }
    var emailCheckPassed by remember { mutableStateOf(false) }

    var fullName by remember { mutableStateOf(firebaseUser.displayName ?: "") }
    var displayName by remember {
        mutableStateOf(firebaseUser.displayName?.split(" ")?.firstOrNull() ?: "")
    }
    var aboutText by remember { mutableStateOf("Hey there! I'm on Buddies.") }
    var photoBase64 by remember { mutableStateOf<String?>(null) }

    var isSubmitting by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val b64 = BuddiesMediaUtils.compressImageUriToBase64(context, uri, maxDimension = 360, maxBytes = 140_000)
                if (b64 != null) photoBase64 = b64
                else errorMsg = "Selected photo is too large; please choose another."
            }
        }
    }

    if (step > 0) {
        BackHandler {
            errorMsg = null
            step -= 1
        }
    }

    Scaffold(
        topBar = {
            Column(modifier = Modifier.statusBarsPadding()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (step > 0) {
                            IconButton(onClick = { step -= 1; errorMsg = null }) {
                                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = stringResource(R.string.cd_back))
                            }
                        } else {
                            BuddiesLogoBadge(size = 36.dp)
                            Spacer(modifier = Modifier.width(10.dp))
                        }
                        Text(
                            text = when (step) {
                                0 -> "Phone Number"
                                1 -> "Verify Email"
                                else -> "Profile Setup"
                            },
                            style = MaterialTheme.typography.titleLarge
                        )
                    }
                    TextButton(onClick = onSignOutRequested) {
                        Text("Switch Account")
                    }
                }
                LinearProgressIndicator(
                    progress = { (step + 1) / 3f },
                    modifier = Modifier.fillMaxWidth(),
                    color = EmeraldPrimary
                )
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 520.dp)
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                if (errorMsg != null) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.error.copy(alpha = 0.14f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = errorMsg!!,
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }

                when (step) {
                    0 -> {
                        Icon(
                            imageVector = Icons.Rounded.Phone,
                            contentDescription = null,
                            tint = EmeraldPrimary,
                            modifier = Modifier.size(40.dp)
                        )
                        Text(
                            text = "Enter your phone number",
                            style = MaterialTheme.typography.headlineSmall
                        )
                        Text(
                            text = "Your number identifies you inside the private Buddies network and is visible only to the Owner.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = LocalBuddiesColors.current.secondaryText
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedButton(
                                onClick = { showCountrySheet = true },
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .height(56.dp)
                                    .testTag("country_selector_button")
                            ) {
                                Text("${selectedCountry.flag} ${selectedCountry.dialCode}")
                                Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = "Choose country")
                            }

                            OutlinedTextField(
                                value = phoneDigits,
                                onValueChange = { raw ->
                                    phoneDigits = raw.filter { it.isDigit() }.take(15)
                                    errorMsg = null
                                },
                                label = { Text("Phone number") },
                                placeholder = { Text("9876543210") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("phone_input")
                            )
                        }

                        Spacer(modifier = Modifier.height(12.dp))
                        Button(
                            onClick = {
                                if (phoneDigits.length !in 6..15) {
                                    errorMsg = "Please enter a valid 6–15 digit phone number."
                                } else {
                                    errorMsg = null
                                    step = 1
                                }
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(54.dp)
                                .testTag("phone_next_button"),
                            shape = RoundedCornerShape(16.dp)
                        ) {
                            Text("Continue")
                        }
                    }

                    1 -> {
                        Icon(
                            imageVector = Icons.Rounded.Email,
                            contentDescription = null,
                            tint = EmeraldPrimary,
                            modifier = Modifier.size(40.dp)
                        )
                        Text(
                            text = "Confirm your email address",
                            style = MaterialTheme.typography.headlineSmall
                        )
                        Text(
                            text = "We check for duplicate email registrations and keep your email strictly private from other members.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = LocalBuddiesColors.current.secondaryText
                        )

                        OutlinedTextField(
                            value = emailInput,
                            onValueChange = {
                                emailInput = it.trim()
                                emailCheckPassed = false
                                errorMsg = null
                            },
                            label = { Text("Email address") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                            trailingIcon = {
                                if (firebaseUser.isEmailVerified && emailInput.equals(firebaseUser.email, ignoreCase = true)) {
                                    Icon(Icons.Rounded.CheckCircle, contentDescription = "Verified", tint = EmeraldPrimary)
                                }
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("email_input")
                        )

                        Button(
                            onClick = {
                                val validFormat = android.util.Patterns.EMAIL_ADDRESS.matcher(emailInput).matches()
                                if (!validFormat) {
                                    errorMsg = "Enter a valid email address."
                                    return@Button
                                }
                                isSubmitting = true
                                scope.launch {
                                    val res = authRepository.checkEmailAvailable(emailInput, firebaseUser.uid)
                                    isSubmitting = false
                                    res.onSuccess { available ->
                                        if (available) {
                                            emailCheckPassed = true
                                            errorMsg = null
                                            step = 2
                                        } else {
                                            errorMsg = "This email address is already registered."
                                        }
                                    }.onFailure {
                                        errorMsg = it.localizedMessage ?: "Could not verify email uniqueness."
                                    }
                                }
                            },
                            enabled = !isSubmitting,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(54.dp)
                                .testTag("email_next_button"),
                            shape = RoundedCornerShape(16.dp)
                        ) {
                            if (isSubmitting) CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp)
                            else Text("Verify & Continue")
                        }
                    }

                    2 -> {
                        Text(
                            text = "Set up your Buddies profile",
                            style = MaterialTheme.typography.headlineSmall
                        )

                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(96.dp)
                                    .clickable {
                                        photoPicker.launch(
                                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                        )
                                    }
                            ) {
                                BuddiesAvatar(
                                    name = displayName.ifBlank { fullName.ifBlank { "B" } },
                                    photoBase64 = photoBase64,
                                    size = 96.dp
                                )
                                Surface(
                                    modifier = Modifier
                                        .align(Alignment.BottomEnd)
                                        .size(32.dp),
                                    shape = CircleShape,
                                    color = EmeraldPrimary
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = Icons.Rounded.AddAPhoto,
                                            contentDescription = "Choose profile photo",
                                            tint = Color.White,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
                            }
                        }

                        OutlinedTextField(
                            value = fullName,
                            onValueChange = { fullName = it.take(100); errorMsg = null },
                            label = { Text("Full name") },
                            leadingIcon = { Icon(Icons.Rounded.Person, contentDescription = null) },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("fullname_input")
                        )

                        OutlinedTextField(
                            value = displayName,
                            onValueChange = { displayName = it.take(60); errorMsg = null },
                            label = { Text("Display name") },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("displayname_input")
                        )

                        OutlinedTextField(
                            value = aboutText,
                            onValueChange = { aboutText = it.take(200) },
                            label = { Text("About / Status (optional)") },
                            maxLines = 2,
                            modifier = Modifier.fillMaxWidth()
                        )

                        Spacer(modifier = Modifier.height(8.dp))

                        Button(
                            onClick = {
                                if (fullName.isBlank() || displayName.isBlank()) {
                                    errorMsg = "Please enter both your full name and display name."
                                    return@Button
                                }
                                isSubmitting = true
                                errorMsg = null
                                scope.launch {
                                    val res = authRepository.completeRegistration(
                                        countryCode = selectedCountry.dialCode,
                                        localPhoneNumber = phoneDigits,
                                        email = emailInput,
                                        fullName = fullName,
                                        displayName = displayName,
                                        about = aboutText,
                                        photoBase64 = photoBase64
                                    )
                                    isSubmitting = false
                                    res.onSuccess { profile ->
                                        onRegistrationComplete(profile)
                                    }.onFailure { e ->
                                        errorMsg = e.localizedMessage ?: "Registration failed."
                                    }
                                }
                            },
                            enabled = !isSubmitting,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(54.dp)
                                .testTag("complete_registration_button"),
                            shape = RoundedCornerShape(16.dp)
                        ) {
                            if (isSubmitting) {
                                CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp, color = Color.White)
                            } else {
                                Text("Enter Buddies")
                            }
                        }
                    }
                }
            }
        }
    }

    if (showCountrySheet) {
        ModalBottomSheet(onDismissRequest = { showCountrySheet = false }) {
            Text(
                text = "Select Country Code",
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp)
            )
            LazyColumn(modifier = Modifier.height(360.dp)) {
                items(CountryDialCodes.all) { item: CountryDialCode ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                selectedCountry = item
                                showCountrySheet = false
                            }
                            .padding(horizontal = 20.dp, vertical = 14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("${item.flag}  ${item.name}", style = MaterialTheme.typography.bodyLarge)
                        Text(
                            text = item.dialCode,
                            style = MaterialTheme.typography.labelLarge,
                            color = EmeraldPrimary
                        )
                    }
                }
            }
        }
    }
}
