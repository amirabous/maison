package com.amy.app.ui;

import android.content.Context;
import android.graphics.Color;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import com.amy.app.data.Models.AmyUser;
import com.amy.app.data.Models.Notice;
import com.amy.app.data.Models.NoticeList;
import com.amy.app.data.Session;
import com.amy.app.data.Session.AuthState;
import com.amy.app.data.Work;
import com.amy.app.ui.kit.Flow;
import com.amy.app.ui.kit.Fmt;
import com.amy.app.ui.kit.Fonts;
import com.amy.app.ui.kit.Ui;

import java.util.List;

/**
 * The frame around every page: the header (MENU · AMY · NOTICES · BAG), the menu, the bell and the footer.
 * Three kinds of frame, like the Kotlin app:
 *   page(...)  — a normal page with header + footer (home, shop…)
 *   bare(...)  — a slim "← Back · AMY" bar (sign-in, bag, moodboard)
 *   space(...) — the dark menu of the designer, atelier and admin spaces
 * Each returns a Page: put your views in page.content, return page.root from build().
 */
public final class Shell {
    private Shell() {}

    /** What a frame gives back: the root view to return, and where to add the content. */
    public static final class Page {
        /** Return this from Screen.build(). */
        public final View root;
        /** Add the page's blocks here (a vertical list). */
        public final LinearLayout content;
        /** The scrolling view (null for bare pages without scroll). */
        public final ScrollView scroll;
        /** For bare pages: the whole area under the bar (for custom layouts like the moodboard). */
        public final FrameLayout body;

        Page(View root, LinearLayout content, ScrollView scroll, FrameLayout body) {
            this.root = root;
            this.content = content;
            this.scroll = scroll;
            this.body = body;
        }
    }

    private static final int HEADER = 72;
    private static final String[][] MAIN_LINKS = {{"shop", "Collections"}, {"designers", "Designers"}, {"studio", "Studio"}, {"discover", "Discover"}};

    /** Where the account link goes, by role and status (same rule as the website's header). */
    public static String accountPath(AmyUser user) {
        if (user == null) return "login";
        if ("pending".equals(user.status) || "rejected".equals(user.status)) return "pending";
        if ("designer".equals(user.role)) return "designer";
        if ("atelier".equals(user.role)) return "atelier";
        if ("admin".equals(user.role)) return "admin";
        return "account";
    }

    private static View statusSpace(Context c) {
        View v = new View(c);
        v.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Nav.statusBar));
        return v;
    }

    private static View navSpace(Context c, int extraDp) {
        View v = new View(c);
        v.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Nav.navBar + Ui.dp(c, extraDp)));
        return v;
    }

    // ── Normal page ──────────────────────────────────────────────────────────────

    /**
     * A normal page: header on top, the content in a scrolling list, the dark footer at the end.
     * overlay = the header floats, see-through, over the first block (home page, look page).
     */
    public static Page page(Screen screen, String current, boolean overlay, boolean footer) {
        Context c = screen.ctx();
        FrameLayout root = new FrameLayout(c);
        root.setBackgroundColor(Ui.BONE);
        ScrollView scroll = new ScrollView(c);
        scroll.setFillViewport(true);
        LinearLayout column = Ui.column(c, 0);
        LinearLayout content = Ui.column(c, 0);
        if (!overlay) {
            View top = new View(c);
            top.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Nav.statusBar + Ui.dp(c, HEADER)));
            column.addView(top);
        }
        column.addView(content, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        if (footer) column.addView(footer(c));
        else column.addView(navSpace(c, 24));
        scroll.addView(column, new ScrollView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        root.addView(scroll, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        Header header = new Header(screen, current, overlay, scroll);
        root.addView(header.view, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP));
        return new Page(root, content, scroll, null);
    }

    /** The header with its menu and bell panels. */
    private static final class Header {
        final LinearLayout view;
        final Screen screen;
        final boolean overlay;
        final ScrollView scroll;
        final TextView menu, amy, notices, bag;
        final FrameLayout bar;
        final LinearLayout menuPanel;
        final ScrollView bellPanel;
        final LinearLayout bellList;
        final String current;
        boolean menuOpen = false, bellOpen = false;

        Header(Screen screen, String current, boolean overlay, ScrollView scroll) {
            this.screen = screen;
            this.overlay = overlay;
            this.scroll = scroll;
            this.current = current;
            Context c = screen.ctx();
            view = Ui.column(c, 0);
            view.addView(statusSpace(c));
            bar = new FrameLayout(c);
            Ui.gutter(bar, 0, 0);
            menu = Ui.caps(c, "Menu", Ui.INK, 11);
            Ui.pad(menu, 0, 12, 12, 12);
            menu.setOnClickListener(v -> {
                menuOpen = !menuOpen;
                bellOpen = false;
                refresh();
            });
            bar.addView(menu, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER_VERTICAL | Gravity.START));
            amy = Ui.display(c, "AMY", 26, Ui.INK);
            amy.setLetterSpacing(0.45f);
            amy.setOnClickListener(v -> {
                closeAll();
                Nav.home();
            });
            bar.addView(amy, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER));
            LinearLayout right = Ui.row(c, 12);
            notices = Ui.caps(c, "Notices", Ui.INK, 11);
            Ui.pad(notices, 0, 12, 0, 12);
            notices.setOnClickListener(v -> {
                bellOpen = !bellOpen;
                menuOpen = false;
                refresh();
            });
            bag = Ui.caps(c, "Bag (0)", Ui.INK, 11);
            Ui.pad(bag, 0, 12, 0, 12);
            bag.setOnClickListener(v -> {
                closeAll();
                Nav.go("cart");
            });
            // Tighter letters on the right, so "NOTICES 3 · BAG (0)" never touches AMY on narrow phones.
            notices.setLetterSpacing(0.16f);
            bag.setLetterSpacing(0.16f);
            right.addView(notices);
            right.addView(bag);
            bar.addView(right, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER_VERTICAL | Gravity.END));
            view.addView(bar, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(c, HEADER)));

            menuPanel = Ui.column(c, 0);
            Ui.gutter(menuPanel, 16, 16);
            menuPanel.setBackground(Ui.underline(c, Ui.LINE, Ui.BONE));
            view.addView(menuPanel);

            bellPanel = new ScrollView(c) {
                @Override
                protected void onMeasure(int w, int h) {
                    super.onMeasure(w, MeasureSpec.makeMeasureSpec(Ui.dp(getContext(), 520), MeasureSpec.AT_MOST));
                }
            };
            bellPanel.setBackground(Ui.underline(c, Ui.LINE, Ui.BONE));
            bellList = Ui.column(c, 0);
            Ui.gutter(bellList, 8, 8);
            bellPanel.addView(bellList);
            view.addView(bellPanel);

            screen.observe(Session.state(), s -> refresh());
            screen.observe(Session.user(), u -> refresh());
            screen.observe(Session.cartCount(), n -> refresh());
            screen.observe(Session.notices(), n -> refresh());
            if (overlay) scroll.getViewTreeObserver().addOnScrollChangedListener(this::paint);
        }

        void closeAll() {
            menuOpen = false;
            bellOpen = false;
            refresh();
        }

        void refresh() {
            Context c = screen.getContext();
            if (c == null) return;
            AuthState state = Session.currentState();
            NoticeList list = Session.notices().getValue();
            int unread = list == null ? 0 : list.unread;
            Integer count = Session.cartCount().getValue();
            menu.setText(menuOpen ? "CLOSE" : "MENU");
            notices.setText(unread > 0 ? "NOTICES " + unread : "NOTICES");
            Ui.show(notices, state == AuthState.READY);
            bag.setText("BAG (" + (count == null ? 0 : count) + ")");

            menuPanel.removeAllViews();
            Ui.show(menuPanel, menuOpen);
            if (menuOpen) {
                for (String[] l : MAIN_LINKS) menuPanel.addView(menuLink(c, l[1], current.startsWith(l[0]), () -> go(l[0])));
                if (state == AuthState.READY) {
                    menuPanel.addView(menuLink(c, "Favorites", "favorites".equals(current), () -> go("favorites")));
                    menuPanel.addView(menuLink(c, "My account", false, () -> go(accountPath(Session.currentUser()))));
                } else if (state == AuthState.NEEDS_REGISTRATION) {
                    menuPanel.addView(menuLink(c, "Finish sign-up", false, () -> go("welcome")));
                } else if (state != AuthState.LOADING) {
                    menuPanel.addView(menuLink(c, "Sign in", "login".equals(current), () -> go("login")));
                }
                menuPanel.addView(menuLink(c, "Contact", "contact".equals(current), () -> go("contact")));
            }
            bellList.removeAllViews();
            Ui.show(bellPanel, bellOpen);
            if (bellOpen && list != null) bellList.addView(noticeList(c, list, false, this::closeAll));
            paint();
        }

        void go(String path) {
            closeAll();
            Nav.go(path);
        }

        /** See-through over the first block of an overlay page, bone everywhere else. */
        void paint() {
            boolean clear = overlay && !menuOpen && !bellOpen && scroll.getScrollY() < Ui.dp(scroll.getContext(), 200);
            int fg = clear ? Ui.BONE : Ui.INK;
            view.setBackgroundColor(clear ? Color.TRANSPARENT : Ui.alpha(Ui.BONE, 0.97f));
            bar.setBackground(Ui.underline(bar.getContext(), clear ? Ui.alpha(Ui.BONE, 0.2f) : Ui.LINE, Color.TRANSPARENT));
            menu.setTextColor(fg);
            amy.setTextColor(fg);
            notices.setTextColor(fg);
            bag.setTextColor(fg);
            screen.statusIcons(clear);
        }
    }

    private static TextView menuLink(Context c, String label, boolean active, Runnable onClick) {
        TextView t = Ui.caps(c, label, Ui.INK, 11);
        t.setPadding(0, Ui.dp(c, 14), 0, Ui.dp(c, active ? 12 : 14));
        if (active) t.setBackground(Ui.underline(c, Ui.INK, Color.TRANSPARENT));
        t.setOnClickListener(v -> onClick.run());
        t.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return t;
    }

    /** The list of notifications (the website's bell panel). Tapping one marks it read and opens its link. */
    public static LinearLayout noticeList(Context c, NoticeList list, boolean dark, Runnable close) {
        int fg = dark ? Ui.BONE : Ui.INK;
        LinearLayout col = Ui.column(c, 0);
        LinearLayout head = Ui.row(c, 0);
        head.setPadding(0, Ui.dp(c, 12), 0, Ui.dp(c, 12));
        head.addView(Ui.caps(c, "Notifications", dark ? Ui.BONE_SOFT : Ui.TEXT_MUTED), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        if (list.unread > 0) {
            TextView all = Ui.caps(c, "Mark all read", fg);
            Ui.pad(all, 8);
            all.setOnClickListener(v -> Work.quietly(Session::readAll));
            head.addView(all);
        }
        col.addView(head);
        if (list.items.isEmpty()) {
            TextView none = Ui.muted(c, "Nothing yet. We will let you know here.");
            none.setPadding(0, Ui.dp(c, 16), 0, Ui.dp(c, 16));
            col.addView(none);
        }
        for (Notice n : list.items) {
            LinearLayout item = Ui.column(c, 4);
            item.setBackground(Ui.overline(c, dark ? Ui.BONE_FAINT : Ui.LINE, Color.TRANSPARENT));
            item.setPadding(0, Ui.dp(c, 14), 0, Ui.dp(c, 14));
            LinearLayout title = Ui.row(c, 8);
            if (!n.read) {
                View dot = new View(c);
                dot.setBackgroundColor(fg);
                title.addView(dot, new LinearLayout.LayoutParams(Ui.dp(c, 6), Ui.dp(c, 6)));
            }
            TextView t = Ui.body(c, n.title, 15, fg);
            t.setTypeface(n.read ? Fonts.jost() : Fonts.jostRegular());
            title.addView(t);
            item.addView(title);
            TextView body = Ui.body(c, n.body, 13, dark ? Ui.BONE_SOFT : Ui.TEXT_BODY);
            body.setMaxLines(4);
            item.addView(body);
            item.addView(Ui.caps(c, Fmt.shortStamp(n.createdAt), dark ? Ui.BONE_SOFT : Ui.TEXT_MUTED, 9));
            item.setOnClickListener(v -> {
                if (close != null) close.run();
                Work.quietly(() -> Session.markRead(n.id));
                if (n.link != null) Nav.go(n.link);
            });
            col.addView(item);
        }
        return col;
    }

    /** The dark footer of the website: three link columns and the giant AMY. */
    public static LinearLayout footer(Context c) {
        LinearLayout col = Ui.column(c, 40);
        col.setBackgroundColor(Ui.NIGHT);
        col.setPadding(Ui.dp(c, Ui.GUTTER), Ui.dp(c, 64), Ui.dp(c, Ui.GUTTER), Nav.navBar);
        LinearLayout intro = Ui.column(c, 16);
        intro.addView(Ui.caps(c, "Amy", Ui.BONE_SOFT));
        TextView line = Ui.display(c, "Furniture from independent ateliers, and the designers who bring rooms to life.", 26, Ui.BONE);
        line.setLineSpacing(0, 1.2f);
        intro.addView(line);
        col.addView(intro);
        String[][][] columns = {
                {{"Amy"}, {"Collections", "shop"}, {"Designers", "designers"}, {"Studio", "studio"}, {"Discover", "discover"}},
                {{"Professionals"}, {"Join as a designer", "signup?role=designer"}, {"Sell your pieces", "signup?role=atelier"}},
                {{"Client care"}, {"Your orders", "orders"}, {"Appointments", "appointments"}, {"Favorites", "favorites"}, {"Contact us", "contact"}},
        };
        Flow flow = Ui.flow(c, 48, 32);
        for (String[][] group : columns) {
            LinearLayout g = Ui.column(c, 10);
            g.addView(Ui.caps(c, group[0][0], Ui.BONE_SOFT));
            for (int i = 1; i < group.length; i++) {
                String path = group[i][1];
                TextView link = Ui.body(c, group[i][0], 14, Ui.BONE);
                link.setOnClickListener(v -> Nav.go(path));
                g.addView(link);
            }
            flow.addView(g);
        }
        col.addView(flow);
        TextView big = Ui.display(c, "AMY", 96, Ui.alpha(Ui.BONE, 0.9f));
        big.setLetterSpacing(0.12f);
        big.setGravity(Gravity.CENTER);
        big.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        col.addView(big);
        LinearLayout bottom = Ui.row(c, 0);
        bottom.setBackground(Ui.overline(c, Ui.BONE_FAINT, Color.TRANSPARENT));
        bottom.setPadding(0, Ui.dp(c, 20), 0, Ui.dp(c, 20));
        bottom.addView(Ui.caps(c, "© 2026 Amy", Ui.BONE_SOFT, 9));
        bottom.addView(Ui.grow(c));
        bottom.addView(Ui.caps(c, "Privacy · Terms", Ui.BONE_SOFT, 9));
        col.addView(bottom);
        return col;
    }

    // ── Bare page ────────────────────────────────────────────────────────────────

    /**
     * A page without the header (sign-in, bag, moodboard): a slim bar with "← title" and AMY.
     * scroll = true: page.content is a scrolling column with the page padding (gap 24 dp).
     * scroll = false: use page.body (a FrameLayout filling the rest of the screen); page.content is null.
     * onBack null = Nav.back(). trailing = an optional view on the right of the bar.
     */
    public static Page bare(Screen screen, String title, boolean dark, boolean scroll, Runnable onBack, View trailing) {
        Context c = screen.ctx();
        int fg = dark ? Ui.BONE : Ui.INK;
        LinearLayout root = Ui.column(c, 0);
        root.setBackgroundColor(dark ? Ui.NIGHT : Ui.BONE);
        root.addView(statusSpace(c));
        FrameLayout bar = new FrameLayout(c);
        Ui.gutter(bar, 0, 0);
        bar.setBackground(Ui.underline(c, dark ? Ui.BONE_FAINT : Ui.LINE, Color.TRANSPARENT));
        TextView back = Ui.caps(c, "← " + (title == null || title.isEmpty() ? "Back" : title), fg, 11);
        Ui.pad(back, 0, 12, 12, 12);
        back.setOnClickListener(v -> {
            if (onBack != null) onBack.run();
            else Nav.back();
        });
        bar.addView(back, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER_VERTICAL | Gravity.START));
        TextView amy = Ui.display(c, "AMY", 22, fg);
        amy.setLetterSpacing(0.45f);
        amy.setOnClickListener(v -> Nav.home());
        bar.addView(amy, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER));
        if (trailing != null) {
            bar.addView(trailing, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER_VERTICAL | Gravity.END));
        }
        // A long back label ("Continue browsing") would run into the centered AMY:
        // then AMY moves to the right side (when nothing else is there).
        bar.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> {
            if (trailing != null || amy.getWidth() == 0) return;
            FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) amy.getLayoutParams();
            int centeredLeft = (bar.getWidth() - amy.getWidth()) / 2;
            boolean crowded = back.getRight() + Ui.dp(c, 16) > centeredLeft;
            int want = crowded ? (Gravity.CENTER_VERTICAL | Gravity.END) : Gravity.CENTER;
            if (lp.gravity != want) {
                lp.gravity = want;
                amy.post(() -> amy.setLayoutParams(lp));
            }
        });
        root.addView(bar, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(c, 64)));
        FrameLayout body = new FrameLayout(c);
        root.addView(body, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        screen.statusIcons(dark);
        if (!scroll) return new Page(root, null, null, body);
        ScrollView sv = new ScrollView(c);
        LinearLayout content = Ui.column(c, 24);
        content.setPadding(Ui.dp(c, Ui.GUTTER), Ui.dp(c, 32), Ui.dp(c, Ui.GUTTER), Ui.dp(c, 48) + Nav.navBar);
        sv.addView(content, new ScrollView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        body.addView(sv, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        return new Page(root, content, sv, body);
    }

    public static Page bare(Screen screen, String title) {
        return bare(screen, title, false, true, null, null);
    }

    // ── The designer, atelier and admin spaces ───────────────────────────────────

    public static final class SpaceLink {
        final String path, label;
        final int count;

        public SpaceLink(String path, String label, int count) {
            this.path = path;
            this.label = label;
            this.count = count;
        }

        public SpaceLink(String path, String label) {
            this(path, label, 0);
        }
    }

    /**
     * The frame of the professional spaces (the website's space-shell): the dark menu on top.
     * Add blocks to page.content, each made with block(...) for the page padding.
     */
    public static Page space(Screen screen, String title, List<SpaceLink> links, String current, boolean admin) {
        Context c = screen.ctx();
        ScrollView scroll = new ScrollView(c);
        scroll.setBackgroundColor(Ui.BONE);
        LinearLayout column = Ui.column(c, 0);
        scroll.addView(column, new ScrollView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        LinearLayout side = Ui.column(c, 0);
        side.setBackgroundColor(Ui.NIGHT);
        side.setPadding(0, Nav.statusBar + Ui.dp(c, 20), 0, Ui.dp(c, 8));
        LinearLayout top = Ui.row(c, 0);
        top.setPadding(Ui.dp(c, 28), 0, Ui.dp(c, 28), 0);
        TextView amy = Ui.display(c, "AMY", 24, Ui.BONE);
        amy.setLetterSpacing(0.45f);
        amy.setOnClickListener(v -> Nav.home());
        top.addView(amy);
        top.addView(Ui.grow(c));
        TextView bell = Ui.body(c, "Notices", 13, Ui.alpha(Ui.BONE, 0.75f));
        Ui.pad(bell, 0, 10, 0, 10);
        top.addView(bell);
        side.addView(top);
        TextView caption = Ui.caps(c, title, admin ? Ui.ADMIN_GOLD : Ui.BONE_SOFT, 9);
        caption.setPadding(Ui.dp(c, 28), Ui.dp(c, 10), Ui.dp(c, 28), Ui.dp(c, 16));
        side.addView(caption);
        LinearLayout bellBox = Ui.column(c, 0);
        bellBox.setPadding(Ui.dp(c, 28), 0, Ui.dp(c, 28), Ui.dp(c, 12));
        bellBox.setVisibility(View.GONE);
        side.addView(bellBox);
        bell.setOnClickListener(v -> {
            boolean open = bellBox.getVisibility() != View.VISIBLE;
            Ui.show(bellBox, open);
            bellBox.removeAllViews();
            NoticeList list = Session.notices().getValue();
            if (open && list != null) bellBox.addView(noticeList(c, list, true, () -> Ui.show(bellBox, false)));
        });
        screen.observe(Session.notices(), list -> {
            bell.setText(list != null && list.unread > 0 ? "Notices  " + list.unread : "Notices");
            if (bellBox.getVisibility() == View.VISIBLE && list != null) {
                bellBox.removeAllViews();
                bellBox.addView(noticeList(c, list, true, () -> Ui.show(bellBox, false)));
            }
        });

        Flow linkRow = Ui.flow(c, 0, 0);
        linkRow.setPadding(Ui.dp(c, 16), 0, Ui.dp(c, 16), 0);
        for (SpaceLink link : links) {
            boolean active = link.path.equals(current);
            LinearLayout r = Ui.row(c, 8);
            r.setMinimumHeight(Ui.dp(c, 46));
            r.setPadding(Ui.dp(c, 12), 0, Ui.dp(c, 12), 0);
            r.addView(Ui.body(c, link.label, 14, active ? Ui.BONE : Ui.alpha(Ui.BONE, 0.6f)));
            if (active) r.addView(Ui.body(c, "—", 14, Ui.BONE));
            else if (link.count > 0) {
                TextView n = Ui.caps(c, String.valueOf(link.count), Ui.BONE, 9);
                n.setPadding(Ui.dp(c, 7), Ui.dp(c, 2), Ui.dp(c, 7), Ui.dp(c, 2));
                n.setBackground(Ui.border(c, Ui.alpha(Ui.BONE, 0.3f), Color.TRANSPARENT));
                r.addView(n);
            }
            r.setOnClickListener(v -> Nav.go(link.path));
            linkRow.addView(r);
        }
        side.addView(linkRow);

        LinearLayout bottom = Ui.row(c, 20);
        bottom.setPadding(Ui.dp(c, 28), Ui.dp(c, 4), Ui.dp(c, 28), 0);
        TextView name = Ui.caps(c, "", Ui.BONE_SOFT, 9);
        bottom.addView(name, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        screen.observe(Session.user(), u -> name.setText(u == null ? "" : u.name.toUpperCase(java.util.Locale.ROOT)));
        bottom.addView(spaceLink(c, "Shop", () -> Nav.go("shop")));
        bottom.addView(spaceLink(c, "Account", () -> Nav.go("account")));
        bottom.addView(spaceLink(c, "Sign out", () -> {
            Session.signOut();
            Nav.home();
        }));
        side.addView(bottom);
        column.addView(side);

        LinearLayout content = Ui.column(c, 0);
        column.addView(content, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        column.addView(navSpace(c, 72));
        screen.statusIcons(true);
        return new Page(scroll, content, scroll, null);
    }

    private static TextView spaceLink(Context c, String label, Runnable onClick) {
        TextView t = Ui.caps(c, label, Ui.BONE_SOFT, 9);
        Ui.pad(t, 0, 12, 0, 12);
        t.setOnClickListener(v -> onClick.run());
        return t;
    }

    /** A block of a space page, with the page padding (16 on the sides, 32 on top). */
    public static LinearLayout block(Context c, int gapDp) {
        LinearLayout col = Ui.column(c, gapDp);
        col.setPadding(Ui.dp(c, Ui.GUTTER), Ui.dp(c, 32), Ui.dp(c, Ui.GUTTER), 0);
        col.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return col;
    }

    public static LinearLayout block(Context c) {
        return block(c, 20);
    }

    /** A space page's title: "Good evening, *Salim*". */
    public static LinearLayout spaceTitle(Context c, String caption, String title, String italic) {
        LinearLayout col = Ui.column(c, 14);
        col.addView(Ui.caps(c, caption, Ui.TEXT_MUTED));
        col.addView(Ui.title(c, title, italic, 40));
        return col;
    }
}
