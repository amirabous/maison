package com.amy.app.ui.screens

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.amy.app.data.Session
import com.amy.app.data.friendlyMessage
import com.amy.app.ui.components.AmyButton
import com.amy.app.ui.components.AmyCheck
import com.amy.app.ui.components.AmyField
import com.amy.app.ui.components.AmyPage
import com.amy.app.ui.components.ButtonKind
import com.amy.app.ui.components.Caps
import com.amy.app.ui.components.DisplayTitle
import com.amy.app.ui.components.LocalNav
import com.amy.app.ui.components.Muted
import com.amy.app.ui.components.Paragraph
import com.amy.app.ui.components.overline
import com.amy.app.ui.components.parseInstant
import com.amy.app.ui.theme.AmyColors
import com.amy.app.ui.theme.AmySpace
import com.amy.app.ui.theme.AmyType
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonPrimitive
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val ROLE_LABELS = mapOf("client" to "Client", "designer" to "Designer", "atelier" to "Atelier", "admin" to "Administrator")

/** "Your account": Profile, Password, Addresses, Letters, Close the account (same sections as the website). */
@Composable
fun AccountScreen() {
    val nav = LocalNav.current
    val scope = rememberCoroutineScope()
    val user by Session.user.collectAsState()
    val u = user ?: run { AmyPage(current = "account") { item("x") { Spacer(Modifier.height(200.dp)) } }; return }

    val parts = u.name.split(" ")
    var first by remember(u.id) { mutableStateOf(parts.firstOrNull() ?: "") }
    var last by remember(u.id) { mutableStateOf(parts.drop(1).joinToString(" ")) }
    var phone by remember(u.id) { mutableStateOf(u.phone ?: "") }
    var profileBusy by remember { mutableStateOf(false) }
    var profileMessage by remember { mutableStateOf<Pair<Boolean, String>?>(null) }
    var firstError by remember { mutableStateOf(false) }

    var current by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf("") }
    var passwordBusy by remember { mutableStateOf(false) }
    var passwordMessage by remember { mutableStateOf<Pair<Boolean, String>?>(null) }
    val rulesText = PASSWORD_RULES.joinToString(" · ") { it.first }
    val passwordOk = PASSWORD_RULES.all { it.second(password) }

    val context = androidx.compose.ui.platform.LocalContext.current
    var confirmingDelete by remember { mutableStateOf(false) }
    var deletePassword by remember { mutableStateOf("") }
    var deleteBusy by remember { mutableStateOf(false) }
    var deleteError by remember { mutableStateOf<String?>(null) }

    val since = parseInstant(u.createdAt)?.atZone(ZoneId.of("Africa/Tunis"))?.format(DateTimeFormatter.ofPattern("MMMM yyyy", Locale.ENGLISH)) ?: ""

    AmyPage(current = "account") {
        if (u.role == "client") item("menu") { MyAmyMenu("account") }
        item("head") {
            Column(Modifier.padding(horizontal = AmySpace.gutter).padding(top = 40.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                DisplayTitle("Your", "account", size = 48.sp)
                Muted("${ROLE_LABELS[u.role] ?: "Client"} since $since · ${u.email}", size = 14.sp)
                if (u.status == "pending") {
                    Notice {
                        Paragraph("Your application is being reviewed — usually two to three working days.")
                        Text("See where it stands", Modifier.clickable { nav.go("pending") }, style = AmyType.body.copy(fontSize = 14.sp, textDecoration = androidx.compose.ui.text.style.TextDecoration.Underline))
                    }
                } else if (u.status == "rejected") {
                    Notice(danger = true) {
                        Paragraph("Your application was not approved. " + (u.rejectionReason ?: "Update your profile and we will look again."), color = AmyColors.Danger)
                    }
                }
            }
        }
        item("profile") {
            Section("Profile", "How designers and ateliers see you.") {
                AmyField("First name", first, { first = it; firstError = false }, error = if (firstError) "Please enter your first name" else null)
                AmyField("Last name", last, { last = it })
                AmyField("Email", u.email, {}, enabled = false)
                AmyField("Phone", phone, { phone = it.take(30) }, keyboard = androidx.compose.ui.text.input.KeyboardType.Phone)
                profileMessage?.let { (ok, t) -> Text(t, style = AmyType.body.copy(fontSize = 14.sp, color = if (ok) AmyColors.Success else AmyColors.Danger)) }
                AmyButton(if (profileBusy) "Saving…" else "Save profile", {
                    if (first.isBlank()) { firstError = true; return@AmyButton }
                    profileBusy = true; profileMessage = null
                    scope.launch {
                        try {
                            Session.updateMe(mapOf("name" to JsonPrimitive("$first $last".trim()), "phone" to JsonPrimitive(phone.trim())))
                            profileMessage = true to "Profile saved."
                        } catch (e: Exception) { profileMessage = false to friendlyMessage(e) } finally { profileBusy = false }
                    }
                }, small = true, enabled = !profileBusy)
            }
        }
        item("password") {
            Section("Password", "Changing it signs you out on every other device.") {
                AmyField("Current password", current, { current = it }, password = true)
                AmyField("New password", password, { password = it }, password = true)
                AmyField("Repeat new password", confirm, { confirm = it }, password = true)
                val m = passwordMessage
                if (m != null) Text(m.second, style = AmyType.body.copy(fontSize = 14.sp, color = if (m.first) AmyColors.Success else AmyColors.Danger))
                else Text((if (passwordOk) "✓ " else "") + rulesText, style = AmyType.body.copy(fontSize = 13.sp, color = if (passwordOk) AmyColors.Success else AmyColors.TextMuted))
                AmyButton(if (passwordBusy) "Updating…" else "Update password", {
                    val problem = when {
                        current.isEmpty() -> "Please fill in your current password."
                        !passwordOk -> "Your new password needs: $rulesText."
                        password != confirm -> "The two new passwords are not the same."
                        else -> null
                    }
                    if (problem != null) { passwordMessage = false to problem; return@AmyButton }
                    passwordBusy = true; passwordMessage = null
                    scope.launch {
                        try {
                            Session.changePassword(current, password)
                            current = ""; password = ""; confirm = ""
                            passwordMessage = true to "Password updated."
                        } catch (e: Exception) { passwordMessage = false to friendlyMessage(e) } finally { passwordBusy = false }
                    }
                }, small = true, kind = ButtonKind.Ghost, enabled = !passwordBusy)
            }
        }
        item("addresses") {
            Section("Addresses", "Where your pieces are delivered.") {
                Column(Modifier.fillMaxWidth().border(1.dp, AmyColors.Line).padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("+ Add an address", style = AmyType.body.copy(fontSize = 14.sp, color = AmyColors.TextMuted))
                    Muted("Coming soon", size = 12.sp)
                }
            }
        }
        item("letters") {
            Section("Letters", "What we may write to you about.") {
                AmyCheck(true, {}, "Replies from my designer and ateliers")
                AmyCheck(true, {}, "Order and delivery updates")
                AmyCheck(false, {}, "New collections, once a month")
                Muted("Choosing your letters is coming soon.", size = 12.sp)
            }
        }
        item("close") {
            Section("Close the account", null) {
                Paragraph("Your name, email, bag, favorites, projects and private documents will be removed. Past orders and reviews are kept without your name, because the ateliers need their sales records. This cannot be undone.")
                if (u.role == "admin") {
                    Muted("Admin accounts cannot be deleted from the app.", size = 12.sp)
                } else if (!confirmingDelete) {
                    AmyButton("Delete my account", { confirmingDelete = true; deleteError = null }, small = true, kind = ButtonKind.Danger)
                } else {
                    if (Session.hasPassword) {
                        AmyField("Type your password to confirm", deletePassword, { deletePassword = it }, password = true)
                    } else {
                        Muted("Google will ask you to confirm it is you.", size = 13.sp)
                    }
                    deleteError?.let { Text(it, style = AmyType.body.copy(fontSize = 14.sp, color = AmyColors.Danger)) }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        AmyButton("Keep my account", { confirmingDelete = false; deletePassword = ""; deleteError = null },
                            Modifier.weight(1f), small = true, kind = ButtonKind.Ghost, enabled = !deleteBusy)
                        AmyButton(if (deleteBusy) "Deleting…" else "Delete for good", {
                            if (Session.hasPassword && deletePassword.isEmpty()) {
                                deleteError = "Please type your password to confirm."; return@AmyButton
                            }
                            deleteBusy = true; deleteError = null
                            scope.launch {
                                try {
                                    Session.deleteAccount(context, deletePassword)
                                    nav.go("home")
                                } catch (e: Exception) { deleteError = friendlyMessage(e) } finally { deleteBusy = false }
                            }
                        }, Modifier.weight(1f), small = true, kind = ButtonKind.Danger, enabled = !deleteBusy)
                    }
                }
            }
        }
        item("end") { Spacer(Modifier.height(48.dp)) }
    }
}

@Composable
private fun Notice(danger: Boolean = false, content: @Composable () -> Unit) {
    Column(Modifier.fillMaxWidth().border(1.dp, if (danger) AmyColors.Danger.copy(alpha = 0.5f) else AmyColors.Line).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)) { content() }
}

@Composable
private fun Section(title: String, text: String?, content: @Composable () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(horizontal = AmySpace.gutter).padding(top = 48.dp).overline().padding(top = 28.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(title, style = AmyType.display(28.sp))
            text?.let { Muted(it, size = 13.sp) }
        }
        content()
    }
}
