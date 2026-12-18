package com.amy.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.amy.app.data.AmyUser
import com.amy.app.data.AuthState
import com.amy.app.data.Session
import com.amy.app.ui.components.Loading
import com.amy.app.ui.components.LocalNav
import com.amy.app.ui.theme.AmyColors

// The same rules as the website's guards (core/auth/*.guard.ts): who may open which page.
// They only make the app nicer — the API checks every request anyway.

sealed interface Rule {
    /** Signed in with an Amy account (account, bag, orders, studio…). */
    data object SignedIn : Rule
    /** Sign-in and sign-up pages: not for people already signed in. */
    data object Guest : Rule
    /** "Choose your role": between Firebase sign-up and Amy registration. */
    data object Onboarding : Rule
    /** "We are reviewing your application". */
    data object Pending : Rule
    /** The designer, atelier and admin spaces. */
    data class Role(val role: String) : Rule
}

/** Where to go instead, or null when the page may open. */
private fun redirect(rule: Rule, state: AuthState, user: AmyUser?): String? = when (rule) {
    Rule.SignedIn -> when (state) {
        AuthState.Ready -> null
        AuthState.NeedsRegistration -> "welcome"
        else -> "login"
    }
    Rule.Guest -> when (state) {
        AuthState.Ready -> "account"
        AuthState.NeedsRegistration -> "welcome"
        else -> null
    }
    Rule.Onboarding -> when (state) {
        AuthState.NeedsRegistration -> null
        AuthState.Ready -> "account"
        else -> "login"
    }
    Rule.Pending -> when {
        state != AuthState.Ready -> "login"
        user?.status == "pending" || user?.status == "rejected" -> null
        else -> "account"
    }
    is Rule.Role -> when {
        state == AuthState.NeedsRegistration -> "welcome"
        state != AuthState.Ready -> "login"
        user?.role != rule.role -> "home"
        user.status == "pending" || user.status == "rejected" -> "pending"
        else -> null
    }
}

/** Opens the page, or sends the person elsewhere. Decided once, when the page opens (like the website's guards). */
@Composable
fun Guarded(rule: Rule, content: @Composable () -> Unit) {
    val nav = LocalNav.current
    val state by Session.state.collectAsState()
    val user by Session.user.collectAsState()
    // The sign-in state when the page opened (null while Amy still checks who is signed in).
    var opened by remember { mutableStateOf<AuthState?>(null) }
    LaunchedEffect(state) { if (opened == null && state != AuthState.Loading) opened = state }
    val first = opened
    if (first == null) {
        Box(Modifier.fillMaxSize().background(AmyColors.Bone)) { Loading() }
        return
    }
    // A problem reaching the API: let the page open and show its own "Try again".
    val target = remember(first) { if (first == AuthState.Error) null else redirect(rule, first, user) }
    if (target == null) {
        content()
    } else {
        Box(Modifier.fillMaxSize().background(AmyColors.Bone)) { Loading() }
        LaunchedEffect(target) { if (target == "home") nav.home() else nav.replace(target) }
    }
}
