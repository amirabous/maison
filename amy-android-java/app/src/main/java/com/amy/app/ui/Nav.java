package com.amy.app.ui;

import android.view.View;

import androidx.fragment.app.Fragment;
import androidx.fragment.app.FragmentActivity;
import androidx.fragment.app.FragmentManager;

import com.amy.app.ui.screens.*;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.List;

/**
 * Moves between screens. Nav.go("shop/123") works like routerLink="/shop/123" on the website.
 * The addresses are the website's (app.routes.ts), so a notification link like "/designer/requests" opens here too.
 */
public final class Nav {
    private Nav() {}

    public static final int CONTAINER = View.generateViewId();
    /** Height of the phone's status bar and navigation bar, in pixels (set by MainActivity). */
    public static int statusBar = 0;
    public static int navBar = 0;

    private static WeakReference<FragmentActivity> activity = new WeakReference<>(null);

    /** One address of the app: a pattern ("shop/{id}"), the screen, and who may open it. */
    static final class Route {
        final String pattern;
        final Class<? extends Screen> screen;
        final Rule rule;

        Route(String pattern, Class<? extends Screen> screen, Rule rule) {
            this.pattern = pattern;
            this.screen = screen;
            this.rule = rule;
        }
    }

    private static final List<Route> ROUTES = new ArrayList<>();

    private static void add(String pattern, Class<? extends Screen> screen, Rule rule) {
        ROUTES.add(new Route(pattern, screen, rule));
    }

    static {
        add("home", HomeScreen.class, Rule.NONE);

        // Accounts
        add("login", LoginScreen.class, Rule.GUEST);
        add("signup", SignupScreen.class, Rule.GUEST); // ?role=designer
        add("forgot-password", ForgotPasswordScreen.class, Rule.NONE);
        add("welcome", WelcomeScreen.class, Rule.ONBOARDING);
        add("pending", PendingScreen.class, Rule.PENDING);

        // Shop
        add("shop", ShopScreen.class, Rule.NONE); // ?category=
        add("shop/{id}", ProductScreen.class, Rule.NONE);
        add("ateliers/{id}", AtelierScreen.class, Rule.NONE);
        add("cart", CartScreen.class, Rule.SIGNED_IN);
        add("orders", OrdersScreen.class, Rule.SIGNED_IN);
        add("orders/{id}/confirmed", ConfirmationScreen.class, Rule.SIGNED_IN);

        // Designers
        add("designers", DesignersScreen.class, Rule.NONE);
        add("designers/{id}", DesignerScreen.class, Rule.NONE);
        add("appointments", AppointmentsScreen.class, Rule.SIGNED_IN); // ?sent=1

        // Inspiration, favorites, Studio, account
        add("discover", DiscoverScreen.class, Rule.NONE);
        add("discover/{id}", LookScreen.class, Rule.NONE);
        add("favorites", FavoritesScreen.class, Rule.SIGNED_IN);
        add("studio", ProjectsScreen.class, Rule.SIGNED_IN);
        add("studio/new", ProjectsScreen.class, Rule.SIGNED_IN); // ?look=  (opens the "new project" form)
        add("studio/{id}", BoardScreen.class, Rule.SIGNED_IN);
        add("account", AccountScreen.class, Rule.SIGNED_IN);
        add("contact", ContactScreen.class, Rule.NONE);

        // Designer space
        add("designer", DesignerDashScreen.class, Rule.role("designer"));
        add("designer/requests", RequestsScreen.class, Rule.role("designer"));
        add("designer/projects", ClientProjectsScreen.class, Rule.role("designer"));
        add("designer/portfolio", PortfolioScreen.class, Rule.role("designer"));
        add("designer/profile", DesignerProfileScreen.class, Rule.role("designer"));

        // Atelier space
        add("atelier", AtelierDashScreen.class, Rule.role("atelier"));
        add("atelier/pieces", PiecesScreen.class, Rule.role("atelier"));
        add("atelier/pieces/{id}", PieceEditScreen.class, Rule.role("atelier"));
        add("atelier/orders", AtelierOrdersScreen.class, Rule.role("atelier"));
        add("atelier/orders/{id}", SaleScreen.class, Rule.role("atelier"));
        add("atelier/profile", AtelierProfileScreen.class, Rule.role("atelier"));

        // Admin space
        add("admin", AdminDashScreen.class, Rule.role("admin"));
        add("admin/approvals", ApprovalsScreen.class, Rule.role("admin"));
        add("admin/users", AdminUsersScreen.class, Rule.role("admin"));
        add("admin/moderation", ModerationScreen.class, Rule.role("admin"));
        add("admin/gallery", AdminGalleryScreen.class, Rule.role("admin"));
        add("admin/orders", AdminOrdersScreen.class, Rule.role("admin"));
        add("admin/categories", CategoriesScreen.class, Rule.role("admin"));
        add("projects", ProjectsScreen.class, Rule.SIGNED_IN);
    }

    public static void attach(FragmentActivity a) {
        activity = new WeakReference<>(a);
    }

    /** "/shop/123?x=1" → "shop/123?x=1" ("" → "home"). */
    static String clean(String path) {
        String p = path == null ? "" : path.trim();
        while (p.startsWith("/")) p = p.substring(1);
        return p.isEmpty() ? "home" : p;
    }

    static Route find(String path) {
        String bare = clean(path);
        int q = bare.indexOf('?');
        if (q >= 0) bare = bare.substring(0, q);
        String[] parts = bare.split("/");
        for (Route r : ROUTES) {
            String[] want = r.pattern.split("/");
            if (want.length != parts.length) continue;
            boolean ok = true;
            for (int i = 0; i < want.length && ok; i++) {
                ok = want[i].startsWith("{") || want[i].equals(parts[i]);
            }
            if (ok) return r;
        }
        return null;
    }

    private static Fragment make(String path) {
        String route = clean(path);
        Route r = find(route);
        if (r == null) {
            route = "home";
            r = find(route);
        }
        return Screen.create(r.screen, route, r.pattern, r.rule);
    }

    private static FragmentManager fm() {
        FragmentActivity a = activity.get();
        return a == null || a.isFinishing() ? null : a.getSupportFragmentManager();
    }

    /** The address of the screen on show. */
    public static String current() {
        FragmentManager fm = fm();
        if (fm == null) return "";
        Fragment f = fm.findFragmentById(CONTAINER);
        return f instanceof Screen ? ((Screen) f).route() : "";
    }

    public static void start(FragmentActivity a, String path) {
        a.getSupportFragmentManager().beginTransaction().replace(CONTAINER, make(path)).commit();
    }

    /** Opens a page (Back comes back here). */
    public static void go(String path) {
        FragmentManager fm = fm();
        if (fm == null || fm.isStateSaved()) return;
        if (clean(path).equals(current())) return;
        fm.beginTransaction().replace(CONTAINER, make(path)).addToBackStack(clean(path)).commit();
    }

    /** Opens a page and forgets the current one (after signing in, after checkout…). */
    public static void replace(String path) {
        FragmentManager fm = fm();
        if (fm == null || fm.isStateSaved()) return;
        if (fm.getBackStackEntryCount() > 0) {
            fm.popBackStack();
            fm.beginTransaction().replace(CONTAINER, make(path)).addToBackStack(clean(path)).commit();
        } else {
            fm.beginTransaction().replace(CONTAINER, make(path)).commit();
        }
    }

    /** Back to the home page, forgetting everything before. */
    public static void home() {
        FragmentManager fm = fm();
        if (fm == null || fm.isStateSaved()) return;
        fm.popBackStack(null, FragmentManager.POP_BACK_STACK_INCLUSIVE);
        fm.beginTransaction().replace(CONTAINER, make("home")).commit();
    }

    /** One step back. */
    public static void back() {
        FragmentActivity a = activity.get();
        if (a != null) back(a);
    }

    /** The phone's Back button. false = nothing left (the app closes). */
    public static boolean back(FragmentActivity a) {
        FragmentManager fm = a.getSupportFragmentManager();
        if (fm.isStateSaved()) return true;
        Fragment f = fm.findFragmentById(CONTAINER);
        if (f instanceof Screen && ((Screen) f).onBack()) return true;
        if (fm.getBackStackEntryCount() > 0) {
            fm.popBackStack();
            return true;
        }
        if (f instanceof Screen && !"home".equals(((Screen) f).route())) {
            home();
            return true;
        }
        return false;
    }
}
