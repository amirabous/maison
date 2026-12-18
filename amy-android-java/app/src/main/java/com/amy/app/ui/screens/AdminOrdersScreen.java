package com.amy.app.ui.screens;

import android.content.Context;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;

import com.amy.app.data.Models.AdminStats;
import com.amy.app.data.Models.Order;
import com.amy.app.data.Models.OrderItem;
import com.amy.app.data.Net;
import com.amy.app.data.Work;
import com.amy.app.ui.Screen;
import com.amy.app.ui.Shell;
import com.amy.app.ui.kit.Fmt;
import com.amy.app.ui.kit.Ui;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import static com.amy.app.ui.screens.AdminDashScreen.at;
import static com.amy.app.ui.screens.AdminDashScreen.blank;
import static com.amy.app.ui.screens.AdminDashScreen.chips;
import static com.amy.app.ui.screens.AdminDashScreen.notice;
import static com.amy.app.ui.screens.AdminDashScreen.num;
import static com.amy.app.ui.screens.AdminDashScreen.sum;

/** Every order of the shop, by status, with a search (Kotlin: AdminSpace.kt → AdminOrdersScreen). */
public class AdminOrdersScreen extends Screen {
    private AdminStats stats;
    private String status;
    private String query = "";
    private List<Order> orders;
    private String loadError;
    private boolean started = false;
    private int generation = 0;
    private Shell.Page page;
    private LinearLayout rows;

    @Override
    protected View build() {
        Context c = ctx();
        page = AdminDashScreen.shell(this, "admin/orders", stats);
        if (!started) {
            started = true;
            loadStats();
            loadOrders();
        }
        Map<String, Integer> by = stats == null ? new HashMap<>() : stats.ordersByStatus;
        int allCount = sum(by);

        LinearLayout head = Shell.block(c);
        head.addView(Ui.caps(c, allCount + " orders · " + Fmt.price(stats == null ? 0 : stats.revenueCents) + " sold", Ui.TEXT_MUTED));
        head.addView(Ui.display(c, Ui.withItalic("All", "orders", false), 40));
        Ui.Field search = Ui.field(c, "", query, "Order number, client or atelier", Ui.TEXT);
        search.onChange(() -> {
            query = search.text();
            paintRows();
        });
        head.addView(search.view);
        List<String> keys = new ArrayList<>();
        List<String> labels = new ArrayList<>();
        List<Boolean> on = new ArrayList<>();
        keys.add(null);
        labels.add("All " + allCount);
        for (String[] s : AdminDashScreen.ORDER_STATUS) {
            keys.add(s[0]);
            labels.add(s[1] + " " + num(by, s[0]));
        }
        for (String k : keys) on.add(k == null ? status == null : k.equals(status));
        head.addView(chips(c, labels, on, true, index -> {
            status = keys.get(index);
            loadOrders();
            refresh();
        }));
        if (loadError != null) head.addView(notice(c, false, loadError));
        page.content.addView(head);

        if (orders == null) {
            rows = null;
            LinearLayout loading = Shell.block(c);
            loading.addView(Ui.muted(c, "Loading…"));
            page.content.addView(loading);
            return page.root;
        }
        rows = Shell.block(c, 0);
        paintRows();
        page.content.addView(rows);
        return page.root;
    }

    /** The rows only (the search filters them while typing, without touching the field). */
    private void paintRows() {
        if (rows == null || orders == null) return;
        Context c = rows.getContext();
        rows.removeAllViews();
        String q = query.trim().toLowerCase(Locale.ROOT);
        List<Order> shown = new ArrayList<>();
        for (Order o : orders) {
            if (q.isEmpty()) shown.add(o);
            else {
                String[] b = buyer(o);
                String text = (o.number() + " " + b[0] + " " + b[1] + " " + ateliersOf(o)).toLowerCase(Locale.ROOT);
                if (text.contains(q)) shown.add(o);
            }
        }
        if (shown.isEmpty()) rows.addView(Ui.muted(c, "No orders here."));
        for (Order o : shown) {
            String label = AdminDashScreen.lookup(AdminDashScreen.ORDER_STATUS, o.status, 1, o.status);
            String tone = AdminDashScreen.lookup(AdminDashScreen.ORDER_STATUS, o.status, 2, "wait");
            LinearLayout right = Ui.column(c, 4);
            right.setGravity(Gravity.END);
            right.addView(Ui.body(c, Fmt.price(o.totalCents, o.currency), 14, Ui.INK));
            right.addView(Ui.badge(c, label, tone));
            if ("paid".equals(o.status) || "completed".equals(o.status)) {
                int delivered = 0;
                for (OrderItem i : o.items) if ("delivered".equals(i.status)) delivered++;
                right.addView(Ui.muted(c, delivered + "/" + o.items.size() + " delivered", 11));
            }
            LinearLayout middle = Ui.column(c, 4);
            middle.addView(Ui.display(c, o.number(), 18));
            middle.addView(Ui.muted(c, at(o.createdAt, "d MMM yyyy, HH:mm"), 12));
            String city = o.shippingAddress == null || o.shippingAddress.city == null ? "" : " · " + o.shippingAddress.city;
            middle.addView(Ui.body(c, buyer(o)[0] + city, 13, Ui.INK));
            int pieces = 0;
            for (OrderItem i : o.items) pieces += i.quantity;
            middle.addView(Ui.muted(c, ateliersOf(o) + " · " + pieces + " pieces", 12));
            rows.addView(Ui.listRow(c, null, right, middle));
        }
    }

    /** { name, email } of the client (the admin list sends the user as an object). */
    private static String[] buyer(Order o) {
        if (o.user == null || !o.user.isJsonObject()) return new String[]{"—", ""};
        JsonObject u = o.user.getAsJsonObject();
        String name = string(u.get("name"));
        String email = string(u.get("email"));
        return new String[]{name == null ? "—" : name, email == null ? "" : email};
    }

    private static String ateliersOf(Order o) {
        Set<String> names = new LinkedHashSet<>();
        for (OrderItem i : o.items) {
            JsonObject a = i.atelier != null && i.atelier.isJsonObject() ? i.atelier.getAsJsonObject() : null;
            String shop = null;
            if (a != null && a.get("atelierProfile") != null && a.get("atelierProfile").isJsonObject()) {
                shop = string(a.getAsJsonObject("atelierProfile").get("shopName"));
                if (blank(shop)) shop = null;
            }
            if (shop == null && a != null) shop = string(a.get("name"));
            names.add(shop == null ? "?" : shop);
        }
        return String.join(", ", names);
    }

    private static String string(JsonElement e) {
        return e != null && e.isJsonPrimitive() ? e.getAsString() : null;
    }

    private void loadStats() {
        Work.run(this, () -> Net.get(Net.api().adminStats()), s -> {
            stats = s;
            refresh();
        }, m -> { });
    }

    private void loadOrders() {
        orders = null;
        loadError = null;
        int gen = ++generation;
        String s = status;
        Work.run(this, () -> Net.get(Net.api().adminOrders(s, 100)).items, list -> {
            if (gen != generation) return;
            orders = list;
            refresh();
        }, m -> {
            if (gen != generation) return;
            loadError = m;
            refresh();
        });
    }

    private void refresh() {
        int y = page == null ? 0 : page.scroll.getScrollY();
        rebuild();
        if (page != null) page.scroll.post(() -> page.scroll.scrollTo(0, y));
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        started = false;
    }
}
