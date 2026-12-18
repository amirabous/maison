package com.amy.app.data;

import android.app.Activity;
import android.os.CancellationSignal;
import android.util.Log;

import androidx.credentials.CredentialManager;
import androidx.credentials.CredentialManagerCallback;
import androidx.credentials.GetCredentialRequest;
import androidx.credentials.GetCredentialResponse;
import androidx.credentials.exceptions.GetCredentialCancellationException;
import androidx.credentials.exceptions.GetCredentialException;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;

import com.amy.app.BuildConfig;
import com.amy.app.data.Models.AmyUser;
import com.amy.app.data.Models.CartView;
import com.amy.app.data.Models.NoticeList;
import com.amy.app.data.Models.RegisterRequest;
import com.google.android.gms.tasks.Tasks;
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption;
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential;
import com.google.firebase.auth.AuthCredential;
import com.google.firebase.auth.AuthResult;
import com.google.firebase.auth.EmailAuthProvider;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.auth.GoogleAuthProvider;
import com.google.firebase.auth.UserInfo;
import com.google.firebase.auth.UserProfileChangeRequest;

import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Executors;

/**
 * Who is using the app, shared by every screen: Firebase login + the Amy account (/users/me),
 * the number of pieces in the bag and the unread notices.
 * Screens "observe" the LiveData below, so the header updates by itself when the bag changes.
 *
 * The methods that talk to Firebase or the API are slow: call them inside Work.run(...).
 */
public final class Session {
    private Session() {}

    /** Where the person is with signing in (same states as the website's AuthStore). */
    public enum AuthState { LOADING, SIGNED_OUT, NEEDS_REGISTRATION, READY, ERROR }

    private static boolean signingUp = false;
    private static boolean started = false;

    private static final MutableLiveData<AuthState> state = new MutableLiveData<>(AuthState.LOADING);
    private static final MutableLiveData<AmyUser> user = new MutableLiveData<>(null);
    private static final MutableLiveData<String> problem = new MutableLiveData<>(null);
    private static final MutableLiveData<Integer> cartCount = new MutableLiveData<>(0);
    private static final MutableLiveData<NoticeList> notices = new MutableLiveData<>(new NoticeList());

    public static LiveData<AuthState> state() { return state; }
    public static LiveData<AmyUser> user() { return user; }
    public static LiveData<String> problem() { return problem; }
    public static LiveData<Integer> cartCount() { return cartCount; }
    public static LiveData<NoticeList> notices() { return notices; }

    public static AuthState currentState() { return state.getValue(); }
    public static AmyUser currentUser() { return user.getValue(); }

    private static FirebaseAuth auth() {
        return FirebaseAuth.getInstance();
    }

    public static String email() {
        FirebaseUser fb = auth().getCurrentUser();
        return fb != null ? fb.getEmail() : null;
    }

    public static String firebaseName() {
        FirebaseUser fb = auth().getCurrentUser();
        return fb != null ? fb.getDisplayName() : null;
    }

    public static void start() {
        if (started) return;
        started = true;
        auth().addAuthStateListener(firebase -> {
            if (firebase.getCurrentUser() == null) {
                user.setValue(null);
                cartCount.setValue(0);
                notices.setValue(new NoticeList());
                state.setValue(AuthState.SIGNED_OUT);
            } else if (!signingUp) {
                Work.quietly(Session::loadProfile);
            }
        });
        // Like the website: look for new notices every 60 seconds while signed in.
        Runnable poll = new Runnable() {
            @Override public void run() {
                if (state.getValue() == AuthState.READY) Work.quietly(Session::refreshNotices);
                Work.later(this, 60_000);
            }
        };
        Work.later(poll, 60_000);
    }

    /** Reads /users/me: the Amy account behind the Firebase login. */
    public static void loadProfile() {
        problem.postValue(null);
        try {
            AmyUser me = Net.get(Net.api().me());
            user.postValue(me);
            state.postValue(AuthState.READY);
            refreshCart();
            refreshNotices();
        } catch (Exception e) {
            user.postValue(null);
            String code = Net.code(e);
            Log.w("Amy", "Profile not loaded: code=" + code);
            if ("NOT_REGISTERED".equals(code)) {
                state.postValue(AuthState.NEEDS_REGISTRATION);
            } else {
                problem.postValue(Net.message(e));
                state.postValue(AuthState.ERROR);
            }
        }
    }

    /** Waits until loadProfile's answer is on the LiveData (postValue arrives a moment later). */
    private static void settle() {
        CompletableFuture<Void> done = new CompletableFuture<>();
        Work.onMain(() -> done.complete(null));
        try {
            done.get();
        } catch (Exception ignored) {
            // nothing to wait for
        }
    }

    public static void signIn(String email, String password) throws Exception {
        Tasks.await(auth().signInWithEmailAndPassword(email.trim(), password));
        loadProfile();
        settle();
    }

    public static AmyUser signUp(String email, String password, RegisterRequest request) throws Exception {
        signingUp = true;
        try {
            AuthResult result = Tasks.await(auth().createUserWithEmailAndPassword(email.trim(), password));
            if (result.getUser() != null) {
                Tasks.await(result.getUser().updateProfile(new UserProfileChangeRequest.Builder().setDisplayName(request.name).build()));
            }
            return register(request);
        } finally {
            signingUp = false;
        }
    }

    /** "Continue with Google" on Sign in (the website's signInWithGoogle). */
    public static void signInWithGoogle(Activity activity) throws Exception {
        Tasks.await(auth().signInWithCredential(googleCredential(activity)));
        loadProfile();
        settle();
    }

    /** "Join with Google": if this Google account already has an Amy account, we just sign in (like the website). */
    public static AmyUser signUpWithGoogle(Activity activity, RegisterRequest request) throws Exception {
        signingUp = true;
        try {
            FirebaseUser fb = Tasks.await(auth().signInWithCredential(googleCredential(activity))).getUser();
            loadProfile();
            settle();
            if (state.getValue() == AuthState.READY && user.getValue() != null) return user.getValue();
            if (request.name == null || request.name.trim().isEmpty()) {
                request.name = fb != null && fb.getDisplayName() != null ? fb.getDisplayName() : "Amy member";
            }
            return register(request);
        } finally {
            signingUp = false;
        }
    }

    /** Shows Google's own account chooser, then turns the chosen account into a Firebase credential. */
    private static AuthCredential googleCredential(Activity activity) throws Exception {
        if (BuildConfig.GOOGLE_WEB_CLIENT_ID.isEmpty()) throw new AmyError("Google sign-in is not set up in the app yet.");
        GetSignInWithGoogleOption option = new GetSignInWithGoogleOption.Builder(BuildConfig.GOOGLE_WEB_CLIENT_ID).build();
        GetCredentialRequest request = new GetCredentialRequest.Builder().addCredentialOption(option).build();
        CompletableFuture<GetCredentialResponse> answer = new CompletableFuture<>();
        CredentialManager.create(activity).getCredentialAsync(activity, request, new CancellationSignal(), Executors.newSingleThreadExecutor(),
                new CredentialManagerCallback<GetCredentialResponse, GetCredentialException>() {
                    @Override public void onResult(GetCredentialResponse result) {
                        answer.complete(result);
                    }

                    @Override public void onError(GetCredentialException e) {
                        answer.completeExceptionally(e);
                    }
                });
        GetCredentialResponse result;
        try {
            result = answer.get();
        } catch (ExecutionException e) {
            if (e.getCause() instanceof GetCredentialCancellationException) throw new AmyError("The Google window was closed before finishing.");
            Log.w("Amy", "Google sign-in failed: " + e.getCause());
            throw new AmyError("Google sign-in did not work. Please try again.");
        }
        GoogleIdTokenCredential google = GoogleIdTokenCredential.createFrom(result.getCredential().getData());
        return GoogleAuthProvider.getCredential(google.getIdToken(), null);
    }

    public static AmyUser register(RegisterRequest request) throws Exception {
        AmyUser me = Net.get(Net.api().register(request));
        user.postValue(me);
        state.postValue(AuthState.READY);
        settle();
        return me;
    }

    public static void sendPasswordReset(String email) throws Exception {
        Tasks.await(auth().sendPasswordResetEmail(email.trim()));
    }

    public static void changePassword(String current, String next) throws Exception {
        FirebaseUser fb = auth().getCurrentUser();
        if (fb == null) throw new AmyError("Not signed in");
        Tasks.await(fb.reauthenticate(EmailAuthProvider.getCredential(fb.getEmail() == null ? "" : fb.getEmail(), current)));
        Tasks.await(fb.updatePassword(next));
    }

    /** True when the person signs in with an email + password (false for Google only). */
    public static boolean hasPassword() {
        FirebaseUser fb = auth().getCurrentUser();
        if (fb == null) return false;
        for (UserInfo info : fb.getProviderData()) if ("password".equals(info.getProviderId())) return true;
        return false;
    }

    /**
     * "Delete my account", like the website's AuthStore.deleteAccount:
     * 1. confirm who you are (your password, or Google's window),
     * 2. erase the Amy account (DELETE /users/me),
     * 3. delete the Firebase login too.
     */
    public static void deleteAccount(Activity activity, String currentPassword) throws Exception {
        FirebaseUser fb = auth().getCurrentUser();
        if (fb == null) throw new AmyError("Not signed in");
        AuthCredential credential = hasPassword()
                ? EmailAuthProvider.getCredential(fb.getEmail() == null ? "" : fb.getEmail(), currentPassword == null ? "" : currentPassword)
                : googleCredential(activity);
        Tasks.await(fb.reauthenticate(credential));
        Net.get(Net.api().deleteMe());
        // The Amy account is gone; if Firebase refuses, at worst we just sign out.
        try {
            Tasks.await(fb.delete());
        } catch (Exception e) {
            auth().signOut();
        }
    }

    public static void signOut() {
        auth().signOut();
    }

    public static void setUser(AmyUser value) {
        user.postValue(value);
    }

    public static AmyUser updateMe(Map<String, Object> changes) throws Exception {
        AmyUser me = Net.get(Net.api().updateMe(changes));
        user.postValue(me);
        return me;
    }

    public static void setCart(CartView cart) {
        cartCount.postValue(cart.count());
    }

    public static void clearCart() {
        cartCount.postValue(0);
    }

    public static void refreshCart() {
        try {
            setCart(Net.get(Net.api().cart()));
        } catch (Exception ignored) {
            // the count stays as it is
        }
    }

    public static void refreshNotices() {
        try {
            notices.postValue(Net.get(Net.api().notifications()));
        } catch (Exception ignored) {
            // the bell stays as it is
        }
    }

    public static void markRead(String id) {
        try {
            Net.get(Net.api().readOne(id));
        } catch (Exception ignored) {
            // still refresh below
        }
        refreshNotices();
    }

    public static void readAll() {
        try {
            Net.get(Net.api().readAll());
        } catch (Exception ignored) {
            // still refresh below
        }
        refreshNotices();
    }
}
