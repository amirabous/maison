package com.amy.app.ui.screens;

import android.content.Context;
import android.graphics.Color;
import android.graphics.Outline;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewOutlineProvider;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.amy.app.data.Models.AddToCart;
import com.amy.app.data.Models.Favorite;
import com.amy.app.data.Models.FavoriteItem;
import com.amy.app.data.Net;
import com.amy.app.data.Session;
import com.amy.app.data.Work;
import com.amy.app.ui.Nav;
import com.amy.app.ui.Screen;
import com.amy.app.ui.Shell;
import com.amy.app.ui.kit.Flow;
import com.amy.app.ui.kit.Fmt;
import com.amy.app.ui.kit.Mood;
import com.amy.app.ui.kit.PhotoView;
import com.amy.app.ui.kit.Ui;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Favorites ("Kept close"): saved pieces, rooms and designers. */
public class FavoritesScreen extends Screen {
    private List<Favorite> favorites;
    private String failed;
    private final Set<String> removed = new HashSet<>();
    private String tab = "product";
    private Boolean messageOk;
    private String message;
    private String busy;

    private LinearLayout head;
    private LinearLayout list;

    @Override
    protected View build() {
        Context c = ctx();
        Shell.Page page = Shell.page(this, "favorites", false, true);
        page.content.addView(myAmyMenu(this, "favorites"));
        head = Ui.gutter(Ui.column(c, 16), 40, 0);
        page.content.addView(head, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        list = Ui.column(c, 0);
        page.content.addView(list, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        page.content.addView(Ui.spacer(c, 56));
        paint();
        if (favorites == null && failed == null) {
            Work.run(this, () -> Net.get(Net.api().favorites(null)), value -> {
                favorites = value == null ? new ArrayList<>() : value;
                paint();
            }, problem -> {
                failed = problem;
                paint();
            });
        }
        return page.root;
    }

    private List<Favorite> all() {
        if (favorites == null) return null;
        List<Favorite> out = new ArrayList<>();
        for (Favorite f : favorites) if (!removed.contains(f.id)) out.add(f);
        return out;
    }

    private void paint() {
        if (getContext() == null || head == null) return;
        Context c = ctx();
        List<Favorite> all = all();

        head.removeAllViews();
        head.addView(Ui.title(c, "Kept", "close", 48));
        String[][] kinds = {{"product", "Pieces"}, {"design", "Rooms"}, {"designer", "Designers"}};
        String[][] tabs = new String[3][];
        for (int i = 0; i < 3; i++) {
            int n = 0;
            if (all != null) for (Favorite f : all) if (kinds[i][0].equals(f.targetType)) n++;
            tabs[i] = new String[]{kinds[i][0], kinds[i][1] + " · " + n};
        }
        head.addView(Ui.capsTabs(c, tabs, tab, value -> {
            tab = value;
            paint();
        }));
        if (message != null) {
            boolean ok = Boolean.TRUE.equals(messageOk);
            Flow line = Ui.flow(c, 0, 0);
            line.addView(Ui.body(c, message + " ", 14, ok ? Ui.SUCCESS : Ui.DANGER));
            if (ok) {
                TextView bag = Ui.body(c, "View my bag", 14, Ui.INK);
                bag.setBackground(Ui.underline(c, Ui.INK, Color.TRANSPARENT));
                bag.setOnClickListener(v -> Nav.go("cart"));
                line.addView(bag);
            }
            head.addView(line);
        }

        list.removeAllViews();
        if (all == null) {
            if (failed != null) {
                TextView error = Ui.body(c, failed, 14, Ui.DANGER);
                Ui.pad(error, Ui.GUTTER);
                list.addView(error);
            } else {
                list.addView(Ui.loading(c));
            }
            return;
        }
        List<Favorite> shown = new ArrayList<>();
        for (Favorite f : all) if (tab.equals(f.targetType)) shown.add(f);
        if (shown.isEmpty()) {
            LinearLayout empty = Ui.column(c, 12);
            empty.setPadding(Ui.dp(c, Ui.GUTTER), Ui.dp(c, Ui.GUTTER + 24), Ui.dp(c, Ui.GUTTER), Ui.dp(c, Ui.GUTTER + 24));
            empty.addView(Ui.paragraph(c, "Nothing kept here yet. Tap “Save to favorites” on anything you like."));
            if ("designer".equals(tab)) empty.addView(Ui.lineLink(c, "Meet the designers", v -> Nav.go("designers")));
            else if ("design".equals(tab)) empty.addView(Ui.lineLink(c, "Discover rooms", v -> Nav.go("discover")));
            else empty.addView(Ui.lineLink(c, "Explore the collections", v -> Nav.go("shop")));
            list.addView(empty);
        }
        for (Favorite f : shown) {
            list.addView(card(c, f, f.id.equals(busy)), new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        }
    }

    private void setMessage(Boolean ok, String text) {
        messageOk = ok;
        message = text;
    }

    private void remove(Favorite f) {
        removed.add(f.id);
        paint();
        Work.action(this, () -> Net.get(Net.api().removeFavorite(f.targetType, f.targetId)), null, problem -> {
            removed.remove(f.id);
            setMessage(false, problem);
            paint();
        });
    }

    private void addToBag(Favorite f) {
        busy = f.id;
        setMessage(null, null);
        paint();
        Work.action(this, () -> Session.setCart(Net.get(Net.api().addToCart(new AddToCart(f.targetId, 1)))), () -> {
            busy = null;
            setMessage(true, (f.item == null ? null : f.item.name) + " was added to your bag.");
            paint();
        }, problem -> {
            busy = null;
            setMessage(false, problem);
            paint();
        });
    }

    private static String pathOf(Favorite f) {
        switch (f.targetType) {
            case "product": return "shop/" + f.targetId;
            case "design": return "discover/" + f.targetId;
            default: return "designers/" + f.targetId;
        }
    }

    private View card(Context c, Favorite f, boolean adding) {
        String mood = Mood.moodFor(f.targetId);
        FavoriteItem item = f.item;
        LinearLayout col = Ui.gutter(Ui.column(c, 10), 32, 0);
        boolean round = "designer".equals(f.targetType);

        FrameLayout box = new FrameLayout(c);
        String url = item == null ? null : item.imageUrls != null && !item.imageUrls.isEmpty() ? item.imageUrls.get(0) : item.avatarUrl;
        PhotoView photo = new PhotoView(c).mood(mood).url(url);
        photo.setOnClickListener(v -> Nav.go(pathOf(f)));
        box.addView(photo, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        if (round) {
            box.setOutlineProvider(new ViewOutlineProvider() {
                @Override
                public void getOutline(View view, Outline outline) {
                    outline.setOval(0, 0, view.getWidth(), view.getHeight());
                }
            });
            box.setClipToOutline(true);
        }
        TextView heart = Ui.body(c, "♥", 17, Ui.INK);
        heart.setLineSpacing(0, 1f);
        heart.setGravity(Gravity.CENTER);
        GradientDrawable circle = new GradientDrawable();
        circle.setShape(GradientDrawable.OVAL);
        circle.setColor(Ui.BONE);
        heart.setBackground(circle);
        heart.setOnClickListener(v -> remove(f));
        int size = Ui.dp(c, 36), m = Ui.dp(c, 12);
        FrameLayout.LayoutParams hp = new FrameLayout.LayoutParams(size, size, (round ? Gravity.BOTTOM : Gravity.TOP) | Gravity.END);
        hp.setMargins(m, m, m, m);
        box.addView(heart, hp);
        if (round) col.addView(box, new LinearLayout.LayoutParams(Ui.dp(c, 200), Ui.dp(c, 200)));
        else col.addView(box, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(c, 360)));

        if ("product".equals(f.targetType)) {
            LinearLayout r = Ui.row(c, 8);
            r.setGravity(Gravity.BOTTOM);
            TextView name = Ui.display(c, item != null && item.name != null ? item.name : "A removed piece", 22);
            name.setOnClickListener(v -> Nav.go("shop/" + f.targetId));
            r.addView(name, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            r.addView(Ui.body(c, Fmt.price(item == null ? null : item.priceCents, item != null && item.currency != null ? item.currency : "TND"), 14, Ui.INK));
            col.addView(r, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            boolean active = item != null && "active".equals(item.status);
            if (!active) col.addView(Ui.body(c, "No longer available", 13, Ui.DANGER));
            LinearLayout buttons = Ui.row(c, 10);
            TextView bag = Ui.button(c, adding ? "Adding…" : "Add to bag", Ui.Kind.GHOST, true, v -> addToBag(f));
            Ui.enable(bag, !adding && active);
            buttons.addView(bag);
            buttons.addView(Ui.button(c, "To a project", Ui.Kind.GHOST, true, v -> Nav.go("studio")));
            col.addView(buttons);
        } else if ("design".equals(f.targetType)) {
            TextView title = Ui.display(c, item != null && item.title != null ? item.title : "A removed room", 22);
            title.setOnClickListener(v -> Nav.go("discover/" + f.targetId));
            col.addView(title);
            col.addView(Ui.button(c, "Discover more rooms", Ui.Kind.GHOST, true, v -> Nav.go("discover")));
        } else {
            TextView name = Ui.display(c, item != null && item.name != null ? item.name : "A designer", 22);
            name.setOnClickListener(v -> Nav.go("designers/" + f.targetId));
            col.addView(name);
            if (item != null && item.designerProfile != null && item.designerProfile.city != null) col.addView(Ui.muted(c, item.designerProfile.city, 13));
            col.addView(Ui.button(c, "Book a consultation", Ui.Kind.GHOST, true, v -> Nav.go("designers/" + f.targetId)));
        }
        return col;
    }

    // ── My Amy (the client's menu: projects, orders, appointments, favorites, account) ──

    private static View myAmyMenu(Screen screen, String current) {
        Context c = screen.ctx();
        String[][] links = {{"studio", "Projects"}, {"orders", "Orders"}, {"appointments", "Appointments"}, {"favorites", "Favorites"}, {"account", "Account"}};
        LinearLayout col = Ui.column(c, 0);
        col.setBackground(Ui.underline(c, Ui.LINE, Color.TRANSPARENT));
        Ui.gutter(col, 32, 12);
        col.addView(Ui.caps(c, "My Amy", Ui.TEXT_MUTED));
        Flow flow = Ui.flow(c, 22, 0);
        for (String[] l : links) {
            boolean on = l[0].equals(current);
            TextView t = Ui.body(c, l[1] + (on ? " —" : ""), 15, on ? Ui.INK : Ui.TEXT_MUTED);
            t.setPadding(0, Ui.dp(c, 12), 0, Ui.dp(c, 12));
            t.setOnClickListener(v -> {
                if (!on) Nav.go(l[0]);
            });
            flow.addView(t);
        }
        TextView out = Ui.body(c, "Sign out", 15, Ui.TEXT_MUTED);
        out.setPadding(0, Ui.dp(c, 12), 0, Ui.dp(c, 12));
        out.setOnClickListener(v -> {
            Session.signOut();
            Nav.home();
        });
        flow.addView(out);
        col.addView(flow);
        return col;
    }
}
