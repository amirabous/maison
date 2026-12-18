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
import com.amy.app.data.Models.AmyUser;
import com.amy.app.data.Models.Look;
import com.amy.app.data.Models.LookAuthor;
import com.amy.app.data.Models.Product;
import com.amy.app.data.Models.Project;
import com.amy.app.data.Net;
import com.amy.app.data.Session;
import com.amy.app.data.Session.AuthState;
import com.amy.app.data.Studio;
import com.amy.app.data.Work;
import com.amy.app.ui.Nav;
import com.amy.app.ui.Screen;
import com.amy.app.ui.Shell;
import com.amy.app.ui.kit.Fmt;
import com.amy.app.ui.kit.Mood;
import com.amy.app.ui.kit.PhotoView;
import com.amy.app.ui.kit.Ui;
import com.google.gson.JsonElement;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** One Discover room ("shop the look"): the photo with numbered pieces, the story, and the pieces to buy or add to a project. */
public class LookScreen extends Screen {
    /** Where the numbered dots sit on the photo (left %, top %). */
    private static final int[][] DOTS = {{58, 52}, {44, 70}, {74, 22}, {20, 58}, {32, 34}, {84, 66}};

    private Look look;
    private boolean loading = false;
    private boolean failed = false;

    private final Set<String> excluded = new HashSet<>();
    private boolean busy = false;
    private Boolean messageOk;
    private String message;
    private boolean choosing = false;
    private List<Project> projects;

    private LinearLayout roomBox;
    private boolean watching = false;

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
        String id = param("id");
        if (look == null) {
            Shell.Page page = Shell.page(this, "discover", false, true);
            if (failed) {
                LinearLayout col = Ui.column(c, 20);
                col.setPadding(Ui.dp(c, Ui.GUTTER), Ui.dp(c, 96), Ui.dp(c, Ui.GUTTER), Ui.dp(c, 96));
                col.addView(Ui.title(c, "This room is", "not here", 44));
                col.addView(Ui.lineLink(c, "Back to Discover", v -> Nav.go("discover")));
                page.content.addView(col);
            } else {
                page.content.addView(Ui.loading(c));
                if (!loading) {
                    loading = true;
                    Work.run(this, () -> Net.get(Net.api().look(id)), value -> {
                        loading = false;
                        look = value;
                        rebuild();
                    }, problem -> {
                        loading = false;
                        failed = true;
                        rebuild();
                    });
                }
            }
            return page.root;
        }

        Shell.Page page = Shell.page(this, "discover", true, true);
        String mood = Studio.lookMood(id);
        List<Product> pieces = pieces();

        // ── Hero ──
        FrameLayout hero = new FrameLayout(c);
        hero.setBackground(new Mood(mood));
        hero.addView(new PhotoView(c).mood(mood).url(look.firstPhoto()), new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        List<View> dots = new ArrayList<>();
        for (int i = 0; i < Math.min(pieces.size(), DOTS.length); i++) {
            TextView dot = Ui.display(c, String.valueOf(i + 1), 14);
            dot.setGravity(Gravity.CENTER);
            GradientDrawable circle = new GradientDrawable();
            circle.setShape(GradientDrawable.OVAL);
            circle.setColor(Ui.alpha(Ui.BONE, 0.92f));
            dot.setBackground(circle);
            hero.addView(dot, new FrameLayout.LayoutParams(Ui.dp(c, 30), Ui.dp(c, 30)));
            dots.add(dot);
        }
        hero.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> {
            int w = r - l, h = b - t, half = Ui.dp(c, 15);
            for (int i = 0; i < dots.size(); i++) {
                dots.get(i).setTranslationX(w * (DOTS[i][0] / 100f) - half);
                dots.get(i).setTranslationY(h * (DOTS[i][1] / 100f) - half);
            }
        });
        LinearLayout heroText = Ui.column(c, 14);
        heroText.setPadding(Ui.dp(c, Ui.GUTTER), Ui.dp(c, Ui.GUTTER), Ui.dp(c, Ui.GUTTER), Ui.dp(c, Ui.GUTTER + 20));
        TextView back = Ui.caps(c, "← Discover · " + lookTag(look), Ui.BONE);
        back.setOnClickListener(v -> Nav.go("discover"));
        heroText.addView(Ui.wrap(back));
        List<String> words = Arrays.asList(look.title.split(" "));
        int cut = Math.max(1, (words.size() + 1) / 2 - 1);
        String plain = String.join(" ", words.subList(0, Math.min(cut, words.size())));
        String italic = String.join(" ", words.subList(Math.min(cut, words.size()), words.size()));
        heroText.addView(Ui.title(c, plain, italic, 54, Ui.BONE, true));
        hero.addView(heroText, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM | Gravity.START));
        page.content.addView(hero, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(c, 620)));

        // ── The story ──
        String text = look.description == null ? "" : look.description;
        int end = text.indexOf(". ");
        String lead = end > 0 ? text.substring(0, end + 1) : text;
        String more = end > 0 ? text.substring(end + 2) : "";
        LinearLayout story = Ui.gutter(Ui.column(c, 20), 48, 48);
        story.addView(Ui.caps(c, "The story", Ui.TEXT_MUTED));
        TextView leadView = Ui.display(c, lead, 26);
        leadView.setLineSpacing(0, 1.3f);
        story.addView(leadView);
        if (!more.isEmpty()) story.addView(Ui.paragraph(c, more));
        LookAuthor a = look.author;
        if (a != null) {
            LinearLayout author = Ui.row(c, 16);
            author.setBackground(Ui.overline(c, Ui.LINE, Color.TRANSPARENT));
            author.setPadding(0, Ui.dp(c, 20), 0, 0);
            author.setOnClickListener(v -> Nav.go("designer".equals(a.role) ? "designers/" + a.id : "designers"));
            View circle = new View(c);
            circle.setBackground(new Mood("linen".equals(mood) ? "stone" : "linen"));
            circle.setOutlineProvider(new ViewOutlineProvider() {
                @Override
                public void getOutline(View view, Outline outline) {
                    outline.setOval(0, 0, view.getWidth(), view.getHeight());
                }
            });
            circle.setClipToOutline(true);
            author.addView(circle, new LinearLayout.LayoutParams(Ui.dp(c, 56), Ui.dp(c, 56)));
            LinearLayout who = Ui.column(c, 4);
            who.addView(Ui.display(c, a.name, 22));
            who.addView(Ui.caps(c, "Book a consultation", Ui.INK, 9));
            author.addView(who);
            story.addView(author, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        }
        page.content.addView(story);

        // ── In this room ──
        roomBox = Ui.gutter(Ui.column(c, 4), 0, 64);
        page.content.addView(roomBox, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        paintRoom();
        if (!watching) {
            watching = true;
            observe(Session.state(), s -> paintRoom());
            observe(Session.user(), u -> paintRoom());
        }
        return page.root;
    }

    private List<Product> pieces() {
        List<Product> out = new ArrayList<>();
        if (look != null && look.products != null) {
            for (JsonElement el : look.products) {
                Product p = Studio.product(el);
                if (p != null) out.add(p);
            }
        }
        return out;
    }

    private boolean needLogin() {
        if (Session.currentState() == AuthState.READY) return false;
        Nav.go("login");
        return true;
    }

    private void setMessage(Boolean ok, String text) {
        messageOk = ok;
        message = text;
    }

    private void paintRoom() {
        if (roomBox == null || getContext() == null || look == null) return;
        Context c = ctx();
        roomBox.removeAllViews();
        List<Product> pieces = pieces();
        List<Product> included = new ArrayList<>();
        long total = 0;
        for (Product p : pieces) {
            if (!excluded.contains(p.id)) {
                included.add(p);
                total += p.priceCents;
            }
        }
        String currency = pieces.isEmpty() ? "TND" : pieces.get(0).currency;
        AuthState state = Session.currentState();
        AmyUser user = Session.currentUser();
        boolean isClient = state != AuthState.READY || (user != null && "client".equals(user.role));

        LinearLayout head = Ui.row(c, 8);
        head.setGravity(Gravity.BOTTOM);
        head.setBackground(Ui.underline(c, Ui.INK, Color.TRANSPARENT));
        head.setPadding(0, 0, 0, Ui.dp(c, 16));
        head.addView(Ui.title(c, "In this", "room", 38), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        head.addView(Ui.caps(c, pieces.size() + " " + (pieces.size() == 1 ? "piece" : "pieces"), Ui.TEXT_MUTED));
        roomBox.addView(head, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        if (pieces.isEmpty()) {
            TextView none = Ui.muted(c, "The pieces of this room are not in the shop any more.");
            none.setPadding(0, Ui.dp(c, 20), 0, Ui.dp(c, 20));
            roomBox.addView(none);
        }
        for (int i = 0; i < pieces.size(); i++) {
            Product p = pieces.get(i);
            boolean out = excluded.contains(p.id);
            LinearLayout r = Ui.row(c, 14);
            r.setBackground(Ui.underline(c, Ui.LINE, out ? Ui.alpha(Ui.BONE, 0.5f) : Color.TRANSPARENT));
            r.setPadding(0, Ui.dp(c, 16), 0, Ui.dp(c, 16));
            TextView n = Ui.displayItalic(c, String.valueOf(i + 1), 22, out ? Ui.TEXT_MUTED : Ui.INK);
            r.addView(n, new LinearLayout.LayoutParams(Ui.dp(c, 22), ViewGroup.LayoutParams.WRAP_CONTENT));
            r.addView(Ui.thumb(c, p.firstPhoto(), Mood.moodFor(p.id), 64));
            LinearLayout info = Ui.column(c, 4);
            info.setOnClickListener(v -> Nav.go("shop/" + p.id));
            info.addView(Ui.display(c, p.name, 18, out ? Ui.TEXT_MUTED : Ui.INK));
            info.addView(Ui.body(c, Fmt.price(p.priceCents, p.currency), 13, Ui.INK));
            if (p.stock < 1) info.addView(Ui.caps(c, "Sold out", Ui.DANGER, 9));
            r.addView(info, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            Ui.Check include = Ui.check(c, "Include", !out);
            include.onToggle(on -> {
                if (on) excluded.remove(p.id);
                else excluded.add(p.id);
                paintRoom();
            });
            r.addView(include.view);
            roomBox.addView(r, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        }

        LinearLayout totalRow = Ui.row(c, 8);
        totalRow.setPadding(0, Ui.dp(c, 24), 0, Ui.dp(c, 24));
        totalRow.addView(Ui.caps(c, "The look, complete"), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        totalRow.addView(Ui.display(c, Fmt.price(total, currency), 30));
        roomBox.addView(totalRow, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        if (message != null) {
            TextView m = Ui.body(c, message, 14, Boolean.TRUE.equals(messageOk) ? Ui.SUCCESS : Ui.DANGER);
            m.setPadding(0, 0, 0, Ui.dp(c, 14));
            roomBox.addView(m);
        }
        if (!isClient) return;

        TextView toBag = Ui.button(c, "Add the look to bag", v -> addLookToBag());
        toBag.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        Ui.enable(toBag, !busy && !included.isEmpty());
        roomBox.addView(toBag);
        roomBox.addView(Ui.spacer(c, 10));
        TextView toProject = Ui.button(c, "Add to a project", Ui.Kind.GHOST, false, v -> {
            if (needLogin()) return;
            choosing = !choosing;
            paintRoom();
            if (projects == null) {
                Work.run(this, () -> Net.get(Net.api().projects()), list -> {
                    projects = list == null ? new ArrayList<>() : list;
                    paintRoom();
                }, problem -> {
                    projects = new ArrayList<>();
                    paintRoom();
                });
            }
        });
        toProject.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        Ui.enable(toProject, !busy && !included.isEmpty());
        roomBox.addView(toProject);

        if (choosing) {
            LinearLayout chooser = Ui.column(c, 4);
            chooser.setBackground(Ui.border(c, Ui.LINE, Color.TRANSPARENT));
            Ui.pad(chooser, 18);
            chooser.addView(Ui.caps(c, "Choose a project", Ui.TEXT_MUTED));
            if (projects == null) {
                chooser.addView(Ui.muted(c, "Loading your projects…"));
            } else {
                for (Project pr : projects) {
                    chooser.addView(chooserRow(c, pr.name, "Add here →", false, () -> addToProject(pr, included)));
                }
                chooser.addView(chooserRow(c, "A new project", "Start →", true, () -> Nav.go("studio/new?look=" + look.id)));
            }
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.topMargin = Ui.dp(c, 16);
            roomBox.addView(chooser, lp);
        }
    }

    private static View chooserRow(Context c, String name, String action, boolean italic, Runnable onClick) {
        LinearLayout r = Ui.row(c, 8);
        r.setBackground(Ui.underline(c, Ui.LINE, Color.TRANSPARENT));
        r.setPadding(0, Ui.dp(c, 14), 0, Ui.dp(c, 14));
        r.setOnClickListener(v -> onClick.run());
        TextView t = italic ? Ui.displayItalic(c, name, 20, Ui.INK) : Ui.display(c, name, 20);
        r.addView(t, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        r.addView(Ui.caps(c, action, Ui.INK, 9));
        r.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return r;
    }

    private void addLookToBag() {
        List<Product> included = new ArrayList<>();
        for (Product p : pieces()) if (!excluded.contains(p.id)) included.add(p);
        if (needLogin() || included.isEmpty()) return;
        busy = true;
        setMessage(null, null);
        paintRoom();
        Work.run(this, () -> {
            List<String> soldOut = new ArrayList<>();
            for (Product p : included) {
                if (p.stock < 1) soldOut.add(p.name);
                else Session.setCart(Net.get(Net.api().addToCart(new AddToCart(p.id, 1))));
            }
            return soldOut;
        }, soldOut -> {
            busy = false;
            if (!soldOut.isEmpty()) {
                setMessage(true, "Added to your bag — except " + String.join(", ", soldOut) + " (sold out).");
                paintRoom();
            } else {
                paintRoom();
                Nav.go("cart");
            }
        }, problem -> {
            busy = false;
            setMessage(false, problem);
            paintRoom();
        });
    }

    private void addToProject(Project pr, List<Product> included) {
        busy = true;
        setMessage(null, null);
        paintRoom();
        List<String> ids = new ArrayList<>();
        for (Product p : included) ids.add(p.id);
        Work.action(this, () -> Studio.addPiecesToBoard(pr.id, ids), () -> {
            busy = false;
            choosing = false;
            setMessage(true, "Added to “" + pr.name + "”.");
            paintRoom();
        }, problem -> {
            busy = false;
            setMessage(false, problem);
            paintRoom();
        });
    }
}
