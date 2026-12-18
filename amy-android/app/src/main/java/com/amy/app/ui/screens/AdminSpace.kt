package com.amy.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.amy.app.data.AdminStats
import com.amy.app.data.AdminUser
import com.amy.app.data.CategoryInput
import com.amy.app.data.CategoryName
import com.amy.app.data.DraftRequest
import com.amy.app.data.Network
import com.amy.app.data.Order
import com.amy.app.data.Reason
import com.amy.app.data.Session
import com.amy.app.data.Studio
import com.amy.app.data.Uploads
import com.amy.app.data.friendlyMessage
import com.amy.app.ui.components.AmyButton
import com.amy.app.ui.components.AmyField
import com.amy.app.ui.components.AmySelect
import com.amy.app.ui.components.Badge
import com.amy.app.ui.components.ButtonKind
import com.amy.app.ui.components.Caps
import com.amy.app.ui.components.CapsTabs
import com.amy.app.ui.components.Card
import com.amy.app.ui.components.ChoiceChips
import com.amy.app.ui.components.DisplayTitle
import com.amy.app.ui.components.Fact
import com.amy.app.ui.components.Kpi
import com.amy.app.ui.components.Kpis
import com.amy.app.ui.components.ListRow
import com.amy.app.ui.components.LocalNav
import com.amy.app.ui.components.Muted
import com.amy.app.ui.components.NoticeLine
import com.amy.app.ui.components.Paragraph
import com.amy.app.ui.components.Photo
import com.amy.app.ui.components.SpaceLink
import com.amy.app.ui.components.SpaceShell
import com.amy.app.ui.components.parseInstant
import com.amy.app.ui.components.price
import com.amy.app.ui.components.rememberLoader
import com.amy.app.ui.components.spaceBlock
import com.amy.app.ui.components.withItalic
import com.amy.app.ui.theme.AmyColors
import com.amy.app.ui.theme.AmyType
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import java.text.Normalizer
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale

// The admin space: overview, applications, users, reviews, Discover gallery, orders, categories.

private val TUNIS = ZoneId.of("Africa/Tunis")
private fun at(iso: String?, pattern: String) = parseInstant(iso)?.atZone(TUNIS)?.format(DateTimeFormatter.ofPattern(pattern, Locale.ENGLISH)) ?: ""

fun adminLinks(s: AdminStats?) = listOf(
    SpaceLink("admin", "Overview"),
    SpaceLink("admin/approvals", "Applications", s?.pendingApprovals ?: 0),
    SpaceLink("admin/users", "Users"),
    SpaceLink("admin/moderation", "Reviews", s?.hiddenReviews ?: 0),
    SpaceLink("admin/gallery", "Discover gallery"),
    SpaceLink("admin/orders", "Orders", s?.ordersByStatus?.get("paid") ?: 0),
    SpaceLink("admin/categories", "Categories & styles"),
)

private val ROLE_NAMES = mapOf("client" to "Client", "designer" to "Designer", "atelier" to "Atelier", "admin" to "Admin")
private val USER_STATUS = mapOf("active" to ("Active" to "ok"), "pending" to ("Waiting" to "gold"), "rejected" to ("Rejected" to "bad"), "suspended" to ("Suspended" to "bad"))
private val ORDER_STATUS = linkedMapOf(
    "pending_payment" to ("Awaiting payment" to "wait"), "paid" to ("Paid" to "gold"), "payment_failed" to ("Payment failed" to "bad"),
    "cancelled" to ("Cancelled" to "off"), "completed" to ("Completed" to "ok"),
)

@Composable
private fun rememberStats() = rememberLoader { Network.api.adminStats() }

@Composable
private fun AdminShell(current: String, stats: AdminStats?, content: androidx.compose.foundation.lazy.LazyListScope.() -> Unit) =
    SpaceShell("Administration", adminLinks(stats), current, admin = true, content = content)

// ── Overview ──────────────────────────────────────────────────────────────────

@Composable
fun AdminDashScreen() {
    val nav = LocalNav.current
    val user by Session.user.collectAsState()
    val stats = rememberStats()
    val s = stats.value
    AdminShell("admin", s) {
        spaceBlock("head") {
            Caps("${java.time.LocalDate.now(TUNIS).format(DateTimeFormatter.ofPattern("EEEE d MMMM yyyy", Locale.ENGLISH))} · Good day, ${(user?.name ?: "").split(" ").first()}", color = AmyColors.TextMuted)
            Text(withItalic("The house, ", "today"), style = AmyType.display(40.sp))
            (stats.load as? com.amy.app.ui.components.Load.Failed)?.let { NoticeLine(false to it.message) }
            if (s == null && stats.load is com.amy.app.ui.components.Load.Loading) Muted("Loading…")
        }
        if (s == null) return@AdminShell
        spaceBlock("kpis") {
            Caps("The last 30 days", color = AmyColors.TextMuted)
            Kpis(listOf(
                Kpi("Sales", price(s.last30.salesCents), "paid orders"),
                Kpi("Orders", s.last30.orders.toString(), "${s.ordersByStatus["paid"] ?: 0} to be delivered"),
                Kpi("Consultations", s.last30.consultations.toString(), "requested"),
                Kpi("New clients", s.last30.newClients.toString(), "${s.usersByRole["client"] ?: 0} in all"),
                Kpi("Commission · 15%", price(Math.round(s.last30.salesCents * 0.15)), "Amy's share", alert = true),
            ))
        }
        spaceBlock("needs", 0.dp) {
            Text(withItalic("Needs ", "you"), Modifier.padding(top = 20.dp, bottom = 8.dp), style = AmyType.display(28.sp))
            listOf(
                listOf("admin/approvals", s.pendingApprovals, "Applications waiting", "Designers and ateliers who want to join"),
                listOf("admin/orders", s.ordersByStatus["paid"] ?: 0, "Paid orders on their way", "Ateliers still have to deliver them"),
                listOf("admin/moderation", s.hiddenReviews, "Hidden reviews", "Check them again or show them"),
                listOf("admin/gallery", s.usersByRole["designer"] ?: 0, "Designers publishing looks", "Look after the Discover gallery"),
            ).forEach { (path, count, title, note) ->
                ListRow(Modifier.clickable { nav.go(path as String) }, left = { Text("$count", Modifier.padding(end = 6.dp), style = AmyType.display(34.sp)) }, right = { Text("→") }) {
                    Text(title as String, style = AmyType.body.copy(fontSize = 15.sp))
                    Muted(note as String, size = 12.sp)
                }
            }
        }
        spaceBlock("weeks") {
            Row(verticalAlignment = Alignment.Bottom) {
                Text(withItalic("Sales by ", "week"), Modifier.weight(1f), style = AmyType.display(28.sp))
                Caps("6 weeks", color = AmyColors.TextMuted)
            }
            val max = maxOf(1L, s.weeks.maxOfOrNull { it.totalCents } ?: 1L)
            Row(Modifier.fillMaxWidth().height(180.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Bottom) {
                s.weeks.forEachIndexed { i, w ->
                    Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.Bottom, horizontalAlignment = Alignment.CenterHorizontally) {
                        if (w.totalCents > 0) Text(price(w.totalCents).removeSuffix(" TND"), style = AmyType.body.copy(fontSize = 9.sp, textAlign = TextAlign.Center))
                        Box(Modifier.fillMaxWidth().fillMaxHeight((w.totalCents.toFloat() / max * 0.85f).coerceAtLeast(0.01f))
                            .background(if (i == s.weeks.lastIndex) AmyColors.AdminGold else AmyColors.Ink))
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                s.weeks.forEachIndexed { i, w ->
                    Text(if (i == s.weeks.lastIndex) "This week" else at(w.start, "d MMM"), Modifier.weight(1f), style = AmyType.body.copy(fontSize = 10.sp, color = AmyColors.TextMuted, textAlign = TextAlign.Center))
                }
            }
            Caps("Top ateliers · 6 weeks", Modifier.padding(top = 12.dp), color = AmyColors.TextMuted)
            if (s.topAteliers.isEmpty()) Muted("No sales in the last six weeks yet.", size = 13.sp)
            s.topAteliers.forEachIndexed { i, a ->
                ListRow(left = { Text("${i + 1}", style = AmyType.display(24.sp)) }) {
                    Text(a.name, style = AmyType.body.copy(fontSize = 15.sp)); Muted("${price(a.totalCents)} sold", size = 12.sp)
                }
            }
            Kpis(listOf(
                Kpi("Designers", "${s.usersByRole["designer"] ?: 0}", ""),
                Kpi("Ateliers", "${s.usersByRole["atelier"] ?: 0}", ""),
                Kpi("Pieces in the shop", "${s.activeProducts}", ""),
                Kpi("All-time sales", price(s.revenueCents), ""),
            ))
        }
    }
}

// ── Applications ──────────────────────────────────────────────────────────────

private fun displayName(u: AdminUser) = (if (u.role == "atelier") u.atelierProfile?.shopName else u.designerProfile?.studioName)?.ifBlank { null } ?: u.name
private fun cityOf(u: AdminUser) = (if (u.role == "atelier") u.atelierProfile?.city else u.designerProfile?.city) ?: ""
private fun aboutOf(u: AdminUser) = (if (u.role == "atelier") u.atelierProfile?.description else u.designerProfile?.bio) ?: ""

@Composable
fun ApprovalsScreen() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val stats = rememberStats()
    var tab by remember { mutableStateOf("pending") }
    var people by remember { mutableStateOf<List<AdminUser>?>(null) }
    var chosenId by remember { mutableStateOf<String?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var message by remember { mutableStateOf<Pair<Boolean, String>?>(null) }
    var decision by remember { mutableStateOf<String?>(null) }
    var reason by remember { mutableStateOf("") }
    var notes by remember { mutableStateOf("") }
    var drafting by remember { mutableStateOf(false) }
    var draftIsAi by remember { mutableStateOf(false) }
    var aiAvailable by remember { mutableStateOf<Boolean?>(null) }
    var busy by remember { mutableStateOf(false) }

    LaunchedEffect(tab) {
        people = null; message = null; error = null
        people = try {
            if (tab == "pending") Network.api.approvals()
            else (Network.api.adminUsers(mapOf("role" to "designer", "status" to tab, "limit" to "100")).items +
                Network.api.adminUsers(mapOf("role" to "atelier", "status" to tab, "limit" to "100")).items).sortedByDescending { it.createdAt ?: "" }
        } catch (e: Exception) { error = friendlyMessage(e); emptyList() }
    }
    val list = people ?: emptyList()
    val chosen = list.firstOrNull { it.id == chosenId } ?: list.firstOrNull()
    fun reset() { decision = null; reason = ""; notes = ""; draftIsAi = false }
    fun draft(u: AdminUser, kind: String) {
        drafting = true
        scope.launch {
            try {
                val d = Network.api.draftMessage(u.id, DraftRequest(kind, notes.trim()))
                if (decision == kind) { reason = d.text; draftIsAi = d.ai; aiAvailable = d.aiAvailable }
            } catch (e: Exception) { message = false to friendlyMessage(e) } finally { drafting = false }
        }
    }
    fun act(u: AdminUser, action: String) {
        busy = true; message = null
        scope.launch {
            try {
                val updated = Network.api.userAction(u.id, action, Reason(if (action == "suspend") null else reason.trim().ifEmpty { null }))
                people = list.flatMap { if (it.id != u.id) listOf(it) else if (updated.status == tab) listOf(updated) else emptyList() }
                val done = mapOf("approve" to "approved — they can use their space now", "reject" to "rejected",
                    "request_info" to "asked for more — the application waits for their answer", "suspend" to "suspended", "reactivate" to "active again")
                message = true to "${displayName(u)} is ${done[action]}."
                reset(); stats.reload()
            } catch (e: Exception) { message = false to friendlyMessage(e) } finally { busy = false }
        }
    }

    AdminShell("admin/approvals", stats.value) {
        spaceBlock("head") {
            Text(withItalic("Appli", "cations"), style = AmyType.display(40.sp))
            CapsTabs(listOf("pending" to "Waiting" + (stats.value?.let { " · ${it.pendingApprovals}" } ?: ""), "active" to "Approved", "rejected" to "Rejected"), tab, { tab = it; chosenId = null; reset() })
            NoticeLine(error?.let { false to it })
        }
        if (people == null) { spaceBlock("loading") { Muted("Loading…") }; return@AdminShell }
        spaceBlock("list", 0.dp) {
            if (list.isEmpty()) Muted(if (tab == "pending") "No one is waiting. All caught up." else "Nobody in this list.")
            list.forEach { u ->
                val days = parseInstant(u.createdAt)?.let { ChronoUnit.DAYS.between(it, Instant.now()) } ?: 0
                Column(Modifier.fillMaxWidth().background(if (chosen?.id == u.id) AmyColors.Paper else AmyColors.Bone)
                    .clickable { chosenId = u.id; reset(); message = null }.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row { Text(displayName(u), Modifier.weight(1f), style = AmyType.body.copy(fontSize = 15.sp)); Muted(if (days < 1) "today" else if (days == 1L) "1 day" else "$days days", size = 12.sp) }
                    Muted("${ROLE_NAMES[u.role]} · ${cityOf(u).ifBlank { "city not given" }}", size = 12.sp)
                    if (u.status == "pending") {
                        val v = u.verification
                        Text(if (v?.infoRequest != null) "Waiting for their answer" else if (v?.submittedAt != null) "${v.documents.size} document(s) to check" else "No documents sent yet",
                            style = AmyType.body.copy(fontSize = 12.sp, color = if (v?.infoRequest != null) AmyColors.AdminGold else AmyColors.Ink))
                    }
                }
            }
        }
        chosen?.let { u ->
            spaceBlock("detail") {
                val (label, tone) = USER_STATUS[u.status] ?: (u.status to "wait")
                Card {
                    Row(verticalAlignment = Alignment.Top) {
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Caps("${ROLE_NAMES[u.role]} · applied ${at(u.createdAt, "d MMMM yyyy")}", color = AmyColors.TextMuted, size = 9.sp)
                            Text(displayName(u), style = AmyType.display(28.sp))
                            if (displayName(u) != u.name) Muted(u.name, size = 12.sp)
                        }
                        Badge(label, tone)
                    }
                    val facts = mutableListOf("Email" to u.email, "Phone" to (u.phone ?: "—"), "City" to cityOf(u).ifBlank { "—" })
                    if (u.role == "designer") {
                        val d = u.designerProfile
                        facts += listOf("Styles" to (d?.specialties?.joinToString(", ")?.ifBlank { null } ?: "—"),
                            "Hourly rate" to (d?.hourlyRateCents?.let { price(it) } ?: "—"), "Practice" to (d?.yearsOfPractice?.let { "$it years" } ?: "—"))
                    } else {
                        val a = u.atelierProfile
                        facts += listOf("Founded" to (a?.foundedYear?.toString() ?: "—"), "Craftspeople" to (a?.craftspeople?.toString() ?: "—"), "Ships to" to (a?.shipsTo ?: "—"))
                    }
                    facts.chunked(2).forEach { pair -> Row { pair.forEach { (k, v) -> Fact(k, v, Modifier.weight(1f)) }; if (pair.size == 1) Spacer(Modifier.weight(1f)) } }
                    Caps("In their words", color = AmyColors.TextMuted, size = 9.sp)
                    Paragraph(aboutOf(u).ifBlank { "They did not write anything yet." })
                    Caps("Checks", color = AmyColors.TextMuted, size = 9.sp)
                    val checks = mutableListOf(
                        "Name of the studio or workshop" to (displayName(u) != u.name), "City given" to cityOf(u).isNotBlank(),
                        "A description of their work" to (aboutOf(u).length >= 40), "A phone number" to !u.phone.isNullOrBlank(),
                    )
                    if (u.role == "designer") checks += listOf("At least one style chosen" to !u.designerProfile?.specialties.isNullOrEmpty(), "Portfolio has a project" to !u.designerProfile?.portfolio.isNullOrEmpty())
                    checks.forEach { (text, ok) ->
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text(if (ok) "✓" else "○", style = AmyType.body.copy(fontSize = 14.sp, color = if (ok) AmyColors.Success else AmyColors.AdminGold))
                            Text(text, style = AmyType.body.copy(fontSize = 14.sp))
                        }
                    }
                    val docs = u.verification?.documents ?: emptyList()
                    Caps("Documents · ${docs.size}", color = AmyColors.TextMuted, size = 9.sp)
                    if (docs.isEmpty()) Muted("No documents sent yet.", size = 13.sp)
                    docs.forEach { d ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) { Text(d.name, style = AmyType.body.copy(fontSize = 14.sp)); Muted("${documentKindLabel(d.kind)} · ${at(d.uploadedAt, "d MMM yyyy")}", size = 12.sp) }
                            Text("Open", Modifier.clickable { scope.launch { runCatching { Uploads.openPrivate(context, d.file, d.name) }.onFailure { message = false to friendlyMessage(it) } } }.padding(6.dp),
                                style = AmyType.body.copy(fontSize = 13.sp, textDecoration = TextDecoration.Underline))
                        }
                    }
                    val v = u.verification
                    if (v?.infoRequest != null) Text("You asked on ${at(v.infoRequestedAt, "d MMM")}: “${v.infoRequest}” — waiting for their answer.", style = AmyType.body.copy(fontSize = 13.sp, color = AmyColors.AdminGold))
                    else if (v?.submittedAt != null) Muted("Sent for review on ${at(v.submittedAt, "d MMM, HH:mm")}.", size = 13.sp)
                    if (u.status == "rejected" && !u.rejectionReason.isNullOrBlank()) { Caps("Reason given", color = AmyColors.TextMuted, size = 9.sp); Paragraph(u.rejectionReason) }

                    if (u.status == "pending" || u.status == "rejected") {
                        Caps("Decision", color = AmyColors.TextMuted, size = 9.sp)
                        val options = if (u.status == "rejected") listOf("approve" to "Approve after all") else listOf("approve" to "Approve", "request_info" to "Ask for more", "reject" to "Reject")
                        ChoiceChips(options.map { it.second }, { l -> options.firstOrNull { it.second == l }?.first == decision }) { l ->
                            val kind = options.first { it.second == l }.first
                            decision = kind; draft(u, kind)
                        }
                        decision?.let { kind ->
                            AmyField("Message to ${u.name} (sent in their notices and by email)", reason, { reason = it.take(1000) }, multiline = true, enabled = !drafting)
                            Muted(when {
                                drafting -> "Writing a draft…"
                                draftIsAi -> "✦ Drafted with Gemini — read it and change anything before sending."
                                aiAvailable == false -> "Ready-made text. Add a free GEMINI_API_KEY to .env to get AI drafts."
                                else -> "Ready-made text (the AI did not answer)."
                            }, size = 12.sp)
                            Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                AmyField("", notes, { notes = it.take(500) }, Modifier.weight(1f), placeholder = "Notes for the AI, e.g. “the ID photo is blurry”")
                                AmyButton("Rewrite", { draft(u, kind) }, small = true, kind = ButtonKind.Ghost, enabled = !drafting)
                            }
                        }
                    }
                    NoticeLine(message)
                    decision?.let { kind ->
                        if (u.status == "pending" || u.status == "rejected") AmyButton(
                            mapOf("approve" to "Approve and send", "request_info" to "Ask and send", "reject" to "Reject and send")[kind]!!,
                            { act(u, kind) }, small = true, kind = if (kind == "reject") ButtonKind.Danger else ButtonKind.Solid,
                            enabled = !busy && !drafting && reason.isNotBlank(),
                        )
                    }
                    if (u.status == "active") AmyButton("Suspend", { act(u, "suspend") }, small = true, kind = ButtonKind.Danger, enabled = !busy)
                }
            }
        }
    }
}

// ── Users ─────────────────────────────────────────────────────────────────────

@Composable
fun AdminUsersScreen() {
    val nav = LocalNav.current
    val scope = rememberCoroutineScope()
    val me by Session.user.collectAsState()
    val stats = rememberStats()
    var role by remember { mutableStateOf<String?>(null) }
    var query by remember { mutableStateOf("") }
    var typed by remember { mutableStateOf("") }
    var page by remember { mutableIntStateOf(1) }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    val users = rememberLoader(role, query, page) {
        Network.api.adminUsers(buildMap { role?.let { put("role", it) }; if (query.isNotEmpty()) put("q", query); put("page", page.toString()) })
    }
    val by = stats.value?.usersByRole ?: emptyMap()
    val total = by.values.sum()

    AdminShell("admin/users", stats.value) {
        spaceBlock("head") {
            Caps("$total people", color = AmyColors.TextMuted)
            DisplayTitle("", "Users", size = 40.sp)
            Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                AmyField("", typed, { typed = it }, Modifier.weight(1f), placeholder = "Search a name or an email")
                AmyButton("Search", { query = typed.trim(); page = 1 }, small = true, kind = ButtonKind.Ghost)
            }
            val chips = listOf<Pair<String?, String>>(null to "All $total") + listOf("client", "designer", "atelier", "admin").map { it to "${ROLE_NAMES[it]}s ${by[it] ?: 0}" }
            ChoiceChips(chips.map { it.second }, { l -> chips.first { it.second == l }.first == role }) { l -> role = chips.first { it.second == l }.first; page = 1 }
            (users.load as? com.amy.app.ui.components.Load.Failed)?.let { NoticeLine(false to it.message) }
            message?.let { NoticeLine(true to it) }
        }
        val p = users.value
        if (p == null) { spaceBlock("loading") { if (users.load is com.amy.app.ui.components.Load.Loading) Muted("Loading…") }; return@AdminShell }
        spaceBlock("rows", 0.dp) {
            if (p.items.isEmpty()) Muted("No one matches.")
            p.items.forEach { u ->
                val (label, tone) = USER_STATUS[u.status] ?: (u.status to "wait")
                ListRow(right = {
                    when {
                        u.id == me?.id -> Muted("You", size = 12.sp)
                        u.status == "pending" -> LinkText("Review") { nav.go("admin/approvals") }
                        u.status == "suspended" -> LinkText("Reinstate", enabled = !busy) {
                            busy = true
                            scope.launch {
                                runCatching { Network.api.userAction(u.id, "reactivate", Reason()) }
                                    .onSuccess { message = "${u.name} is active again."; users.reload() }
                                busy = false
                            }
                        }
                        u.role != "admin" -> LinkText("Suspend", danger = true, enabled = !busy) {
                            busy = true
                            scope.launch {
                                runCatching { Network.api.userAction(u.id, "suspend", Reason()) }
                                    .onSuccess { message = "${u.name} is suspended — they can no longer use Amy."; users.reload() }
                                busy = false
                            }
                        }
                    }
                }) {
                    Text(u.name, style = AmyType.display(18.sp))
                    Muted(u.email, size = 12.sp)
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(ROLE_NAMES[u.role] ?: u.role, style = AmyType.body.copy(fontSize = 12.sp)); Badge(label, tone); Muted(at(u.createdAt, "d MMM yyyy"), size = 11.sp)
                    }
                }
            }
            Row(Modifier.fillMaxWidth().padding(vertical = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                LinkText("← Previous", enabled = p.page > 1) { page = p.page - 1 }
                Muted("Page ${p.page} of ${maxOf(1, p.totalPages)}", Modifier.weight(1f).padding(horizontal = 8.dp), size = 12.sp)
                LinkText("Next →", enabled = p.page < p.totalPages) { page = p.page + 1 }
            }
        }
    }
}

@Composable
private fun LinkText(text: String, danger: Boolean = false, enabled: Boolean = true, onClick: () -> Unit) {
    Text(text, Modifier.clickable(enabled = enabled, onClick = onClick).padding(6.dp),
        style = AmyType.body.copy(fontSize = 13.sp, textDecoration = TextDecoration.Underline,
            color = if (!enabled) AmyColors.TextMuted else if (danger) AmyColors.Danger else AmyColors.Ink))
}

// ── Reviews ───────────────────────────────────────────────────────────────────

@Composable
fun ModerationScreen() {
    val nav = LocalNav.current
    val scope = rememberCoroutineScope()
    val stats = rememberStats()
    val reviews = rememberLoader { Network.api.adminReviews().items }
    var hiddenIds by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    var tab by remember { mutableStateOf("all") }
    var busy by remember { mutableStateOf<String?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    val all = (reviews.value ?: emptyList()).map { r -> hiddenIds[r.id]?.let { r.copy(status = it) } ?: r }

    AdminShell("admin/moderation", stats.value) {
        spaceBlock("head") {
            Caps("A hidden review no longer counts in the rating", color = AmyColors.TextMuted)
            DisplayTitle("Review", "moderation", size = 40.sp)
            CapsTabs(listOf("all" to "All · ${all.size}", "visible" to "Visible · ${all.count { it.status == "visible" }}", "hidden" to "Hidden · ${all.count { it.status == "hidden" }}"), tab, { tab = it })
            NoticeLine((error ?: (reviews.load as? com.amy.app.ui.components.Load.Failed)?.message)?.let { false to it })
        }
        if (reviews.value == null) { spaceBlock("loading") { Muted("Loading…") }; return@AdminShell }
        spaceBlock("reviews") {
            val shown = if (tab == "all") all else all.filter { it.status == tab }
            if (shown.isEmpty()) Muted("No reviews here.")
            shown.forEach { r ->
                Card(Modifier.then(if (r.status == "hidden") Modifier.background(AmyColors.Bone) else Modifier)) {
                    Text("★".repeat(r.rating) + "☆".repeat(5 - r.rating), style = AmyType.body.copy(fontSize = 14.sp))
                    Row {
                        Muted("${r.author?.name ?: "Deleted account"} · on ", size = 12.sp)
                        Text(r.targetName, Modifier.clickable { nav.go(if (r.targetType == "product") "shop/${r.targetId}" else "designers/${r.targetId}") },
                            style = AmyType.body.copy(fontSize = 12.sp, color = AmyColors.TextMuted, textDecoration = TextDecoration.Underline))
                        Muted(" · ${at(r.createdAt, "d MMM yyyy")}", size = 12.sp)
                    }
                    r.title?.takeIf { it.isNotBlank() }?.let { Text(it, style = AmyType.display(20.sp)) }
                    Paragraph(r.comment.ifBlank { "No text — only stars." })
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Badge(if (r.status == "hidden") "Hidden" else "Visible", if (r.status == "hidden") "bad" else "ok", Modifier.weight(1f, fill = false))
                        Spacer(Modifier.weight(1f))
                        val show = r.status != "visible"
                        AmyButton(if (show) "Show again" else "Hide", {
                            busy = r.id; error = null
                            scope.launch {
                                try {
                                    Network.api.setVisible("reviews", r.id, if (show) "show" else "hide")
                                    hiddenIds = hiddenIds + (r.id to if (show) "visible" else "hidden")
                                    stats.reload()
                                } catch (e: Exception) { error = friendlyMessage(e) } finally { busy = null }
                            }
                        }, small = true, kind = if (show) ButtonKind.Ghost else ButtonKind.Danger, enabled = busy != r.id)
                    }
                }
            }
        }
    }
}

// ── Discover gallery ──────────────────────────────────────────────────────────

@Composable
fun AdminGalleryScreen() {
    val nav = LocalNav.current
    val scope = rememberCoroutineScope()
    val stats = rememberStats()
    val looks = rememberLoader { Network.api.adminLooks().items }
    var changed by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    var tab by remember { mutableStateOf("published") }
    var busy by remember { mutableStateOf<String?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    val all = (looks.value ?: emptyList()).map { l -> changed[l.id]?.let { l.copy(status = it) } ?: l }

    AdminShell("admin/gallery", stats.value) {
        spaceBlock("head") {
            Caps("Looks published by designers", color = AmyColors.TextMuted)
            DisplayTitle("Discover", "gallery", size = 40.sp)
            AmyButton("See it as a visitor", { nav.go("discover") }, small = true, kind = ButtonKind.Ghost)
            CapsTabs(listOf("published" to "Published · ${all.count { it.status == "published" }}", "hidden" to "Hidden · ${all.count { it.status == "hidden" }}"), tab, { tab = it })
            NoticeLine((error ?: (looks.load as? com.amy.app.ui.components.Load.Failed)?.message)?.let { false to it })
        }
        if (looks.value == null) { spaceBlock("loading") { Muted("Loading…") }; return@AdminShell }
        spaceBlock("gallery") {
            val shown = all.filter { it.status == tab }
            if (shown.isEmpty()) Muted("No looks here.")
            shown.forEach { l ->
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Photo(l.imageUrls.firstOrNull(), Modifier.fillMaxWidth().height(240.dp).clickable { nav.go("discover/${l.id}") }, fallbackMood = Studio.lookMood(l.id))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(l.title, Modifier.weight(1f), style = AmyType.display(20.sp))
                        Badge(if (l.status == "published") "Live" else "Hidden", if (l.status == "published") "ok" else "bad")
                    }
                    Muted("${l.author?.name ?: "Unknown"} · ${Studio.roomLabel(l.room).ifBlank { "Any room" }}${l.style?.let { " · $it" } ?: ""} · ${l.products.size} pieces", size = 12.sp)
                    val publish = l.status != "published"
                    LinkText(if (publish) "Publish again" else "Hide from Discover", danger = !publish, enabled = busy != l.id) {
                        busy = l.id; error = null
                        scope.launch {
                            try {
                                Network.api.setVisible("designs", l.id, if (publish) "show" else "hide")
                                changed = changed + (l.id to if (publish) "published" else "hidden")
                            } catch (e: Exception) { error = friendlyMessage(e) } finally { busy = null }
                        }
                    }
                }
            }
        }
    }
}

// ── All orders ────────────────────────────────────────────────────────────────

private fun buyer(o: Order): Pair<String, String> {
    val u = o.user as? JsonObject ?: return "—" to ""
    return (u["name"]?.jsonPrimitive?.contentOrNull ?: "—") to (u["email"]?.jsonPrimitive?.contentOrNull ?: "")
}

private fun ateliersOf(o: Order): String = o.items.map { i ->
    val a = i.atelier as? JsonObject
    ((a?.get("atelierProfile") as? JsonObject)?.get("shopName")?.jsonPrimitive?.contentOrNull?.ifBlank { null })
        ?: a?.get("name")?.jsonPrimitive?.contentOrNull ?: "?"
}.distinct().joinToString(", ")

@Composable
fun AdminOrdersScreen() {
    val stats = rememberStats()
    var status by remember { mutableStateOf<String?>(null) }
    var query by remember { mutableStateOf("") }
    val orders = rememberLoader(status) { Network.api.adminOrders(status = status).items }
    val by = stats.value?.ordersByStatus ?: emptyMap()
    val allCount = by.values.sum()

    AdminShell("admin/orders", stats.value) {
        spaceBlock("head") {
            Caps("$allCount orders · ${price(stats.value?.revenueCents ?: 0)} sold", color = AmyColors.TextMuted)
            DisplayTitle("All", "orders", size = 40.sp)
            AmyField("", query, { query = it }, placeholder = "Order number, client or atelier")
            val chips = listOf<Pair<String?, String>>(null to "All $allCount") + ORDER_STATUS.map { (k, v) -> k to "${v.first} ${by[k] ?: 0}" }
            ChoiceChips(chips.map { it.second }, { l -> chips.first { it.second == l }.first == status }) { l -> status = chips.first { it.second == l }.first }
            (orders.load as? com.amy.app.ui.components.Load.Failed)?.let { NoticeLine(false to it.message) }
        }
        val list = orders.value
        if (list == null) { spaceBlock("loading") { Muted("Loading…") }; return@AdminShell }
        spaceBlock("rows", 0.dp) {
            val q = query.trim().lowercase()
            val shown = if (q.isEmpty()) list else list.filter { o -> listOf(o.number, buyer(o).first, buyer(o).second, ateliersOf(o)).joinToString(" ").lowercase().contains(q) }
            if (shown.isEmpty()) Muted("No orders here.")
            shown.forEach { o ->
                val (label, tone) = ORDER_STATUS[o.status] ?: (o.status to "wait")
                ListRow(right = {
                    Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(price(o.totalCents, o.currency), style = AmyType.body.copy(fontSize = 14.sp))
                        Badge(label, tone)
                        if (o.status == "paid" || o.status == "completed") Muted("${o.items.count { it.status == "delivered" }}/${o.items.size} delivered", size = 11.sp)
                    }
                }) {
                    Text(o.number, style = AmyType.display(18.sp))
                    Muted(at(o.createdAt, "d MMM yyyy, HH:mm"), size = 12.sp)
                    Text("${buyer(o).first}${o.shippingAddress?.city?.let { " · $it" } ?: ""}", style = AmyType.body.copy(fontSize = 13.sp))
                    Muted("${ateliersOf(o)} · ${o.items.sumOf { it.quantity }} pieces", size = 12.sp)
                }
            }
        }
    }
}

// ── Categories & styles ───────────────────────────────────────────────────────

private fun slugify(text: String) = Normalizer.normalize(text, Normalizer.Form.NFD).replace(Regex("\\p{M}"), "")
    .lowercase().replace(Regex("[^a-z0-9]+"), "-").trim('-')

@Composable
fun CategoriesScreen() {
    val scope = rememberCoroutineScope()
    val stats = rememberStats()
    val data = rememberLoader { Network.api.categories() to Network.api.catalogUsage() }
    var editing by remember { mutableStateOf<String?>(null) }
    var newName by remember { mutableStateOf("") }
    var renameTo by remember { mutableStateOf("") }
    var parent by remember { mutableStateOf("") }
    var nameError by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var message by remember { mutableStateOf<String?>(null) }
    var confirm by remember { mutableStateOf<com.amy.app.data.Category?>(null) }
    val categories = data.value?.first ?: emptyList()
    val usage = data.value?.second
    val main = categories.filter { it.parent == null }
    val ordered = main.flatMap { m -> listOf(m) + categories.filter { it.parent == m.id } }
    fun count(id: String) = usage?.categories?.get(id) ?: 0
    fun canDelete(id: String) = count(id) == 0 && categories.none { it.parent == id }
    fun run(done: String, job: suspend () -> Unit) {
        busy = true; error = null; message = null
        scope.launch {
            try { job(); message = done; data.reload() } catch (e: Exception) { error = friendlyMessage(e) } finally { busy = false }
        }
    }

    AdminShell("admin/categories", stats.value) {
        spaceBlock("head") {
            Caps("How the shop is organised", color = AmyColors.TextMuted)
            DisplayTitle("Categories", "& styles", size = 40.sp)
            NoticeLine((error ?: (data.load as? com.amy.app.ui.components.Load.Failed)?.message)?.let { false to it })
            message?.let { NoticeLine(true to it) }
        }
        spaceBlock("cats", 0.dp) {
            Row(Modifier.padding(bottom = 8.dp), verticalAlignment = Alignment.Bottom) {
                Text("Categories", Modifier.weight(1f), style = AmyType.display(28.sp)); Caps("${categories.size}", color = AmyColors.TextMuted)
            }
            if (categories.isEmpty() && data.value != null) Muted("No categories yet.")
            ordered.forEach { c ->
                Row(Modifier.fillMaxWidth().padding(start = if (c.parent != null) 24.dp else 0.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (editing == c.id) {
                        AmyField("", renameTo, { renameTo = it.take(80) }, Modifier.weight(1f))
                        LinkText("Save") {
                            val clean = renameTo.trim()
                            if (clean.length < 2 || clean == c.name) editing = null
                            else run("Renamed to “$clean”.") { Network.api.renameCategory(c.id, CategoryName(clean)); editing = null }
                        }
                        LinkText("Cancel") { editing = null }
                    } else {
                        ListRow(Modifier.weight(1f), right = {
                            Row {
                                LinkText("Rename") { editing = c.id; renameTo = c.name }
                                LinkText("Delete", danger = true, enabled = canDelete(c.id)) { confirm = c }
                            }
                        }) {
                            Text(c.name, style = AmyType.display(18.sp))
                            Muted("/${c.slug} · ${count(c.id)} pieces", size = 12.sp)
                        }
                    }
                }
            }
            Card(Modifier.padding(top = 20.dp)) {
                Caps("New category")
                AmyField("Name", newName, { newName = it.take(80); nameError = false }, placeholder = "Lighting", error = if (nameError) "At least 2 letters." else null)
                AmySelect("Inside (optional)", parent, listOf("" to "— A main category —") + main.map { it.id to it.name }, { parent = it })
                AmyButton("Add the category", {
                    val name = newName.trim()
                    if (name.length < 2) { nameError = true; return@AmyButton }
                    run("“$name” was added. Ateliers can choose it now.") {
                        Network.api.createCategory(CategoryInput(name, slugify(name), parent.ifEmpty { null })); newName = ""; parent = ""
                    }
                }, small = true, enabled = !busy)
            }
        }
        spaceBlock("styles") {
            Text("Styles", style = AmyType.display(28.sp))
            Muted("The styles ateliers choose for their pieces, and how many pieces use each.", size = 13.sp)
            val styles = (usage?.styles ?: emptyMap()).entries.sortedByDescending { it.value }
            if (styles.isEmpty()) Muted("No styles in use yet.", size = 13.sp)
            else ChoiceChips(styles.map { "${it.key} · ${it.value}" }, { false }, { false }) {}
            Text("Rooms", Modifier.padding(top = 12.dp), style = AmyType.display(28.sp))
            Muted("Used by the Discover looks and the clients' projects.", size = 13.sp)
            Paragraph(Studio.ROOMS.joinToString(" · ") { it.second })
        }
    }
    confirm?.let { c ->
        AlertDialog(
            onDismissRequest = { confirm = null }, containerColor = AmyColors.Bone,
            text = { Paragraph("Delete the category “${c.name}”?") },
            confirmButton = { AmyButton("Delete", { confirm = null; run("“${c.name}” was deleted.") { Network.api.deleteCategory(c.id) } }, small = true, kind = ButtonKind.Danger) },
            dismissButton = { AmyButton("Cancel", { confirm = null }, small = true, kind = ButtonKind.Ghost) },
        )
    }
}

@Suppress("unused")
private val keep = Modifier.size(1.dp)
