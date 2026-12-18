package com.amy.app.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.border
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.vector.toPath
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.amy.app.data.AuthState
import com.amy.app.data.Network
import com.amy.app.data.RegisterAtelier
import com.amy.app.data.RegisterDesigner
import com.amy.app.data.RegisterRequest
import com.amy.app.data.Session
import com.amy.app.data.SubmitVerification
import com.amy.app.data.Uploads
import com.amy.app.data.friendlyMessage
import com.amy.app.ui.components.AmyButton
import com.amy.app.ui.components.AmyCheck
import com.amy.app.ui.components.AmyField
import com.amy.app.ui.components.AmySelect
import com.amy.app.ui.components.ButtonKind
import com.amy.app.ui.components.Caps
import com.amy.app.ui.components.DisplayTitle
import com.amy.app.ui.components.ErrorText
import com.amy.app.ui.components.LocalNav
import com.amy.app.ui.components.Muted
import com.amy.app.ui.components.NoticeList
import com.amy.app.ui.components.Paragraph
import com.amy.app.ui.components.SuccessText
import com.amy.app.ui.components.accountPath
import com.amy.app.ui.components.day
import com.amy.app.ui.components.mood
import com.amy.app.ui.components.overline
import com.amy.app.ui.components.ruled
import com.amy.app.ui.components.shortStamp
import com.amy.app.ui.components.underline
import com.amy.app.ui.components.withItalic
import com.amy.app.ui.theme.AmyColors
import com.amy.app.ui.theme.AmySpace
import com.amy.app.ui.theme.AmyType
import kotlinx.coroutines.launch
import okhttp3.RequestBody.Companion.toRequestBody

// Sign in, join, forgotten password, "one last step" and the application page
// (amy-web/src/app/features/auth and features/pending).

private val EMAIL = Regex("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$")

internal val PASSWORD_RULES = listOf<Pair<String, (String) -> Boolean>>(
    "10+ characters" to { it.length >= 10 },
    "One number" to { v -> v.any { it.isDigit() } },
    "One capital letter" to { v -> v.any { it.isUpperCase() } },
)

/** The dark photo block on top of the sign-in pages, with AMY and a short sentence. */
@Composable
private fun AuthVisual(mood: String, plain: String, italic: String, credit: String) {
    val nav = LocalNav.current
    Box(Modifier.fillMaxWidth().height(420.dp).mood(mood)) {
        Text(
            "AMY",
            Modifier.windowInsetsPadding(WindowInsets.statusBars).padding(AmySpace.gutter).padding(top = 40.dp).clickable { nav.home() },
            style = AmyType.display(30.sp).copy(color = AmyColors.Bone, letterSpacing = 0.45.em),
        )
        Column(Modifier.align(Alignment.BottomStart).padding(AmySpace.gutter).padding(bottom = 36.dp), verticalArrangement = Arrangement.spacedBy(24.dp)) {
            Text(withItalic(plain, italic), style = AmyType.display(40.sp).copy(color = AmyColors.Bone, lineHeight = 44.sp))
            Caps(credit, color = AmyColors.BoneSoft, style = AmyType.caps(10.sp, 0.24.em))
        }
    }
}

@Composable
private fun AuthTabs(active: String) {
    val nav = LocalNav.current
    Row(horizontalArrangement = Arrangement.spacedBy(36.dp)) {
        listOf("login" to "Sign in", "signup" to "Join Amy").forEach { (path, label) ->
            val on = path == active
            Caps(
                label,
                Modifier.clickable { if (!on) nav.replace(path) }.padding(vertical = 12.dp).then(if (on) Modifier.underline(AmyColors.Ink) else Modifier).padding(bottom = 10.dp),
                color = if (on) AmyColors.Ink else AmyColors.TextMuted,
                size = 11.sp,
            )
        }
    }
}

@Composable
private fun AuthColumn(content: @Composable () -> Unit) {
    Column(
        Modifier
            .fillMaxSize()
            .background(AmyColors.Bone)
            .verticalScroll(rememberScrollState()),
    ) { content() }
}

@Composable
private fun FormBody(content: @Composable () -> Unit) {
    Column(
        Modifier.fillMaxWidth().padding(horizontal = AmySpace.gutter).padding(top = 48.dp, bottom = 64.dp).windowInsetsPadding(WindowInsets.navigationBars),
        verticalArrangement = Arrangement.spacedBy(32.dp),
    ) { content() }
}

// ── "Continue with Google" (the website's google-button.ts) ───────────────────

private val GOOGLE_LOGO = listOf(
    0xFFEA4335 to "M24 9.5c3.5 0 6.6 1.2 9.1 3.6l6.8-6.8C35.8 2.4 30.3 0 24 0 14.6 0 6.6 5.4 2.7 13.3l7.9 6.1C12.5 13.6 17.8 9.5 24 9.5z",
    0xFF4285F4 to "M46.1 24.5c0-1.6-.1-3.1-.4-4.5H24v9h12.4c-.5 2.9-2.2 5.3-4.6 7l7.1 5.5c4.2-3.9 7.2-9.6 7.2-17z",
    0xFFFBBC05 to "M10.6 28.6c-.5-1.4-.8-3-.8-4.6s.3-3.2.8-4.6l-7.9-6.1C1 16.6 0 20.2 0 24s1 7.4 2.7 10.7l7.9-6.1z",
    0xFF34A853 to "M24 48c6.5 0 11.9-2.1 15.9-5.8l-7.1-5.5c-2 1.4-4.6 2.2-8.8 2.2-6.2 0-11.5-4.1-13.4-9.9l-7.9 6.1C6.6 42.6 14.6 48 24 48z",
).map { (color, d) -> androidx.compose.ui.graphics.Color(color) to androidx.compose.ui.graphics.vector.PathParser().parsePathString(d).toPath() }

/** The thin "—— or ——" line between the two ways to sign in. */
@Composable
private fun OrLine() {
    Row(Modifier.fillMaxWidth().padding(vertical = 0.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        Box(Modifier.weight(1f).height(1.dp).background(AmyColors.Ink.copy(alpha = 0.15f)))
        Caps("or", color = AmyColors.TextMuted)
        Box(Modifier.weight(1f).height(1.dp).background(AmyColors.Ink.copy(alpha = 0.15f)))
    }
}

@Composable
private fun GoogleButton(label: String, enabled: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().height(58.dp)
            .border(androidx.compose.foundation.BorderStroke(1.dp, AmyColors.Ink.copy(alpha = if (enabled) 1f else 0.4f)))
            .clickable(enabled = enabled, onClick = onClick),
        horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        androidx.compose.foundation.Canvas(Modifier.size(16.dp)) {
            val k = size.width / 48f
            scale(k, k, pivot = androidx.compose.ui.geometry.Offset.Zero) {
                GOOGLE_LOGO.forEach { (color, path) -> drawPath(path, color) }
            }
        }
        Text(label.uppercase(), style = AmyType.button.copy(fontSize = 11.sp, color = AmyColors.Ink.copy(alpha = if (enabled) 1f else 0.4f)))
    }
}

// ── Sign in ───────────────────────────────────────────────────────────────────

@Composable
fun LoginScreen() {
    val nav = LocalNav.current
    val scope = rememberCoroutineScope()
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var keep by remember { mutableStateOf(true) }
    var tried by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    val context = LocalContext.current

    /** Runs a sign-in, then sends the person to the right page (like the website's login page). */
    fun run(signIn: suspend () -> Unit) {
        busy = true; error = null
        scope.launch {
            try {
                signIn()
                when (Session.state.value) {
                    AuthState.NeedsRegistration -> nav.replace("welcome")
                    AuthState.Ready -> {
                        val u = Session.user.value
                        if (u?.status == "pending" || u?.status == "rejected") nav.replace("pending") else nav.home()
                    }
                    else -> error = Session.problem.value ?: "Something went wrong. Please try again."
                }
            } catch (e: Exception) {
                error = friendlyMessage(e)
            } finally {
                busy = false
            }
        }
    }

    fun submit() {
        tried = true
        if (!EMAIL.matches(email.trim()) || password.isEmpty()) return
        run { Session.signIn(email, password) }
    }

    AuthColumn {
        AuthVisual("walnut", "Welcome", "back.", "Photograph — library in walnut and brass")
        FormBody {
            AuthTabs("login")
            DisplayTitle("Sign", "in", size = 60.sp)
            AmyField("Email", email, { email = it }, keyboard = KeyboardType.Email,
                error = if (tried && !EMAIL.matches(email.trim())) "Please enter a valid email" else null)
            AmyField("Password", password, { password = it }, password = true, placeholder = "Your password",
                error = if (tried && password.isEmpty()) "Please enter your password" else null)
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                AmyCheck(keep, { keep = it }, "Keep me signed in", Modifier.weight(1f))
                Text("Forgotten password?", Modifier.clickable { nav.go("forgot-password") }, style = AmyType.body.copy(fontSize = 13.sp))
            }
            ErrorText(error)
            AmyButton(if (busy) "Signing in…" else "Sign in", ::submit, Modifier.fillMaxWidth().height(58.dp), enabled = !busy)
            OrLine()
            GoogleButton("Continue with Google", enabled = !busy) { run { Session.signInWithGoogle(context) } }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                Text("New to Amy? ", style = AmyType.body.copy(fontSize = 14.sp, color = AmyColors.TextBody))
                Text("Create an account", Modifier.clickable { nav.replace("signup") }.underline(AmyColors.Ink), style = AmyType.body.copy(fontSize = 14.sp))
            }
        }
    }
}

// ── Join ──────────────────────────────────────────────────────────────────────

private data class RoleChoice(val value: String, val n: String, val title: String, val text: String)

private val ROLES = listOf(
    RoleChoice("client", "I", "Client", "Plan projects, compose moodboards, acquire pieces and book designers."),
    RoleChoice("designer", "II", "Interior designer", "Present your work and receive consultation requests."),
    RoleChoice("atelier", "III", "Atelier or brand", "Show your collection and fulfil orders from Amy clients."),
)

@Composable
private fun RolePicker(role: String, onRole: (String) -> Unit) {
    Column {
        Caps("I am joining as", Modifier.padding(bottom = 16.dp), color = AmyColors.TextMuted)
        ROLES.forEach { r ->
            val on = r.value == role
            Row(
                Modifier.fillMaxWidth().overline().clickable { onRole(r.value) }.padding(vertical = 20.dp),
                horizontalArrangement = Arrangement.spacedBy(20.dp),
            ) {
                Box(Modifier.padding(top = 8.dp).size(14.dp).clip(CircleShape).ruled(AmyColors.Ink).background(if (on) AmyColors.Ink else AmyColors.Bone))
                Text(r.n, Modifier.width(24.dp), style = AmyType.display(18.sp, italic = true).copy(color = AmyColors.TextMuted))
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(r.title, style = AmyType.display(26.sp).copy(color = if (on) AmyColors.Ink else AmyColors.TextBody))
                    Text(r.text, style = AmyType.body.copy(fontSize = 13.sp, lineHeight = 21.sp, color = AmyColors.TextBody))
                }
            }
        }
    }
}

@Composable
fun SignupScreen(startRole: String?) {
    val nav = LocalNav.current
    val scope = rememberCoroutineScope()
    var role by remember { mutableStateOf(startRole?.takeIf { it in setOf("client", "designer", "atelier") } ?: "client") }
    var first by remember { mutableStateOf("") }
    var last by remember { mutableStateOf("") }
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var business by remember { mutableStateOf("") }
    var city by remember { mutableStateOf("") }
    var terms by remember { mutableStateOf(false) }
    var tried by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val passwordOk = PASSWORD_RULES.all { it.second(password) }
    val context = LocalContext.current

    fun request(name: String) = RegisterRequest(
        name = name,
        role = role,
        designerProfile = if (role == "designer") RegisterDesigner(studioName = business.ifBlank { null }, city = city.ifBlank { null }) else null,
        atelierProfile = if (role == "atelier") RegisterAtelier(shopName = business.ifBlank { null }, city = city.ifBlank { null }) else null,
    )

    /** Creates the account, then: designers and ateliers wait for approval; clients go straight in. */
    fun run(signUp: suspend () -> com.amy.app.data.AmyUser) {
        busy = true; error = null
        scope.launch {
            try {
                val user = signUp()
                nav.replace(if (user.status == "pending") "pending" else "account")
            } catch (e: Exception) {
                error = friendlyMessage(e)
            } finally {
                busy = false
            }
        }
    }

    /** Google: only the role, terms and (optional) studio/city are needed; Google gives the name and email. */
    fun google() {
        if (!terms) { tried = true; error = "Please accept the terms first."; return }
        val name = listOf(first.trim(), last.trim()).filter { it.isNotEmpty() }.joinToString(" ")
        run { Session.signUpWithGoogle(context, request(name)) }
    }

    fun submit() {
        tried = true
        if (first.isBlank() || !EMAIL.matches(email.trim()) || !passwordOk || !terms) {
            if (!passwordOk) error = "Your password needs 10+ characters, one number and one capital letter."
            return
        }
        val name = listOf(first.trim(), last.trim()).filter { it.isNotEmpty() }.joinToString(" ")
        run { Session.signUp(email, password, request(name)) }
    }

    AuthColumn {
        AuthVisual("salon", "A home designed slowly,", "with the people who make it.", "Photograph — evening light on a linen sofa")
        FormBody {
            AuthTabs("signup")
            DisplayTitle("Welcome", "to the house", size = 52.sp, newLineBeforeItalic = true)
            RolePicker(role) { role = it }
            if (role != "client") {
                Paragraph("Professional accounts are reviewed by our team, usually within two working days. You may complete your profile in the meantime.")
            }
            AmyField("First name", first, { first = it }, error = if (tried && first.isBlank()) "Please enter your first name" else null)
            AmyField("Last name", last, { last = it })
            AmyField("Email", email, { email = it }, keyboard = KeyboardType.Email,
                error = if (tried && !EMAIL.matches(email.trim())) "Please enter a valid email" else null)
            AmyField("Password", password, { password = it }, password = true, placeholder = "At least 10 characters")
            if (role != "client") {
                AmyField(if (role == "designer") "Studio name" else "Atelier or brand name", business, { business = it })
                AmyField("City", city, { city = it })
            }
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                PASSWORD_RULES.forEach { (label, test) ->
                    val ok = test(password)
                    Text((if (ok) "✓ " else "") + label, style = AmyType.body.copy(fontSize = 13.sp, color = if (ok) AmyColors.Success else AmyColors.TextMuted))
                }
            }
            Column {
                AmyCheck(terms, { terms = it }, "I accept the terms of use and the privacy policy.")
                if (tried && !terms) ErrorText("Please accept the terms to continue")
            }
            ErrorText(error)
            AmyButton(if (busy) "Creating your account…" else "Create my account", ::submit, Modifier.fillMaxWidth().height(58.dp), enabled = !busy)
            OrLine()
            GoogleButton("Join with Google", enabled = !busy, onClick = ::google)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                Text("Already a member? ", style = AmyType.body.copy(fontSize = 14.sp, color = AmyColors.TextBody))
                Text("Sign in", Modifier.clickable { nav.replace("login") }.underline(AmyColors.Ink), style = AmyType.body.copy(fontSize = 14.sp))
            }
        }
    }
}

// ── One last step (signed in to Firebase, but no Amy account yet) ─────────────

@Composable
fun WelcomeScreen() {
    val nav = LocalNav.current
    val scope = rememberCoroutineScope()
    var role by remember { mutableStateOf("client") }
    var name by remember { mutableStateOf(Session.firebaseName ?: "") }
    var business by remember { mutableStateOf("") }
    var city by remember { mutableStateOf("") }
    var terms by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    AuthColumn {
        AuthVisual("salon", "One last", "step.", "Photograph — evening light on a linen sofa")
        FormBody {
            DisplayTitle("Welcome", "to the house", size = 52.sp, newLineBeforeItalic = true)
            RolePicker(role) { role = it }
            if (role != "client") {
                Paragraph("Professional accounts are reviewed by our team, usually within two working days. You may complete your profile in the meantime.")
            }
            AmyField("Full name", name, { name = it })
            if (role != "client") {
                AmyField(if (role == "designer") "Studio name" else "Atelier or brand name", business, { business = it })
                AmyField("City", city, { city = it })
            }
            AmyCheck(terms, { terms = it }, "I accept the terms of use and the privacy policy.")
            ErrorText(error)
            AmyButton(if (busy) "Creating your account…" else "Create my account", {
                if (name.isBlank()) { error = "Please enter your name"; return@AmyButton }
                if (!terms) { error = "Please accept the terms to continue"; return@AmyButton }
                busy = true; error = null
                scope.launch {
                    try {
                        val user = Session.register(
                            RegisterRequest(
                                name = name.trim(), role = role,
                                designerProfile = if (role == "designer") RegisterDesigner(studioName = business.ifBlank { null }, city = city.ifBlank { null }) else null,
                                atelierProfile = if (role == "atelier") RegisterAtelier(shopName = business.ifBlank { null }, city = city.ifBlank { null }) else null,
                            ),
                        )
                        nav.replace(if (user.status == "pending") "pending" else "account")
                    } catch (e: Exception) {
                        error = friendlyMessage(e)
                    } finally {
                        busy = false
                    }
                }
            }, Modifier.fillMaxWidth().height(58.dp), enabled = !busy)
            Text(
                "Cancel and sign out",
                Modifier.fillMaxWidth().clickable { Session.signOut(); nav.home() },
                style = AmyType.body.copy(fontSize = 14.sp),
                textAlign = TextAlign.Center,
            )
        }
    }
}

// ── Forgotten password ────────────────────────────────────────────────────────

@Composable
fun ForgotPasswordScreen() {
    val nav = LocalNav.current
    val scope = rememberCoroutineScope()
    var email by remember { mutableStateOf("") }
    var sending by remember { mutableStateOf(false) }
    var sent by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    Column(Modifier.fillMaxSize().background(AmyColors.Bone).verticalScroll(rememberScrollState())) {
        Box(Modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.statusBars).height(72.dp).underline().padding(horizontal = AmySpace.gutter)) {
            Caps("← Back to sign in", Modifier.align(Alignment.CenterStart).clickable { nav.back() }.padding(vertical = 12.dp))
            Text("AMY", Modifier.align(Alignment.Center), style = AmyType.display(24.sp).copy(letterSpacing = 0.45.em))
        }
        Column(Modifier.padding(horizontal = AmySpace.gutter, vertical = 56.dp), verticalArrangement = Arrangement.spacedBy(28.dp)) {
            Caps("Step 1 of 2", color = AmyColors.TextMuted)
            DisplayTitle("Forgotten", "password", size = 52.sp, newLineBeforeItalic = true)
            Paragraph("Enter the email of your account. We will send a link to choose a new password.")
            AmyField("Email", email, { email = it }, keyboard = KeyboardType.Email)
            if (sent) SuccessText("If an account exists for this email, the link is on its way. Check your inbox (and spam folder).")
            ErrorText(error)
            AmyButton(if (sending) "Sending…" else if (sent) "Send it again" else "Send the link", {
                if (!EMAIL.matches(email.trim())) { error = "Please enter a valid email"; return@AmyButton }
                sending = true; error = null
                scope.launch {
                    try { Session.sendPasswordReset(email); sent = true } catch (e: Exception) { error = friendlyMessage(e) } finally { sending = false }
                }
            }, Modifier.fillMaxWidth().height(58.dp), enabled = !sending)
            Column(Modifier.fillMaxWidth().ruled().padding(24.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Caps("Step 2 of 2 — from the email link", color = AmyColors.TextMuted)
                DisplayTitle("A new", "password", size = 30.sp)
                Muted("Open the link in the email to choose your new password, then come back and sign in.", size = 13.sp)
            }
        }
    }
}

// ── Application under review (designers and ateliers) ─────────────────────────

private val DOC_KINDS = listOf(
    Triple("id", "Identity document", "ID card or passport"),
    Triple("business", "Business registration", "Registre de commerce, patente or tax number"),
    Triple("work", "Photos of your work", "Finished rooms or pieces"),
    Triple("other", "Something else", "Diploma, press, certificate…"),
)

fun documentKindLabel(kind: String) = DOC_KINDS.firstOrNull { it.first == kind }?.second ?: kind

@Composable
fun PendingScreen() {
    val nav = LocalNav.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val user by Session.user.collectAsState()
    val notices by Session.notices.collectAsState()
    var kind by remember { mutableStateOf("id") }
    var message by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var notice by remember { mutableStateOf<Pair<Boolean, String>?>(null) }
    var bellOpen by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) { Session.loadProfile() }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        busy = true; notice = null
        scope.launch {
            try {
                val part = Uploads.part(context, uri, Uploads.DOCUMENT_TYPES)
                Session.setUser(Network.api.addDocument(part, kind.toRequestBody()))
                notice = true to "Added. Send it for review when everything is there."
            } catch (e: Exception) {
                notice = false to friendlyMessage(e)
            } finally {
                busy = false
            }
        }
    }

    val u = user ?: return
    val rejected = u.status == "rejected"
    val docs = u.verification?.documents ?: emptyList()
    val ask = u.verification?.infoRequest
    val submittedAt = u.verification?.submittedAt
    val sent = docs.isNotEmpty() && submittedAt != null && ask == null
    val firstName = u.name.split(" ").firstOrNull() ?: u.name
    val needed = (if (u.role == "atelier") listOf("id", "business", "work") else listOf("id", "work")).map { k -> k to docs.any { it.kind == k } }
    val steps = listOf(
        Triple("Account created", "Your profile is with us", "done"),
        Triple("Send your proof", "An ID and photos of your work", if (sent) "done" else "current"),
        Triple("Under review", "A member of our team looks at everything", if (sent) "current" else "later"),
        Triple("Decision by email", "Approved, or a note on what to add", "later"),
        Triple("Your profile goes live", if (u.role == "atelier") "Clients can find and buy your pieces" else "Clients can find and book you", "later"),
    )
    val soft = AmyColors.Bone.copy(alpha = 0.7f)

    Column(Modifier.fillMaxSize().background(AmyColors.Night).verticalScroll(rememberScrollState())) {
        Row(
            Modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.statusBars).height(72.dp).underline(AmyColors.BoneFaint).padding(horizontal = AmySpace.gutter),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("AMY", Modifier.clickable { nav.home() }, style = AmyType.display(24.sp).copy(color = AmyColors.Bone, letterSpacing = 0.45.em))
            Spacer(Modifier.weight(1f))
            Caps(if (notices.unread > 0) "Notices ${notices.unread}" else "Notices", Modifier.clickable { bellOpen = !bellOpen }.padding(12.dp), color = AmyColors.Bone)
            Caps("Sign out", Modifier.clickable { Session.signOut(); nav.home() }.padding(vertical = 12.dp), color = AmyColors.Bone)
        }
        if (bellOpen) {
            Box(Modifier.padding(horizontal = AmySpace.gutter)) {
                NoticeList(notices.items, notices.unread, dark = true,
                    onOpen = { n -> bellOpen = false; scope.launch { Session.markRead(n.id) } },
                    onReadAll = { scope.launch { Session.readAll() } })
            }
        }
        Column(Modifier.padding(horizontal = AmySpace.gutter, vertical = 56.dp), verticalArrangement = Arrangement.spacedBy(28.dp)) {
            Caps("${if (u.role == "atelier") "Atelier" else "Designer"} application · received ${day(u.createdAt)}", color = AmyColors.BoneSoft)
            if (rejected) {
                Text(withItalic("Not this time,", "$firstName."), style = AmyType.display(46.sp).copy(color = AmyColors.Bone))
                Paragraph("Our team could not approve your application yet. Update your profile or your documents, then send it again — we read every new application.", color = soft)
            } else {
                Text(withItalic("Thank you,", "$firstName.") + androidx.compose.ui.text.AnnotatedString("\nWe are reading."), style = AmyType.display(46.sp).copy(color = AmyColors.Bone))
                Paragraph("Every designer and atelier on Amy is checked by a person. Send us your proof below; the review usually takes two to three working days. Your profile stays private until you are approved.", color = soft)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                AmyButton("Complete my profile", { nav.go("account") }, kind = ButtonKind.Light, small = true)
                AmyButton("Browse Amy", { nav.home() }, kind = ButtonKind.Ghost, small = true, modifier = Modifier.ruled(AmyColors.Bone))
            }
            Column(Modifier.padding(top = 16.dp)) {
                steps.forEach { (title, note, state) ->
                    Row(Modifier.fillMaxWidth().overline(AmyColors.BoneFaint).padding(vertical = 16.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        Box(
                            Modifier.padding(top = 6.dp).size(10.dp).clip(CircleShape)
                                .ruled(AmyColors.Bone)
                                .background(if (state == "done") AmyColors.Bone else if (state == "current") AmyColors.AdminGold else AmyColors.Night),
                        )
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(title, style = AmyType.body.copy(fontSize = 15.sp, color = if (state == "later") AmyColors.BoneSoft else AmyColors.Bone))
                            Text(note, style = AmyType.body.copy(fontSize = 13.sp, color = AmyColors.BoneSoft))
                        }
                    }
                }
            }
        }

        // The proof: ID, business registration, photos of work
        Column(
            Modifier.fillMaxWidth().background(AmyColors.Bone).padding(horizontal = AmySpace.gutter, vertical = 56.dp).windowInsetsPadding(WindowInsets.navigationBars),
            verticalArrangement = Arrangement.spacedBy(24.dp),
        ) {
            Caps("Verification", color = AmyColors.TextMuted)
            DisplayTitle("Your", "proof", size = 44.sp)
            Paragraph("Only our team can see these files. PDF or photos, up to 8 MB each.")
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                needed.forEach { (k, ok) ->
                    Text((if (ok) "✓ " else "○ ") + documentKindLabel(k), style = AmyType.body.copy(fontSize = 14.sp, color = if (ok) AmyColors.Success else AmyColors.TextBody))
                }
            }
            if (rejected && !u.rejectionReason.isNullOrBlank()) {
                Column(Modifier.fillMaxWidth().ruled().padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Caps("Our note")
                    Paragraph(u.rejectionReason)
                }
            }
            if (ask != null) {
                Column(Modifier.fillMaxWidth().ruled(AmyColors.AdminGold).background(AmyColors.Paper).padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Caps("We need a little more · ${day(u.verification?.infoRequestedAt)}")
                    Paragraph(ask)
                }
            }
            AmySelect("What is it?", kind, DOC_KINDS.map { it.first to "${it.second} — ${it.third}" }, { kind = it })
            AmyButton(if (busy) "Sending…" else "Choose a file", { picker.launch("*/*") }, Modifier.fillMaxWidth(), enabled = !busy)
            Column {
                if (docs.isEmpty()) Muted("No documents yet.", size = 13.sp)
                docs.forEach { d ->
                    Row(Modifier.fillMaxWidth().overline().padding(vertical = 14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(d.name, style = AmyType.body.copy(fontSize = 14.sp))
                            Muted("${documentKindLabel(d.kind)} · ${sizeLabel(d.size)} · ${day(d.uploadedAt)}", size = 12.sp)
                        }
                        Caps("Open", Modifier.clickable {
                            scope.launch { runCatching { Uploads.openPrivate(context, d.file, d.name) }.onFailure { notice = false to friendlyMessage(it) } }
                        }.padding(6.dp))
                        Caps("Remove", Modifier.clickable(enabled = !busy) {
                            busy = true
                            scope.launch {
                                runCatching { Network.api.removeDocument(d.id) }.onSuccess { Session.setUser(it) }.onFailure { notice = false to friendlyMessage(it) }
                                busy = false
                            }
                        }.padding(6.dp), color = AmyColors.Danger)
                    }
                }
            }
            AmyField("A word for our team (optional)", message, { message = it.take(1000) }, multiline = true, placeholder = "Here is my registration, and three recent projects.")
            notice?.let { (ok, text) -> if (ok) SuccessText(text) else ErrorText(text) }
            AmyButton(if (sent) "Send again" else "Send for review", {
                busy = true; notice = null
                scope.launch {
                    try {
                        Session.setUser(Network.api.submitVerification(SubmitVerification(message.ifBlank { null })))
                        notice = true to "Sent. We will write to you here and by email."
                    } catch (e: Exception) {
                        notice = false to friendlyMessage(e)
                    } finally {
                        busy = false
                    }
                }
            }, Modifier.fillMaxWidth(), enabled = !busy && docs.isNotEmpty())
            if (sent) Muted("Sent on ${shortStamp(submittedAt)}", size = 13.sp)
        }
    }
}

fun sizeLabel(bytes: Long?): String = when {
    bytes == null -> ""
    bytes >= 1024 * 1024 -> "%.1f MB".format(bytes / 1024.0 / 1024.0)
    else -> "${(bytes / 1024).coerceAtLeast(1)} KB"
}

/** Sends the person to the right place after signing in (used by the account link). */
fun afterSignIn(): String = accountPath(Session.user.value)
