package com.amy.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.amy.app.data.AuthState
import com.amy.app.data.Favorite
import com.amy.app.data.Look
import com.amy.app.data.Network
import com.amy.app.data.Project
import com.amy.app.data.Session
import com.amy.app.data.Studio
import com.amy.app.data.friendlyMessage
import com.amy.app.ui.components.AmyButton
import com.amy.app.ui.components.AmyCheck
import com.amy.app.ui.components.AmyPage
import com.amy.app.ui.components.AmySelect
import com.amy.app.ui.components.ButtonKind
import com.amy.app.ui.components.Caps
import com.amy.app.ui.components.CapsTabs
import com.amy.app.ui.components.Chrome
import com.amy.app.ui.components.DisplayTitle
import com.amy.app.ui.components.ErrorText
import com.amy.app.ui.components.LineLink
import com.amy.app.ui.components.Loading
import com.amy.app.ui.components.LocalNav
import com.amy.app.ui.components.Muted
import com.amy.app.ui.components.Paragraph
import com.amy.app.ui.components.Photo
import com.amy.app.ui.components.isDarkMood
import com.amy.app.ui.components.mood
import com.amy.app.ui.components.moodFor
import com.amy.app.ui.components.overline
import com.amy.app.ui.components.price
import com.amy.app.ui.components.rememberLoader
import com.amy.app.ui.components.ruled
import com.amy.app.ui.components.underline
import com.amy.app.ui.components.withItalic
import com.amy.app.ui.theme.AmyColors
import com.amy.app.ui.theme.AmySpace
import com.amy.app.ui.theme.AmyType
import kotlinx.coroutines.launch

// Discover (rooms composed by designers), one look ("shop the look") and the Favorites page.

private val HEIGHTS = listOf(560, 420, 620, 440, 520, 600, 480, 560, 440)

private fun lookTag(l: Look) = listOf(Studio.roomLabel(l.room), l.style ?: "").filter { it.isNotBlank() }.joinToString(" · ")

@Composable
fun DiscoverScreen() {
    val nav = LocalNav.current
    val scope = rememberCoroutineScope()
    val state by Session.state.collectAsState()
    var room by remember { mutableStateOf("") }
    var style by remember { mutableStateOf("") }
    val looks = rememberLoader(room, style) {
        Network.api.looks(buildMap { if (room.isNotEmpty()) put("room", room); if (style.isNotEmpty()) put("style", style); put("limit", "30") }).items
    }
    var saved by remember { mutableStateOf(setOf<String>()) }
    LaunchedEffect(state) {
        if (state == AuthState.Ready) saved = runCatching { Network.api.favorites("design").map { it.targetId }.toSet() }.getOrDefault(emptySet())
    }

    AmyPage(current = "discover") {
        item("intro") {
            Column(Modifier.padding(horizontal = AmySpace.gutter).padding(top = 56.dp, bottom = 40.dp), verticalArrangement = Arrangement.spacedBy(20.dp)) {
                Caps("Inspiration", color = AmyColors.TextMuted)
                DisplayTitle("Discover", size = 64.sp)
                Paragraph("Rooms composed by our designers. Save the ones you love, shop the pieces in them, or bring a whole look into your project.")
            }
        }
        item("bar") {
            Column(Modifier.fillMaxWidth().overline().underline().padding(horizontal = AmySpace.gutter, vertical = 6.dp)) {
                CapsTabs(listOf("" to "All rooms") + Studio.ROOMS, room, { room = it })
                AmySelect("Style", style, listOf("" to "All styles") + Studio.LOOK_STYLES.map { it to it }, { style = it }, inline = true, modifier = Modifier.padding(bottom = 10.dp))
            }
        }
        val list = looks.value
        when {
            looks.load is com.amy.app.ui.components.Load.Failed -> item("error") {
                ErrorText((looks.load as com.amy.app.ui.components.Load.Failed).message, Modifier.padding(AmySpace.gutter))
            }
            list == null -> item("loading") { Loading() }
            list.isEmpty() -> item("empty") {
                Column(Modifier.padding(AmySpace.gutter), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Paragraph("No room matches these filters yet.")
                    LineLink("See all rooms", { room = ""; style = "" })
                }
            }
            else -> list.forEachIndexed { i, l ->
                item(l.id) {
                    val mood = Studio.lookMood(l.id)
                    val on = l.id in saved
                    Column(
                        Modifier.fillMaxWidth().padding(horizontal = AmySpace.gutter).padding(top = 32.dp).clickable { nav.go("discover/${l.id}") },
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Box(Modifier.fillMaxWidth().height((HEIGHTS[i % HEIGHTS.size] * 0.75f).dp)) {
                            Photo(l.imageUrls.firstOrNull(), Modifier.fillMaxSize(), fallbackMood = mood, credit = if (l.imageUrls.isEmpty()) "Photograph" else null)
                            Text(
                                if (on) "♥ Saved" else "Save",
                                Modifier.align(Alignment.TopEnd).padding(14.dp).background(AmyColors.Bone.copy(alpha = 0.9f))
                                    .clickable {
                                        if (state != AuthState.Ready) { nav.go("login"); return@clickable }
                                        saved = if (on) saved - l.id else saved + l.id
                                        scope.launch {
                                            runCatching { if (on) Network.api.removeFavorite("design", l.id) else Network.api.addFavorite("design", l.id) }
                                                .onFailure { saved = if (on) saved + l.id else saved - l.id }
                                        }
                                    }.padding(horizontal = 14.dp, vertical = 8.dp),
                                style = AmyType.caps(10.sp),
                            )
                        }
                        Caps(lookTag(l), color = AmyColors.TextMuted, size = 9.sp)
                        Text(l.title, style = AmyType.display(26.sp))
                        l.author?.let { Muted("Composed by ${it.name}", size = 13.sp) }
                    }
                }
            }
        }
        item("wall-end") { Spacer(Modifier.height(56.dp)) }
    }
}

// Where the numbered dots sit on the photo (left %, top %).
private val DOTS = listOf(58 to 52, 44 to 70, 74 to 22, 20 to 58, 32 to 34, 84 to 66)

@Composable
fun LookScreen(id: String) {
    val nav = LocalNav.current
    val scope = rememberCoroutineScope()
    val state by Session.state.collectAsState()
    val user by Session.user.collectAsState()
    val loader = rememberLoader(id) { Network.api.look(id) }
    var excluded by remember(id) { mutableStateOf(setOf<String>()) }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<Pair<Boolean, String>?>(null) }
    var choosing by remember { mutableStateOf(false) }
    var projects by remember { mutableStateOf<List<Project>?>(null) }
    val isClient = state != AuthState.Ready || user?.role == "client"

    val look = loader.value
    if (look == null) {
        AmyPage(current = "discover") {
            item("state") {
                if (loader.load is com.amy.app.ui.components.Load.Failed) {
                    Column(Modifier.padding(AmySpace.gutter).padding(vertical = 80.dp), verticalArrangement = Arrangement.spacedBy(20.dp)) {
                        DisplayTitle("This room is", "not here", size = 44.sp)
                        LineLink("Back to Discover", { nav.go("discover") })
                    }
                } else Loading()
            }
        }
        return
    }
    val mood = Studio.lookMood(id)
    val pieces = look.products.mapNotNull { Studio.product(it) }
    val included = pieces.filter { it.id !in excluded }
    val total = included.sumOf { it.priceCents }
    val currency = pieces.firstOrNull()?.currency ?: "TND"
    val words = look.title.split(" ")
    val cut = maxOf(1, (words.size + 1) / 2 - 1)
    val text = look.description
    val end = text.indexOf(". ")
    val lead = if (end > 0) text.substring(0, end + 1) else text
    val more = if (end > 0) text.substring(end + 2) else ""

    fun needLogin(): Boolean {
        if (state == AuthState.Ready) return false
        nav.go("login"); return true
    }

    AmyPage(current = "discover", chrome = Chrome.Overlay) {
        item("hero") {
            BoxWithConstraints(Modifier.fillMaxWidth().height(620.dp).mood(mood)) {
                Photo(look.imageUrls.firstOrNull(), Modifier.fillMaxSize(), fallbackMood = mood)
                pieces.take(DOTS.size).forEachIndexed { i, _ ->
                    val (left, top) = DOTS[i]
                    Box(
                        Modifier.offset(maxWidth * (left / 100f) - 15.dp, maxHeight * (top / 100f) - 15.dp).size(30.dp).clip(CircleShape)
                            .background(AmyColors.Bone.copy(alpha = 0.92f)),
                        contentAlignment = Alignment.Center,
                    ) { Text("${i + 1}", style = AmyType.display(14.sp)) }
                }
                Column(Modifier.align(Alignment.BottomStart).padding(AmySpace.gutter).padding(bottom = 20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Caps("← Discover · ${lookTag(look)}", Modifier.clickable { nav.go("discover") }, color = AmyColors.Bone)
                    Text(withItalic(words.take(cut).joinToString(" "), words.drop(cut).joinToString(" "), newLine = true), style = AmyType.display(54.sp).copy(color = AmyColors.Bone))
                }
            }
        }
        item("story") {
            Column(Modifier.padding(horizontal = AmySpace.gutter, vertical = 48.dp), verticalArrangement = Arrangement.spacedBy(20.dp)) {
                Caps("The story", color = AmyColors.TextMuted)
                Text(lead, style = AmyType.display(26.sp).copy(lineHeight = 34.sp))
                if (more.isNotEmpty()) Paragraph(more)
                look.author?.let { a ->
                    Row(
                        Modifier.fillMaxWidth().overline().padding(top = 20.dp).clickable { nav.go(if (a.role == "designer") "designers/${a.id}" else "designers") },
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        Box(Modifier.size(56.dp).clip(CircleShape).mood(if (mood == "linen") "stone" else "linen"))
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(a.name, style = AmyType.display(22.sp))
                            Caps("Book a consultation", size = 9.sp)
                        }
                    }
                }
            }
        }
        item("room") {
            Column(Modifier.padding(horizontal = AmySpace.gutter).padding(bottom = 64.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(Modifier.fillMaxWidth().underline(AmyColors.Ink).padding(bottom = 16.dp), verticalAlignment = Alignment.Bottom) {
                    DisplayTitle("In this", "room", size = 38.sp, modifier = Modifier.weight(1f))
                    Caps("${pieces.size} ${if (pieces.size == 1) "piece" else "pieces"}", color = AmyColors.TextMuted)
                }
                if (pieces.isEmpty()) Muted("The pieces of this room are not in the shop any more.", Modifier.padding(vertical = 20.dp))
                pieces.forEachIndexed { i, p ->
                    val out = p.id in excluded
                    Row(
                        Modifier.fillMaxWidth().underline().padding(vertical = 16.dp).then(if (out) Modifier.background(AmyColors.Bone.copy(alpha = 0.5f)) else Modifier),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        Text("${i + 1}", Modifier.width(22.dp), style = AmyType.display(22.sp, italic = true).copy(color = if (out) AmyColors.TextMuted else AmyColors.Ink))
                        Photo(p.imageUrls.firstOrNull(), Modifier.size(64.dp), fallbackMood = moodFor(p.id))
                        Column(Modifier.weight(1f).clickable { nav.go("shop/${p.id}") }, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(p.name, style = AmyType.display(18.sp).copy(color = if (out) AmyColors.TextMuted else AmyColors.Ink))
                            Text(price(p.priceCents, p.currency), style = AmyType.body.copy(fontSize = 13.sp))
                            if (p.stock < 1) Caps("Sold out", color = AmyColors.Danger, size = 9.sp)
                        }
                        AmyCheck(!out, { excluded = if (out) excluded - p.id else excluded + p.id }, "Include")
                    }
                }
                Row(Modifier.fillMaxWidth().padding(vertical = 24.dp), verticalAlignment = Alignment.CenterVertically) {
                    Caps("The look, complete", Modifier.weight(1f))
                    Text(price(total, currency), style = AmyType.display(30.sp))
                }
                message?.let { (ok, t) -> Text(t, Modifier.padding(bottom = 14.dp), style = AmyType.body.copy(fontSize = 14.sp, color = if (ok) AmyColors.Success else AmyColors.Danger)) }
                if (isClient) {
                    AmyButton("Add the look to bag", {
                        if (needLogin() || included.isEmpty()) return@AmyButton
                        busy = true; message = null
                        scope.launch {
                            val soldOut = mutableListOf<String>()
                            try {
                                for (p in included) {
                                    if (p.stock < 1) soldOut += p.name else Session.setCart(Network.api.addToCart(com.amy.app.data.AddToCart(p.id, 1)))
                                }
                                if (soldOut.isNotEmpty()) message = true to "Added to your bag — except ${soldOut.joinToString(", ")} (sold out)."
                                else nav.go("cart")
                            } catch (e: Exception) {
                                message = false to friendlyMessage(e)
                            } finally { busy = false }
                        }
                    }, Modifier.fillMaxWidth(), enabled = !busy && included.isNotEmpty())
                    Spacer(Modifier.height(10.dp))
                    AmyButton("Add to a project", {
                        if (needLogin()) return@AmyButton
                        choosing = !choosing
                        if (projects == null) scope.launch { projects = runCatching { Network.api.projects() }.getOrDefault(emptyList()) }
                    }, Modifier.fillMaxWidth(), kind = ButtonKind.Ghost, enabled = !busy && included.isNotEmpty())
                    if (choosing) {
                        Column(Modifier.fillMaxWidth().padding(top = 16.dp).ruled().padding(18.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Caps("Choose a project", color = AmyColors.TextMuted)
                            val list = projects
                            if (list == null) Muted("Loading your projects…")
                            else {
                                list.forEach { pr ->
                                    ChooserRow(pr.name, "Add here →", italic = false) {
                                        busy = true; message = null
                                        scope.launch {
                                            try {
                                                Studio.addPiecesToBoard(pr.id, included.map { it.id })
                                                choosing = false
                                                message = true to "Added to “${pr.name}”."
                                            } catch (e: Exception) { message = false to friendlyMessage(e) } finally { busy = false }
                                        }
                                    }
                                }
                                ChooserRow("A new project", "Start →", italic = true) { nav.go("studio/new?look=${look.id}") }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ChooserRow(name: String, action: String, italic: Boolean, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().underline().clickable(onClick = onClick).padding(vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(name, Modifier.weight(1f), style = AmyType.display(20.sp, italic = italic))
        Caps(action, size = 9.sp)
    }
}

// ── Favorites ("Kept close") ──────────────────────────────────────────────────

@Composable
fun FavoritesScreen() {
    val nav = LocalNav.current
    val scope = rememberCoroutineScope()
    val loader = rememberLoader { Network.api.favorites() }
    var removed by remember { mutableStateOf(setOf<String>()) }
    var tab by remember { mutableStateOf("product") }
    var message by remember { mutableStateOf<Pair<Boolean, String>?>(null) }
    var busy by remember { mutableStateOf<String?>(null) }

    AmyPage(current = "favorites") {
        item("menu") { MyAmyMenu("favorites") }
        val all = loader.value?.filter { it.id !in removed }
        item("head") {
            Column(Modifier.padding(horizontal = AmySpace.gutter).padding(top = 40.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                DisplayTitle("Kept", "close", size = 48.sp)
                CapsTabs(
                    listOf("product" to "Pieces", "design" to "Rooms", "designer" to "Designers").map { (k, label) -> k to "$label · ${all?.count { it.targetType == k } ?: 0}" },
                    tab, { tab = it },
                )
                message?.let { (ok, t) ->
                    Row {
                        Text(t + " ", style = AmyType.body.copy(fontSize = 14.sp, color = if (ok) AmyColors.Success else AmyColors.Danger))
                        if (ok) Text("View my bag", Modifier.clickable { nav.go("cart") }.underline(AmyColors.Ink), style = AmyType.body.copy(fontSize = 14.sp))
                    }
                }
            }
        }
        if (all == null) {
            item("state") {
                if (loader.load is com.amy.app.ui.components.Load.Failed) ErrorText((loader.load as com.amy.app.ui.components.Load.Failed).message, Modifier.padding(AmySpace.gutter))
                else Loading()
            }
            return@AmyPage
        }
        val shown = all.filter { it.targetType == tab }
        if (shown.isEmpty()) {
            item("empty") {
                Column(Modifier.padding(AmySpace.gutter).padding(vertical = 24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Paragraph("Nothing kept here yet. Tap “Save to favorites” on anything you like.")
                    when (tab) {
                        "designer" -> LineLink("Meet the designers", { nav.go("designers") })
                        "design" -> LineLink("Discover rooms", { nav.go("discover") })
                        else -> LineLink("Explore the collections", { nav.go("shop") })
                    }
                }
            }
        }
        shown.forEach { f ->
            item(f.id) {
                FavoriteCard(f, busy == f.id,
                    onRemove = {
                        removed = removed + f.id
                        scope.launch {
                            runCatching { Network.api.removeFavorite(f.targetType, f.targetId) }
                                .onFailure { removed = removed - f.id; message = false to friendlyMessage(it) }
                        }
                    },
                    onBag = {
                        busy = f.id; message = null
                        scope.launch {
                            runCatching { Session.setCart(Network.api.addToCart(com.amy.app.data.AddToCart(f.targetId, 1))) }
                                .onSuccess { message = true to "${f.item?.name} was added to your bag." }
                                .onFailure { message = false to friendlyMessage(it) }
                            busy = null
                        }
                    })
            }
        }
        item("end") { Spacer(Modifier.height(56.dp)) }
    }
}

@Composable
private fun FavoriteCard(f: Favorite, adding: Boolean, onRemove: () -> Unit, onBag: () -> Unit) {
    val nav = LocalNav.current
    val mood = moodFor(f.targetId)
    val item = f.item
    Column(Modifier.fillMaxWidth().padding(horizontal = AmySpace.gutter).padding(top = 32.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        val round = f.targetType == "designer"
        Box(if (round) Modifier.size(200.dp).clip(CircleShape) else Modifier.fillMaxWidth().height(360.dp)) {
            Photo(item?.imageUrls?.firstOrNull() ?: item?.avatarUrl, Modifier.fillMaxSize().clickable {
                nav.go(when (f.targetType) { "product" -> "shop/${f.targetId}"; "design" -> "discover/${f.targetId}"; else -> "designers/${f.targetId}" })
            }, fallbackMood = mood)
            Text(
                "♥", Modifier.align(if (round) Alignment.BottomEnd else Alignment.TopEnd).padding(12.dp).size(36.dp).clip(CircleShape)
                    .background(AmyColors.Bone).clickable(onClick = onRemove).padding(top = 6.dp),
                style = AmyType.body.copy(fontSize = 17.sp, textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                    color = if (isDarkMood(mood)) AmyColors.Ink else AmyColors.Ink),
            )
        }
        when (f.targetType) {
            "product" -> {
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(item?.name ?: "A removed piece", Modifier.weight(1f).clickable { nav.go("shop/${f.targetId}") }, style = AmyType.display(22.sp))
                    Text(price(item?.priceCents, item?.currency ?: "TND"), style = AmyType.body.copy(fontSize = 14.sp))
                }
                if (item?.status != "active") Text("No longer available", style = AmyType.body.copy(fontSize = 13.sp, color = AmyColors.Danger))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    AmyButton(if (adding) "Adding…" else "Add to bag", onBag, small = true, kind = ButtonKind.Ghost, enabled = !adding && item?.status == "active")
                    AmyButton("To a project", { nav.go("studio") }, small = true, kind = ButtonKind.Ghost)
                }
            }
            "design" -> {
                Text(item?.title ?: "A removed room", Modifier.clickable { nav.go("discover/${f.targetId}") }, style = AmyType.display(22.sp))
                AmyButton("Discover more rooms", { nav.go("discover") }, small = true, kind = ButtonKind.Ghost)
            }
            else -> {
                Text(item?.name ?: "A designer", Modifier.clickable { nav.go("designers/${f.targetId}") }, style = AmyType.display(22.sp))
                item?.designerProfile?.city?.let { Muted(it, size = 13.sp) }
                AmyButton("Book a consultation", { nav.go("designers/${f.targetId}") }, small = true, kind = ButtonKind.Ghost)
            }
        }
    }
}
