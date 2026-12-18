package com.amy.app.ui.screens

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.amy.app.data.ContactInput
import com.amy.app.data.Network
import com.amy.app.data.Session
import com.amy.app.data.friendlyMessage
import com.amy.app.ui.components.AmyButton
import com.amy.app.ui.components.AmyField
import com.amy.app.ui.components.AmyPage
import com.amy.app.ui.components.AmySelect
import com.amy.app.ui.components.Caps
import com.amy.app.ui.components.DisplayTitle
import com.amy.app.ui.components.ErrorText
import com.amy.app.ui.components.Muted
import com.amy.app.ui.components.Paragraph
import com.amy.app.ui.theme.AmyColors
import com.amy.app.ui.theme.AmySpace
import com.amy.app.ui.theme.AmyType
import kotlinx.coroutines.launch

/** The same topics as the website and the API (contact.routes.ts). */
private val TOPICS = listOf(
    "order" to "An order",
    "delivery" to "Delivery",
    "returns" to "A return",
    "designer" to "Working with a designer",
    "atelier" to "Selling as an atelier",
    "other" to "Something else",
)

private val EMAIL = Regex("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$")

/** Contact: a message to the Amy team (the website's /contact). No sign-in needed; if signed in, name and email are filled in. */
@Composable
fun ContactScreen() {
    val scope = rememberCoroutineScope()
    val me = Session.user.value
    var name by remember { mutableStateOf(me?.name ?: "") }
    var email by remember { mutableStateOf(me?.email ?: Session.email ?: "") }
    var topic by remember { mutableStateOf("order") }
    var orderNumber by remember { mutableStateOf("") }
    var message by remember { mutableStateOf("") }
    var tried by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var sentTo by remember { mutableStateOf<String?>(null) }

    val nameError = if (tried && name.trim().length < 2) "Please write your name" else null
    val emailError = if (tried && !EMAIL.matches(email.trim())) "Please write a valid email" else null
    val messageError = if (tried && message.trim().length < 10) "A few more words, please (10 characters at least)" else null

    AmyPage(current = "contact") {
        item("head") {
            Column(Modifier.padding(horizontal = AmySpace.gutter).padding(top = 40.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Caps("Help · Contact", color = AmyColors.TextMuted)
                DisplayTitle("Write", "to us", size = 48.sp)
                Paragraph("A question about a piece, an order or a delivery? The Amy team reads every message and answers within one working day.")
            }
        }
        item("form") {
            Column(Modifier.fillMaxWidth().padding(horizontal = AmySpace.gutter).padding(top = 32.dp), verticalArrangement = Arrangement.spacedBy(18.dp)) {
                val done = sentTo
                if (done != null) {
                    Column(Modifier.fillMaxWidth().border(1.dp, AmyColors.Line).padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        DisplayTitle("Thank you,", "$done.", size = 30.sp)
                        Paragraph("Your message has reached the Amy team. We answer by email within one working day.")
                        Caps("Write another message", Modifier.clickable { sentTo = null; message = ""; orderNumber = ""; tried = false }.padding(vertical = 8.dp))
                    }
                    return@Column
                }
                Muted("For an order, add its number (AMY-…): you find it in your orders.", size = 13.sp)
                AmyField("Your name", name, { name = it.take(100) }, error = nameError)
                AmyField("Email", email, { email = it.take(200) }, keyboard = KeyboardType.Email, error = emailError)
                AmySelect("About", topic, TOPICS, { topic = it })
                AmyField("Order number (optional)", orderNumber, { orderNumber = it.take(30) }, placeholder = "AMY-4F2A9C")
                AmyField("Message", message, { message = it.take(3000) }, placeholder = "Tell us how we can help…", multiline = true, error = messageError)
                ErrorText(error)
                AmyButton(if (busy) "Sending…" else "Send the message", {
                    tried = true
                    if (name.trim().length < 2 || !EMAIL.matches(email.trim()) || message.trim().length < 10) return@AmyButton
                    busy = true; error = null
                    scope.launch {
                        try {
                            Network.api.contact(ContactInput(name.trim(), email.trim(), topic, orderNumber.trim().ifEmpty { null }, message.trim()))
                            sentTo = name.trim().split(" ").first()
                        } catch (e: Exception) { error = friendlyMessage(e) } finally { busy = false }
                    }
                }, enabled = !busy)
            }
        }
        item("end") { Spacer(Modifier.height(48.dp)) }
    }
}
