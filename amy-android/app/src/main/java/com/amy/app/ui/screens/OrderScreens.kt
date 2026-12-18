package com.amy.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.amy.app.data.CartLine
import com.amy.app.data.CartView
import com.amy.app.data.CheckoutRequest
import com.amy.app.data.Network
import com.amy.app.data.Order
import com.amy.app.data.OrderItem
import com.amy.app.data.Quantity
import com.amy.app.data.ReviewRequest
import com.amy.app.data.Session
import com.amy.app.data.ShippingAddress
import com.amy.app.data.apiErrorCode
import com.amy.app.data.friendlyMessage
import com.amy.app.ui.components.AmyButton
import com.amy.app.ui.components.AmyCheck
import com.amy.app.ui.components.AmyField
import com.amy.app.ui.components.AmyPage
import com.amy.app.ui.components.AmySelect
import com.amy.app.ui.components.BarePage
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
import com.amy.app.ui.components.day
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

// The bag (with delivery and the test payment), the confirmation, the orders and the review window
// (amy-web features/cart, features/orders, features/reviews).

private val COUNTRIES = listOf("Tunisia", "Algeria", "Morocco", "Libya", "France", "Italy")

// ── Bag & checkout ────────────────────────────────────────────────────────────

@Composable
fun CartScreen() {
    val nav = LocalNav.current
    val scope = rememberCoroutineScope()
    val user by Session.user.collectAsState()
    val loader = rememberLoader { Network.api.cart().also { Session.setCart(it) } }
    var lineBusy by remember { mutableStateOf<String?>(null) }
    var placing by remember { mutableStateOf(false) }
    var orderError by remember { mutableStateOf<String?>(null) }
    var decline by remember { mutableStateOf(false) }
    var tried by remember { mutableStateOf(false) }

    val names = (user?.name ?: "").split(" ", limit = 2)
    var first by remember { mutableStateOf(names.getOrElse(0) { "" }) }
    var last by remember { mutableStateOf(names.getOrElse(1) { "" }) }
    var line1 by remember { mutableStateOf("") }
    var postal by remember { mutableStateOf("") }
    var city by remember { mutableStateOf("") }
    var country by remember { mutableStateOf("Tunisia") }
    var phone by remember { mutableStateOf(user?.phone ?: "") }
    var line2 by remember { mutableStateOf("") }

    fun setQuantity(line: CartLine, quantity: Int) {
        lineBusy = line.productId; orderError = null
        scope.launch {
            try {
                val cart = if (quantity <= 0) Network.api.removeFromCart(line.productId) else Network.api.setQuantity(line.productId, Quantity(quantity))
                Session.setCart(cart)
                loader.set(cart)
            } catch (e: Exception) {
                orderError = friendlyMessage(e)
            } finally {
                lineBusy = null
            }
        }
    }

    fun placeOrder() {
        tried = true
        if (first.isBlank() || line1.isBlank() || city.isBlank() || phone.isBlank()) {
            orderError = "Please complete the delivery details."
            return
        }
        placing = true; orderError = null
        scope.launch {
            try {
                val order = Network.api.checkout(
                    CheckoutRequest(
                        ShippingAddress(
                            fullName = "$first $last".trim(), phone = phone.trim(), line1 = line1.trim(), line2 = line2.trim().ifBlank { null },
                            city = city.trim(), postalCode = postal.trim().ifBlank { null }, country = country,
                        ),
                        if (decline) "failure" else "success",
                    ),
                )
                Session.clearCart()
                nav.replace("orders/${order.id}/confirmed")
            } catch (e: Exception) {
                val code = apiErrorCode(e)
                if (code == "PAYMENT_FAILED") {
                    orderError = "The payment was declined (test mode). Nothing was charged and your bag is kept."
                } else {
                    orderError = friendlyMessage(e)
                    if (code == "CART_PROBLEM" || code == "CONFLICT") loader.reload()
                }
            } finally {
                placing = false
            }
        }
    }

    BarePage(title = "Continue browsing", onBack = { nav.go("shop") }) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
            val cart = loader.value
            Row(Modifier.fillMaxWidth().underline().padding(horizontal = AmySpace.gutter, vertical = 14.dp), horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                val count = cart?.count ?: 0
                Caps("I · Bag", color = if (count == 0) AmyColors.Ink else AmyColors.TextMuted, size = 9.sp)
                Caps("II · Delivery", color = if (count > 0) AmyColors.Ink else AmyColors.TextMuted, size = 9.sp)
                Caps("III · Confirmation", color = AmyColors.TextMuted, size = 9.sp)
            }
            if (cart == null) {
                Loaded(loader) {}
                return@Column
            }
            if (cart.items.isEmpty()) {
                Column(Modifier.padding(horizontal = AmySpace.gutter, vertical = 72.dp), verticalArrangement = Arrangement.spacedBy(24.dp)) {
                    DisplayTitle("Your bag is", "empty", size = 44.sp)
                    Paragraph("Pieces you add from the collections wait for you here.")
                    AmyButton("Explore the collections", { nav.go("shop") })
                }
                return@Column
            }
            Column(Modifier.padding(horizontal = AmySpace.gutter, vertical = 40.dp), verticalArrangement = Arrangement.spacedBy(28.dp)) {
                DisplayTitle("Your", "bag", size = 52.sp)
                cart.items.groupBy { it.product?.atelier?.shopName ?: "Amy" }.forEach { (vendor, lines) ->
                    Column(Modifier.fillMaxWidth().ruled()) {
                        Row(Modifier.fillMaxWidth().background(AmyColors.Paper).underline().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                            Caps("Shipped by $vendor", Modifier.weight(1f), color = AmyColors.TextMuted, size = 9.sp)
                            Muted("Prepared by the atelier", size = 12.sp)
                        }
                        lines.forEach { line -> BagLine(line, busy = lineBusy != null, onQuantity = { setQuantity(line, it) }) }
                    }
                }

                Text("Delivery", style = AmyType.display(36.sp), modifier = Modifier.padding(top = 24.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    AmyField("First name", first, { first = it }, Modifier.weight(1f), error = if (tried && first.isBlank()) "Required" else null)
                    AmyField("Last name", last, { last = it }, Modifier.weight(1f))
                }
                AmyField("Address", line1, { line1 = it }, error = if (tried && line1.isBlank()) "Please enter the street and number" else null)
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    AmyField("Postal code", postal, { postal = it }, Modifier.weight(1f), keyboard = KeyboardType.Number)
                    AmyField("City", city, { city = it }, Modifier.weight(1f), error = if (tried && city.isBlank()) "Please enter the city" else null)
                }
                AmySelect("Country", country, COUNTRIES.map { it to it }, { country = it })
                AmyField("Phone", phone, { phone = it }, keyboard = KeyboardType.Phone, placeholder = "For the delivery team",
                    error = if (tried && phone.isBlank()) "Required for the delivery" else null)
                AmyField("Notes for the delivery team", line2, { line2 = it }, placeholder = "Floor, lift, access code")
            }

            // The dark summary
            Column(
                Modifier.fillMaxWidth().background(AmyColors.Night).padding(horizontal = AmySpace.gutter, vertical = 48.dp).windowInsetsPadding(WindowInsets.navigationBars),
                verticalArrangement = Arrangement.spacedBy(18.dp),
            ) {
                Caps("Summary", color = AmyColors.BoneSoft)
                SummaryRow("${cart.count} ${if (cart.count == 1) "piece" else "pieces"}", price(cart.totalCents, cart.currency))
                SummaryRow("Delivery", "Included")
                Row(Modifier.fillMaxWidth().overline(AmyColors.BoneFaint).padding(top = 18.dp), verticalAlignment = Alignment.CenterVertically) {
                    Caps("Total", Modifier.weight(1f), color = AmyColors.BoneSoft)
                    Text(price(cart.totalCents, cart.currency), style = AmyType.display(32.sp).copy(color = AmyColors.Bone))
                }
                Column(Modifier.fillMaxWidth().ruled(AmyColors.BoneFaint).padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Caps("Payment — test mode", color = AmyColors.BoneSoft)
                    Text("No card is charged in this version. Placing the order confirms it so the ateliers can begin.",
                        style = AmyType.body.copy(fontSize = 13.sp, lineHeight = 21.sp, color = AmyColors.Bone.copy(alpha = 0.75f)))
                    Row(Modifier.clickable { decline = !decline }, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Box(Modifier.size(14.dp).ruled(AmyColors.Bone).background(if (decline) AmyColors.Bone else AmyColors.Night))
                        Text("Pretend the card is declined (to test)", style = AmyType.body.copy(fontSize = 13.sp, color = AmyColors.Bone))
                    }
                }
                orderError?.let { Text(it, style = AmyType.body.copy(fontSize = 14.sp, color = AmyColors.AdminGold)) }
                AmyButton(if (placing) "Placing your order…" else "Place order", ::placeOrder, Modifier.fillMaxWidth().height(58.dp),
                    kind = ButtonKind.Light, enabled = !placing && cart.canCheckout)
                Text(
                    "Prices are confirmed again when you place the order. Each atelier ships its own pieces; you can follow them in your orders.",
                    style = AmyType.body.copy(fontSize = 12.sp, lineHeight = 19.sp, color = AmyColors.BoneSoft),
                )
            }
        }
    }
}

@Composable
private fun SummaryRow(left: String, right: String) {
    Row(Modifier.fillMaxWidth()) {
        Text(left, Modifier.weight(1f), style = AmyType.body.copy(fontSize = 14.sp, color = AmyColors.Bone.copy(alpha = 0.8f)))
        Text(right, style = AmyType.body.copy(fontSize = 14.sp, color = AmyColors.Bone))
    }
}

@Composable
private fun BagLine(line: CartLine, busy: Boolean, onQuantity: (Int) -> Unit) {
    val nav = LocalNav.current
    val p = line.product
    Row(Modifier.fillMaxWidth().overline().padding(16.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        if (p == null) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("A piece that is no longer sold", style = AmyType.display(20.sp))
                Caps("Remove", Modifier.clickable { onQuantity(0) }.padding(vertical = 6.dp))
            }
            return@Row
        }
        Photo(p.imageUrls.firstOrNull(), Modifier.width(96.dp).height(120.dp), fallbackMood = moodFor(p.id, p.color))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(p.name, Modifier.clickable { nav.go("shop/${p.id}") }, style = AmyType.display(22.sp))
            listOfNotNull(p.material, p.color).joinToString(" · ").takeIf { it.isNotEmpty() }?.let { Muted(it, size = 13.sp) }
            when (line.problem) {
                "unavailable" -> ErrorText("No longer available — please remove it.")
                "not_enough_stock" -> ErrorText("Only ${p.stock} left — lower the quantity.")
                else -> Muted(if (p.stock <= 3) "Only ${p.stock} left" else "In stock", size = 12.sp)
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Row(Modifier.ruled(), verticalAlignment = Alignment.CenterVertically) {
                    Text("−", Modifier.clickable(enabled = !busy && line.quantity > 1) { onQuantity(line.quantity - 1) }.padding(horizontal = 12.dp, vertical = 6.dp))
                    Text("${line.quantity}", Modifier.padding(horizontal = 6.dp))
                    Text("+", Modifier.clickable(enabled = !busy && line.quantity < p.stock) { onQuantity(line.quantity + 1) }.padding(horizontal = 12.dp, vertical = 6.dp))
                }
                Spacer(Modifier.weight(1f))
                Caps("Remove", Modifier.clickable(enabled = !busy) { onQuantity(0) }.padding(6.dp), color = AmyColors.TextMuted)
            }
            Text(price(line.lineTotalCents, p.currency), style = AmyType.display(20.sp))
            if (line.quantity > 1) Muted("${price(p.priceCents, p.currency)} each", size = 12.sp)
        }
    }
}

// ── Confirmation ──────────────────────────────────────────────────────────────

@Composable
fun ConfirmationScreen(id: String) {
    val nav = LocalNav.current
    val user by Session.user.collectAsState()
    val loader = rememberLoader(id) { Network.api.order(id) }
    Column(Modifier.fillMaxSize().background(AmyColors.Night).verticalScroll(rememberScrollState()).windowInsetsPadding(WindowInsets.navigationBars)) {
        Box(Modifier.fillMaxWidth().windowInsetsPadding(androidx.compose.foundation.layout.WindowInsets.statusBars).height(72.dp).underline(AmyColors.BoneFaint)) {
            Text("AMY", Modifier.align(Alignment.Center).clickable { nav.home() },
                style = AmyType.display(24.sp).copy(color = AmyColors.Bone, letterSpacing = androidx.compose.ui.unit.TextUnit(0.45f, androidx.compose.ui.unit.TextUnitType.Em)))
        }
        Loaded(loader, dark = true) { o ->
            Column(Modifier.padding(horizontal = AmySpace.gutter, vertical = 56.dp), verticalArrangement = Arrangement.spacedBy(28.dp)) {
                Caps("Order ${o.number} · ${day(o.createdAt)}", color = AmyColors.BoneSoft)
                Text(withItalic("Thank you,", "${(user?.name ?: "").split(" ").first()}.", newLine = true), style = AmyType.display(56.sp).copy(color = AmyColors.Bone))
                Paragraph("Your order is confirmed. Each atelier now prepares its own pieces and will tell you when they leave the workshop.", color = AmyColors.Bone.copy(alpha = 0.75f))
                o.items.forEach { item ->
                    Row(Modifier.fillMaxWidth().overline(AmyColors.BoneFaint).padding(vertical = 16.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        Photo(item.imageUrl, Modifier.size(72.dp, 88.dp))
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(item.name + if (item.quantity > 1) " × ${item.quantity}" else "", style = AmyType.display(22.sp).copy(color = AmyColors.Bone))
                            Caps(price(item.priceCents * item.quantity, o.currency), color = AmyColors.BoneSoft)
                        }
                    }
                }
                Row(Modifier.fillMaxWidth().overline(AmyColors.BoneFaint).padding(top = 20.dp), horizontalArrangement = Arrangement.spacedBy(32.dp)) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Caps("Total", color = AmyColors.BoneSoft)
                        Text(price(o.totalCents, o.currency), style = AmyType.display(30.sp).copy(color = AmyColors.Bone))
                    }
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Caps("Delivered to", color = AmyColors.BoneSoft)
                        val a = o.shippingAddress
                        Text("${a?.line1}, ${a?.postalCode ?: ""} ${a?.city}", style = AmyType.body.copy(fontSize = 14.sp, color = AmyColors.Bone))
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    AmyButton("Follow my order", { nav.replace("orders") }, kind = ButtonKind.Light, small = true)
                    AmyButton("Keep browsing", { nav.go("shop") }, kind = ButtonKind.Ghost, small = true, modifier = Modifier.ruled(AmyColors.Bone))
                }
            }
        }
    }
}

// ── My Amy (the client's menu: projects, orders, appointments, favorites, account) ──

@Composable
fun MyAmyMenu(current: String) {
    val nav = LocalNav.current
    val links = listOf("studio" to "Projects", "orders" to "Orders", "appointments" to "Appointments", "favorites" to "Favorites", "account" to "Account")
    Column(Modifier.fillMaxWidth().underline().padding(horizontal = AmySpace.gutter).padding(top = 32.dp, bottom = 12.dp)) {
        Caps("My Amy", color = AmyColors.TextMuted)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(22.dp)) {
            links.forEach { (path, label) ->
                val on = path == current
                Text(
                    label + if (on) " —" else "",
                    Modifier.clickable { if (!on) nav.go(path) }.padding(vertical = 12.dp),
                    style = AmyType.body.copy(fontSize = 15.sp, color = if (on) AmyColors.Ink else AmyColors.TextMuted),
                )
            }
            Text("Sign out", Modifier.clickable { Session.signOut(); nav.home() }.padding(vertical = 12.dp),
                style = AmyType.body.copy(fontSize = 15.sp, color = AmyColors.TextMuted))
        }
    }
}

// ── Orders ────────────────────────────────────────────────────────────────────

private val STATUS_LABELS = mapOf(
    "pending_payment" to "Awaiting payment", "paid" to "In preparation", "payment_failed" to "Payment declined",
    "cancelled" to "Cancelled", "completed" to "Delivered",
)

@Composable
fun OrdersScreen() {
    val nav = LocalNav.current
    val scope = rememberCoroutineScope()
    val loader = rememberLoader { Network.api.orders().items.filter { it.status != "payment_failed" && it.status != "pending_payment" } }
    var busy by remember { mutableStateOf<String?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var confirmCancel by remember { mutableStateOf<Order?>(null) }
    var reviewing by remember { mutableStateOf<ReviewTarget?>(null) }
    var reviewed by remember { mutableStateOf(setOf<String>()) }

    AmyPage(current = "orders") {
        item("menu") { MyAmyMenu("orders") }
        item("title") {
            Column(Modifier.padding(horizontal = AmySpace.gutter, vertical = 40.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                DisplayTitle("Your", "orders", size = 52.sp)
                ErrorText(error)
            }
        }
        val list = loader.value
        if (list == null) {
            item("state") { Loaded(loader) {} }
        } else if (list.isEmpty()) {
            item("empty") {
                Column(Modifier.padding(horizontal = AmySpace.gutter), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    Paragraph("You have not ordered anything yet.")
                    LineLink("Explore the collections", { nav.go("shop") })
                }
            }
        } else {
            list.forEach { o ->
                item(o.id) {
                    Column(
                        Modifier.padding(horizontal = AmySpace.gutter).padding(bottom = 28.dp).fillMaxWidth().ruled()
                            .background(if (o.status == "paid") AmyColors.Bone else AmyColors.Paper),
                    ) {
                        Row(Modifier.fillMaxWidth().underline().padding(18.dp), verticalAlignment = Alignment.Top) {
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(o.number, style = AmyType.display(24.sp))
                                val n = o.items.sumOf { it.quantity }
                                Muted("Placed ${day(o.createdAt)} · $n ${if (n == 1) "piece" else "pieces"} · ${price(o.totalCents, o.currency)}", size = 12.sp)
                            }
                            Caps(STATUS_LABELS[o.status] ?: o.status, color = when (o.status) {
                                "completed" -> AmyColors.Success; "cancelled" -> AmyColors.Danger; else -> AmyColors.Ink
                            }, size = 9.sp)
                        }
                        o.items.forEach { item -> Shipment(o, item, item.product in reviewed) { reviewing = ReviewTarget("product", item.product, item.name, "Your piece") } }
                        if (o.status == "paid" && o.items.all { it.status == "pending" }) {
                            Caps(if (busy == o.id) "Cancelling…" else "Cancel this order",
                                Modifier.clickable(enabled = busy == null) { confirmCancel = o }.padding(18.dp), color = AmyColors.Danger)
                        }
                    }
                }
            }
        }
    }

    confirmCancel?.let { o ->
        AlertDialog(
            onDismissRequest = { confirmCancel = null },
            containerColor = AmyColors.Bone,
            title = { Text("Cancel ${o.number}?", style = AmyType.display(26.sp)) },
            text = { Paragraph("You will be refunded and the pieces go back to the ateliers.") },
            confirmButton = {
                AmyButton("Cancel the order", {
                    confirmCancel = null; busy = o.id; error = null
                    scope.launch {
                        runCatching { Network.api.cancelOrder(o.id) }.onSuccess { loader.reload() }.onFailure { error = friendlyMessage(it) }
                        busy = null
                    }
                }, kind = ButtonKind.Danger, small = true)
            },
            dismissButton = { AmyButton("Keep it", { confirmCancel = null }, kind = ButtonKind.Ghost, small = true) },
        )
    }
    reviewing?.let { target ->
        ReviewDialog(target) { published ->
            if (published) reviewed = reviewed + target.id
            reviewing = null
        }
    }
}

@Composable
private fun Shipment(o: Order, item: OrderItem, reviewedNow: Boolean, onReview: () -> Unit) {
    val nav = LocalNav.current
    Column(Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Photo(item.imageUrl, Modifier.size(64.dp, 76.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(item.name + if (item.quantity > 1) " × ${item.quantity}" else "", Modifier.clickable { nav.go("shop/${item.product}") }, style = AmyType.display(20.sp))
                Caps(price(item.priceCents * item.quantity, o.currency), color = AmyColors.TextMuted)
            }
        }
        when (item.status) {
            "cancelled" -> Text("Cancelled", style = AmyType.body.copy(fontSize = 13.sp, color = AmyColors.Danger))
            "delivered" -> if (reviewedNow) Muted("Thank you for your review", size = 13.sp) else LineLink("Write a review", onReview)
        }
        if (item.status != "cancelled") {
            val level = mapOf("pending" to 0, "shipped" to 1, "delivered" to 2)[item.status] ?: 0
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(Triple("Confirmed", level >= 0, o.paidAt ?: o.createdAt), Triple("Shipped", level >= 1, item.shippedAt), Triple("Delivered", level >= 2, item.deliveredAt))
                    .forEach { (label, done, date) ->
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Box(Modifier.fillMaxWidth().height(2.dp).background(if (done) AmyColors.Ink else AmyColors.Line))
                            Caps(label, color = if (done) AmyColors.Ink else AmyColors.TextMuted, size = 9.sp)
                            Muted(if (done) day(date).substringBeforeLast(" ") else "", size = 11.sp)
                        }
                    }
            }
            if (item.status == "shipped" && !item.trackingNumber.isNullOrBlank()) {
                Muted("${item.carrier ?: "Carrier"} · ${item.trackingNumber}", size = 12.sp)
            }
            // What the atelier posted while making the piece.
            if (item.diary.isNotEmpty()) {
                Caps("From the workshop", color = AmyColors.TextMuted)
                com.amy.app.ui.components.Diary(item.diary)
            }
        }
    }
}

// ── Review window ─────────────────────────────────────────────────────────────

data class ReviewTarget(val type: String, val id: String, val name: String, val caption: String)

private val WORDS = listOf("", "Disappointing", "Could be better", "Good", "Very good", "Exceptional")

@Composable
fun ReviewDialog(target: ReviewTarget, onClose: (published: Boolean) -> Unit) {
    val scope = rememberCoroutineScope()
    val user by Session.user.collectAsState()
    var rating by remember { mutableIntStateOf(0) }
    var title by remember { mutableStateOf("") }
    var comment by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val parts = (user?.name ?: "").split(" ")
    val publicName = if (parts.size > 1 && parts[1].isNotEmpty()) "${parts[0]} ${parts[1].first()}." else parts.firstOrNull() ?: ""

    Dialog(onDismissRequest = { onClose(false) }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(
            Modifier.padding(16.dp).fillMaxWidth().background(AmyColors.Bone).verticalScroll(rememberScrollState()).padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(22.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                Box(Modifier.size(48.dp).mood(if (target.type == "designer") "walnut" else "linen"))
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Caps(target.caption, color = AmyColors.TextMuted)
                    Text(target.name, style = AmyType.display(26.sp))
                }
                Text("×", Modifier.clickable { onClose(false) }.padding(8.dp), style = AmyType.body.copy(fontSize = 24.sp))
            }
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Caps("Your rating", color = AmyColors.TextMuted)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    (1..5).forEach { n ->
                        Text("★", Modifier.clickable { rating = n }.padding(end = 6.dp),
                            style = AmyType.body.copy(fontSize = 30.sp, color = if (n <= rating) AmyColors.Ink else AmyColors.Line))
                    }
                    Spacer(Modifier.width(12.dp))
                    Text(WORDS[rating], style = AmyType.display(20.sp, italic = true))
                }
            }
            AmyField("A title", title, { title = it.take(120) }, placeholder = "In a few words")
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                AmyField("Your words", comment, { comment = it.take(1000) }, multiline = true, placeholder = "What did you like? What should others know?")
                Muted("${comment.length} / 1 000", size = 11.sp)
            }
            Muted("Reviews are published under your first name and initial — “$publicName”. Only clients who received an order or completed a consultation may review.", size = 12.sp)
            ErrorText(error)
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                AmyButton("Later", { onClose(false) }, kind = ButtonKind.Ghost, small = true)
                AmyButton(if (busy) "Publishing…" else "Publish the review", {
                    if (rating == 0) { error = "Please choose a rating."; return@AmyButton }
                    if (comment.trim().length < 10) { error = "Please write at least 10 characters."; return@AmyButton }
                    busy = true; error = null
                    scope.launch {
                        try {
                            Network.api.writeReview(ReviewRequest(target.type, target.id, rating, title.trim(), comment.trim()))
                            onClose(true)
                        } catch (e: Exception) {
                            error = friendlyMessage(e)
                        } finally {
                            busy = false
                        }
                    }
                }, small = true, enabled = !busy)
            }
        }
    }
}

