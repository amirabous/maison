package com.amy.app.ui.screens;

import android.content.Context;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.amy.app.data.Models.AdminStats;
import com.amy.app.data.Models.AdminUser;
import com.amy.app.data.Models.AmyUser;
import com.amy.app.data.Models.Paged;
import com.amy.app.data.Models.Reason;
import com.amy.app.data.Net;
import com.amy.app.data.Session;
import com.amy.app.data.Work;
import com.amy.app.ui.Nav;
import com.amy.app.ui.Screen;
import com.amy.app.ui.Shell;
import com.amy.app.ui.kit.Ui;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static com.amy.app.ui.screens.AdminDashScreen.at;
import static com.amy.app.ui.screens.AdminDashScreen.chips;
import static com.amy.app.ui.screens.AdminDashScreen.linkText;
import static com.amy.app.ui.screens.AdminDashScreen.notice;
import static com.amy.app.ui.screens.AdminDashScreen.num;
import static com.amy.app.ui.screens.AdminDashScreen.roleName;
import static com.amy.app.ui.screens.AdminDashScreen.sum;

/** Every account of Amy, with search, role filter and suspend / reinstate (Kotlin: AdminSpace.kt → AdminUsersScreen). */
public class AdminUsersScreen extends Screen {
    private static final String[] ROLES = {"client", "designer", "atelier", "admin"};

    private AdminStats stats;
    private String role;
    private String query = "";
    private String typed = "";
    private int pageNumber = 1;
    private boolean busy = false;
    private String message;
    private Paged<AdminUser> users;
    private boolean usersLoading = false;
    private String usersError;
    private boolean started = false;
    private int generation = 0;
    private Shell.Page page;

    @Override
    protected View build() {
        Context c = ctx();
        page = AdminDashScreen.shell(this, "admin/users", stats);
        if (!started) {
            started = true;
            loadStats();
            loadUsers(true);
        }
        Map<String, Integer> by = stats == null ? new HashMap<>() : stats.usersByRole;
        int total = sum(by);
        AmyUser me = Session.currentUser();

        LinearLayout head = Shell.block(c);
        head.addView(Ui.caps(c, total + " people", Ui.TEXT_MUTED));
        head.addView(Ui.display(c, Ui.withItalic("", "Users", false), 40));
        LinearLayout search = Ui.row(c, 10);
        search.setGravity(Gravity.BOTTOM);
        Ui.Field field = Ui.field(c, "", typed, "Search a name or an email", Ui.TEXT);
        field.onChange(() -> typed = field.text());
        search.addView(Ui.weight(field.view, 1f));
        search.addView(Ui.button(c, "Search", Ui.Kind.GHOST, true, v -> {
            query = typed.trim();
            pageNumber = 1;
            loadUsers(true);
            refresh();
        }));
        head.addView(search);
        List<String> keys = new ArrayList<>();
        List<String> labels = new ArrayList<>();
        List<Boolean> on = new ArrayList<>();
        keys.add(null);
        labels.add("All " + total);
        for (String r : ROLES) {
            keys.add(r);
            labels.add(roleName(r) + "s " + num(by, r));
        }
        for (String k : keys) on.add(k == null ? role == null : k.equals(role));
        head.addView(chips(c, labels, on, true, index -> {
            role = keys.get(index);
            pageNumber = 1;
            loadUsers(true);
            refresh();
        }));
        if (usersError != null) head.addView(notice(c, false, usersError));
        if (message != null) head.addView(notice(c, true, message));
        page.content.addView(head);

        Paged<AdminUser> p = users;
        if (p == null) {
            LinearLayout loading = Shell.block(c);
            if (usersLoading) loading.addView(Ui.muted(c, "Loading…"));
            page.content.addView(loading);
            return page.root;
        }
        LinearLayout rows = Shell.block(c, 0);
        if (p.items.isEmpty()) rows.addView(Ui.muted(c, "No one matches."));
        for (AdminUser u : p.items) {
            String label = AdminDashScreen.lookup(AdminDashScreen.USER_STATUS, u.status, 1, u.status);
            String tone = AdminDashScreen.lookup(AdminDashScreen.USER_STATUS, u.status, 2, "wait");
            View right = null;
            if (me != null && u.id != null && u.id.equals(me.id)) right = Ui.muted(c, "You", 12);
            else if ("pending".equals(u.status)) right = linkText(c, "Review", () -> Nav.go("admin/approvals"));
            else if ("suspended".equals(u.status)) right = linkText(c, "Reinstate", false, !busy, () -> act(u, "reactivate", u.name + " is active again."));
            else if (!"admin".equals(u.role)) right = linkText(c, "Suspend", true, !busy, () -> act(u, "suspend", u.name + " is suspended — they can no longer use Amy."));
            LinearLayout middle = Ui.column(c, 4);
            middle.addView(Ui.display(c, u.name, 18));
            middle.addView(Ui.muted(c, u.email, 12));
            LinearLayout line = Ui.row(c, 10);
            String rn = roleName(u.role);
            line.addView(Ui.body(c, rn == null ? u.role : rn, 12, Ui.INK));
            line.addView(Ui.badge(c, label, tone));
            line.addView(Ui.muted(c, at(u.createdAt, "d MMM yyyy"), 11));
            middle.addView(line);
            rows.addView(Ui.listRow(c, null, right, middle));
        }
        LinearLayout pager = Ui.row(c, 0);
        Ui.pad(pager, 0, 16, 0, 16);
        int current = p.page;
        pager.addView(linkText(c, "← Previous", false, current > 1, () -> goTo(current - 1)));
        TextView pageLabel = Ui.muted(c, "Page " + current + " of " + Math.max(1, p.totalPages), 12);
        Ui.pad(pageLabel, 8, 0, 8, 0);
        pager.addView(Ui.weight(pageLabel, 1f));
        pager.addView(linkText(c, "Next →", false, current < p.totalPages, () -> goTo(current + 1)));
        rows.addView(pager);
        page.content.addView(rows);
        return page.root;
    }

    private void goTo(int n) {
        pageNumber = n;
        loadUsers(true);
        refresh();
    }

    private void act(AdminUser u, String action, String done) {
        busy = true;
        refresh();
        Work.run(this, () -> Net.get(Net.api().userAction(u.id, action, new Reason(null))), updated -> {
            busy = false;
            message = done;
            loadUsers(false);
            refresh();
        }, m -> {
            busy = false;
            refresh();
        });
    }

    private void loadStats() {
        Work.run(this, () -> Net.get(Net.api().adminStats()), s -> {
            stats = s;
            refresh();
        }, m -> { });
    }

    /** fresh = the filters changed (forget the old list); otherwise a reload that keeps it while waiting. */
    private void loadUsers(boolean fresh) {
        if (fresh) users = null;
        usersLoading = true;
        usersError = null;
        int gen = ++generation;
        Map<String, String> q = new HashMap<>();
        if (role != null) q.put("role", role);
        if (!query.isEmpty()) q.put("q", query);
        q.put("page", String.valueOf(pageNumber));
        Work.run(this, () -> Net.get(Net.api().adminUsers(q)), p -> {
            if (gen != generation) return;
            users = p;
            usersLoading = false;
            refresh();
        }, m -> {
            if (gen != generation) return;
            users = null;
            usersLoading = false;
            usersError = m;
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
