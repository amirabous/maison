package com.amy.app.ui;

import com.amy.app.data.Models.AmyUser;
import com.amy.app.data.Session.AuthState;

/**
 * The same rules as the website's guards (core/auth/*.guard.ts): who may open which page.
 * They only make the app nicer — the API checks every request anyway.
 */
public final class Rule {
    final String kind;
    final String role;

    private Rule(String kind, String role) {
        this.kind = kind;
        this.role = role;
    }

    /** Anyone. */
    public static final Rule NONE = new Rule("none", null);
    /** Signed in with an Amy account (account, bag, orders, studio…). */
    public static final Rule SIGNED_IN = new Rule("signedIn", null);
    /** Sign-in and sign-up pages: not for people already signed in. */
    public static final Rule GUEST = new Rule("guest", null);
    /** "Choose your role": between Firebase sign-up and Amy registration. */
    public static final Rule ONBOARDING = new Rule("onboarding", null);
    /** "We are reviewing your application". */
    public static final Rule PENDING = new Rule("pending", null);

    /** The designer, atelier and admin spaces. */
    public static Rule role(String role) {
        return new Rule("role", role);
    }

    static Rule parse(String text) {
        if (text == null) return NONE;
        if (text.startsWith("role:")) return role(text.substring(5));
        switch (text) {
            case "signedIn": return SIGNED_IN;
            case "guest": return GUEST;
            case "onboarding": return ONBOARDING;
            case "pending": return PENDING;
            default: return NONE;
        }
    }

    @Override
    public String toString() {
        return "role".equals(kind) ? "role:" + role : kind;
    }

    /** Where to go instead, or null when the page may open. */
    String redirect(AuthState state, AmyUser user) {
        boolean waiting = user != null && ("pending".equals(user.status) || "rejected".equals(user.status));
        switch (kind) {
            case "signedIn":
                return state == AuthState.READY ? null : state == AuthState.NEEDS_REGISTRATION ? "welcome" : "login";
            case "guest":
                return state == AuthState.READY ? "account" : state == AuthState.NEEDS_REGISTRATION ? "welcome" : null;
            case "onboarding":
                return state == AuthState.NEEDS_REGISTRATION ? null : state == AuthState.READY ? "account" : "login";
            case "pending":
                if (state != AuthState.READY) return "login";
                return waiting ? null : "account";
            case "role":
                if (state == AuthState.NEEDS_REGISTRATION) return "welcome";
                if (state != AuthState.READY) return "login";
                if (user == null || !role.equals(user.role)) return "home";
                return waiting ? "pending" : null;
            default:
                return null;
        }
    }
}
