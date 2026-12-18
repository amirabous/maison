package com.amy.app.ui.screens;

import android.content.Context;
import android.graphics.Paint;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.amy.app.data.Models.AdminStats;
import com.amy.app.data.Models.AmyUser;
import com.amy.app.data.Models.NamedTotal;
import com.amy.app.data.Models.WeekTotal;
import com.amy.app.data.Net;
import com.amy.app.data.Session;
import com.amy.app.data.Work;
import com.amy.app.ui.Nav;
import com.amy.app.ui.Screen;
import com.amy.app.ui.Shell;
import com.amy.app.ui.kit.Flow;
import com.amy.app.ui.kit.Fmt;
import com.amy.app.ui.kit.Ui;

import java.time.Instant;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * The admin space overview (Kotlin: AdminSpace.kt → AdminDashScreen).
 * Also holds the small helpers shared by the other admin screens of this package (admin links, dates, labels).
 */
public class AdminDashScreen extends Screen {
    private AdminStats stats;
    private String statsError;
    private boolean started = false;
    private Shell.Page page;

    @Override
    protected View build() {
        Context c = ctx();
        page = shell(this, "admin", stats);
        if (!started) {
            started = true;
            statsError = null;
            Work.run(this, () -> Net.get(Net.api().adminStats()), s -> {
                stats = s;
                refresh();
            }, m -> {
                statsError = m;
                refresh();
            });
        }
        AdminStats s = stats;
        AmyUser user = Session.currentUser();

        LinearLayout head = Shell.block(c);
        String first = user == null || user.name == null ? "" : user.name.split(" ")[0];
        head.addView(Ui.caps(c, LocalDate.now(Fmt.TUNIS).format(DateTimeFormatter.ofPattern("EEEE d MMMM yyyy", Locale.ENGLISH)) + " · Good day, " + first, Ui.TEXT_MUTED));
        head.addView(Ui.display(c, Ui.withItalic("The house, ", "today", false), 40));
        if (statsError != null) head.addView(notice(c, false, statsError));
        if (s == null && statsError == null) head.addView(Ui.muted(c, "Loading…"));
        page.content.addView(head);
        if (s == null) return page.root;

        LinearLayout kpis = Shell.block(c);
        kpis.addView(Ui.caps(c, "The last 30 days", Ui.TEXT_MUTED));
        kpis.addView(Ui.kpis(c, Arrays.asList(
                new Ui.Kpi("Sales", Fmt.price(s.last30.salesCents), "paid orders", false),
                new Ui.Kpi("Orders", String.valueOf(s.last30.orders), num(s.ordersByStatus, "paid") + " to be delivered", false),
                new Ui.Kpi("Consultations", String.valueOf(s.last30.consultations), "requested", false),
                new Ui.Kpi("New clients", String.valueOf(s.last30.newClients), num(s.usersByRole, "client") + " in all", false),
                new Ui.Kpi("Commission · 15%", Fmt.price(Math.round(s.last30.salesCents * 0.15)), "Amy's share", true))));
        page.content.addView(kpis);

        LinearLayout needs = Shell.block(c, 0);
        TextView needsTitle = Ui.display(c, Ui.withItalic("Needs ", "you", false), 28);
        Ui.pad(needsTitle, 0, 20, 0, 8);
        needs.addView(needsTitle);
        Object[][] rows = {
                {"admin/approvals", s.pendingApprovals, "Applications waiting", "Designers and ateliers who want to join"},
                {"admin/orders", num(s.ordersByStatus, "paid"), "Paid orders on their way", "Ateliers still have to deliver them"},
                {"admin/moderation", s.hiddenReviews, "Hidden reviews", "Check them again or show them"},
                {"admin/gallery", num(s.usersByRole, "designer"), "Designers publishing looks", "Look after the Discover gallery"},
        };
        for (Object[] r : rows) {
            TextView count = Ui.display(c, String.valueOf(r[1]), 34);
            Ui.pad(count, 0, 0, 6, 0);
            LinearLayout middle = Ui.column(c, 4);
            middle.addView(Ui.body(c, (String) r[2], 15, Ui.INK));
            middle.addView(Ui.muted(c, (String) r[3], 12));
            LinearLayout row = Ui.listRow(c, count, Ui.body(c, "→", 16, Ui.INK), middle);
            String path = (String) r[0];
            row.setOnClickListener(v -> Nav.go(path));
            needs.addView(row);
        }
        page.content.addView(needs);

        LinearLayout weeks = Shell.block(c);
        LinearLayout weeksHead = Ui.row(c, 0);
        weeksHead.setGravity(Gravity.BOTTOM);
        weeksHead.addView(Ui.weight(Ui.display(c, Ui.withItalic("Sales by ", "week", false), 28), 1f));
        weeksHead.addView(Ui.caps(c, "6 weeks", Ui.TEXT_MUTED));
        weeks.addView(weeksHead);
        long max = 1L;
        for (WeekTotal w : s.weeks) max = Math.max(max, w.totalCents);
        LinearLayout bars = Ui.row(c, 8);
        bars.setGravity(Gravity.BOTTOM);
        int chart = Ui.dp(c, 180);
        int last = s.weeks.size() - 1;
        for (int i = 0; i < s.weeks.size(); i++) {
            WeekTotal w = s.weeks.get(i);
            LinearLayout col = Ui.column(c, 0);
            col.setGravity(Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
            if (w.totalCents > 0) {
                String p = Fmt.price(w.totalCents);
                if (p.endsWith(" TND")) p = p.substring(0, p.length() - 4);
                TextView label = Ui.body(c, p, 9, Ui.INK);
                label.setGravity(Gravity.CENTER);
                col.addView(label, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            }
            float frac = Math.max(0.01f, (float) w.totalCents / max * 0.85f);
            View bar = new View(c);
            bar.setBackgroundColor(i == last ? Ui.ADMIN_GOLD : Ui.INK);
            col.addView(bar, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, Math.round(chart * frac))));
            bars.addView(col, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f));
        }
        weeks.addView(bars, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, chart));
        LinearLayout labels = Ui.row(c, 8);
        for (int i = 0; i < s.weeks.size(); i++) {
            TextView t = Ui.body(c, i == last ? "This week" : at(s.weeks.get(i).start, "d MMM"), 10, Ui.TEXT_MUTED);
            t.setGravity(Gravity.CENTER);
            labels.addView(Ui.weight(t, 1f));
        }
        weeks.addView(labels);
        TextView topCaption = Ui.caps(c, "Top ateliers · 6 weeks", Ui.TEXT_MUTED);
        Ui.pad(topCaption, 0, 12, 0, 0);
        weeks.addView(topCaption);
        if (s.topAteliers.isEmpty()) weeks.addView(Ui.muted(c, "No sales in the last six weeks yet.", 13));
        for (int i = 0; i < s.topAteliers.size(); i++) {
            NamedTotal a = s.topAteliers.get(i);
            LinearLayout middle = Ui.column(c, 4);
            middle.addView(Ui.body(c, a.name, 15, Ui.INK));
            middle.addView(Ui.muted(c, Fmt.price(a.totalCents) + " sold", 12));
            weeks.addView(Ui.listRow(c, Ui.display(c, String.valueOf(i + 1), 24), null, middle));
        }
        weeks.addView(Ui.kpis(c, Arrays.asList(
                new Ui.Kpi("Designers", String.valueOf(num(s.usersByRole, "designer")), "", false),
                new Ui.Kpi("Ateliers", String.valueOf(num(s.usersByRole, "atelier")), "", false),
                new Ui.Kpi("Pieces in the shop", String.valueOf(s.activeProducts), "", false),
                new Ui.Kpi("All-time sales", Fmt.price(s.revenueCents), "", false))));
        page.content.addView(weeks);
        return page.root;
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

    // ── Helpers shared by the admin screens (package-private) ───────────────────

    static final String[][] ROLE_NAMES = {{"client", "Client"}, {"designer", "Designer"}, {"atelier", "Atelier"}, {"admin", "Admin"}};
    static final String[][] USER_STATUS = {{"active", "Active", "ok"}, {"pending", "Waiting", "gold"}, {"rejected", "Rejected", "bad"}, {"suspended", "Suspended", "bad"}};
    static final String[][] ORDER_STATUS = {
            {"pending_payment", "Awaiting payment", "wait"}, {"paid", "Paid", "gold"}, {"payment_failed", "Payment failed", "bad"},
            {"cancelled", "Cancelled", "off"}, {"completed", "Completed", "ok"},
    };
    static final String[][] DOC_KINDS = {{"id", "Identity document"}, {"business", "Business registration"}, {"work", "Photos of your work"}, {"other", "Something else"}};

    /** The links of the admin menu, with the counts from the stats (null while they load). */
    static List<Shell.SpaceLink> adminLinks(AdminStats s) {
        List<Shell.SpaceLink> l = new ArrayList<>();
        l.add(new Shell.SpaceLink("admin", "Overview"));
        l.add(new Shell.SpaceLink("admin/approvals", "Applications", s == null ? 0 : s.pendingApprovals));
        l.add(new Shell.SpaceLink("admin/users", "Users"));
        l.add(new Shell.SpaceLink("admin/moderation", "Reviews", s == null ? 0 : s.hiddenReviews));
        l.add(new Shell.SpaceLink("admin/gallery", "Discover gallery"));
        l.add(new Shell.SpaceLink("admin/orders", "Orders", s == null ? 0 : num(s.ordersByStatus, "paid")));
        l.add(new Shell.SpaceLink("admin/categories", "Categories & styles"));
        return l;
    }

    static Shell.Page shell(Screen screen, String current, AdminStats stats) {
        return Shell.space(screen, "Administration", adminLinks(stats), current, true);
    }

    static int num(Map<String, Integer> map, String key) {
        if (map == null) return 0;
        Integer v = map.get(key);
        return v == null ? 0 : v;
    }

    static int sum(Map<String, Integer> map) {
        int n = 0;
        if (map != null) for (Integer v : map.values()) n += v == null ? 0 : v;
        return n;
    }

    /** A date in Tunis time with a pattern ("d MMM yyyy"), "" when missing. */
    static String at(String iso, String pattern) {
        Instant i = Fmt.instant(iso);
        return i == null ? "" : i.atZone(Fmt.TUNIS).format(DateTimeFormatter.ofPattern(pattern, Locale.ENGLISH));
    }

    static String lookup(String[][] table, String key, int column, String fallback) {
        for (String[] r : table) if (r[0].equals(key)) return r[column];
        return fallback;
    }

    static String roleName(String role) {
        return lookup(ROLE_NAMES, role, 1, null);
    }

    static String documentKindLabel(String kind) {
        return lookup(DOC_KINDS, kind, 1, kind);
    }

    static boolean blank(String s) {
        return s == null || s.trim().isEmpty();
    }

    /** The green or red framed line (Kotlin's NoticeLine), already filled. */
    static TextView notice(Context c, boolean ok, String message) {
        TextView t = Ui.noticeLine(c);
        Ui.notice(t, ok, message);
        return t;
    }

    /** The small underlined text link of the admin lists (Kotlin's LinkText). */
    static TextView linkText(Context c, String text, boolean danger, boolean enabled, Runnable onClick) {
        TextView t = Ui.body(c, text, 13, !enabled ? Ui.TEXT_MUTED : danger ? Ui.DANGER : Ui.INK);
        t.setPaintFlags(t.getPaintFlags() | Paint.UNDERLINE_TEXT_FLAG);
        Ui.pad(t, 6);
        t.setEnabled(enabled);
        t.setOnClickListener(v -> {
            if (onClick != null) onClick.run();
        });
        return t;
    }

    static TextView linkText(Context c, String text, Runnable onClick) {
        return linkText(c, text, false, true, onClick);
    }

    /** Frames to choose from (Kotlin's ChoiceChips). */
    interface OnChip {
        void picked(int index);
    }

    static Flow chips(Context c, List<String> labels, List<Boolean> on, boolean clickable, OnChip onPick) {
        Flow f = Ui.flow(c, 8, 8);
        for (int i = 0; i < labels.size(); i++) {
            int index = i;
            TextView chip = Ui.chip(c, labels.get(i), on.get(i), clickable, clickable ? v -> onPick.picked(index) : null);
            f.addView(chip);
        }
        return f;
    }
}
