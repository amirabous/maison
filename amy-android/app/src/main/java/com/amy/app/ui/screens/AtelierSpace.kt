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
import com.amy.app.data.Dimensions
import com.amy.app.data.ItemUpdate
import com.amy.app.data.MyPiece
import com.amy.app.data.Network
import com.amy.app.data.OrderItem
import com.amy.app.data.PieceInput
import com.amy.app.data.PieceStatus
import com.amy.app.data.Sale
import com.amy.app.data.Session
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
import com.amy.app.ui.components.Photo
import com.amy.app.ui.components.PhotoList
import com.amy.app.ui.components.SpaceLink
import com.amy.app.ui.components.SpaceShell
import com.amy.app.ui.components.greeting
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
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

// The atelier space: overview, pieces, one piece, orders, one order, atelier profile.

private val TUNIS = ZoneId.of("Africa/Tunis")
private fun at(iso: String?, pattern: String) = parseInstant(iso)?.atZone(TUNIS)?.format(DateTimeFormatter.ofPattern(pattern, Locale.ENGLISH)) ?: ""

fun atelierLinks(toPrepare: Int = 0) = listOf(
    SpaceLink("atelier", "Overview"),
    SpaceLink("atelier/pieces", "Pieces"),
    SpaceLink("atelier/orders", "Orders", toPrepare),
    SpaceLink("atelier/profile", "Atelier profile"),
)

private fun countToPrepare(sales: List<Sale>) = sales.filter { it.orderStatus == "paid" }.sumOf { s -> s.items.count { it.status == "pending" } }

private data class SaleRow(val sale: Sale, val item: OrderItem, val client: String)
private fun saleRows(sales: List<Sale>) = sales.flatMap { s -> s.items.map { SaleRow(s, it, shortName(s.customer?.name)) } }

/** "Camille Rousseau" → "Camille R." */
private fun shortName(name: String?): String {
    val parts = (name ?: "A client").split(" ")
    return if (parts.size > 1 && parts[1].isNotEmpty()) "${parts[0]} ${parts[1][0]}." else parts[0]
}

private val ITEM_LABELS = mapOf(
    "pending" to ("Confirmed — to prepare" to "gold"), "shipped" to ("Shipped" to "wait"),
    "delivered" to ("Delivered" to "ok"), "cancelled" to ("Cancelled" to "off"),
)
private fun itemBadge(status: String) = ITEM_LABELS[status] ?: (status to "wait")
private fun pieceStatus(p: MyPiece) = if (p.status == "active") "Published" else if (p.status == "hidden") "Hidden by Amy" else "Draft"
private fun stockText(stock: Int) = "$stock" + if (stock == 0) " — sold out" else if (stock <= 2) " — low" else ""

@Composable
private fun rememberToPrepare(): Int = rememberLoader { Network.api.sales().items }.value?.let { countToPrepare(it) } ?: 0

@Composable
private fun PieceRow(p: MyPiece, category: String, showStyle: Boolean = false) {
    val nav = LocalNav.current
    ListRow(
        Modifier.clickable { nav.go("atelier/pieces/${p.id}") },
        left = { Photo(p.imageUrls.firstOrNull(), Modifier.size(56.dp), fallbackMood = moodFor(p.id, p.color)) },
        right = { Text("Edit", style = AmyType.body.copy(fontSize = 13.sp, textDecoration = androidx.compose.ui.text.style.TextDecoration.Underline)) },
    ) {
        Text(p.name, style = AmyType.display(18.sp))
        Muted(listOf(category, if (showStyle) p.style ?: "" else "", price(p.priceCents, p.currency)).filter { it.isNotBlank() }.joinToString(" · "), size = 12.sp)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Stock ${stockText(p.stock)}", style = AmyType.body.copy(fontSize = 12.sp, color = if (p.stock <= 2) AmyColors.Danger else AmyColors.TextBody))
            Badge(pieceStatus(p), if (p.status == "active") "ok" else if (p.status == "hidden" && showStyle) "bad" else "off")
        }
    }
}

@Composable
private fun SaleRowView(r: SaleRow, action: (@Composable () -> Unit)? = null) {
    val nav = LocalNav.current
    val (label, tone) = itemBadge(r.item.status)
    ListRow(Modifier.clickable { nav.go("atelier/orders/${r.sale.orderId}") }, right = { action?.invoke() }) {
        Row { Text(r.sale.number, Modifier.weight(1f), style = AmyType.body.copy(fontSize = 13.sp)); Muted(at(r.sale.createdAt, "d MMM"), size = 12.sp) }
        Text(r.item.name, style = AmyType.display(18.sp))
        Muted("${r.client} · Qty ${r.item.quantity} · ${price(r.item.priceCents * r.item.quantity)}", size = 12.sp)
        Badge(label, tone)
    }
}

@Composable
fun AtelierDashScreen() {
    val nav = LocalNav.current
    val scope = rememberCoroutineScope()
    val user by Session.user.collectAsState()
    var sales by remember { mutableStateOf<List<Sale>?>(null) }
    var pieces by remember { mutableStateOf<List<MyPiece>>(emptyList()) }
    val categories = rememberLoader { Network.api.categories() }
    var error by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(Unit) {
        try { sales = Network.api.sales().items; pieces = Network.api.myPieces().items } catch (e: Exception) { error = friendlyMessage(e); if (sales == null) sales = emptyList() }
    }
    val all = sales ?: emptyList()
    val loading = sales == null
    val open = saleRows(all.filter { it.orderStatus == "paid" }).filter { it.item.status == "pending" || it.item.status == "shipped" }
    val today = LocalDate.now(TUNIS)
    val thisMonth = saleRows(all).filter {
        val d = parseInstant(it.sale.createdAt)?.atZone(TUNIS)?.toLocalDate()
        it.item.status != "cancelled" && d != null && d.month == today.month && d.year == today.year
    }
    val sold = thisMonth.sumOf { it.item.priceCents * it.item.quantity }
    val count = thisMonth.sumOf { it.item.quantity }
    val toPrepare = countToPrepare(all)
    val published = pieces.count { it.status == "active" }
    val drafts = pieces.count { it.status == "archived" }
    val profile = user?.atelierProfile
    val shopName = profile?.shopName?.ifBlank { null } ?: user?.name ?: ""
    fun categoryName(id: String) = categories.value?.firstOrNull { it.id == id }?.name ?: ""

    SpaceShell("Atelier", atelierLinks(toPrepare), "atelier") {
        spaceBlock("head") {
            Caps(todayLabel(), color = AmyColors.TextMuted)
            Text(withItalic("${greeting()},", shopName, newLine = true), style = AmyType.display(40.sp))
            AmyButton("Add a piece", { nav.go("atelier/pieces/new") }, small = true)
            NoticeLine(error?.let { false to it })
            Kpis(listOf(
                Kpi("Sales — ${today.format(DateTimeFormatter.ofPattern("MMMM", Locale.ENGLISH))}", price(sold), "$count ${if (count == 1) "piece" else "pieces"}"),
                Kpi("To prepare", toPrepare.toString(), if (toPrepare > 0) "Ship them soon" else "All shipped", toPrepare > 0),
                Kpi("Published", published.toString(), if (drafts > 0) "$drafts hidden from the shop" else "Every piece is online"),
                Kpi("Rating", if ((profile?.ratingCount ?: 0) > 0) "%.1f".format(profile!!.ratingAvg) else "—", "${profile?.ratingCount ?: 0} verified reviews"),
            ))
        }
        spaceBlock("prepare", 0.dp) {
            Head("To", "prepare", "All orders") { nav.go("atelier/orders") }
            if (open.isEmpty()) Muted(if (loading) "Loading…" else "Nothing to prepare. New orders appear here as soon as they are paid.", Modifier.padding(vertical = 12.dp))
            open.forEach { r ->
                SaleRowView(r) {
                    Text(
                        if (r.item.status == "pending") "Mark shipped" else "Mark delivered",
                        Modifier.clickable(enabled = busy != r.item.id) {
                            busy = r.item.id; error = null
                            scope.launch {
                                try {
                                    Network.api.updateItem(r.sale.orderId, r.item.id, ItemUpdate(if (r.item.status == "pending") "shipped" else "delivered"))
                                    sales = Network.api.sales().items
                                } catch (e: Exception) { error = friendlyMessage(e) } finally { busy = null }
                            }
                        },
                        style = AmyType.body.copy(fontSize = 13.sp, textDecoration = androidx.compose.ui.text.style.TextDecoration.Underline),
                    )
                }
            }
        }
        spaceBlock("collection", 0.dp) {
            Head("The", "collection", "All pieces") { nav.go("atelier/pieces") }
            if (pieces.isEmpty()) Muted(if (loading) "Loading…" else "Your collection is empty. Add your first piece.", Modifier.padding(vertical = 12.dp))
            pieces.take(6).forEach { PieceRow(it, categoryName(it.category)) }
        }
    }
}

@Composable
private fun Head(plain: String, italic: String, link: String, onLink: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(top = 24.dp, bottom = 4.dp), verticalAlignment = Alignment.Bottom) {
        Text(withItalic("$plain ", italic), Modifier.weight(1f), style = AmyType.display(28.sp))
        Text(link, Modifier.clickable(onClick = onLink).padding(4.dp), style = AmyType.body.copy(fontSize = 13.sp, textDecoration = androidx.compose.ui.text.style.TextDecoration.Underline))
    }
}

@Composable
fun PiecesScreen() {
    val nav = LocalNav.current
    val pieces = rememberLoader { Network.api.myPieces().items }
    val categories = rememberLoader { Network.api.categories() }
    val toPrepare = rememberToPrepare()
    var filter by remember { mutableStateOf("all") }
    val all = pieces.value ?: emptyList()
    val shown = when (filter) { "active" -> all.filter { it.status == "active" }; "archived" -> all.filter { it.status != "active" }; else -> all }

    SpaceShell("Atelier", atelierLinks(toPrepare), "atelier/pieces") {
        spaceBlock("head") {
            DisplayTitle("Your", "pieces", size = 40.sp)
            AmyButton("Add a piece", { nav.go("atelier/pieces/new") }, small = true)
            CapsTabs(listOf("all" to "All ${all.size}", "active" to "Published ${all.count { it.status == "active" }}", "archived" to "Drafts & hidden ${all.count { it.status != "active" }}"), filter, { filter = it })
            (pieces.load as? com.amy.app.ui.components.Load.Failed)?.let { NoticeLine(false to it.message) }
        }
        spaceBlock("list", 0.dp) {
            when {
                pieces.value == null -> if (pieces.load is com.amy.app.ui.components.Load.Loading) Muted("Loading…")
                shown.isEmpty() -> Muted(if (all.isNotEmpty()) "Nothing in this list." else "Your collection is empty. Add your first piece — it appears in the shop as soon as you publish it.")
                else -> shown.forEach { p -> PieceRow(p, categories.value?.firstOrNull { it.id == p.category }?.name ?: "", showStyle = true) }
            }
        }
    }
}

@Composable
fun PieceEditScreen(id: String) {
    val nav = LocalNav.current
    val scope = rememberCoroutineScope()
    val isNew = id == "new"
    val categories = rememberLoader { Network.api.categories() }
    val toPrepare = rememberToPrepare()
    var piece by remember(id) { mutableStateOf<MyPiece?>(null) }
    var notFound by remember(id) { mutableStateOf(false) }
    var name by remember(id) { mutableStateOf("") }
    var category by remember(id) { mutableStateOf("") }
    var style by remember(id) { mutableStateOf("") }
    var material by remember(id) { mutableStateOf("") }
    var color by remember(id) { mutableStateOf("") }
    var description by remember(id) { mutableStateOf("") }
    var priceText by remember(id) { mutableStateOf("") }
    var stock by remember(id) { mutableStateOf("1") }
    var width by remember(id) { mutableStateOf("") }
    var depth by remember(id) { mutableStateOf("") }
    var height by remember(id) { mutableStateOf("") }
    var status by remember(id) { mutableStateOf("active") }
    var photos by remember(id) { mutableStateOf(listOf<String>()) }
    var uploading by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<Pair<Boolean, String>?>(null) }
    var tried by remember { mutableStateOf(false) }

    LaunchedEffect(id) {
        if (isNew) return@LaunchedEffect
        try {
            val p = Network.api.myPieces().items.firstOrNull { it.id == id }
            if (p == null) { notFound = true; return@LaunchedEffect }
            piece = p; photos = p.imageUrls
            fun n(v: Double?) = v?.let { if (it % 1.0 == 0.0) it.toLong().toString() else it.toString() } ?: ""
            name = p.name; category = p.category; style = p.style ?: ""; material = p.material ?: ""; color = p.color ?: ""
            description = p.description; priceText = n(p.priceCents / 100.0); stock = p.stock.toString()
            width = n(p.dimensionsCm?.width); depth = n(p.dimensionsCm?.depth); height = n(p.dimensionsCm?.height)
            status = if (p.status == "active") "active" else "archived"
        } catch (e: Exception) { message = false to friendlyMessage(e) }
    }
    val number = Regex("^\\d+([.,]\\d+)?$")
    fun num(s: String) = s.takeIf { it.isNotBlank() }?.replace(",", ".")?.toDoubleOrNull()
    val nameOk = name.trim().length >= 2
    val priceOk = number.matches(priceText)
    val stockOk = Regex("^\\d+$").matches(stock)
    val dimsOk = listOf(width, depth, height).all { it.isBlank() || number.matches(it) }

    fun save() {
        tried = true
        if (!nameOk || category.isEmpty() || !priceOk || !stockOk || !dimsOk) {
            message = false to "Please fill in the name, the category, the price and the stock."; return
        }
        val dims = Dimensions(num(width), num(height), num(depth)).takeIf { it.width != null || it.height != null || it.depth != null }
        val input = PieceInput(category, name.trim(), description.trim(), Math.round(num(priceText)!! * 100), stock.toInt(),
            style.ifEmpty { null }, material.ifEmpty { null }, color.ifEmpty { null }, dims ?: Dimensions(), status, photos)
        busy = true; message = null
        scope.launch {
            try {
                if (isNew) {
                    var created = Network.api.createPiece(input.copy(status = null))
                    if (status == "archived") created = Network.api.setPieceStatus(created.id, PieceStatus("archived"))
                    nav.replace("atelier/pieces/${created.id}")
                } else {
                    piece = Network.api.updatePiece(id, input)
                    message = true to "Saved."
                }
            } catch (e: Exception) { message = false to friendlyMessage(e) } finally { busy = false }
        }
    }

    SpaceShell("Atelier", atelierLinks(toPrepare), "atelier/pieces") {
        spaceBlock("head") {
            Text("← All pieces", Modifier.clickable { nav.go("atelier/pieces") }, style = AmyType.body.copy(fontSize = 13.sp, color = AmyColors.TextMuted))
            if (notFound) { Muted("This piece is not in your collection."); return@spaceBlock }
            val p = piece
            Caps(if (p != null) "${pieceStatus(p)} · last edited ${at(p.updatedAt, "d MMM")}" else "New piece", color = AmyColors.TextMuted)
            val words = (p?.name ?: "A new piece").split(" ")
            DisplayTitle(words.first(), words.drop(1).joinToString(" "), size = 40.sp)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                if (p?.status == "active") AmyButton("Preview", { nav.go("shop/${p.id}") }, small = true, kind = ButtonKind.Ghost)
                AmyButton(if (busy) "Saving…" else if (uploading) "Sending photos…" else "Save", { save() }, small = true, enabled = !busy && !uploading)
            }
            NoticeLine(message)
            if (p?.status == "hidden") NoticeLine(false to "The Amy team has hidden this piece from the shop. Contact us to know why.")
        }
        if (notFound) return@SpaceShell
        spaceBlock("photos") {
            FormSection("Photographs", "Clear photos on a plain background sell best. The original files are kept as they are. Press Save after adding them.") {
                PhotoList(photos, { photos = it }, 10, onBusy = { uploading = it }, onError = { message = false to it })
            }
        }
        spaceBlock("piece") {
            FormSection("The piece") {
                AmyField("Name", name, { name = it.take(150) }, error = if (tried && !nameOk) "Please name the piece" else null)
                AmySelect("Category", category, listOf("" to "Choose…") + (categories.value ?: emptyList()).map { it.id to it.name }, { category = it })
                if (tried && category.isEmpty()) Text("Please choose a category", style = AmyType.body.copy(fontSize = 12.sp, color = AmyColors.Danger))
                AmySelect("Style", style, listOf("" to "—") + STYLES.map { it to it }, { style = it })
                AmySelect("Tone", color, listOf("" to "—") + TONES.map { it.first to it.first }, { color = it })
                AmyField("Description", description, { description = it.take(5000) }, multiline = true)
            }
        }
        spaceBlock("price") {
            FormSection("Price & stock") {
                AmyField("Price (TND)", priceText, { priceText = it }, keyboard = androidx.compose.ui.text.input.KeyboardType.Decimal, error = if (tried && !priceOk) "A number, e.g. 2480" else null)
                AmyField("In stock", stock, { stock = it }, keyboard = androidx.compose.ui.text.input.KeyboardType.Number, error = if (tried && !stockOk) "A whole number" else null)
            }
        }
        spaceBlock("dims") {
            FormSection("Dimensions & materials") {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    AmyField("Width (cm)", width, { width = it }, Modifier.weight(1f), keyboard = androidx.compose.ui.text.input.KeyboardType.Decimal)
                    AmyField("Depth (cm)", depth, { depth = it }, Modifier.weight(1f), keyboard = androidx.compose.ui.text.input.KeyboardType.Decimal)
                    AmyField("Height (cm)", height, { height = it }, Modifier.weight(1f), keyboard = androidx.compose.ui.text.input.KeyboardType.Decimal)
                }
                AmySelect("Main material", material, listOf("" to "—") + MATERIALS.map { it to it }, { material = it })
            }
        }
        spaceBlock("status") {
            FormSection("Status", "A draft stays hidden from the shop until you publish it.") {
                ChoiceChips(listOf("Draft", "Published"), { (it == "Published") == (status == "active") }) { status = if (it == "Published") "active" else "archived" }
                AmyButton(if (busy) "Saving…" else if (uploading) "Sending photos…" else "Save", { save() }, small = true, enabled = !busy && !uploading)
            }
        }
    }
}

@Composable
fun AtelierOrdersScreen() {
    val sales = rememberLoader { Network.api.sales().items }
    var tab by remember { mutableStateOf("pending") }
    val all = saleRows(sales.value ?: emptyList())
    val labels = mapOf("pending" to "To prepare", "shipped" to "Shipped", "delivered" to "Delivered", "cancelled" to "Cancelled")
    SpaceShell("Atelier", atelierLinks(countToPrepare(sales.value ?: emptyList())), "atelier/orders") {
        spaceBlock("head") {
            DisplayTitle("Your", "orders", size = 40.sp)
            CapsTabs(labels.map { (k, v) -> k to "$v · ${all.count { it.item.status == k }}" }, tab, { tab = it })
            (sales.load as? com.amy.app.ui.components.Load.Failed)?.let { NoticeLine(false to it.message) }
        }
        spaceBlock("rows", 0.dp) {
            val rows = all.filter { it.item.status == tab }
            when {
                sales.value == null -> if (sales.load is com.amy.app.ui.components.Load.Loading) Muted("Loading…")
                rows.isEmpty() -> Muted("Nothing here yet.")
                else -> rows.forEach { r -> SaleRowView(r) { Text("Open", style = AmyType.body.copy(fontSize = 13.sp, textDecoration = androidx.compose.ui.text.style.TextDecoration.Underline)) } }
            }
        }
    }
}

@Composable
fun SaleScreen(orderId: String) {
    val nav = LocalNav.current
    val scope = rememberCoroutineScope()
    val loader = rememberLoader(orderId) { Network.api.sales().items }
    var carrier by remember { mutableStateOf("") }
    var tracking by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<Pair<Boolean, String>?>(null) }
    val sale = loader.value?.firstOrNull { it.orderId == orderId }
    val live = sale?.items?.filter { it.status != "cancelled" } ?: emptyList()
    val stage = if (live.isEmpty()) -1 else live.minOf { mapOf("pending" to 0, "shipped" to 1, "delivered" to 2)[it.status] ?: 0 }
    val total = sale?.items?.sumOf { it.priceCents * it.quantity } ?: 0L

    fun move(status: String, done: String) {
        val items = sale?.items?.filter { it.status == if (status == "shipped") "pending" else "shipped" } ?: return
        if (items.isEmpty()) return
        busy = true; message = null
        scope.launch {
            try {
                for (item in items) Network.api.updateItem(orderId, item.id,
                    if (status == "shipped") ItemUpdate(status, carrier.trim().ifEmpty { null }, tracking.trim().ifEmpty { null }) else ItemUpdate(status))
                loader.reload()
                message = true to done
            } catch (e: Exception) { message = false to friendlyMessage(e) } finally { busy = false }
        }
    }

    SpaceShell("Atelier", atelierLinks(countToPrepare(loader.value ?: emptyList())), "atelier/orders") {
        spaceBlock("head") {
            Text("← All orders", Modifier.clickable { nav.go("atelier/orders") }, style = AmyType.body.copy(fontSize = 13.sp, color = AmyColors.TextMuted))
            if (sale == null) {
                Muted(if (loader.value == null) "Loading…" else "This order does not contain any of your pieces.")
                return@spaceBlock
            }
            Caps("Placed ${at(sale.createdAt, "d MMMM yyyy, HH:mm")} · ${if (sale.orderStatus == "cancelled") "cancelled" else "paid"}", color = AmyColors.TextMuted)
            DisplayTitle("Order", sale.number, size = 36.sp)
            if (stage >= 0) Badge(listOf("To prepare", "Shipped", "Delivered")[stage], if (stage == 2) "ok" else "gold")
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                val firstAt = { key: (OrderItem) -> String? -> sale.items.mapNotNull(key).sorted().firstOrNull() }
                listOf(Triple("Confirmed", sale.createdAt, 0), Triple("Shipped", firstAt { it.shippedAt }, 1), Triple("Delivered", firstAt { it.deliveredAt }, 2)).forEach { (label, date, n) ->
                    val done = stage >= n
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Box(Modifier.fillMaxWidth().height(2.dp).background(if (done) AmyColors.Ink else AmyColors.Line))
                        Caps(label, color = if (done) AmyColors.Ink else AmyColors.TextMuted, size = 9.sp)
                        Muted(if (done && date != null) at(date, "d MMM") else "", size = 11.sp)
                    }
                }
            }
            NoticeLine(message)
        }
        if (sale == null) return@SpaceShell
        spaceBlock("items", 0.dp) {
            sale.items.forEach { item ->
                val (label, tone) = itemBadge(item.status)
                ListRow(left = { Photo(item.imageUrl, Modifier.size(64.dp), fallbackMood = moodFor(item.product)) },
                    right = { Text(price(item.priceCents * item.quantity), style = AmyType.display(18.sp)) }) {
                    Text(item.name, style = AmyType.display(18.sp))
                    Muted("Quantity ${item.quantity} · ${price(item.priceCents)} each", size = 12.sp)
                    Badge(label, tone)
                    if (item.trackingNumber != null || item.carrier != null) Muted("${item.carrier ?: ""} ${item.trackingNumber?.let { "· $it" } ?: ""}", size = 12.sp)
                }
            }
            Muted("If this order also contains pieces from other ateliers, you only see and ship your own; the client is told about each shipment separately.", Modifier.padding(vertical = 14.dp), size = 12.sp)
            // The workshop diary: one per piece. The atelier can post until the piece is delivered.
            sale.items.filter { it.status != "cancelled" }.forEach { item ->
                val open = sale.orderStatus == "paid" && item.status != "delivered"
                if (item.diary.isNotEmpty() || open) {
                    Card(Modifier.padding(bottom = 14.dp)) {
                        Text(withItalic("Workshop ", "diary"), style = AmyType.display(24.sp))
                        Muted(item.name, size = 13.sp)
                        com.amy.app.ui.components.Diary(item.diary)
                        if (open) DiaryForm(orderId, item) { loader.reload(); message = true to "Posted — the client has been told." }
                    }
                }
            }
            if (sale.items.any { it.status == "pending" }) {
                Card {
                    Text(withItalic("Mark as ", "shipped"), style = AmyType.display(24.sp))
                    AmyField("Carrier", carrier, { carrier = it }, placeholder = "Aramex, Rapid-Poste…")
                    AmyField("Tracking number", tracking, { tracking = it }, placeholder = "e.g. RP-88412-TN")
                    AmyButton(if (busy) "Saving…" else "Confirm shipment", { move("shipped", "Shipment confirmed — the client has been told.") }, small = true, enabled = !busy)
                }
            } else if (sale.items.any { it.status == "shipped" }) {
                Card {
                    Text(withItalic("On its ", "way"), style = AmyType.display(24.sp))
                    Muted("When the client has received it, mark it as delivered.", size = 13.sp)
                    AmyButton("Mark as delivered", { move("delivered", "Marked as delivered. The client can now review the piece.") }, small = true, enabled = !busy)
                }
            }
        }
        spaceBlock("facts") {
            val a = sale.shippingAddress
            Card {
                Fact("Client", shortName(sale.customer?.name))
                if (a != null) {
                    Fact("Deliver to", listOf(a.fullName, a.line1, a.line2 ?: "", listOf(a.postalCode ?: "", a.city).filter { it.isNotBlank() }.joinToString(" "), a.country).filter { it.isNotBlank() }.joinToString(", "))
                    Fact("Phone", a.phone)
                }
                Fact("Payment", if (sale.orderStatus == "cancelled") "Cancelled and refunded" else "Paid · ${price(total)}")
                Fact("Your payout", "${price(Math.round(total * 0.85))} after 15% commission")
                Muted("Payments are simulated in this first version.", size = 12.sp)
            }
        }
    }
}

/** "Post to the diary": a step, a few words and/or a photo of the piece in the workshop. */
@Composable
private fun DiaryForm(orderId: String, item: OrderItem, onPosted: () -> Unit) {
    val scope = rememberCoroutineScope()
    val context = androidx.compose.ui.platform.LocalContext.current
    var step by remember(item.id) { mutableStateOf("started") }
    var note by remember(item.id) { mutableStateOf("") }
    var photo by remember(item.id) { mutableStateOf<android.net.Uri?>(null) }
    var busy by remember(item.id) { mutableStateOf(false) }
    var error by remember(item.id) { mutableStateOf<String?>(null) }
    val picker = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.GetContent()
    ) { uri -> if (uri != null) photo = uri }
    val full = item.diary.size >= 20

    if (full) { Muted("The diary is full (20 entries).", size = 12.sp); return }
    com.amy.app.ui.components.AmySelect("Step", step, com.amy.app.ui.components.DIARY_STEPS, { step = it })
    AmyField("A few words (optional)", note, { note = it.take(500) }, placeholder = "The walnut is chosen, the first cuts are made…", multiline = true)
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        val chosen = photo
        if (chosen != null) {
            coil3.compose.AsyncImage(chosen, "Photo from the workshop", Modifier.size(56.dp), contentScale = androidx.compose.ui.layout.ContentScale.Crop)
            AmyButton("Remove photo", { photo = null }, small = true, kind = ButtonKind.Ghost, enabled = !busy)
        } else {
            AmyButton("Add a photo", { picker.launch("image/*") }, small = true, kind = ButtonKind.Ghost, enabled = !busy)
        }
    }
    error?.let { Text(it, style = AmyType.body.copy(fontSize = 14.sp, color = AmyColors.Danger)) }
    AmyButton(if (busy) "Posting…" else "Post to the diary", {
        if (note.isBlank() && photo == null) { error = "Add a photo or a few words."; return@AmyButton }
        busy = true; error = null
        scope.launch {
            try {
                val url = photo?.let { com.amy.app.data.Uploads.shrunkPhoto(context, it, "workshop").url }
                Network.api.postDiary(orderId, item.id, com.amy.app.data.DiaryInput(step, note.trim(), url))
                note = ""; photo = null
                onPosted()
            } catch (e: Exception) { error = friendlyMessage(e) } finally { busy = false }
        }
    }, small = true, enabled = !busy)
}

private val RETURNS = listOf("14 days, in-stock pieces only", "30 days, all pieces", "No returns on made-to-order pieces")

@Composable
fun AtelierProfileScreen() {
    val nav = LocalNav.current
    val scope = rememberCoroutineScope()
    val user by Session.user.collectAsState()
    val toPrepare = rememberToPrepare()
    val p = user?.atelierProfile
    var shopName by remember { mutableStateOf(p?.shopName ?: "") }
    var founded by remember { mutableStateOf(p?.foundedYear?.toString() ?: "") }
    var city by remember { mutableStateOf(p?.city ?: "") }
    var craftspeople by remember { mutableStateOf(p?.craftspeople?.toString() ?: "") }
    var description by remember { mutableStateOf(p?.description ?: "") }
    var shipsTo by remember { mutableStateOf(p?.shipsTo ?: "") }
    var returns by remember { mutableStateOf(p?.returnsPolicy ?: "") }
    var leadTime by remember { mutableStateOf(p?.leadTime ?: "") }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<Pair<Boolean, String>?>(null) }

    fun save() {
        if (shopName.trim().length < 2 || !Regex("^(\\d{4})?$").matches(founded) || !Regex("^\\d*$").matches(craftspeople)) {
            message = false to "Please check the name, the year (4 digits) and the number of craftspeople."; return
        }
        busy = true; message = null
        scope.launch {
            try {
                Session.updateMe(mapOf("atelierProfile" to buildJsonObject {
                    put("shopName", shopName.trim()); founded.toIntOrNull()?.let { put("foundedYear", it) }; put("city", city.trim())
                    craftspeople.toIntOrNull()?.let { put("craftspeople", it) }; put("description", description.trim())
                    put("shipsTo", shipsTo.trim()); put("returnsPolicy", returns); put("leadTime", leadTime.trim())
                }))
                message = true to "Saved — your storefront is up to date."
            } catch (e: Exception) { message = false to friendlyMessage(e) } finally { busy = false }
        }
    }

    SpaceShell("Atelier", atelierLinks(toPrepare), "atelier/profile") {
        spaceBlock("head") {
            DisplayTitle("Atelier", "profile", size = 40.sp)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                user?.let { u -> AmyButton("View storefront", { nav.go("ateliers/${u.id}") }, small = true, kind = ButtonKind.Ghost) }
                AmyButton(if (busy) "Saving…" else "Save changes", { save() }, small = true, enabled = !busy)
            }
            NoticeLine(message)
        }
        spaceBlock("logo") {
            FormSection("Logo", "Shown on your atelier page, on each of your pieces, and in your space. Saved as soon as you choose it.") {
                AvatarEditor("Your logo", "Your logo or a photo of the workshop. JPG, PNG or WebP, up to 8 MB.", round = false)
            }
        }
        spaceBlock("workshop") {
            FormSection("The workshop") {
                AmyField("Atelier name", shopName, { shopName = it.take(100) }, error = if (shopName.isNotEmpty() && shopName.trim().length < 2) "At least 2 letters" else null)
                AmyField("Founded", founded, { founded = it.take(4) }, placeholder = "2011", keyboard = androidx.compose.ui.text.input.KeyboardType.Number)
                AmyField("Workshop location", city, { city = it }, placeholder = "Nabeul")
                AmyField("Craftspeople", craftspeople, { craftspeople = it }, keyboard = androidx.compose.ui.text.input.KeyboardType.Number)
                AmyField("Our story", description, { description = it.take(2000) }, multiline = true)
            }
        }
        spaceBlock("shipping") {
            FormSection("Shipping & returns", "Shown on every product page.") {
                AmyField("Ships to", shipsTo, { shipsTo = it }, placeholder = "All of Tunisia")
                AmySelect("Returns", returns, listOf("" to "—") + RETURNS.map { it to it }, { returns = it })
                AmyField("Usual lead time", leadTime, { leadTime = it }, placeholder = "3 to 4 weeks")
            }
        }
        spaceBlock("payouts") {
            FormSection("Payouts", "Paid every Monday for delivered orders.") {
                Muted("Payments are simulated in this first version of Amy, so there is no bank account to fill in yet.", size = 13.sp)
                AmyButton(if (busy) "Saving…" else "Save changes", { save() }, small = true, enabled = !busy)
            }
        }
    }
}
