package com.amy.app.ui.screens;

import android.content.Context;
import android.graphics.Color;
import android.net.Uri;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import com.amy.app.data.Models.AmyUser;
import com.amy.app.data.Models.BoardItem;
import com.amy.app.data.Models.Expense;
import com.amy.app.data.Models.Look;
import com.amy.app.data.Models.Project;
import com.amy.app.data.Models.ProjectInput;
import com.amy.app.data.Net;
import com.amy.app.data.Session;
import com.amy.app.data.Studio;
import com.amy.app.data.Uploads;
import com.amy.app.data.Work;
import com.amy.app.ui.Nav;
import com.amy.app.ui.Screen;
import com.amy.app.ui.Shell;
import com.amy.app.ui.kit.Flow;
import com.amy.app.ui.kit.Fmt;
import com.amy.app.ui.kit.Mood;
import com.amy.app.ui.kit.Ui;
import com.bumptech.glide.Glide;
import com.google.gson.JsonElement;

import java.time.Instant;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/** The Studio: "Your projects" and "A new room" (routes "studio", "studio/new?look=<id>", "projects"). */
public class ProjectsScreen extends Screen {

    // ── The "A new room" window ──
    private boolean dialogOpen = false;
    private String name = "";
    private String room = "living";
    private String style = "Scandinavian";
    private String budget = "";
    private String look = "";
    private boolean busy = false;
    private String error = null;
    private Uri roomPhoto = null;
    private List<Look> looks = null;
    private boolean prepared = false;

    private FrameLayout overlay;

    @Override
    protected View build() {
        Context c = ctx();
        if (!prepared) {
            prepared = true;
            dialogOpen = route().startsWith("studio/new");
            String q = query("look");
            look = q == null ? "" : q;
        }
        AmyUser user = Session.currentUser();
        boolean isClient = user != null && "client".equals(user.role);

        Shell.Page page = Shell.page(this, "studio", false, true);
        page.content.addView(myAmyMenu(c, "studio"));

        LinearLayout head = Ui.column(c, 20);
        Ui.gutter(head, 40, 12);
        head.addView(Ui.title(c, "Your", "projects", 48));
        if (isClient) head.addView(Ui.button(c, "New project", Ui.Kind.SOLID, true, v -> Nav.go("studio/new")));
        TextView loadError = Ui.error(c);
        head.addView(loadError);
        page.content.addView(head);

        if (!isClient) {
            TextView pro = Ui.muted(c, "The Studio is where clients plan their rooms. Designers see the projects shared with them in their own space.");
            Ui.pad(pro, Ui.GUTTER);
            page.content.addView(pro);
        } else {
            LinearLayout list = Ui.column(c, 0);
            page.content.addView(list, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            TextView loading = Ui.muted(c, "Loading your projects…");
            Ui.pad(loading, Ui.GUTTER);
            list.addView(loading);
            Work.run(this, () -> Net.get(Net.api().projects()), projects -> {
                list.removeAllViews();
                if (projects != null) for (Project p : projects) list.addView(projectCard(c, p));
                list.addView(newTile(c));
                list.addView(Ui.spacer(c, 56));
            }, message -> {
                list.removeAllViews();
                Ui.say(loadError, message);
            });
        }

        FrameLayout root = new FrameLayout(c);
        root.addView(page.root, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        overlay = new FrameLayout(c);
        root.addView(overlay, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        if (dialogOpen && isClient) {
            if (looks == null) {
                Work.run(this, () -> Net.get(Net.api().looks(Collections.singletonMap("limit", "30"))).items, list -> {
                    looks = list;
                    paintDialog();
                }, message -> { /* the select keeps "An empty board" only */ });
            }
            paintDialog();
        } else {
            Ui.show(overlay, false);
        }
        return root;
    }

    @Override
    public boolean onBack() {
        if (dialogOpen) {
            close(null);
            return true;
        }
        return false;
    }

    // ── My Amy menu (projects, orders, appointments, favorites, account) ──

    private static View myAmyMenu(Context c, String current) {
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
        col.addView(flow, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        col.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return col;
    }

    // ── Cards ──

    /** "Edited today", "Edited 3 days ago", or the month. */
    private static String editedLabel(String iso) {
        Instant at = Fmt.instant(iso);
        if (at == null) return "";
        long days = ChronoUnit.DAYS.between(at, Instant.now());
        if (days <= 0) return "Edited today";
        if (days == 1) return "Edited yesterday";
        if (days < 30) return "Edited " + days + " days ago";
        return at.atZone(Fmt.TUNIS).format(DateTimeFormatter.ofPattern("MMMM yyyy", Locale.ENGLISH));
    }

    private View projectCard(Context c, Project p) {
        long spent = 0;
        if (p.expenses != null) for (Expense e : p.expenses) spent += e.amountCents;
        int used = p.budgetCents > 0 ? (int) Math.min(100, Math.round(spent * 100.0 / p.budgetCents)) : 0;

        LinearLayout col = Ui.column(c, 10);
        Ui.gutter(col, 32, 0);
        col.setOnClickListener(v -> Nav.go("studio/" + p.id));

        FrameLayout picture = new FrameLayout(c);
        picture.setBackground(new Mood(Studio.projectMood(p.style)));
        TextView status = Ui.caps(c, Studio.statusLabel(p.status), Ui.INK, 9);
        status.setBackgroundColor(Ui.BONE);
        status.setPadding(Ui.dp(c, 10), Ui.dp(c, 5), Ui.dp(c, 10), Ui.dp(c, 5));
        FrameLayout.LayoutParams slp = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP | Gravity.START);
        int m = Ui.dp(c, 14);
        slp.setMargins(m, m, m, m);
        picture.addView(status, slp);
        col.addView(picture, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(c, 240)));

        col.addView(Ui.display(c, p.name, 26));
        List<String> parts = new ArrayList<>();
        String roomName = Studio.roomLabel(p.room);
        if (!roomName.trim().isEmpty()) parts.add(roomName);
        if (p.style != null && !p.style.trim().isEmpty()) parts.add(p.style);
        col.addView(Ui.caps(c, String.join(" · ", parts), Ui.TEXT_MUTED, 9));

        LinearLayout bar = new LinearLayout(c);
        bar.setBackgroundColor(Ui.LINE);
        View fill = new View(c);
        fill.setBackgroundColor(Ui.INK);
        bar.addView(fill, new LinearLayout.LayoutParams(0, Ui.dp(c, 3), used));
        bar.addView(new View(c), new LinearLayout.LayoutParams(0, Ui.dp(c, 3), 100 - used));
        col.addView(bar, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(c, 3)));

        LinearLayout row = Ui.row(c, 0);
        String money = p.budgetCents > 0
                ? Fmt.price(spent, p.currency) + " of " + Fmt.price(p.budgetCents, p.currency)
                : Fmt.price(spent, p.currency) + " spent";
        row.addView(Ui.weight(Ui.muted(c, money, 12), 1f));
        row.addView(Ui.muted(c, editedLabel(p.updatedAt), 12));
        col.addView(row, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        col.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return col;
    }

    private View newTile(Context c) {
        LinearLayout outer = Ui.column(c, 0);
        Ui.gutter(outer, 32, 0);
        LinearLayout tile = Ui.column(c, 0);
        tile.setGravity(Gravity.CENTER);
        tile.setBackground(Ui.border(c, Ui.LINE, Color.TRANSPARENT));
        tile.setOnClickListener(v -> Nav.go("studio/new"));
        TextView plus = Ui.display(c, "+", 56);
        tile.addView(plus);
        tile.addView(Ui.caps(c, "Begin a new room"));
        outer.addView(tile, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(c, 220)));
        outer.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return outer;
    }

    // ── "A new room" (the website's new-project window) ──

    private void close(Project created) {
        dialogOpen = false;
        if (created != null) Nav.replace("studio/" + created.id);
        else Nav.replace("studio");
    }

    private void paintDialog() {
        if (overlay == null || getContext() == null) return;
        Context c = ctx();
        overlay.removeAllViews();
        Ui.show(overlay, true);
        overlay.setBackgroundColor(Ui.alpha(Color.BLACK, 0.45f));
        overlay.setClickable(true);

        ScrollView scroll = new ScrollView(c);
        scroll.setBackgroundColor(Ui.BONE);
        FrameLayout.LayoutParams slp = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
        slp.topMargin = Nav.statusBar + Ui.dp(c, 24);
        overlay.addView(scroll, slp);

        LinearLayout col = Ui.column(c, 26);
        col.setPadding(Ui.dp(c, Ui.GUTTER), Ui.dp(c, Ui.GUTTER), Ui.dp(c, Ui.GUTTER), Ui.dp(c, Ui.GUTTER) + Nav.navBar);
        scroll.addView(col, new ScrollView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        // Title and ×
        LinearLayout top = new LinearLayout(c);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.TOP);
        LinearLayout titles = Ui.column(c, 12);
        titles.addView(Ui.caps(c, "The Studio", Ui.TEXT_MUTED));
        titles.addView(Ui.title(c, "A new", "room", 44));
        top.addView(titles, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView x = Ui.body(c, "×", 28, Ui.INK);
        Ui.pad(x, 8);
        x.setOnClickListener(v -> close(null));
        top.addView(x);
        col.addView(top);

        // Name
        Ui.Field nameField = Ui.field(c, "Name of the project", name, "Master bedroom, La Marsa", Ui.TEXT).maxLength(120);
        nameField.onChange(() -> name = nameField.text());
        col.addView(nameField.view);

        // Room
        LinearLayout rooms = Ui.column(c, 12);
        rooms.addView(Ui.caps(c, "Room", Ui.TEXT_MUTED));
        Flow roomFlow = Ui.flow(c, 8, 8);
        List<TextView> roomChips = new ArrayList<>();
        for (String[] r : Studio.PROJECT_ROOMS) {
            TextView chip = Ui.body(c, r[1], 14, Ui.INK);
            chip.setLineSpacing(0, 1f);
            chip.setPadding(Ui.dp(c, 16), Ui.dp(c, 10), Ui.dp(c, 16), Ui.dp(c, 10));
            chip.setTag(r[0]);
            chip.setOnClickListener(v -> {
                room = r[0];
                for (TextView t : roomChips) styleRoomChip(c, t, room.equals(t.getTag()));
            });
            styleRoomChip(c, chip, room.equals(r[0]));
            roomChips.add(chip);
            roomFlow.addView(chip);
        }
        rooms.addView(roomFlow, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        col.addView(rooms);

        // Style
        LinearLayout styles = Ui.column(c, 12);
        styles.addView(Ui.caps(c, "Style", Ui.TEXT_MUTED));
        HorizontalScrollView hs = new HorizontalScrollView(c);
        hs.setHorizontalScrollBarEnabled(false);
        LinearLayout styleRow = Ui.row(c, 10);
        styleRow.setGravity(Gravity.TOP);
        List<LinearLayout> styleCards = new ArrayList<>();
        for (String[] s : Studio.PROJECT_STYLES) {
            LinearLayout card = Ui.column(c, 8);
            Ui.pad(card, 6);
            card.setTag(s[0]);
            View swatch = new View(c);
            swatch.setBackground(new Mood(s[1]));
            card.addView(swatch, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(c, 90)));
            card.addView(Ui.body(c, s[0], 13, Ui.INK));
            card.setOnClickListener(v -> {
                style = s[0];
                for (LinearLayout l : styleCards) l.setBackground(Ui.border(c, style.equals(l.getTag()) ? Ui.INK : Color.TRANSPARENT, Color.TRANSPARENT));
            });
            card.setBackground(Ui.border(c, style.equals(s[0]) ? Ui.INK : Color.TRANSPARENT, Color.TRANSPARENT));
            styleCards.add(card);
            styleRow.addView(card, new LinearLayout.LayoutParams(Ui.dp(c, 110), ViewGroup.LayoutParams.WRAP_CONTENT));
        }
        hs.addView(styleRow);
        styles.addView(hs);
        col.addView(styles);

        // Budget
        Ui.Field budgetField = Ui.field(c, "Budget (TND)", budget, "18 000", Ui.NUMBER);
        budgetField.onChange(() -> budget = budgetField.text());
        col.addView(budgetField.view);

        // Start from
        List<String[]> options = new ArrayList<>();
        options.add(new String[]{"", "An empty board"});
        if (looks != null) for (Look l : looks) options.add(new String[]{l.id, "A Discover look — “" + l.title + "”"});
        boolean known = false;
        for (String[] o : options) if (o[0].equals(look)) known = true;
        Ui.Select from = Ui.select(c, "Start from", options.toArray(new String[0][]), known ? look : "", false);
        from.onPick(v -> look = v);
        col.addView(from.view);

        // The room today
        LinearLayout photoRow = Ui.row(c, 14);
        photoRow.setBackground(Ui.border(c, Ui.LINE, Color.TRANSPARENT));
        Ui.pad(photoRow, 16);
        Uri chosen = roomPhoto;
        if (chosen != null) {
            ImageView img = new ImageView(c);
            img.setScaleType(ImageView.ScaleType.CENTER_CROP);
            img.setContentDescription("The room today");
            Glide.with(img).load(chosen).into(img);
            photoRow.addView(img, new LinearLayout.LayoutParams(Ui.dp(c, 56), Ui.dp(c, 56)));
        } else {
            photoRow.addView(Ui.body(c, "↑", 20, Ui.INK));
        }
        LinearLayout photoText = Ui.column(c, 0);
        photoText.addView(Ui.body(c, "Add a photo of the room as it is today", 14, Ui.INK));
        photoText.addView(Ui.muted(c, chosen != null ? "It will be the first thing on your board." : "Optional · JPG, PNG or WebP", 12));
        photoRow.addView(photoText, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView photoButton;
        if (chosen != null) {
            photoButton = Ui.button(c, "Remove", Ui.Kind.GHOST, true, v -> {
                roomPhoto = null;
                paintDialog();
            });
        } else {
            photoButton = Ui.button(c, "Choose", Ui.Kind.GHOST, true, v -> pickImage(uri -> {
                roomPhoto = uri;
                paintDialog();
            }));
        }
        Ui.enable(photoButton, !busy);
        photoRow.addView(photoButton);
        col.addView(photoRow, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        TextView errorLine = Ui.error(c);
        Ui.say(errorLine, error);
        col.addView(errorLine);

        LinearLayout buttons = Ui.row(c, 10);
        TextView cancel = Ui.button(c, "Cancel", Ui.Kind.GHOST, false, v -> close(null));
        buttons.addView(cancel, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView create = Ui.button(c, busy ? "Creating…" : "Create and open the board", Ui.Kind.SOLID, false, v -> create());
        Ui.enable(create, !busy);
        buttons.addView(create, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.6f));
        col.addView(buttons, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
    }

    private static void styleRoomChip(Context c, TextView chip, boolean on) {
        chip.setBackground(Ui.border(c, on ? Ui.INK : Ui.LINE, on ? Ui.INK : Color.TRANSPARENT));
        chip.setTextColor(on ? Ui.BONE : Ui.INK);
    }

    private void create() {
        if (busy) return;
        String digits = budget.replace(" ", "");
        if (name.trim().length() < 2) {
            error = "Please give your project a name.";
            paintDialog();
            return;
        }
        if (!digits.isEmpty() && !digits.matches("[0-9]+")) {
            error = "The budget must be a number, in TND.";
            paintDialog();
            return;
        }
        busy = true;
        error = null;
        paintDialog();
        Context app = ctx().getApplicationContext();
        Uri photo = roomPhoto;
        String n = name.trim(), r = room, s = style, l = look;
        long cents;
        try {
            cents = digits.isEmpty() ? 0 : Long.parseLong(digits) * 100;
        } catch (NumberFormatException e) {
            cents = 0;
        }
        long budgetCents = cents;
        Work.run(this, () -> {
            // The photo is sent first: if it fails, nothing is created and the message says why.
            Uploads.SentPhoto sent = photo != null ? Uploads.shrunkPhoto(app, photo, "room") : null;
            ProjectInput input = new ProjectInput(n);
            input.room = r;
            input.style = s;
            input.description = null;
            input.budgetCents = budgetCents;
            input.status = "planning";
            Project project = Net.get(Net.api().createProject(input));
            // The room as it is today goes on the board first; the look's pieces go below it.
            if (sent != null) {
                double width = 520.0;
                double height = Math.max(120.0, (double) sent.height / sent.width * width);
                BoardItem item = new BoardItem("image");
                item.imageUrl = sent.url;
                item.label = "The room today";
                item.x = 20.0;
                item.y = 20.0;
                item.width = width;
                item.height = height;
                item.z = 0;
                List<BoardItem> board = new ArrayList<>();
                board.add(item);
                Studio.saveBoard(project.id, board);
            }
            if (!l.isEmpty()) {
                Look full = Net.get(Net.api().look(l));
                List<String> ids = new ArrayList<>();
                if (full.products != null) for (JsonElement el : full.products) {
                    String id = Studio.idOf(el);
                    if (id != null) ids.add(id);
                }
                if (!ids.isEmpty()) Studio.addPiecesToBoard(project.id, ids);
            }
            return project;
        }, project -> {
            busy = false;
            close(project);
        }, message -> {
            busy = false;
            error = message;
            paintDialog();
        });
    }
}
