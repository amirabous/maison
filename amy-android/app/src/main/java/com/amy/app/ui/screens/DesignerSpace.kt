package com.amy.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.AlertDialog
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.amy.app.data.Appointment
import com.amy.app.data.Network
import com.amy.app.data.Note
import com.amy.app.data.PortfolioInput
import com.amy.app.data.PortfolioItem
import com.amy.app.data.Project
import com.amy.app.data.Session
import com.amy.app.data.Studio
import com.amy.app.data.friendlyMessage
import com.amy.app.ui.components.AmyButton
import com.amy.app.ui.components.AmyField
import com.amy.app.ui.components.AmySelect
import com.amy.app.ui.components.AvatarEditor
import com.amy.app.ui.components.Badge
import com.amy.app.ui.components.ButtonKind
import com.amy.app.ui.components.Caps
import com.amy.app.ui.components.CapsTabs
import com.amy.app.ui.components.Card
import com.amy.app.ui.components.ChoiceChips
import com.amy.app.ui.components.DisplayTitle
import com.amy.app.ui.components.Fact
import com.amy.app.ui.components.FormSection
import com.amy.app.ui.components.Kpi
import com.amy.app.ui.components.Kpis
import com.amy.app.ui.components.ListRow
import com.amy.app.ui.components.LocalNav
import com.amy.app.ui.components.Muted
import com.amy.app.ui.components.NoticeLine
import com.amy.app.ui.components.Paragraph
import com.amy.app.ui.components.Photo
import com.amy.app.ui.components.PhotoList
import com.amy.app.ui.components.SpaceLink
import com.amy.app.ui.components.SpaceShell
import com.amy.app.ui.components.greeting
import com.amy.app.ui.components.mood
import com.amy.app.ui.components.moodFor
import com.amy.app.ui.components.parseInstant
import com.amy.app.ui.components.price
import com.amy.app.ui.components.rememberLoader
import com.amy.app.ui.components.spaceBlock
import com.amy.app.ui.components.todayLabel
import com.amy.app.ui.components.withItalic
import com.amy.app.ui.theme.AmyColors
import com.amy.app.ui.theme.AmyType
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale

// The designer space: overview, requests, client projects, portfolio, public profile.

private val TUNIS = ZoneId.of("Africa/Tunis")
private fun at(iso: String?, pattern: String) = parseInstant(iso)?.atZone(TUNIS)?.format(DateTimeFormatter.ofPattern(pattern, Locale.ENGLISH)) ?: ""

fun designerLinks(openRequests: Int = 0) = listOf(
    SpaceLink("designer", "Overview"),
    SpaceLink("designer/requests", "Requests", openRequests),
    SpaceLink("designer/projects", "Client projects"),
    SpaceLink("designer/portfolio", "Portfolio"),
    SpaceLink("designer/profile", "Public profile"),
)

private fun proSubject(a: Appointment) =
    a.project?.let { listOf(it.name, Studio.roomLabel(it.room)).filter { s -> s.isNotBlank() }.joinToString(" · ") }?.ifBlank { null }

private fun editedShort(iso: String?): String {
    val t = parseInstant(iso) ?: return ""
    val days = ChronoUnit.DAYS.between(t, Instant.now())
    return when {
        days <= 0 -> "today"; days == 1L -> "yesterday"; days < 30 -> "$days days ago"
        else -> t.atZone(TUNIS).format(DateTimeFormatter.ofPattern("MMMM yyyy", Locale.ENGLISH))
    }
}

/** The appointments, loaded once per screen, for the "Requests" count in the menu. */
@Composable
private fun rememberOpenRequests(): Int {
    val list = rememberLoader { Network.api.appointments().items }
    return list.value?.count { it.status == "requested" } ?: 0
}

@Composable
fun DesignerDashScreen() {
    val nav = LocalNav.current
    val scope = rememberCoroutineScope()
    val user by Session.user.collectAsState()
    var appointments by remember { mutableStateOf<List<Appointment>?>(null) }
    var projects by remember { mutableStateOf<List<Project>>(emptyList()) }
    var error by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(Unit) {
        try {
            appointments = Network.api.appointments().items
            projects = Network.api.projects()
        } catch (e: Exception) { error = friendlyMessage(e); if (appointments == null) appointments = emptyList() }
    }
    val all = appointments ?: emptyList()
    val loading = appointments == null
    val requests = all.filter { it.status == "requested" }
    val now = Instant.now()
    val week = all.filter {
        val t = parseInstant(it.startsAt) ?: return@filter false
        it.status == "accepted" && t >= now.minusSeconds(3600) && t <= now.plus(7, ChronoUnit.DAYS)
    }
    val profile = user?.designerProfile
    val today = LocalDate.now(TUNIS)
    val monthly = all.filter {
        val d = parseInstant(it.startsAt)?.atZone(TUNIS)?.toLocalDate()
        d != null && d.month == today.month && d.year == today.year && (it.status == "accepted" || it.status == "completed")
    }
    val earned = monthly.filter { it.status == "completed" }.sumOf { (profile?.hourlyRateCents ?: 0) * it.durationMinutes / 60 }
    val monthName = today.format(DateTimeFormatter.ofPattern("MMMM", Locale.ENGLISH))

    SpaceShell("Designer studio", designerLinks(requests.size), "designer") {
        spaceBlock("head") {
            Caps(todayLabel(), color = AmyColors.TextMuted)
            Text(withItalic("${greeting()}, ", (user?.name ?: "").split(" ").first()), style = AmyType.display(40.sp))
            user?.let { u -> AmyButton("View public profile", { nav.go("designers/${u.id}") }, small = true, kind = ButtonKind.Ghost) }
            NoticeLine(error?.let { false to it })
            Kpis(listOf(
                Kpi("Open requests", requests.size.toString(), "Answer within 48 hours", requests.isNotEmpty()),
                Kpi("Consultations", monthly.size.toString(), "This month"),
                Kpi("Earned", price(earned), "$monthName, completed"),
                Kpi("Rating", if ((profile?.ratingCount ?: 0) > 0) "%.1f".format(profile!!.ratingAvg) else "—", "${profile?.ratingCount ?: 0} reviews"),
            ))
        }
        spaceBlock("requests", 0.dp) {
            SectionHead("New", "requests", "All requests") { nav.go("designer/requests") }
            if (requests.isEmpty()) Muted(if (loading) "Loading…" else "No new request. When a client books you, it appears here.", Modifier.padding(vertical = 12.dp))
            requests.take(3).forEach { r ->
                Card(Modifier.padding(top = 12.dp)) {
                    Text(r.client?.name ?: "", style = AmyType.display(22.sp))
                    Text(proSubject(r) ?: r.message.ifBlank { "First consultation" }, style = AmyType.body.copy(fontSize = 13.sp))
                    Muted("Asks for ${at(r.startsAt, "d MMM, HH:mm")} · ${if (r.mode == "video") "video call" else "at home"}", size = 12.sp)
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        listOf("decline" to "Decline", "accept" to "Accept").forEach { (action, label) ->
                            AmyButton(label, {
                                busy = r.id; error = null
                                scope.launch {
                                    try {
                                        val updated = Network.api.appointmentAction(r.id, action, Note())
                                        appointments = all.map { if (it.id == r.id) it.copy(status = updated.status) else it }
                                        if (action == "accept" && r.project != null) projects = Network.api.projects()
                                    } catch (e: Exception) { error = friendlyMessage(e) } finally { busy = null }
                                }
                            }, small = true, kind = if (action == "accept") ButtonKind.Solid else ButtonKind.Ghost, enabled = busy != r.id)
                        }
                    }
                }
            }
        }
        spaceBlock("week", 0.dp) {
            SectionHead("This", "week")
            if (week.isEmpty()) Muted(if (loading) "Loading…" else "No confirmed consultation in the next seven days.", Modifier.padding(vertical = 12.dp))
            week.forEach { a ->
                ListRow(left = {
                    Column(Modifier.padding(end = 6.dp)) {
                        Caps(at(a.startsAt, "EEE d"), color = AmyColors.TextMuted, size = 9.sp)
                        Text(at(a.startsAt, "HH:mm"), style = AmyType.display(24.sp))
                    }
                }) {
                    Text(a.client?.name ?: "", style = AmyType.body.copy(fontSize = 15.sp))
                    Muted("${if (a.mode == "video") "Video call" else "At the client’s home"} · ${a.durationMinutes} min", size = 12.sp)
                }
            }
        }
        spaceBlock("projects", 0.dp) {
            SectionHead("Client", "projects")
            if (projects.isEmpty()) Muted(if (loading) "Loading…" else "When a client links a project to a consultation you accept, you can follow their board here.", Modifier.padding(vertical = 12.dp))
            projects.forEach { p -> ProjectRow(p, all.firstOrNull { it.project?.id == p.id }?.client?.name ?: "") }
        }
    }
}

@Composable
private fun SectionHead(plain: String, italic: String, link: String? = null, onLink: () -> Unit = {}) {
    Row(Modifier.fillMaxWidth().padding(top = 24.dp, bottom = 4.dp), verticalAlignment = Alignment.Bottom) {
        Text(withItalic("$plain ", italic), Modifier.weight(1f), style = AmyType.display(28.sp))
        link?.let { Text(it, Modifier.clickable(onClick = onLink).padding(4.dp), style = AmyType.body.copy(fontSize = 13.sp, textDecoration = androidx.compose.ui.text.style.TextDecoration.Underline)) }
    }
}

@Composable
private fun ProjectRow(p: Project, client: String, showStatus: Boolean = false) {
    val nav = LocalNav.current
    val pieces = p.moodboard.count { it.type == "furniture" }
    ListRow(
        Modifier.clickable { nav.go("studio/${p.id}") },
        left = { Box(Modifier.size(52.dp).mood(Studio.projectMood(p.style))) },
        right = { Text("Open", style = AmyType.body.copy(fontSize = 13.sp, textDecoration = androidx.compose.ui.text.style.TextDecoration.Underline)) },
    ) {
        Text(p.name, style = AmyType.display(18.sp))
        Muted(listOf(client, Studio.roomLabel(p.room), p.style ?: "").filter { it.isNotBlank() }.joinToString(" · "), size = 12.sp)
        Muted("${if (p.budgetCents > 0) price(p.budgetCents, p.currency) else "—"} · $pieces ${if (pieces == 1) "piece" else "pieces"} · ${editedShort(p.updatedAt)}", size = 12.sp)
        if (showStatus) Badge(Studio.STATUS_LABELS[p.status] ?: p.status, "wait")
    }
}

// ── Requests ──────────────────────────────────────────────────────────────────

private data class ReqTab(val id: String, val label: String, val statuses: List<String>)
private val REQ_TABS = listOf(
    ReqTab("waiting", "Awaiting", listOf("requested")),
    ReqTab("confirmed", "Confirmed", listOf("accepted")),
    ReqTab("completed", "Completed", listOf("completed")),
    ReqTab("closed", "Declined & cancelled", listOf("declined", "cancelled")),
)
private val REQ_STATUS = mapOf(
    "requested" to ("Awaiting reply" to "wait"), "accepted" to ("Confirmed" to "ok"), "completed" to ("Completed" to "ok"),
    "declined" to ("Declined" to "bad"), "cancelled" to ("Cancelled" to "off"),
)

@Composable
fun RequestsScreen() {
    val nav = LocalNav.current
    val scope = rememberCoroutineScope()
    val user by Session.user.collectAsState()
    var all by remember { mutableStateOf<List<Appointment>?>(null) }
    var tab by remember { mutableStateOf("waiting") }
    var chosenId by remember { mutableStateOf<String?>(null) }
    var note by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<Pair<Boolean, String>?>(null) }
    var confirmDecline by remember { mutableStateOf<Appointment?>(null) }
    LaunchedEffect(Unit) {
        try { all = Network.api.appointments().items } catch (e: Exception) { all = emptyList(); message = false to friendlyMessage(e) }
    }
    val statuses = REQ_TABS.first { it.id == tab }.statuses
    val list = (all ?: emptyList()).filter { it.status in statuses }
    val chosen = list.firstOrNull { it.id == chosenId } ?: list.firstOrNull()
    val rate = user?.designerProfile?.hourlyRateCents ?: 0

    fun act(a: Appointment, action: String) {
        busy = true; message = null
        scope.launch {
            try {
                val updated = Network.api.appointmentAction(a.id, action, Note(note.trim().ifEmpty { null }))
                all = all?.map { if (it.id == a.id) it.copy(status = updated.status, designerNote = updated.designerNote) else it }
                message = true to mapOf(
                    "accept" to "Accepted — the client has been notified.",
                    "decline" to "Declined — the client has been notified.",
                    "complete" to "Marked as completed. The client can now review it.",
                )[action]!!
                chosenId = a.id
            } catch (e: Exception) { message = false to friendlyMessage(e) } finally { busy = false }
        }
    }

    SpaceShell("Designer studio", designerLinks((all ?: emptyList()).count { it.status == "requested" }), "designer/requests") {
        spaceBlock("head") {
            DisplayTitle("Consultation", "requests", size = 40.sp)
            CapsTabs(REQ_TABS.map { t -> t.id to "${t.label} · ${(all ?: emptyList()).count { it.status in t.statuses }}" }, tab, { tab = it; chosenId = null; note = "" })
        }
        if (all == null) { spaceBlock("loading") { Muted("Loading…") }; return@SpaceShell }
        spaceBlock("list", 0.dp) {
            if (list.isEmpty()) Muted("Nothing here.")
            list.forEach { a ->
                val (label, tone) = REQ_STATUS[a.status] ?: (a.status to "wait")
                val on = chosen?.id == a.id
                Column(
                    Modifier.fillMaxWidth().background(if (on) AmyColors.Paper else AmyColors.Bone)
                        .clickable { chosenId = a.id; note = a.designerNote ?: ""; message = null }.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(a.client?.name ?: "", Modifier.weight(1f), style = AmyType.body.copy(fontSize = 15.sp))
                        Badge(label, tone)
                    }
                    Text(proSubject(a) ?: "First consultation", style = AmyType.body.copy(fontSize = 13.sp))
                    Muted("${at(a.startsAt, "d MMM, HH:mm")} · ${if (a.mode == "video") "video" else "at home"}", size = 12.sp)
                }
            }
        }
        chosen?.let { a ->
            spaceBlock("detail") {
                val (label, tone) = REQ_STATUS[a.status] ?: (a.status to "wait")
                Card {
                    Row(verticalAlignment = Alignment.Top) {
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Caps("Request · ${at(a.startsAt, "d MMMM yyyy")}", color = AmyColors.TextMuted, size = 9.sp)
                            Text(a.client?.name ?: "", style = AmyType.display(28.sp))
                        }
                        Badge(label, tone)
                    }
                    Row { Fact("Asked for", at(a.startsAt, "EEE d MMM, HH:mm"), Modifier.weight(1f)); Fact("Format", "${if (a.mode == "video") "Video call" else "At home"} · ${a.durationMinutes} min", Modifier.weight(1f)) }
                    Row { Fact("Project", a.project?.name ?: "None linked", Modifier.weight(1f)); Fact("Fee", if (rate > 0) price(rate * a.durationMinutes / 60) else "—", Modifier.weight(1f)) }
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Caps("Their note", color = AmyColors.TextMuted, size = 9.sp)
                        Paragraph(a.message.ifBlank { "No message." })
                    }
                    a.project?.let { p ->
                        val open = a.status == "accepted" || a.status == "completed"
                        Row(Modifier.fillMaxWidth().background(AmyColors.Bone).clickable(enabled = open) { nav.go("studio/${p.id}") }.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Box(Modifier.size(44.dp).mood("linen"))
                            Column(Modifier.weight(1f)) {
                                Text("Linked board · “${p.name}”", style = AmyType.body.copy(fontSize = 14.sp))
                                Muted(if (open) "Open it to see their pieces and budget (view only)" else "You can open it once you accept", size = 12.sp)
                            }
                            if (open) Text("→")
                        }
                    }
                    if (a.status == "requested" || a.status == "accepted") {
                        AmyField("Message to the client (optional)", note, { note = it.take(1000) }, multiline = true,
                            placeholder = "Delighted — please measure the wall behind the bed if you can.")
                    } else if (!a.designerNote.isNullOrBlank()) {
                        Caps("Your message", color = AmyColors.TextMuted, size = 9.sp); Paragraph(a.designerNote)
                    }
                    NoticeLine(message)
                    when (a.status) {
                        "requested" -> Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            AmyButton("Decline", { confirmDecline = a }, small = true, kind = ButtonKind.Ghost, enabled = !busy)
                            AmyButton("Accept", { act(a, "accept") }, small = true, enabled = !busy)
                        }
                        "accepted" -> {
                            AmyButton("Mark as completed", { act(a, "complete") }, small = true, enabled = !busy)
                            Muted("Once the consultation has taken place, mark it as completed so the client can review it.", size = 12.sp)
                        }
                    }
                }
            }
        }
    }
    confirmDecline?.let { a ->
        AlertDialog(
            onDismissRequest = { confirmDecline = null }, containerColor = AmyColors.Bone,
            text = { Paragraph("Decline the request of ${a.client?.name}?") },
            confirmButton = { AmyButton("Decline", { confirmDecline = null; act(a, "decline") }, small = true, kind = ButtonKind.Danger) },
            dismissButton = { AmyButton("Cancel", { confirmDecline = null }, small = true, kind = ButtonKind.Ghost) },
        )
    }
}

// ── Client projects ───────────────────────────────────────────────────────────

@Composable
fun ClientProjectsScreen() {
    val data = rememberLoader { Network.api.projects() to Network.api.appointments().items }
    val appointments = data.value?.second ?: emptyList()
    SpaceShell("Designer studio", designerLinks(appointments.count { it.status == "requested" }), "designer/projects") {
        spaceBlock("head") {
            Caps("Shared with you · view only", color = AmyColors.TextMuted)
            DisplayTitle("Client", "projects", size = 40.sp)
            (data.load as? com.amy.app.ui.components.Load.Failed)?.let { NoticeLine(false to it.message) }
        }
        spaceBlock("list", 0.dp) {
            val list = data.value?.first
            when {
                list == null -> if (data.load is com.amy.app.ui.components.Load.Loading) Muted("Loading…")
                list.isEmpty() -> Muted("No board is shared with you yet. When a client links a project to a consultation and you accept it, the board appears here.")
                else -> list.forEach { p -> ProjectRow(p, appointments.firstOrNull { it.project?.id == p.id }?.client?.name ?: "", showStatus = true) }
            }
        }
    }
}

// ── Portfolio ─────────────────────────────────────────────────────────────────

@Composable
fun PortfolioScreen() {
    val scope = rememberCoroutineScope()
    val user by Session.user.collectAsState()
    val open = rememberOpenRequests()
    var items by remember { mutableStateOf(user?.designerProfile?.portfolio ?: emptyList()) }
    var editing by remember { mutableStateOf<String?>(null) } // null, "new" or an id
    var title by remember { mutableStateOf("") }
    var room by remember { mutableStateOf("") }
    var style by remember { mutableStateOf("") }
    var year by remember { mutableStateOf("") }
    var story by remember { mutableStateOf("") }
    var photos by remember { mutableStateOf(listOf<String>()) }
    var uploading by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var titleError by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<Pair<Boolean, String>?>(null) }
    var confirm by remember { mutableStateOf<PortfolioItem?>(null) }

    fun startEdit(item: PortfolioItem?) {
        val lines = (item?.description ?: "").split("\n")
        val parts = lines.first().split(" · ")
        title = item?.title ?: ""
        room = if (item != null) parts.getOrElse(0) { "" } else ""
        style = if (item != null) parts.getOrElse(1) { "" } else ""
        year = if (item != null) parts.getOrElse(2) { "" } else LocalDate.now().year.toString()
        story = lines.drop(1).joinToString("\n").trim()
        photos = item?.imageUrls ?: emptyList()
        editing = item?.id ?: "new"; message = null; titleError = false
    }

    SpaceShell("Designer studio", designerLinks(open), "designer/portfolio") {
        spaceBlock("head") {
            Caps("${items.size} ${if (items.size == 1) "project" else "projects"} published", color = AmyColors.TextMuted)
            DisplayTitle("Your", "portfolio", size = 40.sp)
            AmyButton("Add a project", { startEdit(null) }, small = true)
            NoticeLine(message)
        }
        if (editing != null) spaceBlock("editor") {
            Card {
                Caps(if (editing == "new") "New project" else "Editing", color = AmyColors.TextMuted, size = 9.sp)
                Text(title.ifBlank { "A finished room" }, style = AmyType.display(26.sp))
                Muted("The room, style and year appear under the title on your profile.", size = 12.sp)
                AmyField("Title", title, { title = it.take(150); titleError = false }, placeholder = "Lafayette apartment", error = if (titleError) "Please give the project a title" else null)
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    AmyField("Room", room, { room = it }, Modifier.weight(1f), placeholder = "Living")
                    AmyField("Style", style, { style = it }, Modifier.weight(1f), placeholder = "Classic")
                }
                AmyField("Year", year, { year = it.take(4) }, keyboard = androidx.compose.ui.text.input.KeyboardType.Number)
                AmyField("The story (optional)", story, { story = it.take(1500) }, multiline = true)
                PhotoList(photos, { photos = it }, 10, onBusy = { uploading = it }, onError = { message = false to it })
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    AmyButton("Cancel", { editing = null }, small = true, kind = ButtonKind.Ghost)
                    AmyButton(if (editing == "new") "Publish" else "Save", {
                        if (title.trim().length < 2) { titleError = true; return@AmyButton }
                        val line = listOf(room.trim(), style.trim(), year.trim()).filter { it.isNotEmpty() }.joinToString(" · ")
                        val body = PortfolioInput(title.trim(), listOf(line, story.trim()).filter { it.isNotEmpty() }.joinToString("\n"), photos)
                        busy = true
                        scope.launch {
                            try {
                                val id = editing
                                if (id == "new") items = items + Network.api.addPortfolio(body)
                                else if (id != null) { val u = Network.api.updatePortfolio(id, body); items = items.map { if (it.id == id) u else it } }
                                editing = null
                                message = true to "Saved — it shows on your public profile."
                                runCatching { Session.setUser(Network.api.me()) }
                            } catch (e: Exception) { message = false to friendlyMessage(e) } finally { busy = false }
                        }
                    }, small = true, enabled = !busy && !uploading)
                }
            }
        }
        spaceBlock("grid") {
            if (items.isEmpty()) Muted("Your portfolio is empty. Add the rooms you are proud of — clients look at them before booking.")
            items.forEach { item ->
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box {
                        Photo(item.imageUrls.firstOrNull(), Modifier.fillMaxWidth().height(260.dp), fallbackMood = moodFor(item.id))
                        if (item.imageUrls.isEmpty()) Caps("Published", Modifier.padding(12.dp).background(AmyColors.Bone).padding(horizontal = 8.dp, vertical = 4.dp), size = 8.sp)
                    }
                    Text(item.title, style = AmyType.display(22.sp))
                    Muted((item.description ?: "").lines().firstOrNull() ?: "", size = 12.sp)
                    Row(horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                        Text("Edit", Modifier.clickable { startEdit(item) }, style = AmyType.body.copy(fontSize = 13.sp, textDecoration = androidx.compose.ui.text.style.TextDecoration.Underline))
                        Text("Remove", Modifier.clickable { confirm = item }, style = AmyType.body.copy(fontSize = 13.sp, color = AmyColors.Danger))
                    }
                }
            }
        }
    }
    confirm?.let { item ->
        AlertDialog(
            onDismissRequest = { confirm = null }, containerColor = AmyColors.Bone,
            text = { Paragraph("Remove “${item.title}” from your portfolio?") },
            confirmButton = {
                AmyButton("Remove", {
                    confirm = null
                    scope.launch {
                        try {
                            Network.api.removePortfolio(item.id)
                            items = items.filter { it.id != item.id }
                            if (editing == item.id) editing = null
                            runCatching { Session.setUser(Network.api.me()) }
                        } catch (e: Exception) { message = false to friendlyMessage(e) }
                    }
                }, small = true, kind = ButtonKind.Danger)
            },
            dismissButton = { AmyButton("Cancel", { confirm = null }, small = true, kind = ButtonKind.Ghost) },
        )
    }
}

// ── Public profile ────────────────────────────────────────────────────────────

private val STYLE_CHOICES = listOf("Classic", "Modern", "Minimal", "Scandinavian", "Art Deco", "Mediterranean", "Industrial", "Japandi")

@Composable
fun DesignerProfileScreen() {
    val nav = LocalNav.current
    val scope = rememberCoroutineScope()
    val user by Session.user.collectAsState()
    val open = rememberOpenRequests()
    val p = user?.designerProfile
    var studioName by remember { mutableStateOf(p?.studioName ?: "") }
    var city by remember { mutableStateOf(p?.city ?: "") }
    var tagline by remember { mutableStateOf(p?.tagline ?: "") }
    var bio by remember { mutableStateOf(p?.bio ?: "") }
    var years by remember { mutableStateOf(p?.yearsOfPractice?.toString() ?: "") }
    var languages by remember { mutableStateOf((p?.languages ?: emptyList()).joinToString(", ")) }
    var rate by remember { mutableStateOf(p?.hourlyRateCents?.let { (it / 100).toString() } ?: "") }
    var formats by remember { mutableStateOf(p?.formats ?: "both") }
    var styles by remember { mutableStateOf(p?.specialties ?: emptyList()) }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<Pair<Boolean, String>?>(null) }

    fun save() {
        if (!Regex("^\\d{0,2}$").matches(years) || !Regex("^\\d*$").matches(rate)) {
            message = false to "Please check the years of practice and the hourly rate (numbers only)."; return
        }
        busy = true; message = null
        scope.launch {
            try {
                Session.updateMe(mapOf("designerProfile" to buildJsonObject {
                    put("studioName", studioName.trim()); put("city", city.trim()); put("tagline", tagline.trim()); put("bio", bio.trim())
                    put("specialties", JsonArray(styles.map { JsonPrimitive(it) }))
                    years.toIntOrNull()?.let { put("yearsOfPractice", it) }
                    put("languages", JsonArray(languages.split(",").map { it.trim() }.filter { it.isNotEmpty() }.map { JsonPrimitive(it) }))
                    rate.toLongOrNull()?.let { put("hourlyRateCents", it * 100) }
                    put("formats", formats)
                }))
                message = true to "Your public profile is up to date."
            } catch (e: Exception) { message = false to friendlyMessage(e) } finally { busy = false }
        }
    }

    SpaceShell("Designer studio", designerLinks(open), "designer/profile") {
        spaceBlock("head") {
            DisplayTitle("Public", "profile", size = 40.sp)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                user?.let { u -> AmyButton("Preview", { nav.go("designers/${u.id}") }, small = true, kind = ButtonKind.Ghost) }
                AmyButton(if (busy) "Saving…" else "Save changes", { save() }, small = true, enabled = !busy)
            }
            NoticeLine(message)
        }
        spaceBlock("portrait") {
            FormSection("Portrait", "Clients see it on your profile and in the list of designers. It is saved as soon as you choose it.") {
                AvatarEditor("Your portrait", "A natural photo of you, in good light. JPG, PNG or WebP, up to 8 MB.")
            }
        }
        spaceBlock("about") {
            FormSection("About you") {
                AmyField("Studio name", studioName, { studioName = it.take(100) })
                AmyField("City", city, { city = it.take(100) })
                AmyField("One line", tagline, { tagline = it.take(160) }, placeholder = "Quiet rooms, made of stone, oak and patience.")
                AmyField("Biography", bio, { bio = it.take(2000) }, multiline = true)
                AmyField("Years of practice", years, { years = it }, keyboard = androidx.compose.ui.text.input.KeyboardType.Number)
                AmyField("Languages", languages, { languages = it }, placeholder = "Arabic, French, English")
            }
        }
        spaceBlock("styles") {
            FormSection("Styles", "Up to three — clients filter by these.") {
                ChoiceChips(STYLE_CHOICES, { it in styles }, { it in styles || styles.size < 3 }) { s ->
                    styles = if (s in styles) styles - s else if (styles.size < 3) styles + s else styles
                }
            }
        }
        spaceBlock("fees") {
            FormSection("Fees", "Clients see your hourly rate and the price of each consultation.") {
                AmyField("Hourly rate (TND)", rate, { rate = it }, keyboard = androidx.compose.ui.text.input.KeyboardType.Number)
                AmySelect("Formats", formats, listOf("both" to "At home & video call", "video" to "Video call only", "in_person" to "At home only"), { formats = it })
                AmyButton(if (busy) "Saving…" else "Save changes", { save() }, small = true, enabled = !busy)
            }
        }
    }
}
