package com.amy.app.data;

import android.util.Log;

import com.amy.app.BuildConfig;
import com.amy.app.data.Models.ApiErrorBody;
import com.google.android.gms.tasks.Tasks;
import com.google.firebase.FirebaseNetworkException;
import com.google.firebase.FirebaseTooManyRequestsException;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseAuthException;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.auth.GetTokenResult;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;

import java.io.IOException;
import java.util.concurrent.TimeUnit;

import okhttp3.OkHttpClient;
import okhttp3.Request;
import retrofit2.Call;
import retrofit2.HttpException;
import retrofit2.Response;
import retrofit2.Retrofit;
import retrofit2.converter.gson.GsonConverterFactory;

/**
 * The connection to the Amy API: one HTTP client, one Retrofit, and plain-words error messages.
 * Every call runs in the background (see Work.java), never on the screen's thread.
 */
public final class Net {
    private Net() {}

    /** Turns JSON into Java objects and back. Empty fields are not sent (like the website). */
    public static final Gson gson = new GsonBuilder()
            // Some answers send a category as just its id ("abc123") instead of a full object.
            .registerTypeAdapter(Models.CategoryRef.class,
                    (com.google.gson.JsonDeserializer<Models.CategoryRef>) (json, type, ctx) -> {
                        Models.CategoryRef ref = new Models.CategoryRef();
                        if (json == null || json.isJsonNull()) return null;
                        if (json.isJsonPrimitive()) {
                            ref.id = json.getAsString();
                            return ref;
                        }
                        com.google.gson.JsonObject o = json.getAsJsonObject();
                        if (o.has("_id") && !o.get("_id").isJsonNull()) ref.id = o.get("_id").getAsString();
                        if (o.has("name") && !o.get("name").isJsonNull()) ref.name = o.get("name").getAsString();
                        if (o.has("slug") && !o.get("slug").isJsonNull()) ref.slug = o.get("slug").getAsString();
                        return ref;
                    })
            .create();

    /** Adds "Authorization: Bearer <Firebase token>" to every call, like the website's auth.interceptor.ts. */
    private static final OkHttpClient client = new OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .addInterceptor(chain -> {
                String token = null;
                FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
                if (user != null) {
                    try {
                        GetTokenResult result = Tasks.await(user.getIdToken(false), 10, TimeUnit.SECONDS);
                        token = result.getToken();
                    } catch (Exception e) {
                        Log.w("Amy", "No sign-in token: " + e);
                    }
                }
                Request.Builder request = chain.request().newBuilder();
                if (token != null) request.header("Authorization", "Bearer " + token);
                return chain.proceed(request.build());
            })
            .build();

    private static final AmyApi api = new Retrofit.Builder()
            .baseUrl(BuildConfig.API_URL)
            .client(client)
            .addConverterFactory(GsonConverterFactory.create(gson))
            .build()
            .create(AmyApi.class);

    public static AmyApi api() {
        return api;
    }

    /** The same client, for photos (Glide) and downloads, so they share the connection pool. */
    public static OkHttpClient http() {
        return client;
    }

    /**
     * Runs a call and returns its answer. Must be called in the background (Work.run).
     * A refusal from the API (404, 409…) becomes an HttpException, read by message() below.
     */
    public static <T> T get(Call<T> call) throws IOException {
        Response<T> response = call.execute();
        if (!response.isSuccessful()) throw new HttpException(response);
        return response.body();
    }

    /** A problem we can show to people, in plain words (like the website's friendlyError()). */
    public static String message(Throwable error) {
        Log.w("Amy", "API problem", error); // the full error, for Logcat in Android Studio
        if (error instanceof AmyError) return or(error.getMessage());
        if (error instanceof HttpException) {
            HttpException http = (HttpException) error;
            if (http.code() >= 502) return "The Amy server is not reachable. Is the API running?";
            ApiErrorBody body = errorBody(http);
            if (body != null && body.error != null && body.error.message != null && !body.error.message.trim().isEmpty()) {
                return body.error.message;
            }
            return "Something went wrong. Please try again.";
        }
        if (error instanceof IOException) return "The Amy server is not reachable. Is the API running?";
        if (error instanceof FirebaseAuthException) return firebaseMessage(((FirebaseAuthException) error).getErrorCode());
        if (error instanceof FirebaseNetworkException) return "No internet connection.";
        if (error instanceof FirebaseTooManyRequestsException) return "Too many attempts. Please wait a moment and try again.";
        // Firebase's Tasks.await() wraps the real problem: show that one.
        if (error instanceof java.util.concurrent.ExecutionException && error.getCause() != null) return message(error.getCause());
        return or(error.getMessage());
    }

    /** The API's error code ("NOT_REGISTERED"), or null. */
    public static String code(Throwable error) {
        if (!(error instanceof HttpException)) return null;
        ApiErrorBody body = errorBody((HttpException) error);
        return body != null && body.error != null ? body.error.code : null;
    }

    /** The error body can be read only once, so it is kept on the exception after the first read. */
    private static final java.util.Map<HttpException, ApiErrorBody> read = java.util.Collections.synchronizedMap(new java.util.WeakHashMap<>());

    private static ApiErrorBody errorBody(HttpException http) {
        if (read.containsKey(http)) return read.get(http);
        ApiErrorBody body = null;
        try {
            Response<?> response = http.response();
            if (response != null && response.errorBody() != null) {
                body = gson.fromJson(response.errorBody().string(), ApiErrorBody.class);
            }
        } catch (Exception ignored) {
            // not JSON: keep the general message
        }
        read.put(http, body);
        return body;
    }

    private static String or(String message) {
        return message == null || message.isEmpty() ? "Something went wrong. Please try again." : message;
    }

    private static String firebaseMessage(String code) {
        switch (code) {
            case "ERROR_INVALID_EMAIL": return "This email address does not look right.";
            case "ERROR_INVALID_CREDENTIAL":
            case "ERROR_WRONG_PASSWORD":
            case "ERROR_USER_NOT_FOUND": return "Wrong email or password.";
            case "ERROR_EMAIL_ALREADY_IN_USE": return "An account already exists with this email. Try signing in.";
            case "ERROR_WEAK_PASSWORD": return "Choose a stronger password (at least 6 characters).";
            case "ERROR_TOO_MANY_REQUESTS": return "Too many attempts. Please wait a moment and try again.";
            case "ERROR_REQUIRES_RECENT_LOGIN": return "For your security, please sign in again before changing this.";
            default: return "Something went wrong. Please try again.";
        }
    }
}
