package com.amy.app.data

import com.amy.app.BuildConfig
import com.google.android.gms.tasks.Tasks
import com.google.firebase.auth.FirebaseAuth
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.RequestBody
import okhttp3.ResponseBody
import retrofit2.HttpException
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.Multipart
import retrofit2.http.PATCH
import retrofit2.http.POST
import retrofit2.http.PUT
import retrofit2.http.Part
import retrofit2.http.Path
import retrofit2.http.Query
import retrofit2.http.QueryMap
import java.io.IOException
import java.util.concurrent.TimeUnit

/**
 * Every call the app makes to the Amy API (the same Express API as the website).
 * Retrofit turns each line into a real HTTP request: @GET("products") → GET http://…/api/v1/products
 */
interface AmyApi {
    // ── Account ──
    @GET("users/me") suspend fun me(): AmyUser
    @POST("users/register") suspend fun register(@Body body: RegisterRequest): AmyUser
    /** "Delete my account" (the API refuses while an order or a consultation is still open). Answers 204. */
    @DELETE("users/me") suspend fun deleteMe(): retrofit2.Response<Unit>
    @PATCH("users/me") suspend fun updateMe(@Body changes: Map<String, @JvmSuppressWildcards kotlinx.serialization.json.JsonElement>): AmyUser
    @POST("users/me/portfolio") suspend fun addPortfolio(@Body item: PortfolioInput): PortfolioItem
    @PATCH("users/me/portfolio/{id}") suspend fun updatePortfolio(@Path("id") id: String, @Body item: PortfolioInput): PortfolioItem
    @DELETE("users/me/portfolio/{id}") suspend fun removePortfolio(@Path("id") id: String): ResponseBody
    @Multipart @POST("users/me/verification/documents")
    suspend fun addDocument(@Part file: MultipartBody.Part, @Part("kind") kind: RequestBody): AmyUser
    @DELETE("users/me/verification/documents/{id}") suspend fun removeDocument(@Path("id") id: String): AmyUser
    @POST("users/me/verification/submit") suspend fun submitVerification(@Body body: SubmitVerification): AmyUser

    // ── Contact (no sign-in needed) ──
    @POST("contact") suspend fun contact(@Body message: ContactInput): ResponseBody

    // ── Files & notifications ──
    @Multipart @POST("files") suspend fun upload(@Part file: MultipartBody.Part): UploadedFile
    @GET("notifications") suspend fun notifications(): NoticeList
    @POST("notifications/read-all") suspend fun readAll(): ResponseBody
    @POST("notifications/{id}/read") suspend fun readOne(@Path("id") id: String): ResponseBody

    // ── Shop ──
    @GET("categories") suspend fun categories(): List<Category>
    @GET("products") suspend fun products(@QueryMap filters: Map<String, String>): Paged<Product>
    @GET("products/{id}") suspend fun product(@Path("id") id: String): Product
    @GET("ateliers") suspend fun ateliers(@Query("limit") limit: Int = 50, @Query("sort") sort: String = "name"): Paged<PublicAtelier>
    @GET("ateliers/{id}") suspend fun atelier(@Path("id") id: String): PublicAtelier
    @GET("reviews") suspend fun reviews(@Query("targetType") type: String, @Query("targetId") id: String, @Query("limit") limit: Int = 5): Paged<Review>
    @POST("reviews") suspend fun writeReview(@Body review: ReviewRequest): Review

    @GET("cart") suspend fun cart(): CartView
    @POST("cart/items") suspend fun addToCart(@Body body: AddToCart): CartView
    @PUT("cart/items/{id}") suspend fun setQuantity(@Path("id") productId: String, @Body body: Quantity): CartView
    @DELETE("cart/items/{id}") suspend fun removeFromCart(@Path("id") productId: String): CartView

    @POST("orders/checkout") suspend fun checkout(@Body body: CheckoutRequest): Order
    @GET("orders") suspend fun orders(@Query("limit") limit: Int = 50): Paged<Order>
    @GET("orders/{id}") suspend fun order(@Path("id") id: String): Order
    @POST("orders/{id}/cancel") suspend fun cancelOrder(@Path("id") id: String): Order

    // ── Favorites ──
    @GET("favorites") suspend fun favorites(@Query("type") type: String? = null): List<Favorite>
    @PUT("favorites/{type}/{id}") suspend fun addFavorite(@Path("type") type: String, @Path("id") id: String): ResponseBody
    @DELETE("favorites/{type}/{id}") suspend fun removeFavorite(@Path("type") type: String, @Path("id") id: String): ResponseBody

    // ── Designers & appointments ──
    @GET("designers") suspend fun designers(@QueryMap filters: Map<String, String>): Paged<Designer>
    @GET("designers/{id}") suspend fun designer(@Path("id") id: String): Designer
    @GET("appointments") suspend fun appointments(@Query("limit") limit: Int = 100): Paged<Appointment>
    @POST("appointments") suspend fun book(@Body body: AppointmentRequest): Appointment
    @POST("appointments/{id}/{action}") suspend fun appointmentAction(@Path("id") id: String, @Path("action") action: String, @Body note: Note): Appointment

    // ── Discover & studio ──
    @GET("designs") suspend fun looks(@QueryMap filters: Map<String, String>): Paged<Look>
    @GET("designs/{id}") suspend fun look(@Path("id") id: String): Look
    @GET("projects") suspend fun projects(): List<Project>
    @GET("projects/{id}") suspend fun project(@Path("id") id: String): Project
    @POST("projects") suspend fun createProject(@Body input: ProjectInput): Project
    @PATCH("projects/{id}") suspend fun updateProject(@Path("id") id: String, @Body input: ProjectInput): Project
    @DELETE("projects/{id}") suspend fun deleteProject(@Path("id") id: String): ResponseBody
    @GET("projects/{id}/budget") suspend fun budget(@Path("id") id: String): Budget
    @PUT("projects/{id}/moodboard") suspend fun saveBoard(@Path("id") id: String, @Body body: SaveBoard): List<BoardItem>
    @POST("projects/{id}/moodboard/add-to-cart") suspend fun boardToBag(@Path("id") id: String): BoardToBag
    @POST("projects/{id}/expenses") suspend fun addExpense(@Path("id") id: String, @Body e: ExpenseInput): Expense
    @PATCH("projects/{id}/expenses/{eid}") suspend fun setExpensePaid(@Path("id") id: String, @Path("eid") eid: String, @Body e: ExpensePaid): Expense
    @DELETE("projects/{id}/expenses/{eid}") suspend fun deleteExpense(@Path("id") id: String, @Path("eid") eid: String): ResponseBody

    // ── Atelier space ──
    @GET("products/mine") suspend fun myPieces(@Query("limit") limit: Int = 100): Paged<MyPiece>
    @POST("products") suspend fun createPiece(@Body input: PieceInput): MyPiece
    @PATCH("products/{id}") suspend fun updatePiece(@Path("id") id: String, @Body input: PieceInput): MyPiece
    @PATCH("products/{id}") suspend fun setPieceStatus(@Path("id") id: String, @Body input: PieceStatus): MyPiece
    @GET("orders/sales") suspend fun sales(@Query("limit") limit: Int = 100): Paged<Sale>
    @POST("orders/{id}/items/{itemId}/diary") suspend fun postDiary(@Path("id") orderId: String, @Path("itemId") itemId: String, @Body entry: DiaryInput): Order
    @PATCH("orders/{id}/items/{itemId}") suspend fun updateItem(@Path("id") orderId: String, @Path("itemId") itemId: String, @Body body: ItemUpdate): Order

    // ── Admin space ──
    @GET("admin/stats") suspend fun adminStats(): AdminStats
    @GET("admin/approvals") suspend fun approvals(): List<AdminUser>
    @GET("admin/users") suspend fun adminUsers(@QueryMap filters: Map<String, String>): Paged<AdminUser>
    @POST("admin/users/{id}/{action}") suspend fun userAction(@Path("id") id: String, @Path("action") action: String, @Body body: Reason): AdminUser
    @POST("admin/users/{id}/draft-message") suspend fun draftMessage(@Path("id") id: String, @Body body: DraftRequest): MessageDraft
    @GET("admin/reviews") suspend fun adminReviews(@Query("limit") limit: Int = 100): Paged<AdminReview>
    @GET("admin/designs") suspend fun adminLooks(@Query("limit") limit: Int = 100): Paged<Look>
    @GET("admin/orders") suspend fun adminOrders(@Query("status") status: String? = null, @Query("limit") limit: Int = 100): Paged<Order>
    @GET("admin/catalog-usage") suspend fun catalogUsage(): CatalogUsage
    @POST("admin/{kind}/{id}/{action}") suspend fun setVisible(@Path("kind") kind: String, @Path("id") id: String, @Path("action") action: String): ResponseBody
    @POST("categories") suspend fun createCategory(@Body input: CategoryInput): Category
    @PATCH("categories/{id}") suspend fun renameCategory(@Path("id") id: String, @Body body: CategoryName): Category
    @DELETE("categories/{id}") suspend fun deleteCategory(@Path("id") id: String): ResponseBody
}

object Network {
    val json = Json {
        ignoreUnknownKeys = true // the API may send more fields than the app uses
        coerceInputValues = true // a null where we expect a value → use the default
        explicitNulls = false // do not send "field": null for things we leave empty
        encodeDefaults = true
    }

    /** Adds "Authorization: Bearer <Firebase token>" to every call, like the website's auth.interceptor.ts. */
    private val client = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .addInterceptor { chain ->
            val user = FirebaseAuth.getInstance().currentUser
            val token = user?.let {
                runCatching { Tasks.await(it.getIdToken(false), 10, TimeUnit.SECONDS).token }
                    .onFailure { e -> android.util.Log.w("Amy", "No sign-in token: ${e.javaClass.simpleName}: ${e.message}") }
                    .getOrNull()
            }
            val request = chain.request().newBuilder().apply {
                if (token != null) header("Authorization", "Bearer $token")
            }.build()
            chain.proceed(request)
        }
        .build()

    val api: AmyApi = Retrofit.Builder()
        .baseUrl(BuildConfig.API_URL)
        .client(client)
        .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
        .build()
        .create(AmyApi::class.java)

    /** The same client, for loading photos (Coil) so they share the connection pool. */
    val http: OkHttpClient get() = client
}

/** A problem we can show to people, in plain words (like the website's friendlyError()). */
class AmyError(message: String, val code: String = "") : Exception(message)

fun friendlyMessage(error: Throwable): String {
    android.util.Log.w("Amy", "API problem", error) // the full error, for Logcat in Android Studio
    return plainMessage(error)
}

private fun plainMessage(error: Throwable): String = when (error) {
    is AmyError -> error.message ?: "Something went wrong. Please try again."
    is HttpException -> {
        val body = runCatching { error.response()?.errorBody()?.string() }.getOrNull()
        val parsed = body?.let { runCatching { Network.json.decodeFromString(ApiErrorBody.serializer(), it) }.getOrNull() }
        when {
            error.code() >= 502 -> "The Amy server is not reachable. Is the API running?"
            parsed?.error?.message?.isNotBlank() == true -> parsed.error.message
            else -> "Something went wrong. Please try again."
        }
    }
    is IOException -> "The Amy server is not reachable. Is the API running?"
    is com.google.firebase.auth.FirebaseAuthException -> firebaseMessage(error.errorCode)
    is com.google.firebase.FirebaseNetworkException -> "No internet connection."
    is com.google.firebase.FirebaseTooManyRequestsException -> "Too many attempts. Please wait a moment and try again."
    else -> error.message ?: "Something went wrong. Please try again."
}

/** The API's error code ("NOT_REGISTERED"), or null. */
fun apiErrorCode(error: Throwable): String? {
    if (error !is HttpException) return null
    val body = runCatching { error.response()?.errorBody()?.string() }.getOrNull() ?: return null
    return runCatching { Network.json.decodeFromString(ApiErrorBody.serializer(), body).error?.code }.getOrNull()
}

private fun firebaseMessage(code: String): String = when (code) {
    "ERROR_INVALID_EMAIL" -> "This email address does not look right."
    "ERROR_INVALID_CREDENTIAL", "ERROR_WRONG_PASSWORD", "ERROR_USER_NOT_FOUND" -> "Wrong email or password."
    "ERROR_EMAIL_ALREADY_IN_USE" -> "An account already exists with this email. Try signing in."
    "ERROR_WEAK_PASSWORD" -> "Choose a stronger password (at least 6 characters)."
    "ERROR_TOO_MANY_REQUESTS" -> "Too many attempts. Please wait a moment and try again."
    "ERROR_REQUIRES_RECENT_LOGIN" -> "For your security, please sign in again before changing this."
    else -> "Something went wrong. Please try again."
}

/** Photo links saved by the website point at localhost (the Mac). The phone reaches the Mac through API_URL instead. */
object Urls {
    private val apiRoot = BuildConfig.API_URL.removeSuffix("/").removeSuffix("/api/v1")
    private val localhost = Regex("^https?://(localhost|127\\.0\\.0\\.1)(:\\d+)?(?=/api/)")

    fun forPhone(url: String?): String? = url?.replace(localhost, apiRoot)

    /** What we save in the database: the same form the website saves, so photos added on the phone also show on the website. */
    fun forDatabase(url: String): String = url.replace(Regex("^https?://[^/]+(?=/api/v1/files/)"), "http://localhost:4200")
}
