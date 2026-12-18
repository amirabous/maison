package com.amy.app.ui.components

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.amy.app.data.Session
import com.amy.app.data.Uploads
import com.amy.app.data.friendlyMessage
import com.amy.app.ui.theme.AmyColors
import com.amy.app.ui.theme.AmyType
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive

// Pieces shared by the designer, atelier and admin spaces (the website's space-page.scss).

data class Kpi(val label: String, val value: String, val note: String, val alert: Boolean = false)

/** The row of figures at the top of a space (2 per line on a phone). */
@Composable
fun Kpis(list: List<Kpi>) {
    Column(Modifier.fillMaxWidth().overline()) {
        list.chunked(2).forEach { row ->
            Row(Modifier.fillMaxWidth().underline()) {
                row.forEach { k ->
                    Column(Modifier.weight(1f).padding(vertical = 22.dp).padding(end = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Caps(k.label, color = AmyColors.TextMuted, size = 9.sp)
                        Text(k.value, style = AmyType.display(34.sp).copy(color = if (k.alert) AmyColors.AdminGold else AmyColors.Ink))
                        Muted(k.note, size = 12.sp)
                    }
                }
                if (row.size == 1) Box(Modifier.weight(1f))
            }
        }
    }
}

/** A small framed status: tone ok · bad · wait · off · gold (the website's .badge). */
@Composable
fun Badge(text: String, tone: String, modifier: Modifier = Modifier) {
    val color = when (tone) {
        "ok" -> AmyColors.Success
        "bad" -> AmyColors.Danger
        "off" -> AmyColors.TextMuted
        "gold" -> Color(0xFF9A7A4C)
        else -> AmyColors.Ink
    }
    StatusTag(text, color, modifier)
}

/** Green or red line under a form (the website's .notice). */
@Composable
fun NoticeLine(message: Pair<Boolean, String>?, modifier: Modifier = Modifier) {
    val m = message ?: return
    Text(
        m.second,
        modifier.fillMaxWidth().border(1.dp, if (m.first) AmyColors.Success.copy(alpha = 0.4f) else AmyColors.Danger.copy(alpha = 0.4f)).padding(14.dp),
        style = AmyType.body.copy(fontSize = 14.sp, color = if (m.first) AmyColors.Success else AmyColors.Danger),
    )
}

/** A titled part of a long form: "About you", "Fees"… */
@Composable
fun FormSection(title: String, intro: String? = null, content: @Composable () -> Unit) {
    Column(Modifier.fillMaxWidth().overline().padding(top = 24.dp), verticalArrangement = Arrangement.spacedBy(18.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(title, style = AmyType.display(26.sp))
            intro?.let { Muted(it, size = 13.sp) }
        }
        content()
    }
}

/** Choices shown as frames (styles, status). */
@Composable
fun ChoiceChips(options: List<String>, isOn: (String) -> Boolean, enabled: (String) -> Boolean = { true }, onClick: (String) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEach { o ->
            val on = isOn(o)
            val ok = enabled(o)
            Text(
                o,
                Modifier.border(1.dp, if (on) AmyColors.Ink else AmyColors.Line).background(if (on) AmyColors.Ink else Color.Transparent)
                    .clickable(enabled = ok) { onClick(o) }.padding(horizontal = 14.dp, vertical = 9.dp),
                style = AmyType.body.copy(fontSize = 13.sp, color = if (on) AmyColors.Bone else if (ok) AmyColors.Ink else AmyColors.TextMuted),
            )
        }
    }
}

/** The person's own photo (designer portrait, atelier logo): upload, change or remove. Saved at once. */
@Composable
fun AvatarEditor(label: String, hint: String, round: Boolean = true) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val user by Session.user.collectAsState()
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    fun run(job: suspend () -> Unit) {
        busy = true; error = null
        scope.launch { try { job() } catch (e: Exception) { error = friendlyMessage(e) } finally { busy = false } }
    }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        if (uri != null) run { Session.updateMe(mapOf("avatarUrl" to JsonPrimitive(Uploads.image(context, uri)))) }
    }
    val url = user?.avatarUrl
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(20.dp)) {
        if (round) Avatar(url, user?.name ?: "?", 96.dp)
        else Photo(url, Modifier.size(96.dp), fallbackMood = "linen")
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Caps(label)
            Muted(hint, size = 13.sp)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                AmyButton(if (busy) "Sending…" else if (url != null) "Change" else "Upload a photo", { picker.launch("image/*") }, small = true, kind = ButtonKind.Ghost, enabled = !busy)
                if (url != null && !busy) Text("Remove", Modifier.clickable { run { Session.updateMe(mapOf("avatarUrl" to JsonNull)) } },
                    style = AmyType.body.copy(fontSize = 13.sp, color = AmyColors.Danger))
            }
            error?.let { Text(it, style = AmyType.body.copy(fontSize = 13.sp, color = AmyColors.Danger)) }
        }
    }
}

/** A list of photos, the first one is the cover (portfolio projects, atelier pieces). */
@Composable
fun PhotoList(photos: List<String>, onChange: (List<String>) -> Unit, max: Int = 10, onBusy: (Boolean) -> Unit = {}, onError: (String) -> Unit = {}) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var sending by remember { mutableIntStateOf(0) }
    val latest by androidx.compose.runtime.rememberUpdatedState(photos)
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetMultipleContents()) { uris: List<Uri> ->
        val chosen = uris.take(max - latest.size)
        if (chosen.isEmpty()) return@rememberLauncherForActivityResult
        scope.launch {
            var current = latest
            for (uri in chosen) {
                sending++; onBusy(true)
                try {
                    val url = Uploads.image(context, uri)
                    current = current + url
                    onChange(current)
                } catch (e: Exception) { onError(friendlyMessage(e)) } finally { sending--; onBusy(sending > 0) }
            }
        }
    }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Caps("Photos · ${photos.size} of $max", color = AmyColors.TextMuted)
        Muted("JPG, PNG or WebP, up to 8 MB each. The first photo is the cover.", size = 12.sp)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            photos.forEachIndexed { i, url ->
                Column(Modifier.width(140.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Box {
                        Photo(url, Modifier.size(140.dp), fallbackMood = "linen")
                        if (i == 0) Caps("Cover", Modifier.padding(6.dp).background(AmyColors.Bone).padding(horizontal = 6.dp, vertical = 3.dp), size = 8.sp)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        if (i > 0) Text("Make cover", Modifier.clickable { onChange(listOf(url) + photos.filter { it != url }) }, style = AmyType.body.copy(fontSize = 12.sp))
                        Text("Remove", Modifier.clickable { onChange(photos.filter { it != url }) }, style = AmyType.body.copy(fontSize = 12.sp, color = AmyColors.Danger))
                    }
                }
            }
            repeat(sending) {
                Box(Modifier.size(140.dp).background(AmyColors.Paper), contentAlignment = Alignment.Center) { Muted("Sending…", size = 12.sp) }
            }
            if (photos.size + sending < max) {
                Column(
                    Modifier.size(140.dp).border(1.dp, AmyColors.Line).clickable { picker.launch("image/*") },
                    verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text("+", style = AmyType.display(30.sp))
                    Muted("Add photos", size = 12.sp)
                }
            }
        }
    }
}

/** A card with a thin frame (the website's .card). */
@Composable
fun Card(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Column(modifier.fillMaxWidth().border(1.dp, AmyColors.Line).background(AmyColors.Paper).padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) { content() }
}

/** A row in a space list: picture, two lines, and something on the right. */
@Composable
fun ListRow(modifier: Modifier = Modifier, left: @Composable () -> Unit = {}, right: @Composable () -> Unit = {}, content: @Composable () -> Unit) {
    Row(modifier.fillMaxWidth().underline().padding(vertical = 14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        left()
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) { content() }
        right()
    }
}

fun greeting(): String {
    val h = java.time.LocalTime.now(java.time.ZoneId.of("Africa/Tunis")).hour
    return if (h < 12) "Good morning" else if (h < 18) "Good afternoon" else "Good evening"
}

fun todayLabel(): String = java.time.LocalDate.now(java.time.ZoneId.of("Africa/Tunis"))
    .format(java.time.format.DateTimeFormatter.ofPattern("EEEE d MMMM", java.util.Locale.ENGLISH))

@Suppress("unused")
private val keepHeight = Modifier.height(1.dp)
