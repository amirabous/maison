package com.amy.app.data;

import com.amy.app.data.Models.*;
import com.google.gson.JsonElement;

import java.util.List;
import java.util.Map;

import okhttp3.MultipartBody;
import okhttp3.RequestBody;
import okhttp3.ResponseBody;
import retrofit2.Call;
import retrofit2.http.Body;
import retrofit2.http.DELETE;
import retrofit2.http.GET;
import retrofit2.http.Multipart;
import retrofit2.http.PATCH;
import retrofit2.http.POST;
import retrofit2.http.PUT;
import retrofit2.http.Part;
import retrofit2.http.Path;
import retrofit2.http.Query;
import retrofit2.http.QueryMap;

/**
 * Every call the app makes to the Amy API (the same Express API as the website).
 * Retrofit turns each line into a real HTTP request: @GET("products") → GET http://…/api/v1/products
 * Each method gives back a Call: Net.get(call) runs it and returns the answer (see Net.java).
 */
public interface AmyApi {
    // ── Account ──
    @GET("users/me") Call<AmyUser> me();
    @POST("users/register") Call<AmyUser> register(@Body RegisterRequest body);
    /** "Delete my account" (the API refuses while an order or a consultation is still open). Answers 204. */
    @DELETE("users/me") Call<Void> deleteMe();
    @PATCH("users/me") Call<AmyUser> updateMe(@Body Map<String, Object> changes);
    @POST("users/me/portfolio") Call<PortfolioItem> addPortfolio(@Body PortfolioInput item);
    @PATCH("users/me/portfolio/{id}") Call<PortfolioItem> updatePortfolio(@Path("id") String id, @Body PortfolioInput item);
    @DELETE("users/me/portfolio/{id}") Call<ResponseBody> removePortfolio(@Path("id") String id);
    @Multipart @POST("users/me/verification/documents")
    Call<AmyUser> addDocument(@Part MultipartBody.Part file, @Part("kind") RequestBody kind);
    @DELETE("users/me/verification/documents/{id}") Call<AmyUser> removeDocument(@Path("id") String id);
    @POST("users/me/verification/submit") Call<AmyUser> submitVerification(@Body SubmitVerification body);

    // ── Contact (no sign-in needed) ──
    @POST("contact") Call<ResponseBody> contact(@Body ContactInput message);

    // ── Files & notifications ──
    @Multipart @POST("files") Call<UploadedFile> upload(@Part MultipartBody.Part file);
    @GET("notifications") Call<NoticeList> notifications();
    @POST("notifications/read-all") Call<ResponseBody> readAll();
    @POST("notifications/{id}/read") Call<ResponseBody> readOne(@Path("id") String id);

    // ── Shop ──
    @GET("categories") Call<List<Category>> categories();
    @GET("products") Call<Paged<Product>> products(@QueryMap Map<String, String> filters);
    @GET("products/{id}") Call<Product> product(@Path("id") String id);
    @GET("ateliers") Call<Paged<PublicAtelier>> ateliers(@Query("limit") int limit, @Query("sort") String sort);
    @GET("ateliers/{id}") Call<PublicAtelier> atelier(@Path("id") String id);
    @GET("reviews") Call<Paged<Review>> reviews(@Query("targetType") String type, @Query("targetId") String id, @Query("limit") int limit);
    @POST("reviews") Call<Review> writeReview(@Body ReviewRequest review);

    @GET("cart") Call<CartView> cart();
    @POST("cart/items") Call<CartView> addToCart(@Body AddToCart body);
    @PUT("cart/items/{id}") Call<CartView> setQuantity(@Path("id") String productId, @Body Quantity body);
    @DELETE("cart/items/{id}") Call<CartView> removeFromCart(@Path("id") String productId);

    @POST("orders/checkout") Call<Order> checkout(@Body CheckoutRequest body);
    @GET("orders") Call<Paged<Order>> orders(@Query("limit") int limit);
    @GET("orders/{id}") Call<Order> order(@Path("id") String id);
    @POST("orders/{id}/cancel") Call<Order> cancelOrder(@Path("id") String id);

    // ── Favorites ──
    @GET("favorites") Call<List<Favorite>> favorites(@Query("type") String type);
    @PUT("favorites/{type}/{id}") Call<ResponseBody> addFavorite(@Path("type") String type, @Path("id") String id);
    @DELETE("favorites/{type}/{id}") Call<ResponseBody> removeFavorite(@Path("type") String type, @Path("id") String id);

    // ── Designers & appointments ──
    @GET("designers") Call<Paged<Designer>> designers(@QueryMap Map<String, String> filters);
    @GET("designers/{id}") Call<Designer> designer(@Path("id") String id);
    @GET("appointments") Call<Paged<Appointment>> appointments(@Query("limit") int limit);
    @POST("appointments") Call<Appointment> book(@Body AppointmentRequest body);
    @POST("appointments/{id}/{action}") Call<Appointment> appointmentAction(@Path("id") String id, @Path("action") String action, @Body Note note);

    // ── Discover & studio ──
    @GET("designs") Call<Paged<Look>> looks(@QueryMap Map<String, String> filters);
    @GET("designs/{id}") Call<Look> look(@Path("id") String id);
    @GET("projects") Call<List<Project>> projects();
    @GET("projects/{id}") Call<Project> project(@Path("id") String id);
    @POST("projects") Call<Project> createProject(@Body ProjectInput input);
    @PATCH("projects/{id}") Call<Project> updateProject(@Path("id") String id, @Body ProjectInput input);
    @DELETE("projects/{id}") Call<ResponseBody> deleteProject(@Path("id") String id);
    @GET("projects/{id}/budget") Call<Budget> budget(@Path("id") String id);
    @PUT("projects/{id}/moodboard") Call<List<BoardItem>> saveBoard(@Path("id") String id, @Body SaveBoard body);
    @POST("projects/{id}/moodboard/add-to-cart") Call<BoardToBag> boardToBag(@Path("id") String id);
    @POST("projects/{id}/expenses") Call<Expense> addExpense(@Path("id") String id, @Body ExpenseInput e);
    @PATCH("projects/{id}/expenses/{eid}") Call<Expense> setExpensePaid(@Path("id") String id, @Path("eid") String eid, @Body ExpensePaid e);
    @DELETE("projects/{id}/expenses/{eid}") Call<ResponseBody> deleteExpense(@Path("id") String id, @Path("eid") String eid);

    // ── Atelier space ──
    @GET("products/mine") Call<Paged<MyPiece>> myPieces(@Query("limit") int limit);
    @POST("products") Call<MyPiece> createPiece(@Body PieceInput input);
    @PATCH("products/{id}") Call<MyPiece> updatePiece(@Path("id") String id, @Body PieceInput input);
    @PATCH("products/{id}") Call<MyPiece> setPieceStatus(@Path("id") String id, @Body PieceStatus input);
    @GET("orders/sales") Call<Paged<Sale>> sales(@Query("limit") int limit);
    @POST("orders/{id}/items/{itemId}/diary") Call<Order> postDiary(@Path("id") String orderId, @Path("itemId") String itemId, @Body DiaryInput entry);
    @PATCH("orders/{id}/items/{itemId}") Call<Order> updateItem(@Path("id") String orderId, @Path("itemId") String itemId, @Body ItemUpdate body);

    // ── Admin space ──
    @GET("admin/stats") Call<AdminStats> adminStats();
    @GET("admin/approvals") Call<List<AdminUser>> approvals();
    @GET("admin/users") Call<Paged<AdminUser>> adminUsers(@QueryMap Map<String, String> filters);
    @POST("admin/users/{id}/{action}") Call<AdminUser> userAction(@Path("id") String id, @Path("action") String action, @Body Reason body);
    @POST("admin/users/{id}/draft-message") Call<MessageDraft> draftMessage(@Path("id") String id, @Body DraftRequest body);
    @GET("admin/reviews") Call<Paged<AdminReview>> adminReviews(@Query("limit") int limit);
    @GET("admin/designs") Call<Paged<Look>> adminLooks(@Query("limit") int limit);
    @GET("admin/orders") Call<Paged<Order>> adminOrders(@Query("status") String status, @Query("limit") int limit);
    @GET("admin/catalog-usage") Call<CatalogUsage> catalogUsage();
    @POST("admin/{kind}/{id}/{action}") Call<ResponseBody> setVisible(@Path("kind") String kind, @Path("id") String id, @Path("action") String action);
    @POST("categories") Call<Category> createCategory(@Body CategoryInput input);
    @PATCH("categories/{id}") Call<Category> renameCategory(@Path("id") String id, @Body CategoryName body);
    @DELETE("categories/{id}") Call<ResponseBody> deleteCategory(@Path("id") String id);

    /** Used by Studio when the board needs a full piece from its id. */
    @GET("products/{id}") Call<JsonElement> productJson(@Path("id") String id);
}
