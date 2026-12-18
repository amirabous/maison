package com.amy.app.ui.screens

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
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.amy.app.data.AddToCart
import com.amy.app.data.AuthState
import com.amy.app.data.Category
import com.amy.app.data.Network
import com.amy.app.data.Product
import com.amy.app.data.Session
import com.amy.app.data.friendlyMessage
import com.amy.app.ui.components.AmyButton
import com.amy.app.ui.components.AmyCheck
import com.amy.app.ui.components.AmyPage
import com.amy.app.ui.components.AmySelect
import com.amy.app.ui.components.ButtonKind
import com.amy.app.ui.components.Caps
import com.amy.app.ui.components.DisplayTitle
import com.amy.app.ui.components.Empty
import com.amy.app.ui.components.ErrorText
import com.amy.app.ui.components.Fact
import com.amy.app.ui.components.LineLink
import com.amy.app.ui.components.Loaded
import com.amy.app.ui.components.Loading
import com.amy.app.ui.components.LocalNav
import com.amy.app.ui.components.Muted
import com.amy.app.ui.components.Paragraph
import com.amy.app.ui.components.Photo
import com.amy.app.ui.components.Problem
import com.amy.app.ui.components.SuccessText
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
import java.time.format.DateTimeFormatter
import java.util.Locale

// The shop: collections (list + filters), one piece, and an atelier's public page.
// Same lists, texts and order as amy-web/src/app/features/shop.

internal val STYLES = listOf("Modern", "Scandinavian", "Art Deco", "Classic", "Mediterranean")
internal val MATERIALS = listOf("Solid wood", "Bouclé & wool", "Leather", "Stone", "Brass")
internal val TONES = listOf(
    "Bone" to Color(0xFFEFE9DF), "Sand" to Color(0xFFCFC4B2), "Walnut" to Color(0xFF4A3528),
    "Moss" to Color(0xFF3D4033), "Clay" to Color(0xFF9C6A4F), "Ink" to Color(0xFF14120F),
)

private data class PriceRange(val key: String, val label: String, val min: Long?, val max: Long?)

private val PRICES = listOf(
    PriceRange("under-1000", "Under 1 000 TND", null, 100_000),
    PriceRange("1000-3000", "1 000 — 3 000 TND", 100_000, 300_000),
    PriceRange("3000-5000", "3 000 — 5 000 TND", 300_000, 500_000),
    PriceRange("over-5000", "Over 5 000 TND", 500_000, null),
)
private val SORTS = listOf("newest" to "Newest", "price_asc" to "Price, ascending", "price_desc" to "Price, descending", "rating" to "Best rated")
private val INTROS = mapOf(
    "" to "Furniture and objects from independent ateliers — each piece with the name of the hands behind it.",
    "seating" to "Lounge chairs, sofas and daybeds from independent ateliers — each made to order, each with the name of the hands behind it.",
    "tables" to "Dining, coffee and side tables in solid wood, stone and brass.",
    "storage" to "Sideboards and cabinets built to last for generations.",
    "lighting" to "Pendants and lamps in blown glass, brass and ceramic, for warm evenings.",
    "decor" to "Bowls, vases and small objects to finish a room.",
)

private const val PAGE = 12

/** One piece in a list: photo (or its gradient), name and price, atelier. */
@Composable
fun ProductCard(p: Product, height: Dp = 480.dp, showAtelier: Boolean = true, modifier: Modifier = Modifier) {
    val nav = LocalNav.current
    val mood = moodFor(p.id, p.color)
    Column(modifier.fillMaxWidth().clickable { nav.go("shop/${p.id}") }, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Box {
            Photo(p.imageUrls.firstOrNull(), Modifier.fillMaxWidth().height(height), fallbackMood = mood)
            val badge = when {
                p.stock == 0 -> "Sold out"
                p.stock <= 3 -> "Last pieces"
                else -> null
            }
            if (badge != null) {
                Caps(badge, Modifier.align(Alignment.TopStart).padding(16.dp).background(AmyColors.Bone).padding(horizontal = 10.dp, vertical = 5.dp), size = 9.sp)
            }
        }
        Row(verticalAlignment = Alignment.Bottom) {
            Text(p.name, Modifier.weight(1f), style = AmyType.display(24.sp).copy(lineHeight = 26.sp))
            Text(price(p.priceCents, p.currency), style = AmyType.body.copy(fontSize = 13.sp))
        }
        if (showAtelier) Caps(p.atelier?.shopName ?: "", color = AmyColors.TextMuted)
    }
}

@Composable
fun ShopScreen(startCategory: String?) {
    val nav = LocalNav.current
    var category by remember { mutableStateOf(startCategory ?: "") }
    var sort by remember { mutableStateOf("newest") }
    var style by remember { mutableStateOf<String?>(null) }
    var material by remember { mutableStateOf<String?>(null) }
    var color by remember { mutableStateOf<String?>(null) }
    var priceKey by remember { mutableStateOf<String?>(null) }
    var panelOpen by remember { mutableStateOf(false) }

    val categories = rememberLoader { Network.api.categories().filter { it.parent == null } }
    val products = remember { mutableStateListOf<Product>() }
    var total by remember { mutableIntStateOf(0) }
    var page by remember { mutableIntStateOf(1) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

    fun filters(p: Int): Map<String, String> = buildMap {
        if (category.isNotEmpty()) categories.value?.firstOrNull { it.slug == category }?.let { put("category", it.id) }
        put("sort", sort)
        style?.let { put("style", it) }
        material?.let { put("material", it) }
        color?.let { put("color", it) }
        PRICES.firstOrNull { it.key == priceKey }?.let { r -> r.min?.let { put("minPrice", it.toString()) }; r.max?.let { put("maxPrice", it.toString()) } }
        put("page", p.toString())
        put("limit", PAGE.toString())
    }

    suspend fun load(p: Int) {
        loading = true; error = null
        try {
            val result = Network.api.products(filters(p))
            if (p == 1) products.clear()
            products.addAll(result.items)
            total = result.total
            page = p
        } catch (e: Exception) {
            error = friendlyMessage(e)
        } finally {
            loading = false
        }
    }

    LaunchedEffect(category, sort, style, material, color, priceKey, categories.value) {
        if (category.isNotEmpty() && categories.value == null) return@LaunchedEffect
        load(1)
    }

    val categoryName = categories.value?.firstOrNull { it.slug == category }?.name
    val chips = buildList {
        categoryName?.let { add("category" to it) }
        style?.let { add("style" to it) }
        material?.let { add("material" to it) }
        color?.let { add("color" to it) }
        PRICES.firstOrNull { it.key == priceKey }?.let { add("price" to it.label) }
    }
    fun remove(key: String) = when (key) {
        "category" -> category = ""
        "style" -> style = null
        "material" -> material = null
        "color" -> color = null
        else -> priceKey = null
    }
    fun clearAll() { category = ""; style = null; material = null; color = null; priceKey = null }

    AmyPage(current = "shop") {
        item("intro") {
            Column(Modifier.fillMaxWidth().padding(horizontal = AmySpace.gutter).padding(top = 56.dp, bottom = 40.dp), verticalArrangement = Arrangement.spacedBy(20.dp)) {
                Caps("Amy — Collections" + (categoryName?.let { " — $it" } ?: ""), Modifier.clickable { category = "" }, color = AmyColors.TextMuted)
                DisplayTitle(categoryName ?: "Collections", size = 58.sp)
                Paragraph(INTROS[category] ?: INTROS.getValue(""))
            }
        }
        item("bar") {
            Column(Modifier.fillMaxWidth().overline().underline().padding(horizontal = AmySpace.gutter, vertical = 8.dp)) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                    Caps("Filter " + if (panelOpen) "⌃" else "⌄", Modifier.clickable { panelOpen = !panelOpen }.padding(vertical = 14.dp), size = 11.sp)
                    categories.value?.forEach { c ->
                        val on = c.slug == category
                        Caps(
                            c.name,
                            Modifier.clickable { category = if (on) "" else c.slug }.padding(vertical = 14.dp)
                                .then(if (on) Modifier.underline(AmyColors.Ink) else Modifier).padding(bottom = if (on) 4.dp else 0.dp),
                            size = 11.sp,
                        )
                    }
                }
                AmySelect("Sort", sort, SORTS, { sort = it }, inline = true, modifier = Modifier.padding(vertical = 8.dp))
            }
        }
        if (panelOpen) {
            item("panel") {
                Column(Modifier.fillMaxWidth().background(AmyColors.Paper).underline().padding(AmySpace.gutter), verticalArrangement = Arrangement.spacedBy(24.dp)) {
                    FilterChecks("Style", STYLES, style) { style = if (style == it) null else it }
                    FilterChecks("Material", MATERIALS, material) { material = if (material == it) null else it }
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Caps("Tone", color = AmyColors.TextMuted)
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            TONES.forEach { (name, hex) ->
                                Box(
                                    Modifier.size(32.dp).clip(CircleShape).background(hex)
                                        .border(if (color == name) 2.dp else 1.dp, if (color == name) AmyColors.Ink else AmyColors.Line, CircleShape)
                                        .clickable { color = if (color == name) null else name },
                                )
                            }
                        }
                    }
                    FilterChecks("Price", PRICES.map { it.label }, PRICES.firstOrNull { it.key == priceKey }?.label) { label ->
                        val key = PRICES.first { it.label == label }.key
                        priceKey = if (priceKey == key) null else key
                    }
                }
            }
        }
        item("status") {
            Row(Modifier.fillMaxWidth().padding(horizontal = AmySpace.gutter, vertical = 20.dp), verticalAlignment = Alignment.CenterVertically) {
                FlowRow(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    chips.forEach { (key, label) ->
                        Text("$label  ×", Modifier.ruled().clickable { remove(key) }.padding(horizontal = 12.dp, vertical = 6.dp), style = AmyType.body.copy(fontSize = 13.sp))
                    }
                    if (chips.size > 1) Caps("Clear all", Modifier.clickable { clearAll() }.padding(8.dp))
                }
                Caps(if (loading && products.isEmpty()) "Loading…" else "$total ${if (total == 1) "piece" else "pieces"}", color = AmyColors.TextMuted)
            }
        }
        when {
            error != null -> item("error") { Problem(error!!, onRetry = { scope.launch { load(1) } }) }
            !loading && products.isEmpty() -> item("empty") {
                Empty("Nothing here yet.", "No piece matches these filters. Try removing one.",
                    action = if (chips.isNotEmpty()) "Clear the filters" else null, onAction = { clearAll() })
            }
            else -> {
                products.forEachIndexed { i, p ->
                    if (i == 2) item("edit") { QuietEdit() }
                    item(p.id) { ProductCard(p, modifier = Modifier.padding(horizontal = AmySpace.gutter).padding(bottom = 48.dp)) }
                }
                if (total > 0) item("more") {
                    Column(Modifier.fillMaxWidth().padding(AmySpace.gutter).padding(bottom = 48.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp)) {
                        Muted("Showing ${products.size} of $total", size = 13.sp)
                        Box(Modifier.width(200.dp).height(1.dp).background(AmyColors.Line)) {
                            Box(Modifier.fillMaxWidth(products.size.toFloat() / total).height(1.dp).background(AmyColors.Ink))
                        }
                        if (products.size < total) LineLink(if (loading) "Loading…" else "Load more pieces", { if (!loading) scope.launch { load(page + 1) } })
                    }
                }
            }
        }
    }
}

@Composable
private fun QuietEdit() {
    val nav = LocalNav.current
    Column(
        Modifier.padding(horizontal = AmySpace.gutter).padding(bottom = 48.dp).fillMaxWidth().height(460.dp).mood("salon").clickable { nav.home() }.padding(28.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp, Alignment.Bottom),
    ) {
        Caps("The Quiet Collection", color = AmyColors.BoneSoft)
        Text(withItalic("Twelve pieces for", "slow evenings"), style = AmyType.display(36.sp).copy(color = AmyColors.Bone))
        LineLink("Discover the edit", { nav.home() }, color = AmyColors.Bone)
    }
}

@Composable
private fun FilterChecks(title: String, options: List<String>, selected: String?, onToggle: (String) -> Unit) {
    Column {
        Caps(title, Modifier.padding(bottom = 4.dp), color = AmyColors.TextMuted)
        options.forEach { AmyCheck(selected == it, { _ -> onToggle(it) }, it) }
    }
}

// ── One piece ─────────────────────────────────────────────────────────────────

@Composable
fun ProductScreen(id: String) {
    val nav = LocalNav.current
    val scope = rememberCoroutineScope()
    val state by Session.state.collectAsState()
    val loader = rememberLoader(id) { Network.api.product(id) }
    val reviews = rememberLoader(id) { Network.api.reviews("product", id).items }
    var quantity by remember(id) { mutableIntStateOf(1) }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<Pair<Boolean, String>?>(null) }
    var favorite by remember(id) { mutableStateOf(false) }
    var open by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(id, state) {
        if (state == AuthState.Ready) favorite = runCatching { Network.api.favorites("product").any { it.targetId == id } }.getOrDefault(false)
    }

    val p = loader.value
    val related = rememberLoader(p?.category?.id) {
        val cat = p?.category?.id ?: return@rememberLoader emptyList()
        Network.api.products(mapOf("category" to cat, "limit" to "5")).items.filter { it.id != id }.take(4)
    }

    AmyPage(current = "shop") {
        if (p == null) {
            item("state") { Loaded(loader) {} }
            return@AmyPage
        }
        val atelierName = p.atelier?.shopName ?: ""
        val words = p.name.split(" ")
        val mood = moodFor(p.id, p.color)

        item("gallery") {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                if (p.imageUrls.isNotEmpty()) {
                    p.imageUrls.forEach { url -> Photo(url, Modifier.fillMaxWidth().height(520.dp), fallbackMood = mood) }
                } else {
                    Photo(null, Modifier.fillMaxWidth().height(520.dp), fallbackMood = mood, credit = "Photograph — ${p.name}, three-quarter view")
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Photo(null, Modifier.weight(1f).height(260.dp), fallbackMood = "stone", credit = "${p.material ?: "Material"}, macro")
                        Photo(null, Modifier.weight(1f).height(260.dp), fallbackMood = "walnut", credit = "Detail")
                    }
                    Photo(null, Modifier.fillMaxWidth().height(360.dp), fallbackMood = "salon", credit = "In situ")
                }
            }
        }
        item("info") {
            Column(Modifier.fillMaxWidth().padding(horizontal = AmySpace.gutter, vertical = 48.dp), verticalArrangement = Arrangement.spacedBy(28.dp)) {
                Row {
                    Caps("Collections", Modifier.clickable { nav.go("shop") }, color = AmyColors.TextMuted)
                    Caps(" — ", color = AmyColors.TextMuted)
                    Caps(p.category?.name ?: "", Modifier.clickable { nav.go("shop?category=${p.category?.slug}") }, color = AmyColors.TextMuted)
                }
                Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    Row(Modifier.clickable { p.atelier?.let { nav.go("ateliers/${it.id}") } }, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        if (!p.atelier?.avatarUrl.isNullOrBlank()) Photo(p.atelier?.avatarUrl, Modifier.size(28.dp))
                        Caps(atelierName)
                    }
                    Text(withItalic(words.first(), words.drop(1).joinToString(" "), newLine = true), style = AmyType.display(52.sp))
                }
                Row(Modifier.fillMaxWidth().overline().underline().padding(vertical = 18.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(price(p.priceCents, p.currency), Modifier.weight(1f), style = AmyType.display(28.sp))
                    if (p.ratingCount > 0) Muted("%.1f — %d %s".format(p.ratingAvg, p.ratingCount, if (p.ratingCount == 1) "review" else "reviews"), size = 13.sp)
                    else Muted("No reviews yet", size = 13.sp)
                }
                if (p.description.isNotBlank()) Paragraph(p.description)
                if (p.stock > 0) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Caps("Quantity", Modifier.weight(1f))
                        Row(Modifier.ruled(), verticalAlignment = Alignment.CenterVertically) {
                            Text("−", Modifier.clickable(enabled = quantity > 1) { quantity-- }.padding(horizontal = 18.dp, vertical = 10.dp), style = AmyType.body)
                            Text("$quantity", Modifier.padding(horizontal = 12.dp), style = AmyType.body)
                            Text("+", Modifier.clickable(enabled = quantity < p.stock) { quantity++ }.padding(horizontal = 18.dp, vertical = 10.dp), style = AmyType.body)
                        }
                    }
                }
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    AmyButton(
                        when { p.stock == 0 -> "Sold out"; busy -> "Adding…"; else -> "Add to bag" },
                        {
                            if (state != AuthState.Ready) { nav.go("login"); return@AmyButton }
                            busy = true; message = null
                            scope.launch {
                                try {
                                    Session.setCart(Network.api.addToCart(AddToCart(p.id, quantity)))
                                    message = true to "Added to your bag."
                                } catch (e: Exception) {
                                    message = false to friendlyMessage(e)
                                } finally {
                                    busy = false
                                }
                            }
                        },
                        Modifier.fillMaxWidth().height(58.dp), enabled = !busy && p.stock > 0,
                    )
                    message?.let { (ok, text) ->
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            if (ok) SuccessText(text) else ErrorText(text)
                            if (ok) Text("View my bag", Modifier.clickable { nav.go("cart") }.underline(AmyColors.Ink), style = AmyType.body.copy(fontSize = 14.sp))
                        }
                    }
                    AmyButton("Add to a project", { nav.go("studio") }, Modifier.fillMaxWidth().height(58.dp), kind = ButtonKind.Ghost)
                    LineLink(if (favorite) "Saved to favorites" else "Save to favorites", {
                        if (state != AuthState.Ready) { nav.go("login"); return@LineLink }
                        val on = !favorite
                        favorite = on
                        scope.launch {
                            runCatching { if (on) Network.api.addFavorite("product", p.id) else Network.api.removeFavorite("product", p.id) }
                                .onFailure { favorite = !on }
                        }
                    })
                }
                Muted(
                    when {
                        p.stock == 0 -> "Sold out for now"
                        p.stock <= 3 -> "Only ${p.stock} left · made by $atelierName"
                        else -> "In stock · made by $atelierName"
                    },
                    size = 13.sp,
                )
                Column {
                    Accordion("Dimensions", open == "dimensions", { open = if (open == "dimensions") null else "dimensions" }) {
                        val d = p.dimensionsCm
                        d?.width?.let { Spec("Width", "${it.clean()} cm") }
                        d?.depth?.let { Spec("Depth", "${it.clean()} cm") }
                        d?.height?.let { Spec("Height", "${it.clean()} cm") }
                        if (d?.width == null && d?.height == null) Paragraph("Ask the atelier for the exact size.")
                    }
                    Accordion("Materials & care", open == "materials", { open = if (open == "materials") null else "materials" }) {
                        p.material?.let { Spec("Material", it) }
                        p.color?.let { Spec("Tone", it) }
                        p.style?.let { Spec("Style", it) }
                        Paragraph("Dust with a soft dry cloth. Keep away from direct sun and heat.")
                    }
                    Accordion("Delivery & returns", open == "delivery", { open = if (open == "delivery") null else "delivery" }) {
                        Paragraph("Shipped by $atelierName. You can follow each piece in your orders, and cancel free of charge until it leaves the workshop.")
                    }
                    Accordion("The atelier", open == "atelier", { open = if (open == "atelier") null else "atelier" }, last = true) {
                        if (!p.atelier?.avatarUrl.isNullOrBlank()) Photo(p.atelier?.avatarUrl, Modifier.size(72.dp))
                        Paragraph(atelierName + (p.atelier?.atelierProfile?.city?.let { " · $it" } ?: ""))
                        p.atelier?.atelierProfile?.description?.takeIf { it.isNotBlank() }?.let { Paragraph(it) }
                        Text("Visit $atelierName", Modifier.clickable { p.atelier?.let { nav.go("ateliers/${it.id}") } }.underline(AmyColors.Ink), style = AmyType.body.copy(fontSize = 14.sp))
                    }
                }
            }
        }
        item("reviews") {
            Column(Modifier.fillMaxWidth().background(AmyColors.Night).padding(horizontal = AmySpace.gutter, vertical = 64.dp), verticalArrangement = Arrangement.spacedBy(20.dp)) {
                Caps("From those who live with it", color = AmyColors.BoneSoft)
                Text(if (p.ratingCount > 0) "%.1f".format(p.ratingAvg) else "—", style = AmyType.display(96.sp).copy(color = AmyColors.Bone))
                Paragraph(
                    if (p.ratingCount > 0) "${p.ratingCount} ${if (p.ratingCount == 1) "review" else "reviews"}, each from a client who received this piece."
                    else "No reviews yet. Only clients who received this piece can write one.",
                    color = AmyColors.Bone.copy(alpha = 0.7f),
                )
                reviews.value?.forEach { r ->
                    Column(Modifier.overline(AmyColors.BoneFaint).padding(vertical = 24.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        Text("“${r.comment.ifBlank { "★".repeat(r.rating) }}”", style = AmyType.display(24.sp, italic = true).copy(color = AmyColors.Bone, lineHeight = 30.sp))
                        Caps("${r.author?.name ?: "A client"} — ${monthYear(r.createdAt)}", color = AmyColors.BoneSoft)
                    }
                }
            }
        }
        related.value?.takeIf { it.isNotEmpty() }?.let { list ->
            item("related") {
                Column(Modifier.fillMaxWidth().padding(horizontal = AmySpace.gutter, vertical = 64.dp), verticalArrangement = Arrangement.spacedBy(32.dp)) {
                    DisplayTitle("Complete", "the room", size = 44.sp, newLineBeforeItalic = true)
                    LineLink("View the collection", { nav.go("shop") })
                    list.forEach { ProductCard(it, height = 400.dp, showAtelier = false) }
                }
            }
        }
    }
}

private fun Double.clean() = if (this % 1.0 == 0.0) toInt().toString() else toString()

fun monthYear(iso: String?): String =
    com.amy.app.ui.components.parseInstant(iso)?.atZone(java.time.ZoneId.of("Africa/Tunis"))?.format(DateTimeFormatter.ofPattern("MMMM yyyy", Locale.ENGLISH)) ?: ""

@Composable
private fun Accordion(title: String, open: Boolean, onToggle: () -> Unit, last: Boolean = false, content: @Composable () -> Unit) {
    Column(Modifier.fillMaxWidth().overline().then(if (last) Modifier.underline() else Modifier)) {
        Row(Modifier.fillMaxWidth().clickable(onClick = onToggle).padding(vertical = 18.dp)) {
            Caps(title, Modifier.weight(1f), size = 11.sp)
            Text(if (open) "−" else "+", style = AmyType.body)
        }
        if (open) Column(Modifier.padding(bottom = 20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) { content() }
    }
}

@Composable
private fun Spec(label: String, value: String) {
    Row(Modifier.fillMaxWidth()) {
        Text(label, Modifier.weight(1f), style = AmyType.body.copy(fontSize = 14.sp, color = AmyColors.TextMuted))
        Text(value, style = AmyType.body.copy(fontSize = 14.sp))
    }
}

// ── An atelier's public page ──────────────────────────────────────────────────

@Composable
fun AtelierScreen(id: String) {
    val nav = LocalNav.current
    val loader = rememberLoader(id) { Network.api.atelier(id) }
    val pieces = rememberLoader(id) { Network.api.products(mapOf("atelier" to id, "limit" to "50")).items }
    AmyPage(current = "shop") {
        val a = loader.value
        if (a == null) {
            item("state") {
                Loaded(loader) {}
                if (loader.load is com.amy.app.ui.components.Load.Failed) LineLink("Back to the collections", { nav.go("shop") }, Modifier.padding(horizontal = AmySpace.gutter))
            }
            return@AmyPage
        }
        val ap = a.atelierProfile
        item("hero") {
            Column(Modifier.fillMaxWidth().padding(horizontal = AmySpace.gutter).padding(top = 48.dp, bottom = 32.dp), verticalArrangement = Arrangement.spacedBy(24.dp)) {
                if (!a.avatarUrl.isNullOrBlank()) {
                    Photo(a.avatarUrl, Modifier.size(120.dp))
                } else {
                    Box(Modifier.size(120.dp).mood("walnut"), contentAlignment = Alignment.Center) {
                        Text(a.shopName.take(1), style = AmyType.display(48.sp).copy(color = AmyColors.Bone))
                    }
                }
                Caps("Atelier" + (ap?.city?.let { " · $it" } ?: "") + (ap?.foundedYear?.let { " · since $it" } ?: ""), color = AmyColors.TextMuted)
                DisplayTitle(a.shopName, size = 52.sp)
                ap?.description?.takeIf { it.isNotBlank() }?.let { Paragraph(it) }
            }
        }
        item("facts") {
            FlowRow(
                Modifier.fillMaxWidth().overline().underline().padding(horizontal = AmySpace.gutter, vertical = 24.dp),
                horizontalArrangement = Arrangement.spacedBy(32.dp), verticalArrangement = Arrangement.spacedBy(20.dp),
            ) {
                ap?.craftspeople?.let { Fact("Craftspeople", it.toString()) }
                ap?.leadTime?.takeIf { it.isNotBlank() }?.let { Fact("Made in", it) }
                ap?.shipsTo?.takeIf { it.isNotBlank() }?.let { Fact("Ships to", it) }
                ap?.returnsPolicy?.takeIf { it.isNotBlank() }?.let { Fact("Returns", it) }
                if ((ap?.ratingCount ?: 0) > 0) Fact("Rating", "${ap?.ratingAvg} / 5 · ${ap?.ratingCount} reviews")
            }
        }
        item("pieces-title") {
            DisplayTitle("The", "collection" + (pieces.value?.let { " · ${it.size}" } ?: ""), size = 40.sp, modifier = Modifier.padding(horizontal = AmySpace.gutter, vertical = 40.dp))
        }
        when (val list = pieces.value) {
            null -> item("loading") { Loading() }
            else -> {
                if (list.isEmpty()) item("none") { Muted("No pieces in the shop right now.", Modifier.padding(horizontal = AmySpace.gutter)) }
                list.forEach { p -> item(p.id) { ProductCard(p, showAtelier = false, modifier = Modifier.padding(horizontal = AmySpace.gutter).padding(bottom = 48.dp)) } }
            }
        }
    }
}

