package com.amy.app.data

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

// The shapes of what the Amy API sends back. They mirror amy-web/src/app/core/shop/shop.models.ts
// and core/auth/user.model.ts, so the app and the website read the same data the same way.
// Every field that can be missing has a default, so a small API change never crashes the app.

// ── Accounts ──────────────────────────────────────────────────────────────────

@Serializable
data class AmyUser(
    val id: String,
    val email: String = "",
    val name: String = "",
    val phone: String? = null,
    val avatarUrl: String? = null,
    val role: String = "client", // client · designer · atelier · admin
    val status: String = "active", // active · pending · rejected · suspended
    val rejectionReason: String? = null,
    val designerProfile: DesignerProfile? = null,
    val atelierProfile: AtelierProfile? = null,
    val verification: Verification? = null,
    val createdAt: String? = null,
)

@Serializable
data class DesignerProfile(
    val studioName: String? = null,
    val tagline: String? = null,
    val bio: String? = null,
    val city: String? = null,
    val specialties: List<String> = emptyList(),
    val hourlyRateCents: Long? = null,
    val yearsOfPractice: Int? = null,
    val languages: List<String> = emptyList(),
    val formats: String? = null, // both · video · in_person
    val portfolio: List<PortfolioItem> = emptyList(),
    val ratingAvg: Double = 0.0,
    val ratingCount: Int = 0,
)

@Serializable
data class AtelierProfile(
    val shopName: String? = null,
    val description: String? = null,
    val city: String? = null,
    val foundedYear: Int? = null,
    val craftspeople: Int? = null,
    val shipsTo: String? = null,
    val returnsPolicy: String? = null,
    val leadTime: String? = null,
    val ratingAvg: Double = 0.0,
    val ratingCount: Int = 0,
)

@Serializable
data class PortfolioItem(
    @SerialName("_id") val id: String = "",
    val title: String = "",
    val description: String? = null,
    val imageUrls: List<String> = emptyList(),
    val createdAt: String? = null,
)

@Serializable
data class Verification(
    val documents: List<VerificationDocument> = emptyList(),
    val submittedAt: String? = null,
    val infoRequest: String? = null,
    val infoRequestedAt: String? = null,
)

@Serializable
data class VerificationDocument(
    @SerialName("_id") val id: String,
    val file: String,
    val name: String = "",
    val kind: String = "other", // id · business · work · other
    val contentType: String? = null,
    val size: Long? = null,
    val uploadedAt: String? = null,
)

@Serializable
data class RegisterRequest(
    val name: String,
    val role: String,
    val phone: String? = null,
    val designerProfile: RegisterDesigner? = null,
    val atelierProfile: RegisterAtelier? = null,
)

@Serializable
data class RegisterDesigner(val studioName: String? = null, val city: String? = null, val bio: String? = null, val specialties: List<String>? = null)

@Serializable
data class RegisterAtelier(val shopName: String? = null, val city: String? = null, val description: String? = null)

/** The error shape every API error uses: { error: { status, code, message } } */
@Serializable
data class ApiErrorBody(val error: ApiErrorDetail? = null)

@Serializable
data class ApiErrorDetail(val status: Int = 0, val code: String = "", val message: String = "")

// ── Shop ──────────────────────────────────────────────────────────────────────

@Serializable
data class Category(
    @SerialName("_id") val id: String,
    val name: String,
    val slug: String = "",
    val parent: String? = null,
)

@Serializable
data class AtelierRef(
    @SerialName("_id") val id: String = "",
    val name: String = "",
    val avatarUrl: String? = null,
    val atelierProfile: AtelierProfile? = null,
) {
    val shopName: String get() = atelierProfile?.shopName?.takeIf { it.isNotBlank() } ?: name
}

@Serializable
data class PublicAtelier(
    val id: String,
    val name: String = "",
    val avatarUrl: String? = null,
    val atelierProfile: AtelierProfile? = null,
) {
    val shopName: String get() = atelierProfile?.shopName?.takeIf { it.isNotBlank() } ?: name
}

@Serializable
data class Dimensions(val width: Double? = null, val height: Double? = null, val depth: Double? = null)

@Serializable
data class CategoryRef(@SerialName("_id") val id: String = "", val name: String = "", val slug: String = "")

@Serializable
data class Product(
    @SerialName("_id") val id: String,
    val name: String = "",
    val description: String = "",
    val priceCents: Long = 0,
    val currency: String = "TND",
    val stock: Int = 0,
    val imageUrls: List<String> = emptyList(),
    val style: String? = null,
    val material: String? = null,
    val color: String? = null,
    val dimensionsCm: Dimensions? = null,
    val ratingAvg: Double = 0.0,
    val ratingCount: Int = 0,
    val atelier: AtelierRef? = null,
    val category: CategoryRef? = null,
    val createdAt: String? = null,
)

@Serializable
data class Paged<T>(
    val items: List<T> = emptyList(),
    val page: Int = 1,
    val limit: Int = 20,
    val total: Int = 0,
    val totalPages: Int = 1,
)

@Serializable
data class Review(
    @SerialName("_id") val id: String,
    val rating: Int = 0,
    val title: String? = null,
    val comment: String = "",
    val author: NameOnly? = null,
    val createdAt: String? = null,
)

@Serializable
data class NameOnly(val name: String = "")

@Serializable
data class CartLine(
    val productId: String,
    val quantity: Int = 1,
    val product: Product? = null,
    val lineTotalCents: Long = 0,
    val available: Boolean = true,
    val problem: String? = null, // unavailable · not_enough_stock
)

@Serializable
data class CartView(
    val items: List<CartLine> = emptyList(),
    val totalCents: Long = 0,
    val currency: String = "TND",
    val canCheckout: Boolean = false,
) {
    val count: Int get() = items.sumOf { it.quantity }
}

@Serializable
data class ShippingAddress(
    val fullName: String = "",
    val phone: String = "",
    val line1: String = "",
    val line2: String? = null,
    val city: String = "",
    val postalCode: String? = null,
    val country: String = "Tunisia",
)

@Serializable
data class OrderItem(
    @SerialName("_id") val id: String,
    val product: String = "",
    val atelier: JsonElement? = null, // an id, or the atelier itself (admin list)
    val name: String = "",
    val imageUrl: String? = null,
    val priceCents: Long = 0,
    val quantity: Int = 1,
    val status: String = "pending", // pending · shipped · delivered · cancelled
    val shippedAt: String? = null,
    val deliveredAt: String? = null,
    val carrier: String? = null,
    val trackingNumber: String? = null,
    /** The workshop diary: what the atelier shows the client while the piece is being made. */
    val diary: List<DiaryEntry> = emptyList(),
) {
    val atelierId: String?
        get() = when (val a = atelier) {
            is JsonPrimitive -> a.contentOrNull
            is JsonObject -> (a["_id"] as? JsonPrimitive)?.contentOrNull
            else -> null
        }
}

@Serializable
data class Order(
    @SerialName("_id") val id: String,
    val items: List<OrderItem> = emptyList(),
    val totalCents: Long = 0,
    val currency: String = "TND",
    val status: String = "paid", // pending_payment · paid · payment_failed · cancelled · completed
    val shippingAddress: ShippingAddress? = null,
    val paidAt: String? = null,
    val createdAt: String? = null,
    val user: JsonElement? = null,
) {
    /** The short order number shown to people: AMY-4F2A9C */
    val number: String get() = "AMY-" + id.takeLast(6).uppercase()
}

@Serializable
data class CheckoutRequest(val shippingAddress: ShippingAddress, val simulatePayment: String = "success")

@Serializable
data class AddToCart(val productId: String, val quantity: Int = 1)

@Serializable
data class Quantity(val quantity: Int)

// ── Designers, favorites, appointments ─────────────────────────────────────────

@Serializable
data class Designer(
    val id: String,
    val name: String = "",
    val avatarUrl: String? = null,
    val designerProfile: DesignerProfile = DesignerProfile(),
)

@Serializable
data class Favorite(
    val id: String = "",
    val targetType: String = "product", // product · design · designer
    val targetId: String = "",
    val createdAt: String? = null,
    val item: FavoriteItem? = null,
)

@Serializable
data class FavoriteItem(
    @SerialName("_id") val id: String = "",
    val name: String? = null,
    val title: String? = null,
    val priceCents: Long? = null,
    val currency: String? = null,
    val imageUrls: List<String> = emptyList(),
    val status: String? = null,
    val avatarUrl: String? = null,
    val designerProfile: DesignerProfile? = null,
)

@Serializable
data class PersonRef(
    @SerialName("_id") val id: String = "",
    val name: String = "",
    val avatarUrl: String? = null,
    val email: String? = null,
    val designerProfile: DesignerProfile? = null,
)

@Serializable
data class ProjectRef(@SerialName("_id") val id: String = "", val name: String = "", val room: String? = null)

@Serializable
data class Appointment(
    @SerialName("_id") val id: String,
    val client: PersonRef? = null,
    val designer: PersonRef? = null,
    val project: ProjectRef? = null,
    val startsAt: String = "",
    val durationMinutes: Int = 60,
    val mode: String = "video", // in_person · video
    val message: String = "",
    val status: String = "requested", // requested · accepted · declined · cancelled · completed
    val designerNote: String? = null,
    val priceCents: Long? = null,
)

@Serializable
data class AppointmentRequest(
    val designer: String,
    val project: String? = null,
    val startsAt: String,
    val durationMinutes: Int,
    val mode: String,
    val message: String,
)

@Serializable
data class Note(val note: String? = null)

@Serializable
data class ReviewRequest(val targetType: String, val targetId: String, val rating: Int, val title: String, val comment: String)

// ── Discover (inspiration rooms, called "designs" by the API) ─────────────────

@Serializable
data class Look(
    @SerialName("_id") val id: String,
    val title: String = "",
    val description: String = "",
    val imageUrls: List<String> = emptyList(),
    val room: String? = null,
    val style: String? = null,
    /** Ids in the list; full pieces on the detail page. */
    val products: List<JsonElement> = emptyList(),
    val author: LookAuthor? = null,
    val createdAt: String? = null,
    val status: String? = null,
)

@Serializable
data class LookAuthor(@SerialName("_id") val id: String = "", val name: String = "", val avatarUrl: String? = null, val role: String = "")

// ── Studio (a client's projects) ──────────────────────────────────────────────

@Serializable
data class BoardItem(
    @SerialName("_id") val id: String? = null,
    val type: String = "note", // furniture · image · color · material · note
    /** The full piece when read from the API, its id when saving. */
    val product: JsonElement? = null,
    val design: JsonElement? = null,
    val imageUrl: String? = null,
    val colorHex: String? = null,
    val label: String? = null,
    val text: String? = null,
    val x: Double = 0.0,
    val y: Double = 0.0,
    val width: Double = 200.0,
    val height: Double = 200.0,
    val z: Int = 0,
)

@Serializable
data class SaveBoard(val items: List<BoardItem>)

@Serializable
data class Expense(
    @SerialName("_id") val id: String,
    val label: String = "",
    val category: String = "other", // furniture · paint · labor · decor · other
    val amountCents: Long = 0,
    val paid: Boolean = false,
    val date: String? = null,
)

@Serializable
data class ExpenseInput(val label: String, val category: String, val amountCents: Long, val paid: Boolean)

@Serializable
data class ExpensePaid(val paid: Boolean)

@Serializable
data class Project(
    @SerialName("_id") val id: String,
    val owner: JsonElement? = null,
    val designer: JsonElement? = null,
    val name: String = "",
    val room: String? = null,
    val style: String? = null,
    val description: String = "",
    val budgetCents: Long = 0,
    val currency: String = "TND",
    val status: String = "planning", // planning · in_progress · done
    val moodboard: List<BoardItem> = emptyList(),
    val expenses: List<Expense> = emptyList(),
    val createdAt: String? = null,
    val updatedAt: String? = null,
)

@Serializable
data class ProjectInput(
    val name: String,
    val room: String? = null,
    val style: String? = null,
    val description: String? = null,
    val budgetCents: Long? = null,
    val status: String? = null,
)

@Serializable
data class Budget(
    val currency: String = "TND",
    val budgetCents: Long = 0,
    val spentCents: Long = 0,
    val paidCents: Long = 0,
    val remainingCents: Long = 0,
    val overBudget: Boolean = false,
    val byCategory: Map<String, Long> = emptyMap(),
    val moodboardFurnitureCents: Long = 0,
)

@Serializable
data class BoardToBag(val added: Int = 0, val skipped: Int = 0, val cart: CartView = CartView())

// ── Notifications ─────────────────────────────────────────────────────────────

@Serializable
data class Notice(
    @SerialName("_id") val id: String,
    val title: String = "",
    val body: String = "",
    val link: String? = null,
    val read: Boolean = false,
    val createdAt: String? = null,
)

@Serializable
data class NoticeList(val items: List<Notice> = emptyList(), val unread: Int = 0)

// ── Files ─────────────────────────────────────────────────────────────────────

@Serializable
data class UploadedFile(val id: String, val url: String, val name: String = "", val contentType: String = "", val size: Long = 0)

// ── Designer & atelier spaces ─────────────────────────────────────────────────

@Serializable
data class MyPiece(
    @SerialName("_id") val id: String,
    val name: String = "",
    val description: String = "",
    val priceCents: Long = 0,
    val currency: String = "TND",
    val stock: Int = 0,
    val imageUrls: List<String> = emptyList(),
    val style: String? = null,
    val material: String? = null,
    val color: String? = null,
    val dimensionsCm: Dimensions? = null,
    val category: String = "",
    val status: String = "active", // active · archived · hidden
    val ratingAvg: Double = 0.0,
    val ratingCount: Int = 0,
    val updatedAt: String? = null,
)

@Serializable
data class PieceInput(
    val category: String,
    val name: String,
    val description: String,
    val priceCents: Long,
    val stock: Int,
    val style: String? = null,
    val material: String? = null,
    val color: String? = null,
    val dimensionsCm: Dimensions? = null,
    val status: String? = null,
    val imageUrls: List<String> = emptyList(),
)

@Serializable
data class PieceStatus(val status: String)

@Serializable
data class Sale(
    val orderId: String,
    val orderStatus: String = "paid",
    val customer: PersonRef? = null,
    val shippingAddress: ShippingAddress? = null,
    val createdAt: String? = null,
    val items: List<OrderItem> = emptyList(),
) {
    val number: String get() = "AMY-" + orderId.takeLast(6).uppercase()
}

/** A message from the Contact screen (POST /contact). Every admin receives it as a notification. */
@Serializable
data class ContactInput(val name: String, val email: String, val topic: String, val orderNumber: String? = null, val message: String)

/** One entry of the workshop diary (POST /orders/:id/items/:itemId/diary). */
@Serializable
data class DiaryEntry(
    @SerialName("_id") val id: String = "",
    val step: String = "note", // started · making · finishing · ready · note
    val note: String = "",
    val imageUrl: String? = null,
    val at: String? = null,
)

@Serializable
data class DiaryInput(val step: String, val note: String = "", val imageUrl: String? = null)

@Serializable
data class ItemUpdate(val status: String, val carrier: String? = null, val trackingNumber: String? = null)

@Serializable
data class PortfolioInput(val title: String, val description: String? = null, val imageUrls: List<String> = emptyList())

@Serializable
data class SubmitVerification(val message: String? = null)

// ── Admin ─────────────────────────────────────────────────────────────────────

@Serializable
data class AdminStats(
    val usersByRole: Map<String, Int> = emptyMap(),
    val pendingApprovals: Int = 0,
    val activeProducts: Int = 0,
    val ordersByStatus: Map<String, Int> = emptyMap(),
    val revenueCents: Long = 0,
    val last30: Last30 = Last30(),
    val weeks: List<WeekTotal> = emptyList(),
    val topAteliers: List<NamedTotal> = emptyList(),
    val hiddenReviews: Int = 0,
)

@Serializable
data class Last30(val salesCents: Long = 0, val orders: Int = 0, val consultations: Int = 0, val newClients: Int = 0)

@Serializable
data class WeekTotal(val start: String = "", val totalCents: Long = 0)

@Serializable
data class NamedTotal(val name: String = "", val totalCents: Long = 0)

@Serializable
data class CatalogUsage(val categories: Map<String, Int> = emptyMap(), val styles: Map<String, Int> = emptyMap(), val categoryCount: Int = 0)

@Serializable
data class CategoryInput(val name: String, val slug: String, val parent: String? = null)

@Serializable
data class CategoryName(val name: String)

@Serializable
data class AdminUser(
    val id: String,
    val email: String = "",
    val name: String = "",
    val phone: String? = null,
    val avatarUrl: String? = null,
    val role: String = "client",
    val status: String = "active",
    val rejectionReason: String? = null,
    val designerProfile: DesignerProfile? = null,
    val atelierProfile: AtelierProfile? = null,
    val verification: Verification? = null,
    val createdAt: String? = null,
)

@Serializable
data class Reason(val reason: String? = null)

@Serializable
data class DraftRequest(val kind: String, val notes: String = "")

@Serializable
data class MessageDraft(val text: String = "", val ai: Boolean = false, val aiAvailable: Boolean = false)

@Serializable
data class AdminReview(
    @SerialName("_id") val id: String,
    val rating: Int = 0,
    val title: String? = null,
    val comment: String = "",
    val status: String = "visible",
    val targetType: String = "",
    val targetId: String = "",
    val targetName: String = "",
    val author: PersonRef? = null,
    val createdAt: String? = null,
)
