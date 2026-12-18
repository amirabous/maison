package com.amy.app.data

import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.UserProfileChangeRequest
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.serialization.json.JsonElement

/** Where the person is with signing in (same states as the website's AuthStore). */
enum class AuthState { Loading, SignedOut, NeedsRegistration, Ready, Error }

/**
 * Who is using the app, shared by every screen: Firebase login + the Amy account (/users/me),
 * the number of pieces in the bag and the unread notices.
 */
object Session {
    private val auth get() = FirebaseAuth.getInstance()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var signingUp = false
    private var started = false

    private val _state = MutableStateFlow(AuthState.Loading)
    val state: StateFlow<AuthState> = _state.asStateFlow()

    private val _user = MutableStateFlow<AmyUser?>(null)
    val user: StateFlow<AmyUser?> = _user.asStateFlow()

    private val _problem = MutableStateFlow<String?>(null)
    val problem: StateFlow<String?> = _problem.asStateFlow()

    private val _cartCount = MutableStateFlow(0)
    val cartCount: StateFlow<Int> = _cartCount.asStateFlow()

    private val _notices = MutableStateFlow(NoticeList())
    val notices: StateFlow<NoticeList> = _notices.asStateFlow()

    val email: String? get() = auth.currentUser?.email
    val firebaseName: String? get() = auth.currentUser?.displayName

    fun start() {
        if (started) return
        started = true
        // The listener receives FirebaseAuth itself; the person is its currentUser (null = signed out).
        auth.addAuthStateListener { firebase ->
            if (firebase.currentUser == null) {
                _user.value = null
                _cartCount.value = 0
                _notices.value = NoticeList()
                _state.value = AuthState.SignedOut
            } else if (!signingUp) {
                scope.launch { loadProfile() }
            }
        }
        // Like the website: look for new notices every 60 seconds while signed in.
        scope.launch {
            while (isActive) {
                delay(60_000)
                if (_state.value == AuthState.Ready) refreshNotices()
            }
        }
    }

    suspend fun loadProfile() {
        _problem.value = null
        try {
            _user.value = Network.api.me()
            _state.value = AuthState.Ready
            refreshCart()
            refreshNotices()
        } catch (e: Exception) {
            _user.value = null
            android.util.Log.w("Amy", "Profile not loaded: code=${apiErrorCode(e)}")
            if (apiErrorCode(e) == "NOT_REGISTERED") {
                _state.value = AuthState.NeedsRegistration
            } else {
                _problem.value = friendlyMessage(e)
                _state.value = AuthState.Error
            }
        }
    }

    suspend fun signIn(email: String, password: String) {
        auth.signInWithEmailAndPassword(email.trim(), password).await()
        loadProfile()
    }

    suspend fun signUp(email: String, password: String, request: RegisterRequest): AmyUser {
        signingUp = true
        try {
            val result = auth.createUserWithEmailAndPassword(email.trim(), password).await()
            result.user?.updateProfile(UserProfileChangeRequest.Builder().setDisplayName(request.name).build())?.await()
            return register(request)
        } finally {
            signingUp = false
        }
    }

    /** "Continue with Google" on Sign in (the website's signInWithGoogle). */
    suspend fun signInWithGoogle(context: android.content.Context) {
        auth.signInWithCredential(googleCredential(context)).await()
        loadProfile()
    }

    /** "Join with Google": if this Google account already has an Amy account, we just sign in (like the website). */
    suspend fun signUpWithGoogle(context: android.content.Context, request: RegisterRequest): AmyUser {
        signingUp = true
        try {
            val fb = auth.signInWithCredential(googleCredential(context)).await().user
            loadProfile()
            _user.value?.let { if (_state.value == AuthState.Ready) return it }
            return register(request.copy(name = request.name.ifBlank { fb?.displayName ?: "Amy member" }))
        } finally {
            signingUp = false
        }
    }

    /** Shows Google's own account chooser, then turns the chosen account into a Firebase credential. */
    private suspend fun googleCredential(context: android.content.Context): com.google.firebase.auth.AuthCredential {
        if (com.amy.app.BuildConfig.GOOGLE_WEB_CLIENT_ID.isBlank()) throw AmyError("Google sign-in is not set up in the app yet.")
        val option = com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
            .Builder(com.amy.app.BuildConfig.GOOGLE_WEB_CLIENT_ID).build()
        val request = androidx.credentials.GetCredentialRequest.Builder().addCredentialOption(option).build()
        val result = try {
            androidx.credentials.CredentialManager.create(context).getCredential(context, request)
        } catch (e: androidx.credentials.exceptions.GetCredentialCancellationException) {
            throw AmyError("The Google window was closed before finishing.")
        } catch (e: androidx.credentials.exceptions.GetCredentialException) {
            android.util.Log.w("Amy", "Google sign-in failed: ${e.type}")
            throw AmyError("Google sign-in did not work. Please try again.")
        }
        val google = com.google.android.libraries.identity.googleid.GoogleIdTokenCredential.createFrom(result.credential.data)
        return com.google.firebase.auth.GoogleAuthProvider.getCredential(google.idToken, null)
    }

    suspend fun register(request: RegisterRequest): AmyUser {
        val user = Network.api.register(request)
        _user.value = user
        _state.value = AuthState.Ready
        return user
    }

    suspend fun sendPasswordReset(email: String) {
        auth.sendPasswordResetEmail(email.trim()).await()
    }

    suspend fun changePassword(current: String, new: String) {
        val fb = auth.currentUser ?: throw AmyError("Not signed in")
        val credential = com.google.firebase.auth.EmailAuthProvider.getCredential(fb.email ?: "", current)
        fb.reauthenticate(credential).await()
        fb.updatePassword(new).await()
    }

    /** True when the person signs in with an email + password (false for Google only). */
    val hasPassword: Boolean get() = auth.currentUser?.providerData?.any { it.providerId == "password" } == true

    /**
     * "Delete my account", like the website's AuthStore.deleteAccount:
     * 1. confirm who you are (your password, or Google's window),
     * 2. erase the Amy account (DELETE /users/me),
     * 3. delete the Firebase login too.
     */
    suspend fun deleteAccount(context: android.content.Context, currentPassword: String?) {
        val fb = auth.currentUser ?: throw AmyError("Not signed in")
        val credential = if (hasPassword) {
            com.google.firebase.auth.EmailAuthProvider.getCredential(fb.email ?: "", currentPassword ?: "")
        } else {
            googleCredential(context)
        }
        fb.reauthenticate(credential).await()
        val answer = Network.api.deleteMe()
        if (!answer.isSuccessful) throw retrofit2.HttpException(answer)
        // The Amy account is gone; if Firebase refuses, at worst we just sign out.
        runCatching { fb.delete().await() }.onFailure { auth.signOut() }
    }

    fun signOut() = auth.signOut()

    fun setUser(user: AmyUser) {
        _user.value = user
    }

    suspend fun updateMe(changes: Map<String, JsonElement>): AmyUser {
        val user = Network.api.updateMe(changes)
        _user.value = user
        return user
    }

    fun setCart(cart: CartView) {
        _cartCount.value = cart.count
    }

    fun clearCart() {
        _cartCount.value = 0
    }

    suspend fun refreshCart() {
        runCatching { Network.api.cart() }.onSuccess { setCart(it) }
    }

    suspend fun refreshNotices() {
        runCatching { Network.api.notifications() }.onSuccess { _notices.value = it }
    }

    suspend fun markRead(id: String) {
        runCatching { Network.api.readOne(id) }
        refreshNotices()
    }

    suspend fun readAll() {
        runCatching { Network.api.readAll() }
        refreshNotices()
    }
}
