package com.amy.app.data;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.annotations.SerializedName;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * The shapes of what the Amy API sends back. They mirror amy-web/src/app/core/shop/shop.models.ts
 * and core/auth/user.model.ts, so the app and the website read the same data the same way.
 * Every field that can be missing has a default, so a small API change never crashes the app.
 * Gson fills these classes from the JSON ("_id" in the JSON becomes the field "id").
 */
public final class Models {
    private Models() {}

    /** "" when the text is null: saves many null checks in the screens. */
    public static String or(String value, String fallback) {
        return value == null || value.trim().isEmpty() ? fallback : value;
    }

    // ── Accounts ──────────────────────────────────────────────────────────────

    public static class AmyUser {
        public String id;
        public String email = "";
        public String name = "";
        public String phone;
        public String avatarUrl;
        public String role = "client"; // client · designer · atelier · admin
        public String status = "active"; // active · pending · rejected · suspended
        public String rejectionReason;
        public DesignerProfile designerProfile;
        public AtelierProfile atelierProfile;
        public Verification verification;
        public String createdAt;
    }

    public static class DesignerProfile {
        public String studioName;
        public String tagline;
        public String bio;
        public String city;
        public List<String> specialties = new ArrayList<>();
        public Long hourlyRateCents;
        public Integer yearsOfPractice;
        public List<String> languages = new ArrayList<>();
        public String formats; // both · video · in_person
        public List<PortfolioItem> portfolio = new ArrayList<>();
        public double ratingAvg = 0;
        public int ratingCount = 0;
    }

    public static class AtelierProfile {
        public String shopName;
        public String description;
        public String city;
        public Integer foundedYear;
        public Integer craftspeople;
        public String shipsTo;
        public String returnsPolicy;
        public String leadTime;
        public double ratingAvg = 0;
        public int ratingCount = 0;
    }

    public static class PortfolioItem {
        @SerializedName("_id") public String id = "";
        public String title = "";
        public String description;
        public List<String> imageUrls = new ArrayList<>();
        public String createdAt;
    }

    public static class Verification {
        public List<VerificationDocument> documents = new ArrayList<>();
        public String submittedAt;
        public String infoRequest;
        public String infoRequestedAt;
    }

    public static class VerificationDocument {
        @SerializedName("_id") public String id;
        public String file;
        public String name = "";
        public String kind = "other"; // id · business · work · other
        public String contentType;
        public Long size;
        public String uploadedAt;
    }

    public static class RegisterRequest {
        public String name;
        public String role;
        public String phone;
        public RegisterDesigner designerProfile;
        public RegisterAtelier atelierProfile;

        public RegisterRequest(String name, String role) {
            this.name = name;
            this.role = role;
        }
    }

    public static class RegisterDesigner {
        public String studioName;
        public String city;
        public String bio;
        public List<String> specialties;
    }

    public static class RegisterAtelier {
        public String shopName;
        public String city;
        public String description;
    }

    /** The error shape every API error uses: { error: { status, code, message } } */
    public static class ApiErrorBody {
        public ApiErrorDetail error;
    }

    public static class ApiErrorDetail {
        public int status = 0;
        public String code = "";
        public String message = "";
    }

    // ── Shop ──────────────────────────────────────────────────────────────────

    public static class Category {
        @SerializedName("_id") public String id;
        public String name;
        public String slug = "";
        public String parent;
    }

    public static class AtelierRef {
        @SerializedName("_id") public String id = "";
        public String name = "";
        public String avatarUrl;
        public AtelierProfile atelierProfile;

        public String shopName() {
            return atelierProfile != null ? or(atelierProfile.shopName, name) : name;
        }
    }

    public static class PublicAtelier {
        public String id;
        public String name = "";
        public String avatarUrl;
        public AtelierProfile atelierProfile;

        public String shopName() {
            return atelierProfile != null ? or(atelierProfile.shopName, name) : name;
        }
    }

    public static class Dimensions {
        public Double width;
        public Double height;
        public Double depth;
    }

    public static class CategoryRef {
        @SerializedName("_id") public String id = "";
        public String name = "";
        public String slug = "";
    }

    public static class Product {
        @SerializedName("_id") public String id;
        public String name = "";
        public String description = "";
        public long priceCents = 0;
        public String currency = "TND";
        public int stock = 0;
        public List<String> imageUrls = new ArrayList<>();
        public String style;
        public String material;
        public String color;
        public Dimensions dimensionsCm;
        public double ratingAvg = 0;
        public int ratingCount = 0;
        public AtelierRef atelier;
        public CategoryRef category;
        public String createdAt;

        public String firstPhoto() {
            return imageUrls != null && !imageUrls.isEmpty() ? imageUrls.get(0) : null;
        }
    }

    /** One page of a list: { items, page, limit, total, totalPages }. */
    public static class Paged<T> {
        public List<T> items = new ArrayList<>();
        public int page = 1;
        public int limit = 20;
        public int total = 0;
        public int totalPages = 1;
    }

    public static class Review {
        @SerializedName("_id") public String id;
        public int rating = 0;
        public String title;
        public String comment = "";
        public NameOnly author;
        public String createdAt;
    }

    public static class NameOnly {
        public String name = "";
    }

    public static class CartLine {
        public String productId;
        public int quantity = 1;
        public Product product;
        public long lineTotalCents = 0;
        public boolean available = true;
        public String problem; // unavailable · not_enough_stock
    }

    public static class CartView {
        public List<CartLine> items = new ArrayList<>();
        public long totalCents = 0;
        public String currency = "TND";
        public boolean canCheckout = false;

        public int count() {
            int n = 0;
            if (items != null) for (CartLine l : items) n += l.quantity;
            return n;
        }
    }

    public static class ShippingAddress {
        public String fullName = "";
        public String phone = "";
        public String line1 = "";
        public String line2;
        public String city = "";
        public String postalCode;
        public String country = "Tunisia";
    }

    public static class OrderItem {
        @SerializedName("_id") public String id;
        public String product = "";
        /** An id, or the atelier itself (admin list). */
        public JsonElement atelier;
        public String name = "";
        public String imageUrl;
        public long priceCents = 0;
        public int quantity = 1;
        public String status = "pending"; // pending · shipped · delivered · cancelled
        public String shippedAt;
        public String deliveredAt;
        public String carrier;
        public String trackingNumber;
        /** The workshop diary: what the atelier shows the client while the piece is being made. */
        public List<DiaryEntry> diary = new ArrayList<>();

        public String atelierId() {
            if (atelier == null || atelier.isJsonNull()) return null;
            if (atelier.isJsonPrimitive()) return atelier.getAsString();
            if (atelier.isJsonObject() && atelier.getAsJsonObject().has("_id")) return atelier.getAsJsonObject().get("_id").getAsString();
            return null;
        }
    }

    public static class Order {
        @SerializedName("_id") public String id;
        public List<OrderItem> items = new ArrayList<>();
        public long totalCents = 0;
        public String currency = "TND";
        public String status = "paid"; // pending_payment · paid · payment_failed · cancelled · completed
        public ShippingAddress shippingAddress;
        public String paidAt;
        public String createdAt;
        public JsonElement user;

        /** The short order number shown to people: AMY-4F2A9C */
        public String number() {
            return "AMY-" + id.substring(Math.max(0, id.length() - 6)).toUpperCase(Locale.ROOT);
        }
    }

    public static class CheckoutRequest {
        public ShippingAddress shippingAddress;
        public String simulatePayment = "success";

        public CheckoutRequest(ShippingAddress address) {
            this.shippingAddress = address;
        }
    }

    public static class AddToCart {
        public String productId;
        public int quantity;

        public AddToCart(String productId, int quantity) {
            this.productId = productId;
            this.quantity = quantity;
        }
    }

    public static class Quantity {
        public int quantity;

        public Quantity(int quantity) {
            this.quantity = quantity;
        }
    }

    // ── Designers, favorites, appointments ─────────────────────────────────────────

    public static class Designer {
        public String id;
        public String name = "";
        public String avatarUrl;
        public DesignerProfile designerProfile = new DesignerProfile();

        public DesignerProfile profile() {
            return designerProfile != null ? designerProfile : new DesignerProfile();
        }
    }

    public static class Favorite {
        public String id = "";
        public String targetType = "product"; // product · design · designer
        public String targetId = "";
        public String createdAt;
        public FavoriteItem item;
    }

    public static class FavoriteItem {
        @SerializedName("_id") public String id = "";
        public String name;
        public String title;
        public Long priceCents;
        public String currency;
        public List<String> imageUrls = new ArrayList<>();
        public String status;
        public String avatarUrl;
        public DesignerProfile designerProfile;
    }

    public static class PersonRef {
        @SerializedName("_id") public String id = "";
        public String name = "";
        public String avatarUrl;
        public String email;
        public DesignerProfile designerProfile;
    }

    public static class ProjectRef {
        @SerializedName("_id") public String id = "";
        public String name = "";
        public String room;
    }

    public static class Appointment {
        @SerializedName("_id") public String id;
        public PersonRef client;
        public PersonRef designer;
        public ProjectRef project;
        public String startsAt = "";
        public int durationMinutes = 60;
        public String mode = "video"; // in_person · video
        public String message = "";
        public String status = "requested"; // requested · accepted · declined · cancelled · completed
        public String designerNote;
        public Long priceCents;
    }

    public static class AppointmentRequest {
        public String designer;
        public String project;
        public String startsAt;
        public int durationMinutes;
        public String mode;
        public String message;
    }

    public static class Note {
        public String note;

        public Note(String note) {
            this.note = note;
        }
    }

    public static class ReviewRequest {
        public String targetType;
        public String targetId;
        public int rating;
        public String title;
        public String comment;

        public ReviewRequest(String targetType, String targetId, int rating, String title, String comment) {
            this.targetType = targetType;
            this.targetId = targetId;
            this.rating = rating;
            this.title = title;
            this.comment = comment;
        }
    }

    // ── Discover (inspiration rooms, called "designs" by the API) ─────────────────

    public static class Look {
        @SerializedName("_id") public String id;
        public String title = "";
        public String description = "";
        public List<String> imageUrls = new ArrayList<>();
        public String room;
        public String style;
        /** Ids in the list; full pieces on the detail page. */
        public List<JsonElement> products = new ArrayList<>();
        public LookAuthor author;
        public String createdAt;
        public String status;

        public String firstPhoto() {
            return imageUrls != null && !imageUrls.isEmpty() ? imageUrls.get(0) : null;
        }
    }

    public static class LookAuthor {
        @SerializedName("_id") public String id = "";
        public String name = "";
        public String avatarUrl;
        public String role = "";
    }

    // ── Studio (a client's projects) ──────────────────────────────────────────────

    public static class BoardItem {
        @SerializedName("_id") public String id;
        public String type = "note"; // furniture · image · color · material · note
        /** The full piece when read from the API, its id when saving. */
        public JsonElement product;
        public JsonElement design;
        public String imageUrl;
        public String colorHex;
        public String label;
        public String text;
        public double x = 0;
        public double y = 0;
        public double width = 200;
        public double height = 200;
        public int z = 0;

        public BoardItem() {}

        public BoardItem(String type) {
            this.type = type;
        }

        /** A copy, to change one thing without touching the original (the board keeps a history for Undo). */
        public BoardItem copy() {
            BoardItem c = new BoardItem(type);
            c.id = id; c.product = product; c.design = design; c.imageUrl = imageUrl; c.colorHex = colorHex;
            c.label = label; c.text = text; c.x = x; c.y = y; c.width = width; c.height = height; c.z = z;
            return c;
        }
    }

    public static class SaveBoard {
        public List<BoardItem> items;

        public SaveBoard(List<BoardItem> items) {
            this.items = items;
        }
    }

    public static class Expense {
        @SerializedName("_id") public String id;
        public String label = "";
        public String category = "other"; // furniture · paint · labor · decor · other
        public long amountCents = 0;
        public boolean paid = false;
        public String date;
    }

    public static class ExpenseInput {
        public String label;
        public String category;
        public long amountCents;
        public boolean paid;

        public ExpenseInput(String label, String category, long amountCents, boolean paid) {
            this.label = label;
            this.category = category;
            this.amountCents = amountCents;
            this.paid = paid;
        }
    }

    public static class ExpensePaid {
        public boolean paid;

        public ExpensePaid(boolean paid) {
            this.paid = paid;
        }
    }

    public static class Project {
        @SerializedName("_id") public String id;
        public JsonElement owner;
        public JsonElement designer;
        public String name = "";
        public String room;
        public String style;
        public String description = "";
        public long budgetCents = 0;
        public String currency = "TND";
        public String status = "planning"; // planning · in_progress · done
        public List<BoardItem> moodboard = new ArrayList<>();
        public List<Expense> expenses = new ArrayList<>();
        public String createdAt;
        public String updatedAt;
    }

    public static class ProjectInput {
        public String name;
        public String room;
        public String style;
        public String description;
        public Long budgetCents;
        public String status;

        public ProjectInput(String name) {
            this.name = name;
        }
    }

    public static class Budget {
        public String currency = "TND";
        public long budgetCents = 0;
        public long spentCents = 0;
        public long paidCents = 0;
        public long remainingCents = 0;
        public boolean overBudget = false;
        public Map<String, Long> byCategory = new HashMap<>();
        public long moodboardFurnitureCents = 0;
    }

    public static class BoardToBag {
        public int added = 0;
        public int skipped = 0;
        public CartView cart = new CartView();
    }

    // ── Notifications ─────────────────────────────────────────────────────────────

    public static class Notice {
        @SerializedName("_id") public String id;
        public String title = "";
        public String body = "";
        public String link;
        public boolean read = false;
        public String createdAt;
    }

    public static class NoticeList {
        public List<Notice> items = new ArrayList<>();
        public int unread = 0;
    }

    // ── Files ─────────────────────────────────────────────────────────────────────

    public static class UploadedFile {
        public String id;
        public String url;
        public String name = "";
        public String contentType = "";
        public long size = 0;
    }

    // ── Designer & atelier spaces ─────────────────────────────────────────────────

    public static class MyPiece {
        @SerializedName("_id") public String id;
        public String name = "";
        public String description = "";
        public long priceCents = 0;
        public String currency = "TND";
        public int stock = 0;
        public List<String> imageUrls = new ArrayList<>();
        public String style;
        public String material;
        public String color;
        public Dimensions dimensionsCm;
        public String category = "";
        public String status = "active"; // active · archived · hidden
        public double ratingAvg = 0;
        public int ratingCount = 0;
        public String updatedAt;
    }

    public static class PieceInput {
        public String category;
        public String name;
        public String description;
        public long priceCents;
        public int stock;
        public String style;
        public String material;
        public String color;
        public Dimensions dimensionsCm;
        public String status;
        public List<String> imageUrls = new ArrayList<>();
    }

    public static class PieceStatus {
        public String status;

        public PieceStatus(String status) {
            this.status = status;
        }
    }

    public static class Sale {
        public String orderId;
        public String orderStatus = "paid";
        public PersonRef customer;
        public ShippingAddress shippingAddress;
        public String createdAt;
        public List<OrderItem> items = new ArrayList<>();

        public String number() {
            return "AMY-" + orderId.substring(Math.max(0, orderId.length() - 6)).toUpperCase(Locale.ROOT);
        }
    }

    /** A message from the Contact screen (POST /contact). Every admin receives it as a notification. */
    public static class ContactInput {
        public String name;
        public String email;
        public String topic;
        public String orderNumber;
        public String message;
    }

    /** One entry of the workshop diary (POST /orders/:id/items/:itemId/diary). */
    public static class DiaryEntry {
        @SerializedName("_id") public String id = "";
        public String step = "note"; // started · making · finishing · ready · note
        public String note = "";
        public String imageUrl;
        public String at;
    }

    public static class DiaryInput {
        public String step;
        public String note;
        public String imageUrl;

        public DiaryInput(String step, String note, String imageUrl) {
            this.step = step;
            this.note = note;
            this.imageUrl = imageUrl;
        }
    }

    public static class ItemUpdate {
        public String status;
        public String carrier;
        public String trackingNumber;

        public ItemUpdate(String status, String carrier, String trackingNumber) {
            this.status = status;
            this.carrier = carrier;
            this.trackingNumber = trackingNumber;
        }
    }

    public static class PortfolioInput {
        public String title;
        public String description;
        public List<String> imageUrls = new ArrayList<>();

        public PortfolioInput(String title, String description, List<String> imageUrls) {
            this.title = title;
            this.description = description;
            this.imageUrls = imageUrls;
        }
    }

    public static class SubmitVerification {
        public String message;

        public SubmitVerification(String message) {
            this.message = message;
        }
    }

    // ── Admin ─────────────────────────────────────────────────────────────────────

    public static class AdminStats {
        public Map<String, Integer> usersByRole = new HashMap<>();
        public int pendingApprovals = 0;
        public int activeProducts = 0;
        public Map<String, Integer> ordersByStatus = new HashMap<>();
        public long revenueCents = 0;
        public Last30 last30 = new Last30();
        public List<WeekTotal> weeks = new ArrayList<>();
        public List<NamedTotal> topAteliers = new ArrayList<>();
        public int hiddenReviews = 0;
    }

    public static class Last30 {
        public long salesCents = 0;
        public int orders = 0;
        public int consultations = 0;
        public int newClients = 0;
    }

    public static class WeekTotal {
        public String start = "";
        public long totalCents = 0;
    }

    public static class NamedTotal {
        public String name = "";
        public long totalCents = 0;
    }

    public static class CatalogUsage {
        public Map<String, Integer> categories = new HashMap<>();
        public Map<String, Integer> styles = new HashMap<>();
        public int categoryCount = 0;
    }

    public static class CategoryInput {
        public String name;
        public String slug;
        public String parent;

        public CategoryInput(String name, String slug, String parent) {
            this.name = name;
            this.slug = slug;
            this.parent = parent;
        }
    }

    public static class CategoryName {
        public String name;

        public CategoryName(String name) {
            this.name = name;
        }
    }

    public static class AdminUser {
        public String id;
        public String email = "";
        public String name = "";
        public String phone;
        public String avatarUrl;
        public String role = "client";
        public String status = "active";
        public String rejectionReason;
        public DesignerProfile designerProfile;
        public AtelierProfile atelierProfile;
        public Verification verification;
        public String createdAt;
    }

    public static class Reason {
        public String reason;

        public Reason(String reason) {
            this.reason = reason;
        }
    }

    public static class DraftRequest {
        public String kind;
        public String notes;

        public DraftRequest(String kind, String notes) {
            this.kind = kind;
            this.notes = notes;
        }
    }

    public static class MessageDraft {
        public String text = "";
        public boolean ai = false;
        public boolean aiAvailable = false;
    }

    public static class AdminReview {
        @SerializedName("_id") public String id;
        public int rating = 0;
        public String title;
        public String comment = "";
        public String status = "visible";
        public String targetType = "";
        public String targetId = "";
        public String targetName = "";
        public PersonRef author;
        public String createdAt;
    }

    /** Helper for JSON objects built by hand (board items keep a small copy of a piece). */
    public static JsonObject object() {
        return new JsonObject();
    }
}
