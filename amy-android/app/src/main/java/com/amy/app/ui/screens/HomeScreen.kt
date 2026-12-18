package com.amy.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import com.amy.app.data.Designer
import com.amy.app.data.Network
import com.amy.app.data.Product
import com.amy.app.ui.components.AmyPage
import com.amy.app.ui.components.Caps
import com.amy.app.ui.components.Chrome
import com.amy.app.ui.components.DisplayTitle
import com.amy.app.ui.components.LineLink
import com.amy.app.ui.components.LocalNav
import com.amy.app.ui.components.Paragraph
import com.amy.app.ui.components.Photo
import com.amy.app.ui.components.mood
import com.amy.app.ui.components.overline
import com.amy.app.ui.components.price
import com.amy.app.ui.components.rememberLoader
import com.amy.app.ui.components.withItalic
import com.amy.app.ui.theme.AmyColors
import com.amy.app.ui.theme.AmySpace
import com.amy.app.ui.theme.AmyType

// The home page — the same blocks as amy-web/src/app/features/home, filled with real pieces, ateliers and designers from the API.

private data class Way(val n: String, val title: String, val link: String, val cta: String, val mood: String, val photo: String?, val text: String)

/** One project from a designer's portfolio, with who made it. */
private data class Project(val title: String, val image: String, val caption: String, val designer: String, val designerId: String)

/** Everything the home page shows from the API. Each list loads on its own: if one fails, the rest still fills in. */
private class HomeData(val products: List<Product>, val designers: List<Designer>, val ateliers: List<String>) {
    /** Pieces that have a photo, newest first. */
    val withPhoto = products.filter { it.imageUrls.isNotEmpty() }

    /** Every portfolio project, taking one from each designer in turn so the page mixes them. */
    val projects: List<Project> = run {
        val lists = designers.map { d ->
            d.designerProfile.portfolio.filter { it.imageUrls.isNotEmpty() }
                .map { Project(it.title, it.imageUrls[0], captionOf(it.description.orEmpty()), d.name, d.id) }
        }
        val mixed = mutableListOf<Project>()
        var i = 0
        while (lists.any { i < it.size }) { lists.forEach { l -> l.getOrNull(i)?.let(mixed::add) }; i++ }
        mixed
    }

    // Each section uses different photos, so nothing appears twice.
    val heroPhoto = projects.getOrNull(0)?.image
    val rooms = projects.drop(3).take(2)

    /** The most precious piece with a photo becomes "piece of the season". */
    val season = withPhoto.maxByOrNull { it.priceCents }
    val pieces = withPhoto.filter { it.id != season?.id }.take(4)

    /** A designer with a portrait and words of their own, for the quote. */
    val featured = designers.filter { !it.avatarUrl.isNullOrBlank() }.let { ds ->
        ds.firstOrNull { !it.designerProfile.tagline.isNullOrBlank() || !it.designerProfile.bio.isNullOrBlank() } ?: ds.firstOrNull()
    }

    val ways = listOf(
        Way("I", "The Studio", "studio", "Begin a project", "stone", projects.getOrNull(1)?.image,
            "Compose each room on a moodboard — pieces, materials, colors and notes — with your budget kept beside it."),
        Way("II", "The Ateliers", "shop", "Explore the collection", "walnut", withPhoto.firstOrNull { it.id != season?.id }?.imageUrls?.firstOrNull(),
            "Furniture from independent makers, with exact dimensions, materials and the hands behind each piece."),
        Way("III", "The Designers", "designers", "Meet the designers", "linen", projects.getOrNull(2)?.image,
            "Choose an interior designer by style and city, and request a consultation online or at home."),
    )
}

private suspend fun loadHome(): HomeData = coroutineScope {
    val products = async { runCatching { Network.api.products(mapOf("sort" to "newest", "limit" to "24")).items }.getOrDefault(emptyList()) }
    val designers = async { runCatching { Network.api.designers(mapOf("limit" to "12")).items }.getOrDefault(emptyList()) }
    val ateliers = async { runCatching { Network.api.ateliers().items.map { it.shopName }.filter { it.isNotBlank() } }.getOrDefault(emptyList()) }
    HomeData(products.await(), designers.await(), ateliers.await())
}

/** "bedroom · Modern Luxury · 2026\n…" → "Bedroom · Modern Luxury" */
private fun captionOf(description: String): String {
    val first = description.lines().firstOrNull().orEmpty()
    if ("·" !in first) return ""
    return first.split("·").map { it.trim() }.filter { it.isNotEmpty() && !Regex("^\\d{4}$").matches(it) }
        .joinToString(" · ") { it.replaceFirstChar(Char::uppercase) }
}

private fun firstSentence(text: String): String {
    val s = text.trim().split(Regex("(?<=[.!?])\\s")).firstOrNull().orEmpty()
    return if (s.length > 180) "" else s
}

@Composable
fun HomeScreen() {
    val nav = LocalNav.current
    // While it loads (or if the API has nothing yet) the soft gradient "photos" stay in their place.
    val data = rememberLoader { loadHome() }.value ?: HomeData(emptyList(), emptyList(), emptyList())
    AmyPage(current = "home", chrome = Chrome.Overlay) {
        // Hero: the header floats over this "photo".
        item("hero") {
            Box(Modifier.fillMaxWidth().height(780.dp).mood("salon")) {
                if (data.heroPhoto != null) {
                    Photo(data.heroPhoto, Modifier.matchParentSize(), fallbackMood = "salon")
                    Box(Modifier.matchParentSize().background(AmyColors.Night.copy(alpha = 0.45f)))
                }
                Column(
                    Modifier.align(Alignment.BottomStart).padding(horizontal = AmySpace.gutter).padding(bottom = 72.dp),
                    verticalArrangement = Arrangement.spacedBy(28.dp),
                ) {
                    Caps("Autumn – Winter 2026 · The Quiet Collection", color = AmyColors.Bone.copy(alpha = 0.75f), size = 11.sp)
                    Text(
                        withItalic("The art of living,", "composed.", newLine = true),
                        style = AmyType.display(58.sp).copy(color = AmyColors.Bone, lineHeight = 53.sp),
                    )
                    Paragraph(
                        "Furniture from independent ateliers, the eye of leading interior designers, and a studio to compose every room.",
                        color = AmyColors.Bone.copy(alpha = 0.8f),
                    )
                    LineLink("Discover the collection", { nav.go("shop") }, color = AmyColors.Bone)
                }
                if (data.heroPhoto == null) Caps("Photograph — evening salon", Modifier.align(Alignment.BottomStart).padding(20.dp), color = AmyColors.BoneSoft)
            }
        }

        // Statement
        item("statement") {
            Column(
                Modifier.fillMaxWidth().padding(horizontal = AmySpace.gutter, vertical = 96.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(40.dp),
            ) {
                Caps("Amy — Est. 2026", color = AmyColors.TextMuted)
                Text(
                    withItalicMiddle("A home is never bought in one afternoon. It is ", "gathered", " — piece by piece, room by room — with the people who make it."),
                    style = AmyType.display(32.sp).copy(lineHeight = 39.sp),
                    textAlign = TextAlign.Center,
                )
                Box(Modifier.width(1.dp).height(96.dp).background(AmyColors.Ink))
            }
        }

        // Three ways in
        data.ways.forEach { w ->
            item("way-${w.n}") {
                Column(
                    Modifier.fillMaxWidth().clickable { nav.go(w.link) }.padding(horizontal = AmySpace.gutter).padding(bottom = 64.dp),
                    verticalArrangement = Arrangement.spacedBy(24.dp),
                ) {
                    Photo(w.photo, Modifier.fillMaxWidth().height(440.dp), fallbackMood = w.mood)
                    Row(horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                        Text(w.n, style = AmyType.display(22.sp, italic = true).copy(color = AmyColors.TextMuted))
                        Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                            Text(w.title, style = AmyType.display(40.sp))
                            Paragraph(w.text)
                            LineLink(w.cta, { nav.go(w.link) })
                        }
                    }
                }
            }
        }

        // Piece of the season: the most precious piece in the shop
        data.season?.let { p ->
            item("season") {
                Column(Modifier.fillMaxWidth().background(AmyColors.Night).clickable { nav.go("shop/${p.id}") }) {
                    Photo(p.imageUrls.firstOrNull(), Modifier.fillMaxWidth().height(480.dp), fallbackMood = "walnut")
                    Column(Modifier.padding(horizontal = AmySpace.gutter, vertical = 56.dp), verticalArrangement = Arrangement.spacedBy(28.dp)) {
                        Caps("Piece of the season", color = AmyColors.BoneSoft)
                        Text(p.name, style = AmyType.display(56.sp).copy(color = AmyColors.Bone, lineHeight = 53.sp))
                        if (p.description.isNotBlank()) Paragraph(p.description, color = AmyColors.Bone.copy(alpha = 0.75f))
                        Row(Modifier.fillMaxWidth().overline(AmyColors.BoneFaint).padding(top = 20.dp), horizontalArrangement = Arrangement.spacedBy(32.dp)) {
                            com.amy.app.ui.components.Fact("Atelier", p.atelier?.shopName.orEmpty(), dark = true)
                            com.amy.app.ui.components.Fact("Price", price(p.priceCents, p.currency), dark = true)
                            p.material?.takeIf { it.isNotBlank() }?.let { com.amy.app.ui.components.Fact("Material", it, dark = true) }
                        }
                        LineLink("Discover the piece", { nav.go("shop/${p.id}") }, color = AmyColors.Bone)
                    }
                }
            }
        }

        // New from the ateliers
        item("new") {
            Column(
                Modifier.fillMaxWidth().background(AmyColors.Night).overline(AmyColors.BoneFaint).padding(horizontal = AmySpace.gutter, vertical = 64.dp),
                verticalArrangement = Arrangement.spacedBy(36.dp),
            ) {
                Text(withItalic("New from", "the ateliers", newLine = true), style = AmyType.display(44.sp).copy(color = AmyColors.Bone))
                LineLink("View all pieces", { nav.go("shop") }, color = AmyColors.Bone)
                if (data.pieces.isEmpty()) {
                    Paragraph("The first pieces from the ateliers arrive soon.", color = AmyColors.Bone.copy(alpha = 0.7f))
                }
                data.pieces.forEach { p ->
                    Column(Modifier.fillMaxWidth().clickable { nav.go("shop/${p.id}") }, verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        Photo(p.imageUrls.firstOrNull(), Modifier.fillMaxWidth().height(360.dp), fallbackMood = "linen")
                        Row(verticalAlignment = Alignment.Bottom) {
                            Text(p.name, Modifier.weight(1f), style = AmyType.display(22.sp).copy(color = AmyColors.Bone))
                            Text(price(p.priceCents, p.currency), style = AmyType.body.copy(fontSize = 13.sp, color = AmyColors.Bone.copy(alpha = 0.7f)))
                        }
                        Caps(p.atelier?.shopName.orEmpty(), color = AmyColors.Bone.copy(alpha = 0.5f))
                    }
                }
            }
        }

        if (data.ateliers.isNotEmpty()) item("marquee") {
            Box(
                Modifier.fillMaxWidth().background(AmyColors.Night).overline(AmyColors.BoneFaint)
                    .horizontalScroll(rememberScrollState()).padding(vertical = 40.dp),
            ) {
                Text((data.ateliers + data.ateliers).joinToString("  ✦  "), Modifier.padding(horizontal = AmySpace.gutter), style = AmyType.display(48.sp, italic = true).copy(color = AmyColors.Bone.copy(alpha = 0.85f)), softWrap = false)
            }
        }

        // A designer's word
        data.featured?.let { d ->
            val profile = d.designerProfile
            val words = profile.tagline?.takeIf { it.isNotBlank() } ?: firstSentence(profile.bio.orEmpty()).ifBlank { "Rooms that feel collected over time, never bought in one go." }
            item("quote") {
                Column(Modifier.fillMaxWidth().padding(horizontal = AmySpace.gutter, vertical = 80.dp), verticalArrangement = Arrangement.spacedBy(28.dp)) {
                    Photo(d.avatarUrl, Modifier.fillMaxWidth().height(440.dp).clickable { nav.go("designers/${d.id}") }, fallbackMood = "linen")
                    Caps("The designers", color = AmyColors.TextMuted)
                    Text("“$words”", style = AmyType.display(36.sp, italic = true).copy(lineHeight = 41.sp))
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(d.name, style = AmyType.body.copy(fontSize = 15.sp, fontWeight = androidx.compose.ui.text.font.FontWeight(400)))
                        Caps(listOfNotNull(profile.studioName, profile.city).filter { it.isNotBlank() }.joinToString(" · "), color = AmyColors.TextMuted)
                    }
                    LineLink("Meet our designers", { nav.go("designers") })
                }
            }
        }

        // Rooms to return to
        if (data.rooms.isNotEmpty()) item("rooms") {
            Column(Modifier.fillMaxWidth().padding(horizontal = AmySpace.gutter).padding(bottom = 96.dp), verticalArrangement = Arrangement.spacedBy(32.dp)) {
                DisplayTitle("Rooms to", "return to", size = 44.sp, newLineBeforeItalic = true)
                LineLink("All designers", { nav.go("designers") })
                data.rooms.forEach { r -> Room(r) { nav.go("designers/${r.designerId}") } }
            }
        }
    }
}

@Composable
private fun Room(r: Project, onClick: () -> Unit) {
    Column(Modifier.fillMaxWidth().clickable(onClick = onClick), verticalArrangement = Arrangement.spacedBy(18.dp)) {
        Photo(r.image, Modifier.fillMaxWidth().height(480.dp), fallbackMood = "dusk")
        Caps("By ${r.designer}", color = AmyColors.TextMuted)
        if (r.caption.isNotBlank()) Caps(r.caption, color = AmyColors.TextMuted)
        Text(r.title, style = AmyType.display(30.sp))
        Spacer(Modifier.height(8.dp))
    }
}

private fun withItalicMiddle(a: String, italic: String, b: String) = androidx.compose.ui.text.buildAnnotatedString {
    append(a)
    pushStyle(androidx.compose.ui.text.SpanStyle(fontStyle = androidx.compose.ui.text.font.FontStyle.Italic))
    append(italic)
    pop()
    append(b)
}
