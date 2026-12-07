package com.example.data.repository

import android.app.Activity
import android.content.Context
import android.util.Log
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import com.example.R
import com.example.data.firebase.OperationType
import com.example.data.firebase.handleFirestoreError
import com.example.data.model.AccountStatus
import com.example.data.model.ConversationType
import com.example.data.model.MessageType
import com.example.data.model.ThemeMode
import com.example.data.model.UserPrivateInfo
import com.example.data.model.UserProfile
import com.example.data.model.UserRole
import com.example.util.BuddiesMediaUtils
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential.Companion.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

private const val TAG = "AuthRepo"
private const val BOOTSTRAPPED_OWNER_EMAIL = "moopanar11@gmail.com"

fun FirebaseAuth.authStateFlow(): Flow<FirebaseUser?> = callbackFlow {
    val listener = FirebaseAuth.AuthStateListener { auth ->
        trySend(auth.currentUser)
    }
    addAuthStateListener(listener)
    awaitClose { removeAuthStateListener(listener) }
}

class AuthRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    fun currentUser(): FirebaseUser? = auth.currentUser

    fun isBootstrappedOwnerUser(user: FirebaseUser? = auth.currentUser): Boolean {
        if (user == null) return false
        return user.isEmailVerified && user.email?.equals(BOOTSTRAPPED_OWNER_EMAIL, ignoreCase = true) == true
    }

    fun attemptAutoSignIn(
        context: Context,
        credentialManager: CredentialManager,
        scope: CoroutineScope,
        onAuthSuccess: () -> Unit,
        onUnauthenticated: () -> Unit
    ) {
        if (auth.currentUser != null) {
            onAuthSuccess()
            return
        }
        val clientId = try {
            context.getString(R.string.default_web_client_id)
        } catch (_: Exception) {
            onUnauthenticated()
            return
        }
        val googleIdOption = GetGoogleIdOption.Builder()
            .setFilterByAuthorizedAccounts(true)
            .setServerClientId(clientId)
            .setAutoSelectEnabled(true)
            .build()
        val request = GetCredentialRequest.Builder()
            .addCredentialOption(googleIdOption)
            .build()
        scope.launch {
            try {
                val cred = credentialManager.getCredential(context, request).credential
                if (cred is CustomCredential && cred.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                    val token = GoogleIdTokenCredential.createFrom(cred.data).idToken
                    auth.signInWithCredential(GoogleAuthProvider.getCredential(token, null)).await()
                    onAuthSuccess()
                } else {
                    onUnauthenticated()
                }
            } catch (_: Exception) {
                onUnauthenticated()
            }
        }
    }

    fun signInWithGoogle(
        context: Context,
        credentialManager: CredentialManager,
        scope: CoroutineScope,
        onAuthSuccess: () -> Unit,
        onAuthError: (String) -> Unit,
        onAuthCancelled: () -> Unit
    ) {
        val clientId = try {
            context.getString(R.string.default_web_client_id)
        } catch (_: Exception) {
            onAuthError("Google Sign-In configuration missing: default_web_client_id not found")
            return
        }
        val signInOption = GetSignInWithGoogleOption.Builder(serverClientId = clientId).build()
        val request = GetCredentialRequest.Builder()
            .addCredentialOption(signInOption)
            .build()
        scope.launch {
            try {
                val activityContext = context as? Activity ?: context
                val cred = credentialManager.getCredential(activityContext, request).credential
                if (cred is CustomCredential && cred.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                    val token = GoogleIdTokenCredential.createFrom(cred.data).idToken
                    auth.signInWithCredential(GoogleAuthProvider.getCredential(token, null)).await()
                    onAuthSuccess()
                } else {
                    onAuthError("Unexpected credential type returned.")
                }
            } catch (e: GetCredentialCancellationException) {
                Log.w("Auth", "Google Sign-In cancelled or dismissed: ${e.message}", e)
                onAuthCancelled()
            } catch (e: Exception) {
                Log.e("Auth", "Google Sign-In failed", e)
                onAuthError(e.localizedMessage ?: "Sign in failed")
            }
        }
    }

    fun signOut(
        credentialManager: CredentialManager,
        scope: CoroutineScope,
        onComplete: () -> Unit = {}
    ) {
        scope.launch {
            withContext(NonCancellable) {
                try {
                    credentialManager.clearCredentialState(ClearCredentialStateRequest())
                } catch (e: Exception) {
                    Log.w("Auth", "Failed to clear credential state: ${e.message}")
                } finally {
                    auth.signOut()
                    onComplete()
                }
            }
        }
    }

    suspend fun getExistingUserProfile(uid: String): Result<UserProfile?> {
        return try {
            val snap = db.collection("users").document(uid).get().await()
            val profile = if (snap.exists()) {
                snap.toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            } else {
                null
            }
            Result.success(profile)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, "users/$uid")
            Result.failure(e)
        }
    }

    suspend fun ensureOwnerBootstrap(user: FirebaseUser): Result<Unit> {
        if (!isBootstrappedOwnerUser(user)) return Result.success(Unit)
        val uid = user.uid
        return try {
            val adminRef = db.collection("admins").document(uid)
            if (!adminRef.get().await().exists()) {
                adminRef.set(
                    mapOf(
                        "uid" to uid,
                        "email" to (user.email ?: BOOTSTRAPPED_OWNER_EMAIL),
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            val configRef = db.collection("appConfig").document("owner")
            if (!configRef.get().await().exists()) {
                configRef.set(
                    mapOf(
                        "ownerUid" to uid,
                        "ownerDisplayName" to (user.displayName?.takeIf { it.isNotBlank() } ?: "Buddies Owner"),
                        "ownerAbout" to "Network Owner & Administrator",
                        "requireCircleForCalls" to true,
                        "allowMediaSharing" to true,
                        "allowVoiceNotes" to true,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "admins/$uid")
            Result.failure(e)
        }
    }

    suspend fun checkEmailAvailable(email: String, currentUid: String): Result<Boolean> {
        val hash = BuddiesMediaUtils.sha256Hex(email)
        return try {
            val doc = db.collection("emailRegistry").document(hash).get().await()
            val available = !doc.exists() || doc.getString("userId") == currentUid
            Result.success(available)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, "emailRegistry/$hash")
            Result.failure(e)
        }
    }

    suspend fun completeRegistration(
        countryCode: String,
        localPhoneNumber: String,
        email: String,
        fullName: String,
        displayName: String,
        about: String,
        photoBase64: String?
    ): Result<UserProfile> {
        val user = auth.currentUser
            ?: return Result.failure(IllegalStateException("User must sign in before completing registration."))
        val uid = user.uid
        val cleanFull = fullName.trim().take(100)
        val cleanDisplay = displayName.trim().take(60)
        val cleanAbout = about.trim().take(200)
        val cleanEmail = email.trim().lowercase()
        val digits = localPhoneNumber.filter { it.isDigit() }
        val fullPhone = "$countryCode$digits".take(24)

        require(cleanFull.isNotEmpty()) { "Full name is required." }
        require(cleanDisplay.isNotEmpty()) { "Display name is required." }
        require(digits.length in 6..15) { "Enter a valid phone number." }
        require(cleanEmail.contains("@") && cleanEmail.contains(".")) { "Enter a valid email address." }

        return try {
            val emailHash = BuddiesMediaUtils.sha256Hex(cleanEmail)
            val registryRef = db.collection("emailRegistry").document(emailHash)
            val registrySnap = registryRef.get().await()
            if (registrySnap.exists() && registrySnap.getString("userId") != uid) {
                return Result.failure(IllegalStateException("This email address is already registered to another account."))
            }

            val isOwner = isBootstrappedOwnerUser(user)
            if (isOwner) {
                ensureOwnerBootstrap(user).getOrThrow()
            }

            val role = if (isOwner) UserRole.OWNER.name else UserRole.MEMBER.name
            val status = if (isOwner) AccountStatus.ACTIVE.name else AccountStatus.PENDING.name

            val userMap = mutableMapOf<String, Any>(
                "uid" to uid,
                "displayName" to cleanDisplay,
                "fullName" to cleanFull,
                "role" to role,
                "accountStatus" to status,
                "circleIds" to emptyList<String>(),
                "online" to true,
                "lastSeenAt" to FieldValue.serverTimestamp(),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (cleanAbout.isNotEmpty()) userMap["about"] = cleanAbout
            if (!photoBase64.isNullOrBlank()) userMap["photoBase64"] = photoBase64

            val privateMap = mapOf(
                "uid" to uid,
                "countryCode" to countryCode,
                "phoneNumber" to fullPhone,
                "email" to cleanEmail,
                "emailHash" to emailHash,
                "phoneVerified" to true,
                "emailVerified" to (user.isEmailVerified || cleanEmail.equals(user.email, ignoreCase = true)),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )

            val settingsMap = mapOf(
                "userId" to uid,
                "themeMode" to ThemeMode.DARK.name,
                "readReceiptsEnabled" to true,
                "typingIndicatorsEnabled" to true,
                "notificationsEnabled" to true,
                "updatedAt" to FieldValue.serverTimestamp()
            )

            if (!registrySnap.exists()) {
                registryRef.set(
                    mapOf(
                        "userId" to uid,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }

            db.collection("users").document(uid).set(userMap).await()
            db.collection("users").document(uid).collection("private").document("info").set(privateMap).await()
            db.collection("userSettings").document(uid).set(settingsMap, SetOptions.merge()).await()

            if (isOwner) {
                db.collection("appConfig").document("owner").set(
                    mapOf(
                        "ownerUid" to uid,
                        "ownerDisplayName" to cleanDisplay,
                        "ownerAbout" to cleanAbout.ifEmpty { "Buddies Network Owner" },
                        "requireCircleForCalls" to true,
                        "allowMediaSharing" to true,
                        "allowVoiceNotes" to true,
                        "updatedAt" to FieldValue.serverTimestamp()
                    ).let { base ->
                        if (!photoBase64.isNullOrBlank()) base + ("ownerPhotoBase64" to photoBase64) else base
                    }
                ).await()
            } else {
                // Ensure the newly registered member has an initial private Owner conversation
                val ownerConfig = try {
                    db.collection("appConfig").document("owner").get().await()
                } catch (_: Exception) {
                    null
                }
                val ownerUid = ownerConfig?.getString("ownerUid")?.takeIf { it.isNotBlank() }
                val participants = if (ownerUid != null && ownerUid != uid) listOf(uid, ownerUid) else listOf(uid)
                val convId = "owner_$uid"
                val convRef = db.collection("conversations").document(convId)
                if (!convRef.get().await().exists()) {
                    convRef.set(
                        mapOf(
                            "type" to ConversationType.OWNER_DIRECT.name,
                            "title" to "Buddies Owner",
                            "participantUids" to participants,
                            "pinnedByUids" to listOf(uid),
                            "lastMessageText" to "Private channel with the Buddies owner",
                            "lastMessageType" to MessageType.SYSTEM.name,
                            "lastMessageSenderId" to uid,
                            "lastMessageAt" to FieldValue.serverTimestamp(),
                            "unreadCounts" to emptyMap<String, Long>(),
                            "typingUids" to emptyMap<String, Boolean>(),
                            "createdBy" to uid,
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                }
            }

            val saved = db.collection("users").document(uid).get().await()
                .toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                ?: UserProfile(
                    id = uid,
                    uid = uid,
                    displayName = cleanDisplay,
                    fullName = cleanFull,
                    about = cleanAbout.ifEmpty { null },
                    photoBase64 = photoBase64,
                    role = role,
                    accountStatus = status
                )
            Result.success(saved)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "users/$uid")
            Result.failure(e)
        }
    }

    suspend fun loadPrivateInfo(uid: String): Result<UserPrivateInfo?> {
        return try {
            val snap = db.collection("users").document(uid).collection("private").document("info").get().await()
            Result.success(snap.toObject(UserPrivateInfo::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, "users/$uid/private/info")
            Result.failure(e)
        }
    }
}
