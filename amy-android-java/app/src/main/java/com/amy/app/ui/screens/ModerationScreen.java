package com.amy.app.ui.screens;

import android.content.Context;
import android.graphics.Paint;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.amy.app.data.Models.AdminReview;
import com.amy.app.data.Models.AdminStats;
import com.amy.app.data.Net;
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
import static com.amy.app.ui.screens.AdminDashScreen.blank;
import static com.amy.app.ui.screens.AdminDashScreen.notice;

/** Hide or show reviews again (Kotlin: AdminSpace.kt → ModerationScreen). */
public class ModerationScreen extends Screen {
    private AdminStats stats;
    private List<AdminReview> reviews;
    private String loadError;
    private final Map<String, String> changed = new HashMap<>();
    private String tab = "all";
    private String busy;
    private String error;
    private boolean started = false;
    private Shell.Page page;

    @Override
    protected View build() {
        Context c = ctx();
        page = AdminDashScreen.shell(this, "admin/moderation", stats);
        if (!started) {
            started = true;
            loadStats();
            loadReviews();
        }
        List<AdminReview> all = new ArrayList<>();
        if (reviews != null) for (AdminReview r : reviews) {
            String s = changed.get(r.id);
            if (s != null) r.status = s;
            all.add(r);
        }
        int visible = 0, hidden = 0;
        for (AdminReview r : all) {
            if ("visible".equals(r.status)) visible++;
            if ("hidden".equals(r.status)) hidden++;
        }

        LinearLayout head = Shell.block(c);
        head.addView(Ui.caps(c, "A hidden review no longer counts in the rating", Ui.TEXT_MUTED));
        head.addView(Ui.display(c, Ui.withItalic("Review", "moderation", false), 40));
        String[][] tabs = {{"all", "All · " + all.size()}, {"visible", "Visible · " + visible}, {"hidden", "Hidden · " + hidden}};
        head.addView(Ui.capsTabs(c, tabs, tab, value -> {
            tab = value;
            refresh();
        }));
        String problem = error != null ? error : loadError;
        if (problem != null) head.addView(notice(c, false, problem));
        page.content.addView(head);

        if (reviews == null) {
            LinearLayout loading = Shell.block(c);
            loading.addView(Ui.muted(c, "Loading…"));
            page.content.addView(loading);
            return page.root;
        }
        LinearLayout list = Shell.block(c);
        List<AdminReview> shown = new ArrayList<>();
        for (AdminReview r : all) if ("all".equals(tab) || tab.equals(r.status)) shown.add(r);
        if (shown.isEmpty()) list.addView(Ui.muted(c, "No reviews here."));
        for (AdminReview r : shown) list.addView(card(c, r));
        page.content.addView(list);
        return page.root;
    }

    private View card(Context c, AdminReview r) {
        LinearLayout card = Ui.card(c);
        if ("hidden".equals(r.status)) card.setBackground(Ui.border(c, Ui.LINE, Ui.BONE));
        int rating = Math.max(0, Math.min(5, r.rating));
        card.addView(Ui.body(c, stars(rating), 14, Ui.INK));

        LinearLayout by = Ui.row(c, 0);
        by.addView(Ui.muted(c, (r.author == null ? "Deleted account" : r.author.name) + " · on ", 12));
        TextView target = Ui.body(c, r.targetName, 12, Ui.TEXT_MUTED);
        target.setPaintFlags(target.getPaintFlags() | Paint.UNDERLINE_TEXT_FLAG);
        target.setOnClickListener(v -> Nav.go("product".equals(r.targetType) ? "shop/" + r.targetId : "designers/" + r.targetId));
        by.addView(target);
        by.addView(Ui.muted(c, " · " + at(r.createdAt, "d MMM yyyy"), 12));
        card.addView(by);

        if (!blank(r.title)) card.addView(Ui.display(c, r.title, 20));
        card.addView(Ui.paragraph(c, blank(r.comment) ? "No text — only stars." : r.comment));

        LinearLayout bottom = Ui.row(c, 0);
        boolean isHidden = "hidden".equals(r.status);
        bottom.addView(Ui.badge(c, isHidden ? "Hidden" : "Visible", isHidden ? "bad" : "ok"));
        bottom.addView(Ui.grow(c));
        boolean show = !"visible".equals(r.status);
        TextView button = Ui.button(c, show ? "Show again" : "Hide", show ? Ui.Kind.GHOST : Ui.Kind.DANGER, true, v -> {
            busy = r.id;
            error = null;
            refresh();
            Work.action(this, () -> Net.get(Net.api().setVisible("reviews", r.id, show ? "show" : "hide")), () -> {
                changed.put(r.id, show ? "visible" : "hidden");
                busy = null;
                loadStats();
                refresh();
            }, m -> {
                error = m;
                busy = null;
                refresh();
            });
        });
        Ui.enable(button, busy == null || !busy.equals(r.id));
        bottom.addView(button);
        card.addView(bottom);
        return card;
    }

    private static String stars(int rating) {
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < 5; i++) b.append(i < rating ? "★" : "☆");
        return b.toString();
    }

    private void loadStats() {
        Work.run(this, () -> Net.get(Net.api().adminStats()), s -> {
            stats = s;
            refresh();
        }, m -> { });
    }

    private void loadReviews() {
        loadError = null;
        Work.run(this, () -> Net.get(Net.api().adminReviews(100)).items, list -> {
            reviews = list;
            changed.clear();
            refresh();
        }, m -> {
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
