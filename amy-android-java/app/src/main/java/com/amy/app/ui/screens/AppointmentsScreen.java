package com.amy.app.ui.screens;

import android.app.AlertDialog;
import android.content.Context;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import com.amy.app.data.Models.AmyUser;
import com.amy.app.data.Models.Appointment;
import com.amy.app.data.Models.Note;
import com.amy.app.data.Models.PersonRef;
import com.amy.app.data.Models.ReviewRequest;
import com.amy.app.data.Net;
import com.amy.app.data.Session;
import com.amy.app.data.Work;
import com.amy.app.ui.Nav;
import com.amy.app.ui.Screen;
import com.amy.app.ui.Shell;
import com.amy.app.ui.kit.Flow;
import com.amy.app.ui.kit.Fmt;
import com.amy.app.ui.kit.Mood;
import com.amy.app.ui.kit.Ui;

import java.time.Instant;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/** Appointments (client: with designers; designer: with clients), from amy-web features/appointments. */
public class AppointmentsScreen extends Screen {

    private static final Map<String, String> LABELS = new HashMap<>();

    static {
        LABELS.put("requested", "Awaiting reply");
        LABELS.put("accepted", "Confirmed");
        LABELS.put("completed", "Completed");
        LABELS.put("declined", "Declined");
        LABELS.put("cancelled", "Cancelled");
    }

    static String appointmentLabel(String status) {
        String l = LABELS.get(status);
        return l != null ? l : status;
    }

    static String appointmentSubject(Appointment a) {
        if (a.project != null) {
            String s = a.project.name + (a.project.room != null ? " — " + a.project.room : "");
            if (!s.trim().isEmpty()) return s;
        }
        if (a.message != null && !a.message.trim().isEmpty()) return a.message;
        return "First consultation";
    }

    static String appointmentWhere(Appointment a) {
        return ("video".equals(a.mode) ? "Video call" : "At home") + " · " + a.durationMinutes + " minutes";
    }

    private static String fmt(String iso, String pattern) {
        Instant i = Fmt.instant(iso);
        return i == null ? "" : i.atZone(Fmt.TUNIS).format(DateTimeFormatter.ofPattern(pattern, Locale.ENGLISH));
    }

    private static final class ReviewTarget {
        final String type, id, name, caption;

        ReviewTarget(String type, String id, String name, String caption) {
            this.type = type; this.id = id; this.name = name; this.caption = caption;
        }
    }

    private boolean sent;
    private boolean client = true;
    private List<Appointment> all; // null while loading
    private String busy;
    private String error;
    private final Set<String> reviewed = new HashSet<>();

    private LinearLayout head, list;

    @Override
    protected View build() {
        sent = "1".equals(query("sent"));
        Context c = ctx();
        Shell.Page page = Shell.page(this, "appointments", false, true);
        page.content.addView(myAmyMenu(c, "appointments"));
        head = Ui.column(c, 20);
        head.setPadding(Ui.dp(c, Ui.GUTTER), Ui.dp(c, 40), Ui.dp(c, Ui.GUTTER), Ui.dp(c, 40));
        page.content.addView(head);
        list = Ui.column(c, 0);
        page.content.addView(list);
        observe(Session.user(), u -> {
            client = u == null || !"designer".equals(u.role);
            paintHead();
            if (all != null) paintList();
        });
        paintHead();
        loadList();
        return page.root;
    }

    private void loadList() {
        load(list, () -> Net.get(Net.api().appointments(100)).items, items -> {
            all = items;
            paintList();
        });
    }

    private void paintHead() {
        if (head == null || getContext() == null) return;
        Context c = ctx();
        head.removeAllViews();
        head.addView(Ui.title(c, "Your", "appointments", 48));
        if (client) head.addView(Ui.button(c, "Book a designer", Ui.Kind.SOLID, true, v -> Nav.go("designers")));
        if (sent) head.addView(Ui.body(c, "Your request was sent. The designer usually answers within two days — you will be notified.", 14, Ui.SUCCESS));
        if (error != null) head.addView(Ui.body(c, error, 14, Ui.DANGER));
    }

    private void paintList() {
        if (list == null || all == null || getContext() == null) return;
        Context c = ctx();
        int gutter = Ui.dp(c, Ui.GUTTER);
        list.removeAllViews();
        List<Appointment> upcoming = new ArrayList<>();
        List<Appointment> past = new ArrayList<>();
        for (Appointment a : all) {
            if ("requested".equals(a.status) || "accepted".equals(a.status)) upcoming.add(a);
            else past.add(a);
        }
        past.sort((x, y) -> (y.startsAt == null ? "" : y.startsAt).compareTo(x.startsAt == null ? "" : x.startsAt));

        TextView upTitle = Ui.caps(c, "Upcoming", Ui.TEXT_MUTED);
        upTitle.setPadding(gutter, 0, gutter, Ui.dp(c, 12));
        list.addView(upTitle);
        if (upcoming.isEmpty()) {
            LinearLayout none = Ui.row(c, 0);
            none.setPadding(gutter, Ui.dp(c, 8), gutter, Ui.dp(c, 8));
            none.addView(Ui.muted(c, "No appointment planned. ", 14));
            if (client) {
                TextView find = Ui.body(c, "Find a designer.", 14, Ui.INK);
                find.setBackground(Ui.underline(c, Ui.INK, Color.TRANSPARENT));
                find.setOnClickListener(v -> Nav.go("designers"));
                none.addView(find);
            }
            list.addView(none);
        }
        for (Appointment a : upcoming) list.addView(upcomingRow(c, a));

        if (!past.isEmpty()) {
            TextView pastTitle = Ui.caps(c, "Past", Ui.TEXT_MUTED);
            pastTitle.setPadding(gutter, Ui.dp(c, 32), gutter, Ui.dp(c, 8));
            list.addView(pastTitle);
            for (Appointment a : past) list.addView(pastRow(c, a));
        }
    }

    private View upcomingRow(Context c, Appointment a) {
        int gutter = Ui.dp(c, Ui.GUTTER);
        LinearLayout outer = Ui.column(c, 0);
        outer.setPadding(gutter, 0, gutter, Ui.dp(c, 16));
        LinearLayout r = Ui.row(c, 16);
        r.setGravity(Gravity.TOP);
        r.setBackground(Ui.border(c, Ui.LINE, Color.TRANSPARENT));
        Ui.pad(r, 18);

        LinearLayout when = Ui.column(c, 0);
        when.setGravity(Gravity.CENTER_HORIZONTAL);
        when.addView(Ui.caps(c, fmt(a.startsAt, "MMM"), Ui.TEXT_MUTED));
        when.addView(Ui.display(c, fmt(a.startsAt, "d"), 36));
        when.addView(Ui.muted(c, fmt(a.startsAt, "HH:mm"), 12));
        r.addView(when, new LinearLayout.LayoutParams(Ui.dp(c, 54), ViewGroup.LayoutParams.WRAP_CONTENT));

        LinearLayout info = Ui.column(c, 5);
        PersonRef other = client ? a.designer : a.client;
        TextView name = Ui.display(c, other != null ? other.name : "", 22);
        if (client) name.setOnClickListener(v -> {
            if (a.designer != null) Nav.go("designers/" + a.designer.id);
        });
        info.addView(name);
        info.addView(Ui.body(c, appointmentSubject(a), 14, Ui.INK));
        info.addView(Ui.muted(c, appointmentWhere(a), 12));
        if (a.designerNote != null && !a.designerNote.trim().isEmpty()) info.addView(Ui.muted(c, "Note: " + a.designerNote, 12));
        TextView status = Ui.caps(c, appointmentLabel(a.status), "accepted".equals(a.status) ? Ui.SUCCESS : Ui.INK, 9);
        status.setPadding(0, Ui.dp(c, 6), 0, 0);
        info.addView(status);
        if (client) {
            LinearLayout actions = Ui.row(c, 18);
            TextView cancel = Ui.caps(c, a.id.equals(busy) ? "Cancelling…" : "Cancel", Ui.DANGER);
            cancel.setPadding(0, Ui.dp(c, 8), 0, Ui.dp(c, 8));
            cancel.setOnClickListener(v -> {
                if (busy == null) confirmCancel(a);
            });
            actions.addView(cancel);
            TextView next;
            if (a.project != null) {
                next = Ui.caps(c, "Open project");
                next.setOnClickListener(v -> Nav.go("studio/" + a.project.id));
            } else {
                next = Ui.caps(c, "View designer");
                next.setOnClickListener(v -> {
                    if (a.designer != null) Nav.go("designers/" + a.designer.id);
                });
            }
            next.setPadding(0, Ui.dp(c, 8), 0, Ui.dp(c, 8));
            actions.addView(next);
            info.addView(actions);
        }
        r.addView(info, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        outer.addView(r);
        return outer;
    }

    private View pastRow(Context c, Appointment a) {
        int gutter = Ui.dp(c, Ui.GUTTER);
        LinearLayout outer = Ui.column(c, 0);
        outer.setPadding(gutter, 0, gutter, 0);
        LinearLayout col = Ui.column(c, 4);
        col.setBackground(Ui.overline(c, Ui.LINE, Color.TRANSPARENT));
        col.setPadding(0, Ui.dp(c, 16), 0, Ui.dp(c, 16));
        col.addView(Ui.muted(c, fmt(a.startsAt, "d MMM yyyy"), 12));
        PersonRef other = client ? a.designer : a.client;
        col.addView(Ui.display(c, other != null ? other.name : "", 20));
        col.addView(Ui.body(c, appointmentSubject(a), 13, Ui.INK));
        LinearLayout r = Ui.row(c, 16);
        r.addView(Ui.caps(c, appointmentLabel(a.status), "completed".equals(a.status) ? Ui.SUCCESS : Ui.TEXT_MUTED, 9));
        if (client && "completed".equals(a.status)) {
            String did = a.designer != null ? a.designer.id : "";
            if (reviewed.contains(did)) {
                r.addView(Ui.muted(c, "Thank you for your review", 12));
            } else {
                TextView write = Ui.caps(c, "Write a review");
                write.setPadding(0, Ui.dp(c, 8), 0, Ui.dp(c, 8));
                write.setOnClickListener(v -> reviewDialog(new ReviewTarget("designer", did, a.designer != null ? a.designer.name : "", "Your consultation")));
                r.addView(write);
            }
        } else if (client && "declined".equals(a.status)) {
            TextView again = Ui.caps(c, "Book another");
            again.setPadding(0, Ui.dp(c, 8), 0, Ui.dp(c, 8));
            again.setOnClickListener(v -> Nav.go("designers"));
            r.addView(again);
        }
        col.addView(r);
        outer.addView(col);
        return outer;
    }

    // ── Cancel ──

    private void confirmCancel(Appointment a) {
        Context c = ctx();
        LinearLayout box = Ui.column(c, 18);
        Ui.pad(box, 24);
        box.setBackgroundColor(Ui.BONE);
        box.addView(Ui.display(c, "Cancel this consultation?", 24));
        box.addView(Ui.paragraph(c, (a.designer != null ? a.designer.name : "null") + " · " + fmt(a.startsAt, "d MMMM, HH:mm")));
        LinearLayout buttons = Ui.row(c, 12);
        buttons.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
        box.addView(buttons, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        AlertDialog dialog = new AlertDialog.Builder(c).setView(box).create();
        buttons.addView(Ui.button(c, "Keep it", Ui.Kind.GHOST, true, v -> dialog.dismiss()));
        buttons.addView(Ui.button(c, "Cancel it", Ui.Kind.DANGER, true, v -> {
            dialog.dismiss();
            busy = a.id;
            error = null;
            paintHead();
            paintList();
            Work.run(this, () -> Net.get(Net.api().appointmentAction(a.id, "cancel", new Note(null))), done -> {
                busy = null;
                loadList();
            }, problem -> {
                busy = null;
                error = problem;
                paintHead();
                paintList();
            });
        }));
        dialog.show();
        if (dialog.getWindow() != null) dialog.getWindow().setBackgroundDrawable(new ColorDrawable(Ui.BONE));
    }

    // ── Review window ──

    private static final String[] WORDS = {"", "Disappointing", "Could be better", "Good", "Very good", "Exceptional"};

    private void reviewDialog(ReviewTarget target) {
        Context c = ctx();
        AmyUser me = Session.currentUser();
        String[] parts = (me != null ? me.name : "").split(" ");
        String publicName = parts.length > 1 && !parts[1].isEmpty() ? parts[0] + " " + parts[1].charAt(0) + "." : parts.length > 0 ? parts[0] : "";

        int[] rating = {0};
        boolean[] working = {false};

        ScrollView scroll = new ScrollView(c);
        scroll.setBackgroundColor(Ui.BONE);
        LinearLayout box = Ui.column(c, 22);
        Ui.pad(box, 24);
        scroll.addView(box);
        AlertDialog dialog = new AlertDialog.Builder(c).setView(scroll).create();

        LinearLayout top = Ui.row(c, 14);
        View mood = new View(c);
        mood.setBackground(new Mood("designer".equals(target.type) ? "walnut" : "linen"));
        top.addView(mood, new LinearLayout.LayoutParams(Ui.dp(c, 48), Ui.dp(c, 48)));
        LinearLayout who = Ui.column(c, 4);
        who.addView(Ui.caps(c, target.caption, Ui.TEXT_MUTED));
        who.addView(Ui.display(c, target.name, 26));
        top.addView(who, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView close = Ui.body(c, "×", 24, Ui.INK);
        Ui.pad(close, 8);
        close.setOnClickListener(v -> dialog.dismiss());
        top.addView(close);
        box.addView(top);

        LinearLayout rate = Ui.column(c, 8);
        rate.addView(Ui.caps(c, "Your rating", Ui.TEXT_MUTED));
        LinearLayout stars = Ui.row(c, 0);
        rate.addView(stars);
        box.addView(rate);
        Runnable[] paintStars = new Runnable[1];
        paintStars[0] = () -> {
            stars.removeAllViews();
            for (int n = 1; n <= 5; n++) {
                int value = n;
                TextView star = Ui.body(c, "★", 30, n <= rating[0] ? Ui.INK : Ui.LINE);
                star.setLineSpacing(0, 1f);
                star.setPadding(0, 0, Ui.dp(c, 6), 0);
                star.setOnClickListener(v -> {
                    rating[0] = value;
                    paintStars[0].run();
                });
                stars.addView(star);
            }
            stars.addView(Ui.spacer(c, 0), new LinearLayout.LayoutParams(Ui.dp(c, 12), 1));
            stars.addView(Ui.displayItalic(c, WORDS[rating[0]], 20, Ui.INK));
        };
        paintStars[0].run();

        Ui.Field title = Ui.field(c, "A title", "", "In a few words", Ui.TEXT).maxLength(120);
        box.addView(title.view);
        LinearLayout words = Ui.column(c, 4);
        Ui.Field comment = Ui.field(c, "Your words", "", "What did you like? What should others know?", Ui.TEXT, true, null).maxLength(1000);
        words.addView(comment.view);
        TextView counter = Ui.muted(c, "0 / 1 000", 11);
        words.addView(counter);
        comment.onChange(() -> counter.setText(comment.text().length() + " / 1 000"));
        box.addView(words);
        box.addView(Ui.muted(c, "Reviews are published under your first name and initial — “" + publicName
                + "”. Only clients who received an order or completed a consultation may review.", 12));
        TextView problem = Ui.error(c);
        box.addView(problem);

        LinearLayout buttons = Ui.row(c, 12);
        buttons.addView(Ui.button(c, "Later", Ui.Kind.GHOST, true, v -> dialog.dismiss()));
        TextView publish = Ui.button(c, "Publish the review", Ui.Kind.SOLID, true, null);
        publish.setOnClickListener(v -> {
            if (working[0]) return;
            if (rating[0] == 0) {
                Ui.say(problem, "Please choose a rating.");
                return;
            }
            if (comment.trimmed().length() < 10) {
                Ui.say(problem, "Please write at least 10 characters.");
                return;
            }
            working[0] = true;
            Ui.say(problem, null);
            publish.setText("PUBLISHING…");
            Ui.enable(publish, false);
            ReviewRequest request = new ReviewRequest(target.type, target.id, rating[0], title.trimmed(), comment.trimmed());
            Work.run(this, () -> Net.get(Net.api().writeReview(request)), done -> {
                working[0] = false;
                reviewed.add(target.id);
                dialog.dismiss();
                paintList();
            }, message -> {
                working[0] = false;
                Ui.say(problem, message);
                publish.setText("PUBLISH THE REVIEW");
                Ui.enable(publish, true);
            });
        });
        buttons.addView(publish);
        box.addView(buttons);

        dialog.show();
        if (dialog.getWindow() != null) dialog.getWindow().setBackgroundDrawable(new ColorDrawable(Ui.BONE));
    }

    // ── My Amy (the client's menu: projects, orders, appointments, favorites, account) ──

    private static View myAmyMenu(Context c, String current) {
        String[][] links = {{"studio", "Projects"}, {"orders", "Orders"}, {"appointments", "Appointments"}, {"favorites", "Favorites"}, {"account", "Account"}};
        LinearLayout col = Ui.column(c, 0);
        col.setBackground(Ui.underline(c, Ui.LINE, Color.TRANSPARENT));
        col.setPadding(Ui.dp(c, Ui.GUTTER), Ui.dp(c, 32), Ui.dp(c, Ui.GUTTER), Ui.dp(c, 12));
        col.addView(Ui.caps(c, "My Amy", Ui.TEXT_MUTED));
        Flow row = Ui.flow(c, 22, 0);
        for (String[] l : links) {
            boolean on = l[0].equals(current);
            TextView t = Ui.body(c, l[1] + (on ? " —" : ""), 15, on ? Ui.INK : Ui.TEXT_MUTED);
            t.setPadding(0, Ui.dp(c, 12), 0, Ui.dp(c, 12));
            t.setOnClickListener(v -> {
                if (!on) Nav.go(l[0]);
            });
            row.addView(t);
        }
        TextView out = Ui.body(c, "Sign out", 15, Ui.TEXT_MUTED);
        out.setPadding(0, Ui.dp(c, 12), 0, Ui.dp(c, 12));
        out.setOnClickListener(v -> {
            Session.signOut();
            Nav.home();
        });
        row.addView(out);
        col.addView(row);
        return col;
    }
}
