package com.amy.app.ui.screens

import android.app.DatePickerDialog
import androidx.compose.foundation.background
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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.amy.app.data.Appointment
import com.amy.app.data.AppointmentRequest
import com.amy.app.data.AuthState
import com.amy.app.data.Designer
import com.amy.app.data.Network
import com.amy.app.data.Note
import com.amy.app.data.Session
import com.amy.app.data.friendlyMessage
import com.amy.app.ui.components.AmyButton
import com.amy.app.ui.components.AmyField
import com.amy.app.ui.components.AmyPage
import com.amy.app.ui.components.AmySelect
import com.amy.app.ui.components.ButtonKind
import com.amy.app.ui.components.Caps
import com.amy.app.ui.components.DisplayTitle
import com.amy.app.ui.components.ErrorText
import com.amy.app.ui.components.LineLink
import com.amy.app.ui.components.Loaded
import com.amy.app.ui.components.LocalNav
import com.amy.app.ui.components.Muted
import com.amy.app.ui.components.Paragraph
import com.amy.app.ui.components.Photo
import com.amy.app.ui.components.Problem
import com.amy.app.ui.components.SuccessText
import com.amy.app.ui.components.isDarkMood
import com.amy.app.ui.components.moodFor
import com.amy.app.ui.components.overline
import com.amy.app.ui.components.parseInstant
import com.amy.app.ui.components.price
import com.amy.app.ui.components.rememberLoader
import com.amy.app.ui.components.ruled
import com.amy.app.ui.components.underline
import com.amy.app.ui.components.withItalic
import com.amy.app.ui.theme.AmyColors
import com.amy.app.ui.theme.AmySpace
import com.amy.app.ui.theme.AmyType
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

// "An expert eye": the designers, one designer with the booking form, and the client's appointments
// (amy-web features/designers and features/appointments).

private val CITIES = listOf("Tunis", "Sousse", "Sfax", "Hammamet", "Nabeul", "Bizerte")
private val DESIGN_STYLES = listOf("Classic", "Art Deco", "Modern", "Scandinavian", "Mediterranean")
private val RATES = listOf(120, 150, 180)
private val SLOTS = listOf("09:00", "10:30", "12:00", "14:00", "15:30", "17:00")
private val DURATIONS = listOf(60, 90, 120)
private const val PAGE_SIZE = 10

/** "Selma Gharbi" → ("Selma", "Gharbi"); the last name is shown in italics. */
fun splitName(name: String): Pair<String, String> {
    val parts = name.trim().split(" ")
    return parts.first() to parts.drop(1).joinToString(" ")
}

@Composable
fun DesignersScreen() {
    val nav = LocalNav.current
    val scope = rememberCoroutineScope()
    var city by remember { mutableStateOf("") }
    var style by remember { mutableStateOf("") }
    var rate by remember { mutableStateOf("") }
    val designers = remember { mutableStateListOf<Designer>() }
    var total by remember { mutableIntStateOf(0) }
    var page by remember { mutableIntStateOf(1) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }

    suspend fun load(p: Int) {
        loading = true; error = null
        try {
            val result = Network.api.designers(buildMap {
                if (city.isNotEmpty()) put("city", city)
                if (style.isNotEmpty()) put("specialty", style)
                if (rate.isNotEmpty()) put("maxRate", (rate.toInt() * 100).toString())
                put("page", p.toString()); put("limit", PAGE_SIZE.toString())
            })
            if (p == 1) designers.clear()
            designers.addAll(result.items)
            total = result.total; page = p
        } catch (e: Exception) {
            error = friendlyMessage(e)
        } finally {
            loading = false
        }
    }
    LaunchedEffect(city, style, rate) { load(1) }

    AmyPage(current = "designers") {
        item("intro") {
            Column(Modifier.fillMaxWidth().padding(horizontal = AmySpace.gutter).padding(top = 56.dp, bottom = 40.dp), verticalArrangement = Arrangement.spacedBy(20.dp)) {
                Caps("The designers", color = AmyColors.TextMuted)
                DisplayTitle("An expert", "eye", size = 58.sp)
                Paragraph("Every designer on Amy is reviewed by our team. Compare their work, then request a first consultation online or at home.")
            }
        }
        item("bar") {
            Column(Modifier.fillMaxWidth().overline().underline().padding(horizontal = AmySpace.gutter, vertical = 20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    AmySelect("City", city, listOf("" to "All cities") + CITIES.map { it to it }, { city = it }, Modifier.weight(1f))
                    AmySelect("Style", style, listOf("" to "All styles") + DESIGN_STYLES.map { it to it }, { style = it }, Modifier.weight(1f))
                }
                Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    AmySelect("Rate per hour", rate, listOf("" to "Any rate") + RATES.map { it.toString() to "Up to $it TND" }, { rate = it }, Modifier.weight(1f))
                    if (error == null && (!loading || designers.isNotEmpty())) {
                        Muted("$total ${if (total == 1) "designer" else "designers"}", Modifier.padding(bottom = 14.dp), size = 13.sp)
                    }
                }
            }
        }
        error?.let { e -> item("error") { Problem(e, onRetry = { scope.launch { load(1) } }) } }
        if (designers.isEmpty() && error == null) {
            item("empty") {
                if (loading) com.amy.app.ui.components.Loading()
                else Column(Modifier.padding(AmySpace.gutter), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Paragraph("No designer matches these filters yet.")
                    LineLink("See all designers", { city = ""; style = ""; rate = "" })
                }
            }
        }
        designers.forEach { d ->
            item(d.id) { DesignerRow(d) }
        }
        if (designers.size < total) {
            item("more") {
                Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                    AmyButton(if (loading) "Loading…" else "Show more designers", { scope.launch { load(page + 1) } }, kind = ButtonKind.Ghost, small = true, enabled = !loading)
                }
            }
        }
    }
}

@Composable
private fun DesignerRow(d: Designer) {
    val nav = LocalNav.current
    val (first, last) = splitName(d.name)
    val p = d.designerProfile
    Column(Modifier.fillMaxWidth().padding(horizontal = AmySpace.gutter).underline().padding(vertical = 40.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Photo(d.avatarUrl, Modifier.width(170.dp).height(210.dp).clickable { nav.go("designers/${d.id}") }, fallbackMood = moodFor(d.id))
        Caps(listOfNotNull(p.city, p.specialties.joinToString(", ").ifEmpty { null }).joinToString(" · "), color = AmyColors.TextMuted)
        Text(withItalic(first, last), Modifier.clickable { nav.go("designers/${d.id}") }, style = AmyType.display(40.sp))
        p.bio?.takeIf { it.isNotBlank() }?.let { Paragraph(it) }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(28.dp)) {
            Muted(if (p.ratingCount > 0) "%.1f — %d %s".format(p.ratingAvg, p.ratingCount, if (p.ratingCount == 1) "review" else "reviews") else "New on Amy", size = 13.sp)
            Muted(p.hourlyRateCents?.let { "From ${price(it)} / hour" } ?: "Rate on request", size = 13.sp)
            p.studioName?.takeIf { it.isNotBlank() }?.let { Muted(it, size = 13.sp) }
        }
        if (p.portfolio.isNotEmpty()) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                p.portfolio.take(3).forEach { w ->
                    Photo(w.imageUrls.firstOrNull(), Modifier.weight(1f).height(120.dp), fallbackMood = moodFor(w.id))
                }
            }
        }
    }
}

// ── One designer + booking ────────────────────────────────────────────────────

@Composable
fun DesignerScreen(id: String) {
    val nav = LocalNav.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val state by Session.state.collectAsState()
    val user by Session.user.collectAsState()
    val loader = rememberLoader(id) { Network.api.designer(id) }
    val reviews = rememberLoader(id) { Network.api.reviews("designer", id, 3).items }
    val projects = rememberLoader(state) { if (state == AuthState.Ready && user?.role == "client") Network.api.projects() else emptyList() }
    var favorite by remember(id) { mutableStateOf(false) }
    LaunchedEffect(id, state) {
        if (state == AuthState.Ready) favorite = runCatching { Network.api.favorites("designer").any { it.targetId == id } }.getOrDefault(false)
    }

    var mode by remember { mutableStateOf("video") }
    var date by remember { mutableStateOf(LocalDate.now().plusDays(1)) }
    var time by remember { mutableStateOf("10:30") }
    var duration by remember { mutableIntStateOf(60) }
    var project by remember { mutableStateOf("") }
    var message by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var note by remember { mutableStateOf<String?>(null) }
    val canBook = state != AuthState.Ready || user?.role == "client"

    AmyPage(current = "designers") {
        val d = loader.value
        if (d == null) {
            item("state") {
                Loaded(loader) {}
                if (loader.load is com.amy.app.ui.components.Load.Failed) LineLink("See all designers", { nav.go("designers") }, Modifier.padding(horizontal = AmySpace.gutter))
            }
            return@AmyPage
        }
        val p = d.designerProfile
        val (first, last) = splitName(d.name)
        val mood = moodFor(d.id)
        item("hero") {
            LaunchedEffect(p.formats) { if (p.formats == "in_person") mode = "in_person" }
            LaunchedEffect(projects.value) { project = projects.value?.firstOrNull()?.id ?: "" }
            Column {
                Photo(d.avatarUrl, Modifier.fillMaxWidth().height(520.dp), fallbackMood = mood, credit = "Portrait — ${d.name} in the studio")
                Column(Modifier.padding(horizontal = AmySpace.gutter, vertical = 40.dp), verticalArrangement = Arrangement.spacedBy(22.dp)) {
                    Row {
                        Caps("Designers", Modifier.clickable { nav.go("designers") }, color = AmyColors.TextMuted)
                        Caps(" — ${p.city ?: ""}", color = AmyColors.TextMuted)
                    }
                    Caps("Interior designer · ${p.city ?: ""}")
                    Text(withItalic(first, last, newLine = true), style = AmyType.display(60.sp))
                    p.tagline?.takeIf { it.isNotBlank() }?.let { Text(it, style = AmyType.display(24.sp, italic = true).copy(lineHeight = 30.sp)) }
                    p.bio?.takeIf { it.isNotBlank() }?.let { Paragraph(it) }
                    Row(Modifier.fillMaxWidth().overline().underline().padding(vertical = 22.dp)) {
                        Stat("Rating", if (p.ratingCount > 0) "%.1f".format(p.ratingAvg) else "—", "${p.ratingCount} ${if (p.ratingCount == 1) "review" else "reviews"}", Modifier.weight(1f))
                        if (p.yearsOfPractice != null) Stat("Practice", "${p.yearsOfPractice} yrs", p.studioName ?: "projects shown", Modifier.weight(1f))
                        else Stat("Practice", "${p.portfolio.size}", p.studioName?.takeIf { it.isNotBlank() } ?: "projects shown", Modifier.weight(1f))
                        Stat("From", p.hourlyRateCents?.let { (it / 100).toString() } ?: "—", "TND per hour", Modifier.weight(1f))
                    }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        p.specialties.forEach { Caps(it, Modifier.ruled().padding(horizontal = 12.dp, vertical = 6.dp), size = 9.sp) }
                    }
                    Text(
                        if (favorite) "♥ In your favorites" else "♡ Keep in favorites",
                        Modifier.clickable {
                            if (state != AuthState.Ready) { nav.go("login"); return@clickable }
                            val on = !favorite; favorite = on
                            scope.launch { runCatching { if (on) Network.api.addFavorite("designer", id) else Network.api.removeFavorite("designer", id) }.onFailure { favorite = !on } }
                        }.padding(vertical = 8.dp),
                        style = AmyType.body.copy(fontSize = 14.sp),
                    )
                }
            }
        }
        if (p.portfolio.isNotEmpty()) {
            item("work") {
                Column(Modifier.fillMaxWidth().padding(horizontal = AmySpace.gutter).padding(bottom = 56.dp), verticalArrangement = Arrangement.spacedBy(28.dp)) {
                    Row(verticalAlignment = Alignment.Bottom) {
                        DisplayTitle("Selected", "work", size = 44.sp, newLineBeforeItalic = true, modifier = Modifier.weight(1f))
                        Caps("${p.portfolio.size} ${if (p.portfolio.size == 1) "project" else "projects"}", color = AmyColors.TextMuted)
                    }
                    p.portfolio.forEachIndexed { i, w ->
                        val parts = (w.description ?: "").lines().firstOrNull().orEmpty().split(" · ")
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Photo(w.imageUrls.firstOrNull(), Modifier.fillMaxWidth().height(if (i % 3 == 0) 420.dp else 320.dp), fallbackMood = moodFor(w.id))
                            Row(verticalAlignment = Alignment.Bottom) {
                                Text(w.title, Modifier.weight(1f), style = AmyType.display(22.sp))
                                Caps(parts.getOrNull(2) ?: "", color = AmyColors.TextMuted)
                            }
                            listOfNotNull(parts.getOrNull(0)?.ifBlank { null }, parts.getOrNull(1)).joinToString(" · ").takeIf { it.isNotBlank() }?.let { Muted(it, size = 13.sp) }
                        }
                    }
                }
            }
        }
        item("book") {
            Column(Modifier.fillMaxWidth().background(AmyColors.Night).padding(horizontal = AmySpace.gutter, vertical = 64.dp), verticalArrangement = Arrangement.spacedBy(24.dp)) {
                Caps("A first conversation", color = AmyColors.BoneSoft)
                Text(withItalic("Request a", "consultation", newLine = true), style = AmyType.display(48.sp).copy(color = AmyColors.Bone))
                Paragraph("We discuss your space, your budget and a direction. Link an Amy project and $first will study your moodboard beforehand. Nothing is charged when you send a request.",
                    color = AmyColors.Bone.copy(alpha = 0.75f))
                reviews.value?.forEach { r ->
                    val (rf, rl) = splitName(r.author?.name ?: "A client")
                    Column(Modifier.overline(AmyColors.BoneFaint).padding(top = 20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("“${r.comment}”", style = AmyType.display(22.sp, italic = true).copy(color = AmyColors.Bone, lineHeight = 28.sp))
                        Caps("${if (rl.isNotEmpty()) "$rf ${rl.first()}." else rf} — completed consultation", color = AmyColors.BoneSoft)
                    }
                }
                if (!canBook) {
                    Paragraph("Consultations are booked from a client account.", color = AmyColors.Bone.copy(alpha = 0.75f))
                    return@Column
                }
                Column(Modifier.fillMaxWidth().ruled(AmyColors.BoneFaint).padding(20.dp), verticalArrangement = Arrangement.spacedBy(22.dp)) {
                    DarkLabel("Format")
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        if (p.formats != "in_person") Chip("Online", mode == "video") { mode = "video" }
                        if (p.formats != "video") Chip("At home", mode == "in_person") { mode = "in_person" }
                    }
                    DarkLabel("Date")
                    Text(
                        date.format(DateTimeFormatter.ofPattern("EEEE d MMMM yyyy", Locale.ENGLISH)),
                        Modifier.fillMaxWidth().underline(AmyColors.Bone.copy(alpha = 0.3f)).clickable {
                            DatePickerDialog(context, { _, y, m, dd -> date = LocalDate.of(y, m + 1, dd) }, date.year, date.monthValue - 1, date.dayOfMonth)
                                .apply { datePicker.minDate = System.currentTimeMillis() + 86_400_000 }.show()
                        }.padding(vertical = 12.dp),
                        style = AmyType.body.copy(fontSize = 15.sp, color = AmyColors.Bone),
                    )
                    DarkLabel("Time")
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        SLOTS.forEach { s -> Chip(s, time == s) { time = s } }
                    }
                    DarkLabel("Duration")
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        DURATIONS.forEach { m ->
                            Chip("$m min — ${p.hourlyRateCents?.let { price(it * m / 60) } ?: "price on request"}", duration == m) { duration = m }
                        }
                    }
                    projects.value?.takeIf { it.isNotEmpty() }?.let { list ->
                        DarkLabel("Project")
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            list.forEach { pr -> Chip(pr.name + (pr.room?.let { " — $it" } ?: ""), project == pr.id) { project = pr.id } }
                            Chip("No project", project == "") { project = "" }
                        }
                    }
                    DarkLabel("Message")
                    androidx.compose.foundation.text.BasicTextField(
                        message, { message = it.take(2000) },
                        Modifier.fillMaxWidth().height(110.dp).ruled(AmyColors.Bone.copy(alpha = 0.3f)).padding(12.dp),
                        textStyle = AmyType.body.copy(fontSize = 15.sp, color = AmyColors.Bone),
                        cursorBrush = androidx.compose.ui.graphics.SolidColor(AmyColors.Bone),
                        decorationBox = { inner -> Box { if (message.isEmpty()) Text("What would you like to change?", style = AmyType.body.copy(fontSize = 15.sp, color = AmyColors.BoneSoft)); inner() } },
                    )
                    note?.let { Text(it, style = AmyType.body.copy(fontSize = 14.sp, color = AmyColors.AdminGold)) }
                    AmyButton(if (busy) "Sending…" else "Send request", {
                        if (state != AuthState.Ready) { nav.go("login"); return@AmyButton }
                        val starts = date.atTime(LocalTime.parse(time)).atZone(ZoneId.systemDefault()).toInstant()
                        if (starts.toEpochMilli() <= System.currentTimeMillis()) { note = "Please choose a date in the future."; return@AmyButton }
                        busy = true; note = null
                        scope.launch {
                            try {
                                Network.api.book(AppointmentRequest(id, project.ifEmpty { null }, starts.toString(), duration, mode, message.trim()))
                                nav.replace("appointments?sent=1")
                            } catch (e: Exception) {
                                note = friendlyMessage(e)
                            } finally {
                                busy = false
                            }
                        }
                    }, Modifier.fillMaxWidth(), kind = ButtonKind.Light, enabled = !busy)
                }
            }
        }
    }
}

@Composable
private fun Stat(label: String, big: String, small: String, modifier: Modifier = Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Caps(label, color = AmyColors.TextMuted)
        Text(big, style = AmyType.display(32.sp))
        Muted(small, size = 12.sp)
    }
}

@Composable
private fun DarkLabel(text: String) = Caps(text, color = AmyColors.BoneSoft)

@Composable
private fun Chip(text: String, on: Boolean, onClick: () -> Unit) {
    Text(
        text,
        Modifier.ruled(if (on) AmyColors.Bone else AmyColors.Bone.copy(alpha = 0.3f)).background(if (on) AmyColors.Bone else AmyColors.Night)
            .clickable(onClick = onClick).padding(horizontal = 14.dp, vertical = 10.dp),
        style = AmyType.body.copy(fontSize = 13.sp, color = if (on) AmyColors.Ink else AmyColors.Bone),
    )
}

// ── Appointments (client: with designers; designer: with clients) ─────────────

private val LABELS = mapOf("requested" to "Awaiting reply", "accepted" to "Confirmed", "completed" to "Completed", "declined" to "Declined", "cancelled" to "Cancelled")

fun appointmentLabel(status: String) = LABELS[status] ?: status

fun appointmentSubject(a: Appointment): String =
    a.project?.let { it.name + (it.room?.let { r -> " — $r" } ?: "") }?.ifBlank { null } ?: a.message.ifBlank { null } ?: "First consultation"

fun appointmentWhere(a: Appointment) = "${if (a.mode == "video") "Video call" else "At home"} · ${a.durationMinutes} minutes"

private fun fmt(iso: String, pattern: String) =
    parseInstant(iso)?.atZone(ZoneId.of("Africa/Tunis"))?.format(DateTimeFormatter.ofPattern(pattern, Locale.ENGLISH)) ?: ""

@Composable
fun AppointmentsScreen(sent: Boolean) {
    val nav = LocalNav.current
    val scope = rememberCoroutineScope()
    val user by Session.user.collectAsState()
    val client = user?.role != "designer"
    val loader = rememberLoader { Network.api.appointments().items }
    var busy by remember { mutableStateOf<String?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var confirm by remember { mutableStateOf<Appointment?>(null) }
    var reviewing by remember { mutableStateOf<ReviewTarget?>(null) }
    var reviewed by remember { mutableStateOf(setOf<String>()) }

    AmyPage(current = "appointments") {
        item("menu") { MyAmyMenu("appointments") }
        item("head") {
            Column(Modifier.padding(horizontal = AmySpace.gutter, vertical = 40.dp), verticalArrangement = Arrangement.spacedBy(20.dp)) {
                DisplayTitle("Your", "appointments", size = 48.sp)
                if (client) AmyButton("Book a designer", { nav.go("designers") }, small = true)
                if (sent) SuccessText("Your request was sent. The designer usually answers within two days — you will be notified.")
                ErrorText(error)
            }
        }
        val all = loader.value
        if (all == null) { item("state") { Loaded(loader) {} }; return@AmyPage }
        val upcoming = all.filter { it.status == "requested" || it.status == "accepted" }
        val past = all.filter { it !in upcoming }.sortedByDescending { it.startsAt }

        item("upcoming-title") { Caps("Upcoming", Modifier.padding(horizontal = AmySpace.gutter).padding(bottom = 12.dp), color = AmyColors.TextMuted) }
        if (upcoming.isEmpty()) {
            item("none") {
                Row(Modifier.padding(horizontal = AmySpace.gutter, vertical = 8.dp)) {
                    Muted("No appointment planned. ", size = 14.sp)
                    if (client) Text("Find a designer.", Modifier.clickable { nav.go("designers") }.underline(AmyColors.Ink), style = AmyType.body.copy(fontSize = 14.sp))
                }
            }
        }
        upcoming.forEach { a ->
            item(a.id) {
                Row(Modifier.padding(horizontal = AmySpace.gutter).padding(bottom = 16.dp).fillMaxWidth().ruled().padding(18.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    Column(Modifier.width(54.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Caps(fmt(a.startsAt, "MMM"), color = AmyColors.TextMuted)
                        Text(fmt(a.startsAt, "d"), style = AmyType.display(36.sp))
                        Muted(fmt(a.startsAt, "HH:mm"), size = 12.sp)
                    }
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        val other = if (client) a.designer else a.client
                        Text(other?.name ?: "", Modifier.clickable(enabled = client) { a.designer?.let { nav.go("designers/${it.id}") } }, style = AmyType.display(22.sp))
                        Text(appointmentSubject(a), style = AmyType.body.copy(fontSize = 14.sp))
                        Muted(appointmentWhere(a), size = 12.sp)
                        a.designerNote?.takeIf { it.isNotBlank() }?.let { Muted("Note: $it", size = 12.sp) }
                        Caps(appointmentLabel(a.status), Modifier.padding(top = 6.dp), color = if (a.status == "accepted") AmyColors.Success else AmyColors.Ink, size = 9.sp)
                        if (client) {
                            Row(horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                                Caps(if (busy == a.id) "Cancelling…" else "Cancel", Modifier.clickable(enabled = busy == null) { confirm = a }.padding(vertical = 8.dp), color = AmyColors.Danger)
                                if (a.project != null) Caps("Open project", Modifier.clickable { nav.go("studio/${a.project.id}") }.padding(vertical = 8.dp))
                                else Caps("View designer", Modifier.clickable { a.designer?.let { nav.go("designers/${it.id}") } }.padding(vertical = 8.dp))
                            }
                        }
                    }
                }
            }
        }
        if (past.isNotEmpty()) {
            item("past-title") { Caps("Past", Modifier.padding(horizontal = AmySpace.gutter).padding(top = 32.dp, bottom = 8.dp), color = AmyColors.TextMuted) }
            past.forEach { a ->
                item("p" + a.id) {
                    Column(Modifier.padding(horizontal = AmySpace.gutter).fillMaxWidth().overline().padding(vertical = 16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Muted(fmt(a.startsAt, "d MMM yyyy"), size = 12.sp)
                        Text((if (client) a.designer else a.client)?.name ?: "", style = AmyType.display(20.sp))
                        Text(appointmentSubject(a), style = AmyType.body.copy(fontSize = 13.sp))
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                            Caps(appointmentLabel(a.status), color = if (a.status == "completed") AmyColors.Success else AmyColors.TextMuted, size = 9.sp)
                            if (client && a.status == "completed") {
                                val did = a.designer?.id ?: ""
                                if (did in reviewed) Muted("Thank you for your review", size = 12.sp)
                                else Caps("Write a review", Modifier.clickable { reviewing = ReviewTarget("designer", did, a.designer?.name ?: "", "Your consultation") }.padding(vertical = 8.dp))
                            } else if (client && a.status == "declined") {
                                Caps("Book another", Modifier.clickable { nav.go("designers") }.padding(vertical = 8.dp))
                            }
                        }
                    }
                }
            }
        }
    }

    confirm?.let { a ->
        AlertDialog(
            onDismissRequest = { confirm = null },
            containerColor = AmyColors.Bone,
            title = { Text("Cancel this consultation?", style = AmyType.display(24.sp)) },
            text = { Paragraph("${a.designer?.name} · ${fmt(a.startsAt, "d MMMM, HH:mm")}") },
            confirmButton = {
                AmyButton("Cancel it", {
                    confirm = null; busy = a.id; error = null
                    scope.launch {
                        runCatching { Network.api.appointmentAction(a.id, "cancel", Note()) }.onSuccess { loader.reload() }.onFailure { error = friendlyMessage(it) }
                        busy = null
                    }
                }, kind = ButtonKind.Danger, small = true)
            },
            dismissButton = { AmyButton("Keep it", { confirm = null }, kind = ButtonKind.Ghost, small = true) },
        )
    }
    reviewing?.let { t -> ReviewDialog(t) { ok -> if (ok) reviewed = reviewed + t.id; reviewing = null } }
}

@Suppress("unused")
private fun unusedMood(m: String) = isDarkMood(m)
