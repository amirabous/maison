package com.amy.app.ui.screens;

import android.app.AlertDialog;
import android.content.Context;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.amy.app.data.Models.AmyUser;
import com.amy.app.data.Models.Appointment;
import com.amy.app.data.Models.Note;
import com.amy.app.data.Models.ProjectRef;
import com.amy.app.data.Net;
import com.amy.app.data.Session;
import com.amy.app.data.Work;
import com.amy.app.ui.Nav;
import com.amy.app.ui.Screen;
import com.amy.app.ui.Shell;
import com.amy.app.ui.kit.Fmt;
import com.amy.app.ui.kit.Mood;
import com.amy.app.ui.kit.Ui;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import static com.amy.app.ui.screens.DesignerDashScreen.at;
import static com.amy.app.ui.screens.DesignerDashScreen.designerLinks;
import static com.amy.app.ui.screens.DesignerDashScreen.notice;
import static com.amy.app.ui.screens.DesignerDashScreen.proSubject;

/** The designer's consultation requests (Kotlin: DesignerSpace.kt → RequestsScreen). */
public class RequestsScreen extends Screen {
    /** { id, label, statuses… } */
    private static final String[][] TABS = {
            {"waiting", "Awaiting", "requested"},
            {"confirmed", "Confirmed", "accepted"},
            {"completed", "Completed", "completed"},
            {"closed", "Declined & cancelled", "declined", "cancelled"},
    };
    /** { status, label, tone } */
    private static final String[][] STATUS = {
            {"requested", "Awaiting reply", "wait"}, {"accepted", "Confirmed", "ok"}, {"completed", "Completed", "ok"},
            {"declined", "Declined", "bad"}, {"cancelled", "Cancelled", "off"},
    };

    private List<Appointment> all; // null while loading
    private String tab = "waiting";
    private String chosenId;
    private String note = "";
    private boolean busy = false;
    private Boolean messageOk;
    private String message;
    private boolean started = false;
    private Shell.Page page;

    @Override
    protected View build() {
        Context c = ctx();
        if (!started) {
            started = true;
            Work.run(this, () -> Net.get(Net.api().appointments(100)).items, list -> {
                all = list;
                refresh();
            }, m -> {
                all = new ArrayList<>();
                setMessage(false, m);
                refresh();
            });
        }
        AmyUser user = Session.currentUser();
        List<Appointment> everything = all == null ? new ArrayList<>() : all;
        List<String> statuses = statusesOf(tab);
        List<Appointment> list = new ArrayList<>();
        for (Appointment a : everything) if (statuses.contains(a.status)) list.add(a);
        Appointment chosen = null;
        for (Appointment a : list) if (a.id.equals(chosenId)) chosen = a;
        if (chosen == null && !list.isEmpty()) chosen = list.get(0);
        long rate = user == null || user.designerProfile == null || user.designerProfile.hourlyRateCents == null ? 0 : user.designerProfile.hourlyRateCents;
        int open = 0;
        for (Appointment a : everything) if ("requested".equals(a.status)) open++;

        page = Shell.space(this, "Designer studio", designerLinks(open), "designer/requests", false);

        LinearLayout head = Shell.block(c);
        head.addView(Ui.title(c, "Consultation", "requests", 40));
        String[][] tabs = new String[TABS.length][2];
        for (int i = 0; i < TABS.length; i++) {
            List<String> st = statusesOf(TABS[i][0]);
            int n = 0;
            for (Appointment a : everything) if (st.contains(a.status)) n++;
            tabs[i] = new String[]{TABS[i][0], TABS[i][1] + " · " + n};
        }
        head.addView(Ui.capsTabs(c, tabs, tab, v -> {
            tab = v;
            chosenId = null;
            note = "";
            refresh();
        }));
        page.content.addView(head);

        if (all == null) {
            LinearLayout loading = Shell.block(c);
            loading.addView(Ui.muted(c, "Loading…"));
            page.content.addView(loading);
            return page.root;
        }

        LinearLayout listBlock = Shell.block(c, 0);
        if (list.isEmpty()) listBlock.addView(Ui.muted(c, "Nothing here."));
        for (Appointment a : list) {
            String[] st = statusOf(a.status);
            boolean on = chosen != null && chosen.id.equals(a.id);
            LinearLayout item = Ui.column(c, 4);
            item.setBackgroundColor(on ? Ui.PAPER : Ui.BONE);
            Ui.pad(item, 14);
            LinearLayout top = Ui.row(c, 0);
            top.addView(Ui.weight(Ui.body(c, a.client == null ? "" : a.client.name, 15, Ui.INK), 1f));
            top.addView(Ui.badge(c, st[1], st[2]));
            item.addView(top);
            String subject = proSubject(a);
            item.addView(Ui.body(c, subject != null ? subject : "First consultation", 13, Ui.INK));
            item.addView(Ui.muted(c, at(a.startsAt, "d MMM, HH:mm") + " · " + ("video".equals(a.mode) ? "video" : "at home"), 12));
            item.setOnClickListener(v -> {
                chosenId = a.id;
                note = a.designerNote == null ? "" : a.designerNote;
                setMessage(null, null);
                refresh();
            });
            listBlock.addView(item, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        }
        page.content.addView(listBlock);

        if (chosen != null) page.content.addView(detail(c, chosen, rate));
        return page.root;
    }

    private LinearLayout detail(Context c, Appointment a, long rate) {
        LinearLayout block = Shell.block(c);
        String[] st = statusOf(a.status);
        LinearLayout card = Ui.card(c);

        LinearLayout top = Ui.row(c, 0);
        top.setGravity(Gravity.TOP);
        LinearLayout titles = Ui.column(c, 6);
        titles.addView(Ui.caps(c, "Request · " + at(a.startsAt, "d MMMM yyyy"), Ui.TEXT_MUTED, 9));
        titles.addView(Ui.display(c, a.client == null ? "" : a.client.name, 28));
        top.addView(titles, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        top.addView(Ui.badge(c, st[1], st[2]));
        card.addView(top);

        card.addView(factRow(c, "Asked for", at(a.startsAt, "EEE d MMM, HH:mm"),
                "Format", ("video".equals(a.mode) ? "Video call" : "At home") + " · " + a.durationMinutes + " min"));
        card.addView(factRow(c, "Project", a.project == null ? "None linked" : a.project.name,
                "Fee", rate > 0 ? Fmt.price(rate * a.durationMinutes / 60) : "—"));

        LinearLayout theirNote = Ui.column(c, 6);
        theirNote.addView(Ui.caps(c, "Their note", Ui.TEXT_MUTED, 9));
        theirNote.addView(Ui.paragraph(c, a.message == null || a.message.trim().isEmpty() ? "No message." : a.message));
        card.addView(theirNote);

        if (a.project != null) {
            ProjectRef p = a.project;
            boolean open = "accepted".equals(a.status) || "completed".equals(a.status);
            LinearLayout r = Ui.row(c, 12);
            r.setBackgroundColor(Ui.BONE);
            Ui.pad(r, 12);
            View box = new View(c);
            box.setBackground(new Mood("linen"));
            r.addView(box, new LinearLayout.LayoutParams(Ui.dp(c, 44), Ui.dp(c, 44)));
            LinearLayout col = Ui.column(c, 0);
            col.addView(Ui.body(c, "Linked board · “" + p.name + "”", 14, Ui.INK));
            col.addView(Ui.muted(c, open ? "Open it to see their pieces and budget (view only)" : "You can open it once you accept", 12));
            r.addView(col, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            if (open) {
                r.addView(Ui.body(c, "→", 16, Ui.INK));
                String id = p.id;
                r.setOnClickListener(v -> Nav.go("studio/" + id));
            }
            card.addView(r, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        }

        if ("requested".equals(a.status) || "accepted".equals(a.status)) {
            Ui.Field field = Ui.field(c, "Message to the client (optional)", note,
                    "Delighted — please measure the wall behind the bed if you can.", Ui.TEXT, true, null).maxLength(1000);
            field.onChange(() -> note = field.text());
            card.addView(field.view);
        } else if (a.designerNote != null && !a.designerNote.trim().isEmpty()) {
            card.addView(Ui.caps(c, "Your message", Ui.TEXT_MUTED, 9));
            card.addView(Ui.paragraph(c, a.designerNote));
        }
        if (message != null) card.addView(notice(c, messageOk != null && messageOk, message));

        if ("requested".equals(a.status)) {
            LinearLayout buttons = Ui.row(c, 10);
            TextView decline = Ui.button(c, "Decline", Ui.Kind.GHOST, true, v -> confirmDecline(a));
            TextView accept = Ui.button(c, "Accept", Ui.Kind.SOLID, true, v -> act(a, "accept"));
            Ui.enable(decline, !busy);
            Ui.enable(accept, !busy);
            buttons.addView(decline);
            buttons.addView(accept);
            card.addView(buttons);
        } else if ("accepted".equals(a.status)) {
            TextView done = Ui.button(c, "Mark as completed", Ui.Kind.SOLID, true, v -> act(a, "complete"));
            Ui.enable(done, !busy);
            card.addView(done);
            card.addView(Ui.muted(c, "Once the consultation has taken place, mark it as completed so the client can review it.", 12));
        }
        block.addView(card);
        return block;
    }

    private static LinearLayout factRow(Context c, String l1, String v1, String l2, String v2) {
        LinearLayout r = Ui.row(c, 0);
        r.setGravity(Gravity.TOP);
        r.addView(Ui.fact(c, l1, v1, false), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        r.addView(Ui.fact(c, l2, v2, false), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        return r;
    }

    private void confirmDecline(Appointment a) {
        new AlertDialog.Builder(ctx())
                .setMessage("Decline the request of " + (a.client == null ? "null" : a.client.name) + "?")
                .setPositiveButton("Decline", (d, w) -> act(a, "decline"))
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void act(Appointment a, String action) {
        busy = true;
        setMessage(null, null);
        refresh();
        String trimmed = note.trim();
        Note body = new Note(trimmed.isEmpty() ? null : trimmed);
        Work.run(this, () -> Net.get(Net.api().appointmentAction(a.id, action, body)), updated -> {
            if (all != null) for (Appointment x : all) {
                if (x.id.equals(a.id)) {
                    x.status = updated.status;
                    x.designerNote = updated.designerNote;
                }
            }
            String done;
            if ("accept".equals(action)) done = "Accepted — the client has been notified.";
            else if ("decline".equals(action)) done = "Declined — the client has been notified.";
            else done = "Marked as completed. The client can now review it.";
            setMessage(true, done);
            chosenId = a.id;
            busy = false;
            refresh();
        }, m -> {
            setMessage(false, m);
            busy = false;
            refresh();
        });
    }

    private void setMessage(Boolean ok, String text) {
        messageOk = ok;
        message = text;
    }

    private static List<String> statusesOf(String tabId) {
        for (String[] t : TABS) if (t[0].equals(tabId)) return Arrays.asList(t).subList(2, t.length);
        return new ArrayList<>();
    }

    private static String[] statusOf(String status) {
        for (String[] s : STATUS) if (s[0].equals(status)) return s;
        return new String[]{status, status, "wait"};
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
