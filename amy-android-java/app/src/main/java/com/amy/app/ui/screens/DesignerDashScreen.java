package com.amy.app.ui.screens;

import android.content.Context;
import android.graphics.Paint;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.amy.app.data.Models.AmyUser;
import com.amy.app.data.Models.Appointment;
import com.amy.app.data.Models.BoardItem;
import com.amy.app.data.Models.DesignerProfile;
import com.amy.app.data.Models.Note;
import com.amy.app.data.Models.Project;
import com.amy.app.data.Net;
import com.amy.app.data.Session;
import com.amy.app.data.Studio;
import com.amy.app.data.Work;
import com.amy.app.ui.Nav;
import com.amy.app.ui.Screen;
import com.amy.app.ui.Shell;
import com.amy.app.ui.kit.Fmt;
import com.amy.app.ui.kit.Mood;
import com.amy.app.ui.kit.Ui;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.function.IntConsumer;

/**
 * The designer space overview (Kotlin: DesignerSpace.kt → DesignerDashScreen).
 * Also holds the small helpers shared by the other designer screens of this package (links, dates, rows).
 */
public class DesignerDashScreen extends Screen {
    private List<Appointment> appointments; // null while loading
    private List<Project> projects = new ArrayList<>();
    private String error;
    private String busy;
    private boolean started = false;
    private Shell.Page page;

    @Override
    protected View build() {
        Context c = ctx();
        if (!started) {
            started = true;
            Work.run(this, () -> Net.get(Net.api().appointments(100)).items, list -> {
                appointments = list;
                refresh();
                Work.run(this, () -> Net.get(Net.api().projects()), p -> {
                    projects = p;
                    refresh();
                }, m -> {
                    error = m;
                    refresh();
                });
            }, m -> {
                error = m;
                if (appointments == null) appointments = new ArrayList<>();
                refresh();
            });
        }
        AmyUser user = Session.currentUser();
        List<Appointment> all = appointments == null ? new ArrayList<>() : appointments;
        boolean loading = appointments == null;
        List<Appointment> requests = new ArrayList<>();
        for (Appointment a : all) if ("requested".equals(a.status)) requests.add(a);
        Instant now = Instant.now();
        List<Appointment> week = new ArrayList<>();
        for (Appointment a : all) {
            Instant t = Fmt.instant(a.startsAt);
            if (t == null) continue;
            if ("accepted".equals(a.status) && !t.isBefore(now.minusSeconds(3600)) && !t.isAfter(now.plus(7, ChronoUnit.DAYS))) week.add(a);
        }
        DesignerProfile profile = user == null ? null : user.designerProfile;
        LocalDate today = LocalDate.now(Fmt.TUNIS);
        List<Appointment> monthly = new ArrayList<>();
        for (Appointment a : all) {
            Instant t = Fmt.instant(a.startsAt);
            if (t == null) continue;
            LocalDate d = t.atZone(Fmt.TUNIS).toLocalDate();
            if (d.getMonth() == today.getMonth() && d.getYear() == today.getYear() && ("accepted".equals(a.status) || "completed".equals(a.status))) monthly.add(a);
        }
        long rate = profile == null || profile.hourlyRateCents == null ? 0 : profile.hourlyRateCents;
        long earned = 0;
        for (Appointment a : monthly) if ("completed".equals(a.status)) earned += rate * a.durationMinutes / 60;
        String monthName = today.format(DateTimeFormatter.ofPattern("MMMM", Locale.ENGLISH));

        page = Shell.space(this, "Designer studio", designerLinks(requests.size()), "designer", false);

        LinearLayout head = Shell.block(c);
        head.addView(Ui.caps(c, Fmt.today(), Ui.TEXT_MUTED));
        String first = user == null || user.name == null ? "" : user.name.split(" ")[0];
        head.addView(Ui.display(c, Ui.withItalic(Fmt.greeting() + ",", first, false), 40));
        if (user != null) {
            String id = user.id;
            head.addView(Ui.button(c, "View public profile", Ui.Kind.GHOST, true, v -> Nav.go("designers/" + id)));
        }
        if (error != null) head.addView(notice(c, false, error));
        int ratingCount = profile == null ? 0 : profile.ratingCount;
        head.addView(Ui.kpis(c, Arrays.asList(
                new Ui.Kpi("Open requests", String.valueOf(requests.size()), "Answer within 48 hours", !requests.isEmpty()),
                new Ui.Kpi("Consultations", String.valueOf(monthly.size()), "This month", false),
                new Ui.Kpi("Earned", Fmt.price(earned), monthName + ", completed", false),
                new Ui.Kpi("Rating", ratingCount > 0 ? String.format("%.1f", profile.ratingAvg) : "—", ratingCount + " reviews", false))));
        page.content.addView(head);

        LinearLayout req = Shell.block(c, 0);
        req.addView(sectionHead(c, "New", "requests", "All requests", () -> Nav.go("designer/requests")));
        if (requests.isEmpty()) req.addView(padded(Ui.muted(c, loading ? "Loading…" : "No new request. When a client books you, it appears here.")));
        for (int i = 0; i < Math.min(3, requests.size()); i++) {
            Appointment r = requests.get(i);
            LinearLayout card = Ui.card(c);
            card.addView(Ui.display(c, r.client == null ? "" : r.client.name, 22));
            String subject = proSubject(r);
            card.addView(Ui.body(c, subject != null ? subject : (r.message == null || r.message.trim().isEmpty() ? "First consultation" : r.message), 13, Ui.INK));
            card.addView(Ui.muted(c, "Asks for " + at(r.startsAt, "d MMM, HH:mm") + " · " + ("video".equals(r.mode) ? "video call" : "at home"), 12));
            LinearLayout buttons = Ui.row(c, 10);
            String[][] actions = {{"decline", "Decline"}, {"accept", "Accept"}};
            for (String[] act : actions) {
                String action = act[0];
                TextView b = Ui.button(c, act[1], "accept".equals(action) ? Ui.Kind.SOLID : Ui.Kind.GHOST, true, v -> {
                    busy = r.id;
                    error = null;
                    refresh();
                    Work.run(this, () -> Net.get(Net.api().appointmentAction(r.id, action, new Note(null))), updated -> {
                        if (appointments != null) for (Appointment a : appointments) if (a.id.equals(r.id)) a.status = updated.status;
                        busy = null;
                        refresh();
                        if ("accept".equals(action) && r.project != null) {
                            Work.run(this, () -> Net.get(Net.api().projects()), p -> {
                                projects = p;
                                refresh();
                            }, m -> {
                                error = m;
                                refresh();
                            });
                        }
                    }, m -> {
                        error = m;
                        busy = null;
                        refresh();
                    });
                });
                Ui.enable(b, !r.id.equals(busy));
                buttons.addView(b);
            }
            card.addView(buttons);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.topMargin = Ui.dp(c, 12);
            req.addView(card, lp);
        }
        page.content.addView(req);

        LinearLayout weekBlock = Shell.block(c, 0);
        weekBlock.addView(sectionHead(c, "This", "week", null, null));
        if (week.isEmpty()) weekBlock.addView(padded(Ui.muted(c, loading ? "Loading…" : "No confirmed consultation in the next seven days.")));
        for (Appointment a : week) {
            LinearLayout left = Ui.column(c, 0);
            Ui.pad(left, 0, 0, 6, 0);
            left.addView(Ui.caps(c, at(a.startsAt, "EEE d"), Ui.TEXT_MUTED, 9));
            left.addView(Ui.display(c, at(a.startsAt, "HH:mm"), 24));
            LinearLayout middle = Ui.column(c, 0);
            middle.addView(Ui.body(c, a.client == null ? "" : a.client.name, 15, Ui.INK));
            middle.addView(Ui.muted(c, ("video".equals(a.mode) ? "Video call" : "At the client’s home") + " · " + a.durationMinutes + " min", 12));
            weekBlock.addView(Ui.listRow(c, left, null, middle));
        }
        page.content.addView(weekBlock);

        LinearLayout proj = Shell.block(c, 0);
        proj.addView(sectionHead(c, "Client", "projects", null, null));
        if (projects.isEmpty()) proj.addView(padded(Ui.muted(c, loading ? "Loading…" : "When a client links a project to a consultation you accept, you can follow their board here.")));
        for (Project p : projects) proj.addView(projectRow(c, p, clientOf(all, p.id), false));
        page.content.addView(proj);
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

    // ── Helpers shared by the designer screens (package-private) ────────────────

    static List<Shell.SpaceLink> designerLinks(int openRequests) {
        List<Shell.SpaceLink> l = new ArrayList<>();
        l.add(new Shell.SpaceLink("designer", "Overview"));
        l.add(new Shell.SpaceLink("designer/requests", "Requests", openRequests));
        l.add(new Shell.SpaceLink("designer/projects", "Client projects"));
        l.add(new Shell.SpaceLink("designer/portfolio", "Portfolio"));
        l.add(new Shell.SpaceLink("designer/profile", "Public profile"));
        return l;
    }

    /** The appointments, loaded once, for the "Requests" count in the menu. */
    static void loadOpenRequests(Screen screen, IntConsumer done) {
        Work.run(screen, () -> Net.get(Net.api().appointments(100)).items, list -> {
            int n = 0;
            for (Appointment a : list) if ("requested".equals(a.status)) n++;
            done.accept(n);
        }, m -> { });
    }

    /** A date in Tunis time with the given pattern ("" when missing). */
    static String at(String iso, String pattern) {
        Instant i = Fmt.instant(iso);
        if (i == null) return "";
        ZonedDateTime z = i.atZone(Fmt.TUNIS);
        return z.format(DateTimeFormatter.ofPattern(pattern, Locale.ENGLISH));
    }

    /** "Living room project · Living room", or null without a project. */
    static String proSubject(Appointment a) {
        if (a.project == null) return null;
        List<String> parts = new ArrayList<>();
        if (a.project.name != null && !a.project.name.trim().isEmpty()) parts.add(a.project.name);
        String room = Studio.roomLabel(a.project.room);
        if (!room.trim().isEmpty()) parts.add(room);
        String s = String.join(" · ", parts);
        return s.trim().isEmpty() ? null : s;
    }

    static String editedShort(String iso) {
        Instant t = Fmt.instant(iso);
        if (t == null) return "";
        long days = ChronoUnit.DAYS.between(t, Instant.now());
        if (days <= 0) return "today";
        if (days == 1L) return "yesterday";
        if (days < 30) return days + " days ago";
        return t.atZone(Fmt.TUNIS).format(DateTimeFormatter.ofPattern("MMMM yyyy", Locale.ENGLISH));
    }

    static String clientOf(List<Appointment> all, String projectId) {
        for (Appointment a : all) {
            if (a.project != null && a.project.id.equals(projectId)) return a.client == null ? "" : a.client.name;
        }
        return "";
    }

    static TextView notice(Context c, boolean ok, String message) {
        TextView t = Ui.noticeLine(c);
        Ui.notice(t, ok, message);
        return t;
    }

    static TextView underlined(Context c, String text, float sp) {
        TextView t = Ui.body(c, text, sp, Ui.INK);
        t.setPaintFlags(t.getPaintFlags() | Paint.UNDERLINE_TEXT_FLAG);
        return t;
    }

    static <T extends View> T padded(T v) {
        return Ui.pad(v, 0, 12, 0, 12);
    }

    /** "New *requests*" ………… "All requests" */
    static LinearLayout sectionHead(Context c, String plain, String italic, String link, Runnable onLink) {
        LinearLayout r = Ui.row(c, 0);
        r.setGravity(Gravity.BOTTOM);
        r.setPadding(0, Ui.dp(c, 24), 0, Ui.dp(c, 4));
        r.addView(Ui.weight(Ui.display(c, Ui.withItalic(plain, italic, false), 28), 1f));
        if (link != null) {
            TextView l = underlined(c, link, 13);
            Ui.pad(l, 4);
            l.setOnClickListener(v -> onLink.run());
            r.addView(l);
        }
        r.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return r;
    }

    static LinearLayout projectRow(Context c, Project p, String client, boolean showStatus) {
        int pieces = 0;
        for (BoardItem b : p.moodboard) if ("furniture".equals(b.type)) pieces++;
        View box = new View(c);
        box.setBackground(new Mood(Studio.projectMood(p.style)));
        box.setLayoutParams(new LinearLayout.LayoutParams(Ui.dp(c, 52), Ui.dp(c, 52)));
        LinearLayout middle = Ui.column(c, 0);
        middle.addView(Ui.display(c, p.name, 18));
        List<String> line = new ArrayList<>();
        for (String s : new String[]{client, Studio.roomLabel(p.room), p.style == null ? "" : p.style}) if (s != null && !s.trim().isEmpty()) line.add(s);
        middle.addView(Ui.muted(c, String.join(" · ", line), 12));
        middle.addView(Ui.muted(c, (p.budgetCents > 0 ? Fmt.price(p.budgetCents, p.currency) : "—") + " · " + pieces + " " + (pieces == 1 ? "piece" : "pieces") + " · " + editedShort(p.updatedAt), 12));
        if (showStatus) middle.addView(Ui.badge(c, Studio.statusLabel(p.status), "wait"));
        LinearLayout row = Ui.listRow(c, box, underlined(c, "Open", 13), middle);
        String id = p.id;
        row.setOnClickListener(v -> Nav.go("studio/" + id));
        return row;
    }
}
