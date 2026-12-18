package com.amy.app.ui.screens;

import android.content.Context;
import android.view.View;
import android.widget.LinearLayout;

import com.amy.app.data.Models.AdminStats;
import com.amy.app.data.Models.Look;
import com.amy.app.data.Net;
import com.amy.app.data.Studio;
import com.amy.app.data.Work;
import com.amy.app.ui.Nav;
import com.amy.app.ui.Screen;
import com.amy.app.ui.Shell;
import com.amy.app.ui.kit.PhotoView;
import com.amy.app.ui.kit.Ui;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static com.amy.app.ui.screens.AdminDashScreen.blank;
import static com.amy.app.ui.screens.AdminDashScreen.linkText;
import static com.amy.app.ui.screens.AdminDashScreen.notice;

/** The looks of the Discover gallery: hide or publish them again (Kotlin: AdminSpace.kt → AdminGalleryScreen). */
public class AdminGalleryScreen extends Screen {
    private AdminStats stats;
    private List<Look> looks;
    private String loadError;
    private final Map<String, String> changed = new HashMap<>();
    private String tab = "published";
    private String busy;
    private String error;
    private boolean started = false;
    private Shell.Page page;

    @Override
    protected View build() {
        Context c = ctx();
        page = AdminDashScreen.shell(this, "admin/gallery", stats);
        if (!started) {
            started = true;
            loadStats();
            loadLooks();
        }
        List<Look> all = new ArrayList<>();
        if (looks != null) for (Look l : looks) {
            String s = changed.get(l.id);
            if (s != null) l.status = s;
            all.add(l);
        }
        int published = 0, hidden = 0;
        for (Look l : all) {
            if ("published".equals(l.status)) published++;
            if ("hidden".equals(l.status)) hidden++;
        }

        LinearLayout head = Shell.block(c);
        head.addView(Ui.caps(c, "Looks published by designers", Ui.TEXT_MUTED));
        head.addView(Ui.display(c, Ui.withItalic("Discover", "gallery", false), 40));
        head.addView(Ui.button(c, "See it as a visitor", Ui.Kind.GHOST, true, v -> Nav.go("discover")));
        String[][] tabs = {{"published", "Published · " + published}, {"hidden", "Hidden · " + hidden}};
        head.addView(Ui.capsTabs(c, tabs, tab, value -> {
            tab = value;
            refresh();
        }));
        String problem = error != null ? error : loadError;
        if (problem != null) head.addView(notice(c, false, problem));
        page.content.addView(head);

        if (looks == null) {
            LinearLayout loading = Shell.block(c);
            loading.addView(Ui.muted(c, "Loading…"));
            page.content.addView(loading);
            return page.root;
        }
        LinearLayout gallery = Shell.block(c);
        List<Look> shown = new ArrayList<>();
        for (Look l : all) if (tab.equals(l.status)) shown.add(l);
        if (shown.isEmpty()) gallery.addView(Ui.muted(c, "No looks here."));
        for (Look l : shown) gallery.addView(item(c, l));
        page.content.addView(gallery);
        return page.root;
    }

    private View item(Context c, Look l) {
        LinearLayout col = Ui.column(c, 8);
        PhotoView photo = Ui.photo(c, l.firstPhoto(), Studio.lookMood(l.id), 240);
        photo.setOnClickListener(v -> Nav.go("discover/" + l.id));
        col.addView(photo);
        LinearLayout r = Ui.row(c, 0);
        r.addView(Ui.weight(Ui.display(c, l.title, 20), 1f));
        boolean live = "published".equals(l.status);
        r.addView(Ui.badge(c, live ? "Live" : "Hidden", live ? "ok" : "bad"));
        col.addView(r);
        String room = Studio.roomLabel(l.room);
        String line = (l.author == null ? "Unknown" : l.author.name) + " · " + (blank(room) ? "Any room" : room)
                + (l.style != null ? " · " + l.style : "") + " · " + (l.products == null ? 0 : l.products.size()) + " pieces";
        col.addView(Ui.muted(c, line, 12));
        boolean publish = !live;
        col.addView(Ui.wrap(linkText(c, publish ? "Publish again" : "Hide from Discover", !publish, busy == null || !busy.equals(l.id), () -> {
            busy = l.id;
            error = null;
            refresh();
            Work.action(this, () -> Net.get(Net.api().setVisible("designs", l.id, publish ? "show" : "hide")), () -> {
                changed.put(l.id, publish ? "published" : "hidden");
                busy = null;
                refresh();
            }, m -> {
                error = m;
                busy = null;
                refresh();
            });
        })));
        return col;
    }

    private void loadStats() {
        Work.run(this, () -> Net.get(Net.api().adminStats()), s -> {
            stats = s;
            refresh();
        }, m -> { });
    }

    private void loadLooks() {
        loadError = null;
        Work.run(this, () -> Net.get(Net.api().adminLooks(100)).items, list -> {
            looks = list;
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
