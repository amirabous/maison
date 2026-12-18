package com.amy.app.ui.screens

import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.amy.app.data.BoardItem
import com.amy.app.data.Expense
import com.amy.app.data.ExpenseInput
import com.amy.app.data.Look
import com.amy.app.data.AmyError
import com.amy.app.data.Cutout
import com.amy.app.data.Network
import com.amy.app.data.Product
import com.amy.app.data.Project
import com.amy.app.data.ProjectInput
import com.amy.app.data.Session
import com.amy.app.data.Studio
import com.amy.app.data.Uploads
import com.amy.app.data.friendlyMessage
import com.amy.app.ui.components.AmyButton
import com.amy.app.ui.components.AmyCheck
import com.amy.app.ui.components.AmyField
import com.amy.app.ui.components.AmyPage
import com.amy.app.ui.components.AmySelect
import com.amy.app.ui.components.ButtonKind
import com.amy.app.ui.components.Caps
import com.amy.app.ui.components.DisplayTitle
import com.amy.app.ui.components.ErrorText
import com.amy.app.ui.components.LineLink
import com.amy.app.ui.components.Loading
import com.amy.app.ui.components.LocalNav
import com.amy.app.ui.components.Muted
import com.amy.app.ui.components.Paragraph
import com.amy.app.ui.components.Photo
import com.amy.app.ui.components.day
import com.amy.app.ui.components.mood
import com.amy.app.ui.components.moodFor
import com.amy.app.ui.components.overline
import com.amy.app.ui.components.parseInstant
import com.amy.app.ui.components.price
import com.amy.app.ui.components.rememberLoader
import com.amy.app.ui.components.ruled
import com.amy.app.ui.components.underline
import com.amy.app.ui.theme.AmyColors
import com.amy.app.ui.theme.AmySpace
import com.amy.app.ui.theme.AmyType
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale

// The Studio: "Your projects", "A new room" and the moodboard of one project with its budget.

/** "Edited today", "Edited 3 days ago", or the month. */
private fun editedLabel(iso: String?): String {
    val at = parseInstant(iso) ?: return ""
    val days = ChronoUnit.DAYS.between(at, Instant.now())
    return when {
        days <= 0 -> "Edited today"
        days == 1L -> "Edited yesterday"
        days < 30 -> "Edited $days days ago"
        else -> at.atZone(ZoneId.of("Africa/Tunis")).format(DateTimeFormatter.ofPattern("MMMM yyyy", Locale.ENGLISH))
    }
}

@Composable
fun ProjectsScreen(newProject: Boolean = false, look: String? = null) {
    val nav = LocalNav.current
    val user by Session.user.collectAsState()
    val isClient = user?.role == "client"
    val loader = rememberLoader { Network.api.projects() }

    AmyPage(current = "studio") {
        item("menu") { MyAmyMenu("studio") }
        item("head") {
            Column(Modifier.padding(horizontal = AmySpace.gutter).padding(top = 40.dp, bottom = 12.dp), verticalArrangement = Arrangement.spacedBy(20.dp)) {
                DisplayTitle("Your", "projects", size = 48.sp)
                if (isClient) AmyButton("New project", { nav.go("studio/new") }, small = true)
                (loader.load as? com.amy.app.ui.components.Load.Failed)?.let { ErrorText(it.message) }
            }
        }
        if (!isClient) {
            item("pro") {
                Muted("The Studio is where clients plan their rooms. Designers see the projects shared with them in their own space.", Modifier.padding(AmySpace.gutter))
            }
            return@AmyPage
        }
        val list = loader.value
        if (list == null) {
            item("loading") { if (loader.load is com.amy.app.ui.components.Load.Loading) Muted("Loading your projects…", Modifier.padding(AmySpace.gutter)) }
            return@AmyPage
        }
        list.forEach { p -> item(p.id) { ProjectCard(p) } }
        item("new") {
            Column(
                Modifier.padding(horizontal = AmySpace.gutter).padding(top = 32.dp).fillMaxWidth().height(220.dp)
                    .border(1.dp, AmyColors.Line).clickable { nav.go("studio/new") },
                verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text("+", style = AmyType.display(56.sp))
                Caps("Begin a new room")
            }
        }
        item("end") { Spacer(Modifier.height(56.dp)) }
    }

    if (newProject && isClient) {
        NewProjectDialog(look) { created -> if (created != null) nav.replace("studio/${created.id}") else nav.replace("studio") }
    }
}

@Composable
private fun ProjectCard(p: Project) {
    val nav = LocalNav.current
    val spent = p.expenses.sumOf { it.amountCents }
    val used = if (p.budgetCents > 0) minOf(100, Math.round(spent * 100.0 / p.budgetCents).toInt()) else 0
    Column(Modifier.fillMaxWidth().padding(horizontal = AmySpace.gutter).padding(top = 32.dp).clickable { nav.go("studio/${p.id}") }, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Box(Modifier.fillMaxWidth().height(240.dp).mood(Studio.projectMood(p.style))) {
            Caps(Studio.STATUS_LABELS[p.status] ?: p.status, Modifier.padding(14.dp).background(AmyColors.Bone).padding(horizontal = 10.dp, vertical = 5.dp), size = 9.sp)
        }
        Text(p.name, style = AmyType.display(26.sp))
        Caps(listOf(Studio.roomLabel(p.room), p.style ?: "").filter { it.isNotBlank() }.joinToString(" · "), color = AmyColors.TextMuted, size = 9.sp)
        Box(Modifier.fillMaxWidth().height(3.dp).background(AmyColors.Line)) {
            Box(Modifier.fillMaxWidth(used / 100f).height(3.dp).background(AmyColors.Ink))
        }
        Row {
            Muted(if (p.budgetCents > 0) "${price(spent, p.currency)} of ${price(p.budgetCents, p.currency)}" else "${price(spent, p.currency)} spent", Modifier.weight(1f), size = 12.sp)
            Muted(editedLabel(p.updatedAt), size = 12.sp)
        }
    }
}

/** "A new room" (the website's new-project window). */
@Composable
private fun NewProjectDialog(startLook: String?, onClose: (Project?) -> Unit) {
    val scope = rememberCoroutineScope()
    var name by remember { mutableStateOf("") }
    var room by remember { mutableStateOf("living") }
    var style by remember { mutableStateOf("Scandinavian") }
    var budget by remember { mutableStateOf("") }
    var look by remember { mutableStateOf(startLook ?: "") }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val context = androidx.compose.ui.platform.LocalContext.current
    var roomPhoto by remember { mutableStateOf<Uri?>(null) }
    val roomPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? -> if (uri != null) roomPhoto = uri }
    val looks = rememberLoader { Network.api.looks(mapOf("limit" to "30")).items }
    BackHandler { onClose(null) }

    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.45f)).zIndex(10f)) {
        Column(
            Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.statusBars).padding(top = 24.dp).background(AmyColors.Bone)
                .verticalScroll(rememberScrollState()).padding(AmySpace.gutter).windowInsetsPadding(WindowInsets.navigationBars),
            verticalArrangement = Arrangement.spacedBy(26.dp),
        ) {
            Row(verticalAlignment = Alignment.Top) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Caps("The Studio", color = AmyColors.TextMuted)
                    DisplayTitle("A new", "room", size = 44.sp)
                }
                Text("×", Modifier.clickable { onClose(null) }.padding(8.dp), style = AmyType.body.copy(fontSize = 28.sp))
            }
            AmyField("Name of the project", name, { name = it.take(120) }, placeholder = "Master bedroom, La Marsa")
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Caps("Room", color = AmyColors.TextMuted)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Studio.PROJECT_ROOMS.forEach { (value, label) ->
                        val on = room == value
                        Text(label, Modifier.border(1.dp, if (on) AmyColors.Ink else AmyColors.Line).background(if (on) AmyColors.Ink else Color.Transparent)
                            .clickable { room = value }.padding(horizontal = 16.dp, vertical = 10.dp),
                            style = AmyType.body.copy(fontSize = 14.sp, color = if (on) AmyColors.Bone else AmyColors.Ink))
                    }
                }
            }
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Caps("Style", color = AmyColors.TextMuted)
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Studio.PROJECT_STYLES.forEach { (value, m) ->
                        val on = style == value
                        Column(Modifier.width(110.dp).border(1.dp, if (on) AmyColors.Ink else Color.Transparent).clickable { style = value }.padding(6.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Box(Modifier.fillMaxWidth().height(90.dp).mood(m))
                            Text(value, style = AmyType.body.copy(fontSize = 13.sp))
                        }
                    }
                }
            }
            AmyField("Budget (TND)", budget, { budget = it }, placeholder = "18 000", keyboard = androidx.compose.ui.text.input.KeyboardType.Number)
            AmySelect("Start from", look, listOf("" to "An empty board") + (looks.value ?: emptyList()).map { it.id to "A Discover look — “${it.title}”" }, { look = it })
            Row(Modifier.fillMaxWidth().border(1.dp, AmyColors.Line, ).padding(16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                val chosen = roomPhoto
                if (chosen != null) {
                    coil3.compose.AsyncImage(chosen, "The room today", Modifier.size(56.dp), contentScale = androidx.compose.ui.layout.ContentScale.Crop)
                } else {
                    Text("↑", style = AmyType.body.copy(fontSize = 20.sp))
                }
                Column(Modifier.weight(1f)) {
                    Text("Add a photo of the room as it is today", style = AmyType.body.copy(fontSize = 14.sp))
                    Muted(if (chosen != null) "It will be the first thing on your board." else "Optional · JPG, PNG or WebP", size = 12.sp)
                }
                if (chosen != null) AmyButton("Remove", { roomPhoto = null }, small = true, kind = ButtonKind.Ghost, enabled = !busy)
                else AmyButton("Choose", { roomPicker.launch("image/*") }, small = true, kind = ButtonKind.Ghost, enabled = !busy)
            }
            ErrorText(error)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                AmyButton("Cancel", { onClose(null) }, Modifier.weight(1f), kind = ButtonKind.Ghost)
                AmyButton(if (busy) "Creating…" else "Create and open the board", {
                    val digits = budget.replace(" ", "")
                    if (name.trim().length < 2) { error = "Please give your project a name."; return@AmyButton }
                    if (digits.isNotEmpty() && !digits.all { it.isDigit() }) { error = "The budget must be a number, in TND."; return@AmyButton }
                    busy = true; error = null
                    scope.launch {
                        try {
                            // The photo is sent first: if it fails, nothing is created and the message says why.
                            val sent = roomPhoto?.let { Uploads.shrunkPhoto(context, it, "room") }
                            val project = Network.api.createProject(ProjectInput(name.trim(), room, style, null, (digits.toLongOrNull() ?: 0) * 100, "planning"))
                            // The room as it is today goes on the board first; the look's pieces go below it.
                            if (sent != null) {
                                val width = 520.0
                                val height = maxOf(120.0, sent.height.toDouble() / sent.width * width)
                                Studio.saveBoard(project.id, listOf(BoardItem(type = "image", imageUrl = sent.url, label = "The room today", x = 20.0, y = 20.0, width = width, height = height, z = 0)))
                            }
                            if (look.isNotEmpty()) {
                                val ids = Network.api.look(look).products.map { Studio.idOf(it) }
                                if (ids.isNotEmpty()) Studio.addPiecesToBoard(project.id, ids)
                            }
                            onClose(project)
                        } catch (e: Exception) {
                            error = friendlyMessage(e)
                        } finally { busy = false }
                    }
                }, Modifier.weight(1.6f), enabled = !busy)
            }
        }
    }
}

// ── The moodboard ─────────────────────────────────────────────────────────────

private const val BOARD_WIDTH = 1000.0
private const val MIN_SIZE = 80.0
private val TOOLS = listOf("pieces" to "Pieces", "photos" to "My photos", "images" to "Images", "colors" to "Colors", "notes" to "Notes")
private val EXPENSE_KINDS = listOf("furniture", "paint", "labor", "decor", "other")

/** Saves that must finish even when the page closes. */
private val lasting = CoroutineScope(SupervisorJob() + Dispatchers.Main)

@Composable
fun BoardScreen(id: String) {
    val nav = LocalNav.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val user by Session.user.collectAsState()

    var project by remember(id) { mutableStateOf<Project?>(null) }
    var notFound by remember(id) { mutableStateOf(false) }
    val items = remember(id) { mutableStateListOf<BoardItem>() }
    val expenses = remember(id) { mutableStateListOf<Expense>() }
    var selected by remember { mutableStateOf<Int?>(null) }
    var saveState by remember { mutableStateOf("saved") }
    var message by remember { mutableStateOf<Pair<Boolean, String>?>(null) }
    val history = remember { ArrayDeque<List<BoardItem>>() }
    var canUndo by remember { mutableStateOf(false) }
    var saveJob by remember { mutableStateOf<Job?>(null) }

    LaunchedEffect(id) {
        try {
            val p = Network.api.project(id)
            project = p; items.clear(); items.addAll(p.moodboard); expenses.clear(); expenses.addAll(p.expenses)
        } catch (e: Exception) { notFound = true }
    }
    val readOnly = project?.let { Studio.ownerId(it) != user?.id } ?: true

    suspend fun save() {
        saveJob = null
        try {
            Studio.saveBoard(id, items.toList())
            if (saveJob == null) saveState = "saved"
        } catch (e: Exception) { saveState = "error" }
    }
    fun scheduleSave() {
        saveState = "saving"
        saveJob?.cancel()
        saveJob = scope.launch { delay(1200); save() }
    }
    fun keepHistory() {
        history.addLast(items.toList()); if (history.size > 50) history.removeFirst(); canUndo = true
    }
    fun change(next: List<BoardItem>, keep: Boolean = true) {
        if (keep) keepHistory()
        items.clear(); items.addAll(next); scheduleSave()
    }
    fun topZ() = items.maxOfOrNull { it.z } ?: 0
    fun placed(item: BoardItem, w: Double, h: Double): BoardItem {
        val n = items.size
        return item.copy(x = 40.0 + (n % 4) * 60, y = 40.0 + (n % 6) * 50, width = w, height = h, z = topZ() + 1)
    }
    fun add(item: BoardItem) { change(items + item); selected = items.size - 1 }

    // Background removal (✂): which pieces/photos the AI is working on, and cut-outs already made in this visit.
    val cutting = remember { mutableStateListOf<String>() }
    val cutouts = remember { mutableMapOf<String, String>() }
    fun cut(i: Int) {
        val item = items.getOrNull(i) ?: return
        val piece = Studio.product(item.product)
        message = null
        if (piece != null) {
            // A shop piece: every copy of it on the board that still shows the original photo gets the cut-out.
            val photo = piece.imageUrls.firstOrNull() ?: return
            if (piece.id in cutting) return
            scope.launch {
                cutting.add(piece.id)
                try {
                    val url = cutouts[piece.id] ?: (Cutout.fromUrl(context, photo, "piece-${piece.id}")
                        ?: throw AmyError("The AI could not find the piece in its photo, so the original photo stays.")).url.also { cutouts[piece.id] = it }
                    change(items.map { if (Studio.product(it.product)?.id == piece.id && it.imageUrl == null) it.copy(imageUrl = url) else it })
                } catch (e: Exception) { message = false to friendlyMessage(e) } finally { cutting.remove(piece.id) }
            }
        } else {
            // Your own photo already on the board, cut out afterwards.
            val original = item.imageUrl ?: return
            if (original in cutting) return
            scope.launch {
                cutting.add(original)
                try {
                    val result = Cutout.fromUrl(context, original, (item.label ?: "photo").removePrefix("cutout:"))
                        ?: throw AmyError("The AI could not find a piece in this photo, so it stays as it is.")
                    change(items.map {
                        if (it.imageUrl == original && it.design == null) {
                            val s = maxOf(it.width, it.height) / maxOf(result.width, result.height)
                            it.copy(imageUrl = result.url, label = "cutout:" + (it.label ?: "photo").removePrefix("cutout:"),
                                width = maxOf(MIN_SIZE, result.width * s), height = maxOf(MIN_SIZE, result.height * s))
                        } else it
                    })
                } catch (e: Exception) { message = false to friendlyMessage(e) } finally { cutting.remove(original) }
            }
        }
    }

    DisposableEffect(id) {
        onDispose { if (saveJob != null) { saveJob?.cancel(); val snapshot = items.toList(); lasting.launch { runCatching { Studio.saveBoard(id, snapshot) } } } }
    }

    val p = project
    com.amy.app.ui.components.StatusBarIcons(light = true)
    Column(Modifier.fillMaxSize().background(AmyColors.Bone)) {
        // ── Dark top bar ──
        Column(Modifier.fillMaxWidth().background(AmyColors.Night).windowInsetsPadding(WindowInsets.statusBars).padding(horizontal = AmySpace.gutter, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                Text("AMY", Modifier.clickable { nav.home() }, style = AmyType.display(20.sp).copy(color = AmyColors.Bone, letterSpacing = 0.45.em))
                Box(Modifier.width(1.dp).height(26.dp).background(AmyColors.BoneFaint))
                Column(Modifier.weight(1f)) {
                    Caps("My projects", Modifier.clickable { nav.go("studio") }, color = AmyColors.BoneSoft, size = 9.sp)
                    Text(p?.name ?: "", style = AmyType.display(20.sp, italic = true).copy(color = AmyColors.Bone), maxLines = 1)
                }
            }
            if (p != null) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Caps(
                        if (readOnly) "Shared with you · view only" else when (saveState) { "saving" -> "Saving…"; "error" -> "Not saved — check your connection"; else -> "Saved" },
                        Modifier.weight(1f), color = if (saveState == "error") AmyColors.AdminGold else AmyColors.BoneSoft, size = 9.sp,
                    )
                    if (!readOnly) {
                        TopButton("Undo", enabled = canUndo) {
                            history.removeLastOrNull()?.let { prev -> canUndo = history.isNotEmpty(); selected = null; change(prev, keep = false) }
                        }
                        TopButton("Designer") { nav.go("designers") }
                        TopButton("Board to bag", solid = true) {
                            message = null
                            scope.launch {
                                try {
                                    if (saveJob != null) { saveJob?.cancel(); save() }
                                    val r = Network.api.boardToBag(id)
                                    Session.setCart(r.cart)
                                    if (r.added == 0) message = false to "There is no piece in stock on this board yet."
                                    else if (r.skipped > 0) message = true to "${r.added} added to your bag, ${r.skipped} sold out."
                                    else nav.go("cart")
                                } catch (e: Exception) { message = false to friendlyMessage(e) }
                            }
                        }
                    }
                }
            }
        }
        message?.let { (ok, t) ->
            Row(Modifier.fillMaxWidth().background(if (ok) AmyColors.Cream else AmyColors.Danger.copy(alpha = 0.12f)).padding(horizontal = AmySpace.gutter, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Text(t, Modifier.weight(1f), style = AmyType.body.copy(fontSize = 14.sp, color = if (ok) AmyColors.Ink else AmyColors.Danger))
                Text("×", Modifier.clickable { message = null }.padding(6.dp), style = AmyType.body.copy(fontSize = 20.sp))
            }
        }
        when {
            notFound -> Column(Modifier.padding(AmySpace.gutter).padding(top = 64.dp), verticalArrangement = Arrangement.spacedBy(20.dp)) {
                DisplayTitle("This project is", "not here", size = 40.sp)
                LineLink("Back to your projects", { nav.go("studio") })
            }
            p == null -> Muted("Opening the board…", Modifier.padding(AmySpace.gutter))
            else -> Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).windowInsetsPadding(WindowInsets.navigationBars)) {
                Board(items, selected, readOnly, onSelect = { selected = it },
                    onStartMove = { keepHistory() },
                    onMove = { i, next -> items[i] = next },
                    onEndMove = { scheduleSave() },
                    onFront = { i -> change(items.mapIndexed { j, it -> if (j == i) it.copy(z = topZ() + 1) else it }) },
                    onUncut = { i -> change(items.mapIndexed { j, it -> if (j == i) it.copy(imageUrl = null) else it }) },
                    onCut = { i -> cut(i) },
                    cutting = cutting,
                    onRemove = { i -> selected = null; change(items.filterIndexed { j, _ -> j != i }) },
                )
                if (!readOnly) Library(
                    onPiece = { prod -> add(placed(BoardItem(type = "furniture", product = Studio.pieceJson(prod)), 220.0, 270.0)) },
                    onLook = { l -> add(placed(BoardItem(type = "image", design = Studio.lookJson(l), label = l.title), 400.0, 300.0)) },
                    onColor = { hex, label -> add(placed(BoardItem(type = "color", colorHex = hex, label = label), 160.0, 160.0)) },
                    onNote = { text -> add(placed(BoardItem(type = "note", text = text), 220.0, 160.0)) },
                    onPhoto = { url, name, w, h -> add(placed(BoardItem(type = "image", imageUrl = url, label = name), w, h)) },
                    onWarning = { message = false to it },
                )
                Money(
                    project = p, items = items, expenses = expenses, readOnly = readOnly,
                    onProject = { project = it }, onMessage = { message = false to it },
                )
            }
        }
    }
}

@Composable
private fun TopButton(text: String, solid: Boolean = false, enabled: Boolean = true, onClick: () -> Unit) {
    Caps(
        text,
        Modifier.border(1.dp, AmyColors.Bone.copy(alpha = if (enabled) 0.5f else 0.2f)).background(if (solid) AmyColors.Bone else Color.Transparent)
            .clickable(enabled = enabled, onClick = onClick).padding(horizontal = 10.dp, vertical = 8.dp),
        color = if (solid) AmyColors.Ink else AmyColors.Bone.copy(alpha = if (enabled) 1f else 0.4f), size = 9.sp,
    )
}

/** The board itself: 1000 units wide like the website's, scaled to the phone. Tap to select, then drag to move, corner to resize. */
@Composable
private fun Board(
    items: List<BoardItem>,
    selected: Int?,
    readOnly: Boolean,
    onSelect: (Int?) -> Unit,
    onStartMove: () -> Unit,
    onMove: (Int, BoardItem) -> Unit,
    onEndMove: () -> Unit,
    onFront: (Int) -> Unit,
    onUncut: (Int) -> Unit,
    onCut: (Int) -> Unit,
    cutting: List<String>,
    onRemove: (Int) -> Unit,
) {
    val nav = LocalNav.current
    BoxWithConstraints(Modifier.fillMaxWidth().background(AmyColors.Cream).padding(8.dp)) {
        val scale = (maxWidth.value / BOARD_WIDTH).toFloat()
        val height = maxOf(800.0, items.maxOfOrNull { it.y + it.height + 80 } ?: 0.0)
        Box(
            Modifier.width((BOARD_WIDTH * scale).dp).height((height * scale).dp).background(AmyColors.Paper)
                .pointerInput(Unit) { detectTapGestures { onSelect(null) } },
        ) {
            if (items.isEmpty()) {
                Muted(if (readOnly) "The board is empty." else "Your board is empty. Add a piece, a room from Discover, a color or a note.",
                    Modifier.align(Alignment.Center).padding(32.dp), size = 13.sp)
            }
            items.forEachIndexed { i, item ->
                val isSelected = selected == i
                val piece = Studio.product(item.product)
                Box(
                    Modifier
                        .offset((item.x * scale).dp, (item.y * scale).dp)
                        .size((item.width * scale).dp, (item.height * scale).dp)
                        .zIndex(item.z.toFloat() + if (isSelected) 10_000f else 0f)
                        .then(if (isSelected) Modifier.border(1.dp, AmyColors.Ink) else Modifier)
                        .pointerInput(i, isSelected, readOnly) {
                            detectTapGestures { onSelect(i) }
                        }
                        .pointerInput(i, isSelected, readOnly, scale) {
                            if (!isSelected || readOnly) return@pointerInput
                            var current = items[i]
                            detectDragGestures(
                                onDragStart = { onStartMove(); current = items[i] },
                                onDragEnd = onEndMove,
                                onDragCancel = onEndMove,
                            ) { change, drag ->
                                change.consume()
                                current = current.copy(
                                    x = (current.x + drag.x / scale).coerceIn(0.0, BOARD_WIDTH - current.width),
                                    y = maxOf(0.0, current.y + drag.y / scale),
                                )
                                onMove(i, current)
                            }
                        },
                ) {
                    BoardItemView(item, piece, scale)
                    val busy = (piece?.id ?: item.imageUrl) in cutting
                    if (busy) {
                        Text("Removing the background…", Modifier.align(Alignment.Center).background(AmyColors.Ink.copy(alpha = 0.8f)).padding(horizontal = 8.dp, vertical = 4.dp),
                            style = AmyType.body.copy(fontSize = 11.sp, color = AmyColors.Bone))
                    }
                    // ✂ = remove the background: a shop piece still showing its photo, or your own photo not cut out yet.
                    val canCut = !busy && if (piece != null) item.imageUrl == null && piece.imageUrls.isNotEmpty()
                        else item.type == "image" && item.imageUrl != null && item.design == null && !(item.label ?: "").startsWith("cutout:")
                    if (isSelected && !readOnly) {
                        Row(Modifier.align(Alignment.TopEnd).offset(y = (-34).dp).background(AmyColors.Ink), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                            Mini("⧉") { onFront(i) }
                            if (canCut) Mini("✂") { onCut(i) }
                            if (piece != null && item.imageUrl != null) Mini("▢") { onUncut(i) }
                            if (piece != null) Mini("↗") { nav.go("shop/${piece.id}") }
                            Mini("✕") { onRemove(i) }
                        }
                        // The corner to resize.
                        Box(
                            Modifier.align(Alignment.BottomEnd).size(26.dp).background(AmyColors.Ink.copy(alpha = 0.85f))
                                .pointerInput(i, scale) {
                                    var current = items[i]
                                    detectDragGestures(onDragStart = { onStartMove(); current = items[i] }, onDragEnd = onEndMove, onDragCancel = onEndMove) { change, drag ->
                                        change.consume()
                                        current = current.copy(
                                            width = (current.width + drag.x / scale).coerceIn(MIN_SIZE, BOARD_WIDTH - current.x),
                                            height = maxOf(MIN_SIZE, current.height + drag.y / scale),
                                        )
                                        onMove(i, current)
                                    }
                                },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun Mini(text: String, onClick: () -> Unit) {
    Text(text, Modifier.clickable(onClick = onClick).padding(horizontal = 10.dp, vertical = 6.dp), style = AmyType.body.copy(fontSize = 14.sp, color = AmyColors.Bone))
}

@Composable
private fun BoardItemView(item: BoardItem, piece: Product?, scale: Float) {
    val small = (11 / scale * 0.5f).coerceIn(9f, 12f).sp
    when (item.type) {
        "furniture" -> Column(Modifier.fillMaxSize().then(if (item.imageUrl == null) Modifier.shadow(2.dp).background(AmyColors.Bone) else Modifier)) {
            Photo(item.imageUrl ?: piece?.imageUrls?.firstOrNull(), Modifier.fillMaxWidth().weight(1f),
                fallbackMood = moodFor(piece?.id ?: ""), contentScale = if (item.imageUrl != null) ContentScale.Fit else ContentScale.Crop,
                backdrop = item.imageUrl == null)
            // No caption once the background is removed: only the piece itself stays on the board (like the website).
            if (item.imageUrl == null) Column(Modifier.padding(4.dp)) {
                Text(piece?.name ?: "A piece", style = AmyType.display(small), maxLines = 1)
                Text(piece?.let { price(it.priceCents, it.currency) } ?: "", style = AmyType.body.copy(fontSize = small, color = AmyColors.TextMuted), maxLines = 1)
            }
        }
        "image" -> {
            val look = Studio.look(item.design)
            val cutout = item.imageUrl != null && item.design == null && (item.label ?: "").startsWith("cutout:")
            Box(Modifier.fillMaxSize()) {
                Photo(item.imageUrl ?: look?.imageUrls?.firstOrNull(), Modifier.fillMaxSize(), fallbackMood = Studio.lookMood(look?.id ?: "x"),
                    contentScale = if (cutout) ContentScale.Fit else ContentScale.Crop, backdrop = !cutout)
                if (!cutout) Text(
                    (if (item.design != null) "Inspiration — " else "Your photo — ") + (item.label ?: look?.title ?: ""),
                    Modifier.align(Alignment.BottomStart).padding(4.dp), style = AmyType.body.copy(fontSize = small, color = AmyColors.Bone), maxLines = 1,
                )
            }
        }
        "color" -> Column(Modifier.fillMaxSize().shadow(2.dp).background(AmyColors.Bone).padding(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Caps("Color", size = small)
            Box(Modifier.fillMaxWidth().weight(1f).background(parseHex(item.colorHex)))
            Text("${item.label ?: ""} · ${item.colorHex ?: ""}", style = AmyType.body.copy(fontSize = small, color = AmyColors.TextMuted), maxLines = 1)
        }
        "note" -> Column(Modifier.fillMaxSize().background(AmyColors.Night).padding(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Caps("Note", color = AmyColors.BoneSoft, size = small)
            Text(item.text ?: "", style = AmyType.display((small.value * 1.4f).sp, italic = true).copy(color = AmyColors.Bone))
        }
        else -> Muted(item.label ?: item.type, size = small)
    }
}

private fun parseHex(hex: String?): Color =
    runCatching { Color(android.graphics.Color.parseColor(hex ?: "#cccccc")) }.getOrDefault(AmyColors.Line)

/** Things to add to the board (the website's left column). */
@Composable
private fun Library(
    onPiece: (Product) -> Unit,
    onLook: (Look) -> Unit,
    onColor: (String, String) -> Unit,
    onNote: (String) -> Unit,
    onPhoto: (String, String, Double, Double) -> Unit,
    onWarning: (String) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var tool by remember { mutableStateOf("pieces") }
    var search by remember { mutableStateOf("") }
    var shelf by remember { mutableStateOf("all") }
    val categories = rememberLoader { Network.api.categories() }
    val favorites = rememberLoader { runCatching { Network.api.favorites("product").map { it.targetId }.toSet() }.getOrDefault(emptySet()) }
    val library = rememberLoader(search, shelf, favorites.value) {
        delay(250)
        val page = runCatching {
            Network.api.products(buildMap {
                if (search.isNotBlank()) put("q", search.trim())
                if (shelf != "all" && shelf != "favorites") put("category", shelf)
                put("limit", "40")
            }).items
        }.getOrDefault(emptyList())
        if (shelf == "favorites") page.filter { it.id in (favorites.value ?: emptySet()) } else page
    }
    val looks = rememberLoader { Network.api.looks(mapOf("limit" to "30")).items }
    var note by remember { mutableStateOf("") }
    var custom by remember { mutableStateOf("#9c6a4f") }
    var photoBusy by remember { mutableStateOf(false) }
    var photoError by remember { mutableStateOf<String?>(null) }
    var cutBackground by remember { mutableStateOf(true) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        photoBusy = true; photoError = null
        scope.launch {
            try {
                // With the box ticked, the AI removes the background first (like the website).
                val cut = if (cutBackground) Cutout.fromUri(context, uri, "photo") else null
                if (cutBackground && cut == null) onWarning("The AI could not find a piece in this photo, so we kept the whole photo. Try a photo with the piece in the middle.")
                // Otherwise big phone photos are made smaller, then sent.
                val (url, w, h) = cut?.let { Triple(it.url, it.width, it.height) }
                    ?: Uploads.shrunkPhoto(context, uri).let { Triple(it.url, it.width, it.height) }
                val s = 280.0 / maxOf(w, h)
                onPhoto(url, if (cut != null) "cutout:photo" else "photo", maxOf(60.0, w * s), maxOf(60.0, h * s))
            } catch (e: Exception) { photoError = friendlyMessage(e) } finally { photoBusy = false }
        }
    }

    Column(Modifier.fillMaxWidth().padding(AmySpace.gutter).padding(top = 12.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Caps("Add to the moodboard", color = AmyColors.TextMuted)
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).underline(), horizontalArrangement = Arrangement.spacedBy(20.dp)) {
            TOOLS.forEach { (key, label) ->
                Caps(label, Modifier.clickable { tool = key }.padding(vertical = 12.dp).then(if (tool == key) Modifier.underline(AmyColors.Ink) else Modifier).padding(bottom = 4.dp),
                    color = if (tool == key) AmyColors.Ink else AmyColors.TextMuted, size = 10.sp)
            }
        }
        when (tool) {
            "pieces" -> {
                AmyField("", search, { search = it }, placeholder = "Search the collection")
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    (listOf("all" to "All", "favorites" to "Favorites") + (categories.value ?: emptyList()).map { it.id to it.name }).forEach { (key, label) ->
                        Shelf(label, shelf == key) { shelf = key }
                    }
                }
                val list = library.value
                if (list == null) Loading()
                else if (list.isEmpty()) Muted("Nothing here yet.", size = 13.sp)
                else list.take(40).forEach { item ->
                    LibRow(item.imageUrls.firstOrNull(), moodFor(item.id), item.name, price(item.priceCents, item.currency)) { onPiece(item) }
                }
            }
            "photos" -> {
                Muted("Photograph a piece you own or saw in a shop. Amy removes the background so it sits on your board like a cut-out.", size = 13.sp)
                AmyCheck(cutBackground, { if (!photoBusy) cutBackground = it }, "Remove the background automatically")
                AmyButton(if (photoBusy) (if (cutBackground) "Removing the background…" else "Sending…") else "Choose a photo", { picker.launch("image/*") }, small = true, enabled = !photoBusy)
                ErrorText(photoError)
                Muted("JPG, PNG or WebP.", size = 12.sp)
            }
            "images" -> {
                Muted("Rooms from Discover, to set the mood.", size = 13.sp)
                looks.value?.forEach { l -> LibRow(null, Studio.lookMood(l.id), l.title, l.style ?: "") { onLook(l) } }
            }
            "colors" -> {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    TONES.forEach { (name, color) ->
                        val hex = String.format("#%06x", (color.value shr 32).toLong() and 0xFFFFFF)
                        Row(Modifier.border(1.dp, AmyColors.Line).clickable { onColor(hex, name) }.padding(8.dp), verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Box(Modifier.size(22.dp).background(color))
                            Text(name, style = AmyType.body.copy(fontSize = 13.sp))
                        }
                    }
                }
                Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Box(Modifier.size(40.dp).background(parseHex(custom)))
                    AmyField("Your own color", custom, { custom = it.take(7) }, Modifier.weight(1f))
                    AmyButton("Add", { if (Regex("^#[0-9a-fA-F]{6}$").matches(custom)) onColor(custom, custom) }, small = true, kind = ButtonKind.Ghost)
                }
            }
            "notes" -> {
                AmyField("A note for the board", note, { note = it.take(2000) }, placeholder = "Keep the mouldings white…", multiline = true)
                AmyButton("Add the note", { onNote(note.trim()); note = "" }, small = true, enabled = note.isNotBlank())
            }
        }
        Muted("Press + to place it on the board. Tap an item to select it, then drag it where you like. ✂ removes the background of a piece or a photo.", size = 12.sp)
    }
}

@Composable
private fun Shelf(text: String, on: Boolean, onClick: () -> Unit) {
    Text(text, Modifier.border(1.dp, if (on) AmyColors.Ink else AmyColors.Line).background(if (on) AmyColors.Ink else Color.Transparent)
        .clickable(onClick = onClick).padding(horizontal = 12.dp, vertical = 7.dp),
        style = AmyType.body.copy(fontSize = 12.sp, color = if (on) AmyColors.Bone else AmyColors.Ink))
}

@Composable
private fun LibRow(image: String?, mood: String, name: String, sub: String, onAdd: () -> Unit) {
    Row(Modifier.fillMaxWidth().underline().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Photo(image, Modifier.size(52.dp), fallbackMood = mood)
        Column(Modifier.weight(1f)) {
            Text(name, style = AmyType.display(16.sp), maxLines = 1)
            Muted(sub, size = 12.sp)
        }
        Text("+", Modifier.size(38.dp).border(1.dp, AmyColors.Ink).clickable(onClick = onAdd).padding(top = 4.dp),
            style = AmyType.body.copy(fontSize = 20.sp, textAlign = androidx.compose.ui.text.style.TextAlign.Center))
    }
}

/** Budget, status and expenses (the website's right column). */
@Composable
private fun Money(
    project: Project,
    items: List<BoardItem>,
    expenses: MutableList<Expense>,
    readOnly: Boolean,
    onProject: (Project) -> Unit,
    onMessage: (String) -> Unit,
) {
    val scope = rememberCoroutineScope()
    val currency = project.currency
    val spent = expenses.sumOf { it.amountCents }
    val onBoard = items.sumOf { Studio.product(it.product)?.priceCents ?: 0L }
    val budget = project.budgetCents
    val remaining = budget - spent - onBoard
    val total = maxOf(budget, spent + onBoard, 1).toFloat()
    var editingBudget by remember { mutableStateOf(false) }
    var amount by remember(project.id) { mutableStateOf(if (budget > 0) (budget / 100).toString() else "") }
    var adding by remember { mutableStateOf(false) }
    var label by remember { mutableStateOf("") }
    var kind by remember { mutableStateOf("other") }
    var cost by remember { mutableStateOf("") }
    var paid by remember { mutableStateOf(true) }
    var expenseError by remember { mutableStateOf<String?>(null) }
    var confirm by remember { mutableStateOf<Expense?>(null) }
    fun p(c: Long) = price(c, currency)

    Column(Modifier.fillMaxWidth().overline().padding(AmySpace.gutter).padding(bottom = 40.dp), verticalArrangement = Arrangement.spacedBy(18.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Caps("Budget", Modifier.weight(1f))
            if (!readOnly) Text(if (editingBudget) "Close" else "Edit", Modifier.clickable { editingBudget = !editingBudget }.underline(AmyColors.Ink),
                style = AmyType.body.copy(fontSize = 13.sp))
        }
        if (editingBudget) {
            Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                AmyField("Planned for this room ($currency)", amount, { amount = it }, Modifier.weight(1f), keyboard = androidx.compose.ui.text.input.KeyboardType.Number)
                AmyButton("Save", {
                    val digits = amount.replace(" ", "")
                    if (digits.isNotEmpty() && !digits.all { it.isDigit() }) return@AmyButton
                    scope.launch {
                        runCatching { Network.api.updateProject(project.id, ProjectInput(project.name, budgetCents = (digits.toLongOrNull() ?: 0) * 100)) }
                            .onSuccess { onProject(project.copy(budgetCents = it.budgetCents)); editingBudget = false }
                            .onFailure { onMessage(friendlyMessage(it)) }
                    }
                }, small = true)
            }
        } else {
            Column {
                Text(if (budget > 0) p(budget) else "—", style = AmyType.display(38.sp))
                Muted("Planned for this room", size = 12.sp)
            }
        }
        Row(Modifier.fillMaxWidth().height(6.dp).background(AmyColors.Line)) {
            if (spent > 0) Box(Modifier.weight(spent.toFloat()).height(6.dp).background(AmyColors.Ink))
            if (onBoard > 0) Box(Modifier.weight(onBoard.toFloat()).height(6.dp).background(AmyColors.Clay))
            val rest = total - spent - onBoard
            if (rest > 0) Spacer(Modifier.weight(rest))
        }
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SumRow(AmyColors.Ink, "Spent", p(spent))
            SumRow(AmyColors.Clay, "On the board", p(onBoard))
            Row(Modifier.fillMaxWidth().overline().padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(if (remaining < 0) "Over budget" else "Remaining", Modifier.weight(1f),
                    style = AmyType.body.copy(fontSize = 14.sp, color = if (remaining < 0) AmyColors.Danger else AmyColors.Ink))
                Text(p(remaining), style = AmyType.display(24.sp).copy(color = if (remaining < 0) AmyColors.Danger else AmyColors.Ink))
            }
        }
        if (!readOnly) {
            AmySelect("Status", project.status, Studio.STATUS_LABELS.toList(), { s ->
                scope.launch {
                    runCatching { Network.api.updateProject(project.id, ProjectInput(project.name, status = s)) }
                        .onSuccess { onProject(project.copy(status = it.status)) }.onFailure { onMessage(friendlyMessage(it)) }
                }
            })
        }
        Row(Modifier.padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Caps("Expenses", Modifier.weight(1f))
            if (!readOnly) Caps(if (adding) "Close" else "+ Add", Modifier.clickable { adding = !adding }.padding(6.dp))
        }
        if (adding) {
            Column(Modifier.fillMaxWidth().ruled().padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                AmyField("What", label, { label = it.take(150) }, placeholder = "Plaster repair")
                AmySelect("Kind", kind, EXPENSE_KINDS.map { it to it.replaceFirstChar { c -> c.uppercase() } }, { kind = it })
                AmyField("Amount ($currency)", cost, { cost = it }, keyboard = androidx.compose.ui.text.input.KeyboardType.Decimal)
                AmyCheck(paid, { paid = it }, "Already paid")
                ErrorText(expenseError)
                AmyButton("Add the expense", {
                    val clean = cost.replace(" ", "").replace(",", ".")
                    val value = clean.toDoubleOrNull()
                    if (label.isBlank() || value == null || value <= 0) { expenseError = "Please fill in what it is and the amount."; return@AmyButton }
                    expenseError = null
                    scope.launch {
                        runCatching { Network.api.addExpense(project.id, ExpenseInput(label.trim(), kind, Math.round(value * 100), paid)) }
                            .onSuccess { expenses.add(it); label = ""; kind = "other"; cost = ""; paid = true; adding = false }
                            .onFailure { onMessage(friendlyMessage(it)) }
                    }
                }, small = true)
            }
        }
        if (expenses.isEmpty()) Muted("No expense yet.", size = 13.sp)
        expenses.toList().forEach { e ->
            Row(Modifier.fillMaxWidth().underline().padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(e.label, style = AmyType.body.copy(fontSize = 14.sp))
                    Muted("${e.category.replaceFirstChar { it.uppercase() }} · ${shortDay(e.date)}${if (e.paid) "" else " · to pay"}", size = 12.sp)
                }
                Text(p(e.amountCents), style = AmyType.body.copy(fontSize = 14.sp))
                if (!readOnly) Text("×", Modifier.clickable { confirm = e }.padding(horizontal = 10.dp), style = AmyType.body.copy(fontSize = 18.sp))
            }
        }
    }

    confirm?.let { e ->
        AlertDialog(
            onDismissRequest = { confirm = null }, containerColor = AmyColors.Bone,
            text = { Paragraph("Remove “${e.label}”?") },
            confirmButton = {
                AmyButton("Remove", {
                    confirm = null
                    scope.launch {
                        runCatching { Network.api.deleteExpense(project.id, e.id) }.onSuccess { expenses.remove(e) }.onFailure { onMessage(friendlyMessage(it)) }
                    }
                }, small = true, kind = ButtonKind.Danger)
            },
            dismissButton = { AmyButton("Cancel", { confirm = null }, small = true, kind = ButtonKind.Ghost) },
        )
    }
}

private fun shortDay(iso: String?) =
    parseInstant(iso)?.atZone(ZoneId.of("Africa/Tunis"))?.format(DateTimeFormatter.ofPattern("d MMM", Locale.ENGLISH)) ?: ""

@Composable
private fun SumRow(color: Color, label: String, value: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Box(Modifier.size(8.dp).background(color))
        Text(label, Modifier.weight(1f), style = AmyType.body.copy(fontSize = 14.sp))
        Text(value, style = AmyType.body.copy(fontSize = 14.sp))
    }
}
