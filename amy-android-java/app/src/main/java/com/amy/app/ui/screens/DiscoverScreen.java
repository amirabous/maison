package com.amy.app.ui.screens;

import android.content.Context;
import android.graphics.Color;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.amy.app.data.Models.Favorite;
import com.amy.app.data.Models.Look;
import com.amy.app.data.Net;
import com.amy.app.data.Session;
import com.amy.app.data.Session.AuthState;
import com.amy.app.data.Studio;
import com.amy.app.data.Work;
import com.amy.app.ui.Nav;
import com.amy.app.ui.Screen;
import com.amy.app.ui.Shell;
import com.amy.app.ui.kit.PhotoView;
import com.amy.app.ui.kit.Ui;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Discover: rooms composed by designers, filtered by room and style; each can be saved to favorites. */
public class DiscoverScreen extends Screen {
    private static final int[] HEIGHTS = {560, 420, 620, 440, 520, 600, 480, 560, 440};

    private String room = "";
    private String style = "";
    private List<Look> looks;
    private String failed;
    private final Set<String> saved = new HashSet<>();
    private int request = 0;

    private LinearLayout bar;
    private LinearLayout list;

    private static String lookTag(Look l) {
        List<String> parts = new ArrayList<>();
        String r = Studio.roomLabel(l.room);
        if (!r.trim().isEmpty()) parts.add(r);
        if (l.style != null && !l.style.trim().isEmpty()) parts.add(l.style);
        return String.join(" · ", parts);
    }

    @Override
    protected View build() {
        Context c = ctx();
        Shell.Page page = Shell.page(this, "discover", false, true);

        LinearLayout intro = Ui.gutter(Ui.column(c, 20), 56, 40);
        intro.addView(Ui.caps(c, "Inspiration", Ui.TEXT_MUTED));
        intro.addView(Ui.title(c, "Discover", null, 64));
        intro.addView(Ui.paragraph(c, "Rooms composed by our designers. Save the ones you love, shop the pieces in them, or bring a whole look into your project."));
        page.content.addView(intro);

        LinearLayout lines = Ui.column(c, 0);
        lines.setBackground(Ui.overline(c, Ui.LINE, Color.TRANSPARENT));
        bar = Ui.column(c, 0);
        bar.setBackground(Ui.underline(c, Ui.LINE, Color.TRANSPARENT));
        Ui.gutter(bar, 6, 6);
        lines.addView(bar, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        page.content.addView(lines, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        list = Ui.column(c, 0);
        page.content.addView(list, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        page.content.addView(Ui.spacer(c, 56));

        paintBar();
        if (looks == null && failed == null) reload();
        else paintList();

        observe(Session.state(), state -> {
            if (state != AuthState.READY) return;
            Work.run(this, () -> {
                Set<String> ids = new HashSet<>();
                for (Favorite f : Net.get(Net.api().favorites("design"))) ids.add(f.targetId);
                return ids;
            }, ids -> {
                saved.clear();
                saved.addAll(ids);
                paintList();
            }, message -> {
                saved.clear();
                paintList();
            });
        });
        return page.root;
    }

    private void paintBar() {
        Context c = ctx();
        bar.removeAllViews();
        String[][] rooms = new String[Studio.ROOMS.length + 1][];
        rooms[0] = new String[]{"", "All rooms"};
        System.arraycopy(Studio.ROOMS, 0, rooms, 1, Studio.ROOMS.length);
        bar.addView(Ui.capsTabs(c, rooms, room, value -> {
            room = value;
            paintBar();
            reload();
        }));
        String[][] styles = new String[Studio.LOOK_STYLES.size() + 1][];
        styles[0] = new String[]{"", "All styles"};
        for (int i = 0; i < Studio.LOOK_STYLES.size(); i++) styles[i + 1] = new String[]{Studio.LOOK_STYLES.get(i), Studio.LOOK_STYLES.get(i)};
        Ui.Select select = Ui.select(c, "Style", styles, style, true);
        select.onPick(value -> {
            style = value;
            reload();
        });
        select.view.setPadding(0, 0, 0, Ui.dp(c, 10));
        bar.addView(select.view);
    }

    private void reload() {
        looks = null;
        failed = null;
        int mine = ++request;
        Map<String, String> filters = new LinkedHashMap<>();
        if (!room.isEmpty()) filters.put("room", room);
        if (!style.isEmpty()) filters.put("style", style);
        filters.put("limit", "30");
        paintList();
        Work.run(this, () -> Net.get(Net.api().looks(filters)).items, value -> {
            if (mine != request) return;
            looks = value;
            paintList();
        }, message -> {
            if (mine != request) return;
            failed = message;
            paintList();
        });
    }

    private void paintList() {
        if (getContext() == null || list == null) return;
        Context c = ctx();
        list.removeAllViews();
        if (failed != null) {
            TextView error = Ui.body(c, failed, 14, Ui.DANGER);
            Ui.pad(error, Ui.GUTTER);
            list.addView(error);
            return;
        }
        if (looks == null) {
            list.addView(Ui.loading(c));
            return;
        }
        if (looks.isEmpty()) {
            LinearLayout empty = Ui.column(c, 12);
            Ui.pad(empty, Ui.GUTTER);
            empty.addView(Ui.paragraph(c, "No room matches these filters yet."));
            empty.addView(Ui.lineLink(c, "See all rooms", v -> {
                room = "";
                style = "";
                paintBar();
                reload();
            }));
            list.addView(empty);
            return;
        }
        for (int i = 0; i < looks.size(); i++) {
            list.addView(card(c, looks.get(i), i), new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        }
    }

    private View card(Context c, Look l, int i) {
        String mood = Studio.lookMood(l.id);
        LinearLayout col = Ui.gutter(Ui.column(c, 10), 32, 0);
        col.setOnClickListener(v -> Nav.go("discover/" + l.id));

        FrameLayout box = new FrameLayout(c);
        PhotoView photo = new PhotoView(c).mood(mood);
        if (l.imageUrls == null || l.imageUrls.isEmpty()) photo.credit("Photograph");
        photo.url(l.firstPhoto());
        box.addView(photo, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        TextView save = Ui.caps(c, saved.contains(l.id) ? "♥ Saved" : "Save", Ui.INK, 10);
        save.setBackgroundColor(Ui.alpha(Ui.BONE, 0.9f));
        Ui.pad(save, 14, 8, 14, 8);
        save.setOnClickListener(v -> {
            if (Session.currentState() != AuthState.READY) {
                Nav.go("login");
                return;
            }
            boolean on = saved.contains(l.id);
            if (on) saved.remove(l.id);
            else saved.add(l.id);
            save.setText(on ? "SAVE" : "♥ SAVED");
            Work.action(this, () -> {
                if (on) Net.get(Net.api().removeFavorite("design", l.id));
                else Net.get(Net.api().addFavorite("design", l.id));
            }, null, message -> {
                if (on) saved.add(l.id);
                else saved.remove(l.id);
                save.setText(on ? "♥ SAVED" : "SAVE");
            });
        });
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP | Gravity.END);
        int m = Ui.dp(c, 14);
        lp.setMargins(m, m, m, m);
        box.addView(save, lp);
        col.addView(box, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(c, HEIGHTS[i % HEIGHTS.length] * 0.75f)));

        col.addView(Ui.caps(c, lookTag(l), Ui.TEXT_MUTED, 9));
        col.addView(Ui.display(c, l.title, 26));
        if (l.author != null) col.addView(Ui.muted(c, "Composed by " + l.author.name, 13));
        return col;
    }
}
