package com.amy.app.ui.screens;

import android.content.Context;
import android.graphics.Paint;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.amy.app.data.Models.AdminStats;
import com.amy.app.data.Models.AdminUser;
import com.amy.app.data.Models.AtelierProfile;
import com.amy.app.data.Models.DesignerProfile;
import com.amy.app.data.Models.DraftRequest;
import com.amy.app.data.Models.Reason;
import com.amy.app.data.Models.Verification;
import com.amy.app.data.Models.VerificationDocument;
import com.amy.app.data.Net;
import com.amy.app.data.Uploads;
import com.amy.app.data.Work;
import com.amy.app.ui.Screen;
import com.amy.app.ui.Shell;
import com.amy.app.ui.kit.Fmt;
import com.amy.app.ui.kit.Ui;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static com.amy.app.ui.screens.AdminDashScreen.at;
import static com.amy.app.ui.screens.AdminDashScreen.blank;
import static com.amy.app.ui.screens.AdminDashScreen.chips;
import static com.amy.app.ui.screens.AdminDashScreen.documentKindLabel;
import static com.amy.app.ui.screens.AdminDashScreen.notice;
import static com.amy.app.ui.screens.AdminDashScreen.roleName;

/** Applications of designers and ateliers (Kotlin: AdminSpace.kt → ApprovalsScreen). */
public class ApprovalsScreen extends Screen {
    private AdminStats stats;
    private String tab = "pending";
    private List<AdminUser> people;
    private String chosenId;
    private String error;
    private Boolean messageOk;
    private String message;
    private String decision;
    private String reason = "";
    private String notes = "";
    private boolean drafting = false;
    private boolean draftIsAi = false;
    private Boolean aiAvailable;
    private boolean busy = false;
    private boolean started = false;
    private int generation = 0;
    private Shell.Page page;

    @Override
    protected View build() {
        Context c = ctx();
        page = AdminDashScreen.shell(this, "admin/approvals", stats);
        if (!started) {
            started = true;
            loadStats();
            loadPeople();
        }

        LinearLayout head = Shell.block(c);
        head.addView(Ui.display(c, Ui.withItalic("Appli", "cations", false), 40));
        String[][] tabs = {
                {"pending", "Waiting" + (stats != null ? " · " + stats.pendingApprovals : "")},
                {"active", "Approved"},
                {"rejected", "Rejected"},
        };
        head.addView(Ui.capsTabs(c, tabs, tab, value -> {
            tab = value;
            chosenId = null;
            reset();
            loadPeople();
            refresh();
        }));
        if (error != null) head.addView(notice(c, false, error));
        page.content.addView(head);

        if (people == null) {
            LinearLayout loading = Shell.block(c);
            loading.addView(Ui.muted(c, "Loading…"));
            page.content.addView(loading);
            return page.root;
        }
        List<AdminUser> list = people;
        AdminUser chosen = null;
        for (AdminUser u : list) if (u.id != null && u.id.equals(chosenId)) chosen = u;
        if (chosen == null && !list.isEmpty()) chosen = list.get(0);

        LinearLayout rows = Shell.block(c, 0);
        if (list.isEmpty()) rows.addView(Ui.muted(c, "pending".equals(tab) ? "No one is waiting. All caught up." : "Nobody in this list."));
        for (AdminUser u : list) rows.addView(listItem(c, u, chosen != null && chosen.id != null && chosen.id.equals(u.id)));
        page.content.addView(rows);

        if (chosen != null) {
            LinearLayout detail = Shell.block(c);
            detail.addView(detail(c, chosen));
            page.content.addView(detail);
        }
        return page.root;
    }

    private View listItem(Context c, AdminUser u, boolean selected) {
        Instant created = Fmt.instant(u.createdAt);
        long days = created == null ? 0 : ChronoUnit.DAYS.between(created, Instant.now());
        LinearLayout col = Ui.column(c, 4);
        col.setBackgroundColor(selected ? Ui.PAPER : Ui.BONE);
        Ui.pad(col, 14);
        col.setOnClickListener(v -> {
            chosenId = u.id;
            reset();
            message = null;
            refresh();
        });
        LinearLayout top = Ui.row(c, 0);
        top.addView(Ui.weight(Ui.body(c, displayName(u), 15, Ui.INK), 1f));
        top.addView(Ui.muted(c, days < 1 ? "today" : days == 1L ? "1 day" : days + " days", 12));
        col.addView(top);
        String city = cityOf(u);
        col.addView(Ui.muted(c, roleName(u.role) + " · " + (blank(city) ? "city not given" : city), 12));
        if ("pending".equals(u.status)) {
            Verification v = u.verification;
            String text = v != null && v.infoRequest != null ? "Waiting for their answer"
                    : v != null && v.submittedAt != null ? v.documents.size() + " document(s) to check" : "No documents sent yet";
            col.addView(Ui.body(c, text, 12, v != null && v.infoRequest != null ? Ui.ADMIN_GOLD : Ui.INK));
        }
        return col;
    }

    private View detail(Context c, AdminUser u) {
        LinearLayout card = Ui.card(c);
        String label = AdminDashScreen.lookup(AdminDashScreen.USER_STATUS, u.status, 1, u.status);
        String tone = AdminDashScreen.lookup(AdminDashScreen.USER_STATUS, u.status, 2, "wait");

        LinearLayout head = Ui.row(c, 0);
        head.setGravity(Gravity.TOP);
        LinearLayout names = Ui.column(c, 6);
        names.addView(Ui.caps(c, roleName(u.role) + " · applied " + at(u.createdAt, "d MMMM yyyy"), Ui.TEXT_MUTED, 9));
        names.addView(Ui.display(c, displayName(u), 28));
        if (!displayName(u).equals(u.name)) names.addView(Ui.muted(c, u.name, 12));
        head.addView(Ui.weight(names, 1f));
        head.addView(Ui.badge(c, label, tone));
        card.addView(head);

        String city = cityOf(u);
        List<String[]> facts = new ArrayList<>();
        facts.add(new String[]{"Email", u.email});
        facts.add(new String[]{"Phone", u.phone == null ? "—" : u.phone});
        facts.add(new String[]{"City", blank(city) ? "—" : city});
        if ("designer".equals(u.role)) {
            DesignerProfile d = u.designerProfile;
            String styles = d == null || d.specialties == null ? "" : String.join(", ", d.specialties);
            facts.add(new String[]{"Styles", blank(styles) ? "—" : styles});
            facts.add(new String[]{"Hourly rate", d == null || d.hourlyRateCents == null ? "—" : Fmt.price(d.hourlyRateCents, "TND")});
            facts.add(new String[]{"Practice", d == null || d.yearsOfPractice == null ? "—" : d.yearsOfPractice + " years"});
        } else {
            AtelierProfile a = u.atelierProfile;
            facts.add(new String[]{"Founded", a == null || a.foundedYear == null ? "—" : String.valueOf(a.foundedYear)});
            facts.add(new String[]{"Craftspeople", a == null || a.craftspeople == null ? "—" : String.valueOf(a.craftspeople)});
            facts.add(new String[]{"Ships to", a == null || a.shipsTo == null ? "—" : a.shipsTo});
        }
        for (int i = 0; i < facts.size(); i += 2) {
            LinearLayout r = Ui.row(c, 0);
            r.setGravity(Gravity.TOP);
            for (int j = i; j < i + 2 && j < facts.size(); j++) r.addView(Ui.weight(Ui.fact(c, facts.get(j)[0], facts.get(j)[1], false), 1f));
            if (i + 1 >= facts.size()) r.addView(Ui.grow(c));
            card.addView(r);
        }

        card.addView(Ui.caps(c, "In their words", Ui.TEXT_MUTED, 9));
        String about = aboutOf(u);
        card.addView(Ui.paragraph(c, blank(about) ? "They did not write anything yet." : about));

        card.addView(Ui.caps(c, "Checks", Ui.TEXT_MUTED, 9));
        List<Object[]> checks = new ArrayList<>();
        checks.add(new Object[]{"Name of the studio or workshop", !displayName(u).equals(u.name)});
        checks.add(new Object[]{"City given", !blank(city)});
        checks.add(new Object[]{"A description of their work", about.length() >= 40});
        checks.add(new Object[]{"A phone number", !blank(u.phone)});
        if ("designer".equals(u.role)) {
            DesignerProfile d = u.designerProfile;
            checks.add(new Object[]{"At least one style chosen", d != null && d.specialties != null && !d.specialties.isEmpty()});
            checks.add(new Object[]{"Portfolio has a project", d != null && d.portfolio != null && !d.portfolio.isEmpty()});
        }
        for (Object[] check : checks) {
            boolean ok = (Boolean) check[1];
            LinearLayout r = Ui.row(c, 10);
            r.setGravity(Gravity.TOP);
            r.addView(Ui.body(c, ok ? "✓" : "○", 14, ok ? Ui.SUCCESS : Ui.ADMIN_GOLD));
            r.addView(Ui.body(c, (String) check[0], 14, Ui.INK));
            card.addView(r);
        }

        List<VerificationDocument> docs = u.verification == null || u.verification.documents == null ? new ArrayList<>() : u.verification.documents;
        card.addView(Ui.caps(c, "Documents · " + docs.size(), Ui.TEXT_MUTED, 9));
        if (docs.isEmpty()) card.addView(Ui.muted(c, "No documents sent yet.", 13));
        Context app = c.getApplicationContext();
        for (VerificationDocument d : docs) {
            LinearLayout r = Ui.row(c, 0);
            LinearLayout text = Ui.column(c, 0);
            text.addView(Ui.body(c, d.name, 14, Ui.INK));
            text.addView(Ui.muted(c, documentKindLabel(d.kind) + " · " + at(d.uploadedAt, "d MMM yyyy"), 12));
            r.addView(Ui.weight(text, 1f));
            TextView open = Ui.body(c, "Open", 13, Ui.INK);
            open.setPaintFlags(open.getPaintFlags() | Paint.UNDERLINE_TEXT_FLAG);
            Ui.pad(open, 6);
            open.setOnClickListener(v -> Work.action(this, () -> Uploads.openPrivate(app, d.file, d.name), null, m -> {
                messageOk = false;
                message = m;
                refresh();
            }));
            r.addView(open);
            card.addView(r);
        }

        Verification v = u.verification;
        if (v != null && v.infoRequest != null) {
            card.addView(Ui.body(c, "You asked on " + at(v.infoRequestedAt, "d MMM") + ": “" + v.infoRequest + "” — waiting for their answer.", 13, Ui.ADMIN_GOLD));
        } else if (v != null && v.submittedAt != null) {
            card.addView(Ui.muted(c, "Sent for review on " + at(v.submittedAt, "d MMM, HH:mm") + ".", 13));
        }
        if ("rejected".equals(u.status) && !blank(u.rejectionReason)) {
            card.addView(Ui.caps(c, "Reason given", Ui.TEXT_MUTED, 9));
            card.addView(Ui.paragraph(c, u.rejectionReason));
        }

        boolean decidable = "pending".equals(u.status) || "rejected".equals(u.status);
        TextView send = null;
        if (decidable && decision != null) {
            String kind = decision;
            String sendLabel = "approve".equals(kind) ? "Approve and send" : "request_info".equals(kind) ? "Ask and send" : "Reject and send";
            send = Ui.button(c, sendLabel, "reject".equals(kind) ? Ui.Kind.DANGER : Ui.Kind.SOLID, true, x -> act(u, kind));
            Ui.enable(send, !busy && !drafting && !blank(reason));
        }

        if (decidable) {
            card.addView(Ui.caps(c, "Decision", Ui.TEXT_MUTED, 9));
            String[][] options = "rejected".equals(u.status)
                    ? new String[][]{{"approve", "Approve after all"}}
                    : new String[][]{{"approve", "Approve"}, {"request_info", "Ask for more"}, {"reject", "Reject"}};
            List<String> labels = new ArrayList<>();
            List<Boolean> on = new ArrayList<>();
            for (String[] o : options) {
                labels.add(o[1]);
                on.add(o[0].equals(decision));
            }
            card.addView(chips(c, labels, on, true, index -> {
                String kind = options[index][0];
                decision = kind;
                draft(u, kind);
            }));
            if (decision != null) {
                String kind = decision;
                Ui.Field field = Ui.field(c, "Message to " + u.name + " (sent in their notices and by email)", reason, null, Ui.TEXT, true, null);
                field.maxLength(1000).enabled(!drafting);
                TextView sendButton = send;
                field.onChange(() -> {
                    reason = field.text();
                    if (sendButton != null) Ui.enable(sendButton, !busy && !drafting && !blank(reason));
                });
                card.addView(field.view);
                String status = drafting ? "Writing a draft…"
                        : draftIsAi ? "✦ Drafted with Gemini — read it and change anything before sending."
                        : Boolean.FALSE.equals(aiAvailable) ? "Ready-made text. Add a free GEMINI_API_KEY to .env to get AI drafts."
                        : "Ready-made text (the AI did not answer).";
                card.addView(Ui.muted(c, status, 12));
                LinearLayout r = Ui.row(c, 10);
                r.setGravity(Gravity.BOTTOM);
                Ui.Field notesField = Ui.field(c, "", notes, "Notes for the AI, e.g. “the ID photo is blurry”", Ui.TEXT);
                notesField.maxLength(500).onChange(() -> notes = notesField.text());
                r.addView(Ui.weight(notesField.view, 1f));
                TextView rewrite = Ui.button(c, "Rewrite", Ui.Kind.GHOST, true, x -> draft(u, kind));
                Ui.enable(rewrite, !drafting);
                r.addView(rewrite);
                card.addView(r);
            }
        }
        if (message != null) card.addView(notice(c, Boolean.TRUE.equals(messageOk), message));
        if (send != null) card.addView(send);
        if ("active".equals(u.status)) {
            TextView suspend = Ui.button(c, "Suspend", Ui.Kind.DANGER, true, x -> act(u, "suspend"));
            Ui.enable(suspend, !busy);
            card.addView(suspend);
        }
        return card;
    }

    private void reset() {
        decision = null;
        reason = "";
        notes = "";
        draftIsAi = false;
    }

    private void loadStats() {
        Work.run(this, () -> Net.get(Net.api().adminStats()), s -> {
            stats = s;
            refresh();
        }, m -> { });
    }

    private void loadPeople() {
        people = null;
        message = null;
        error = null;
        int gen = ++generation;
        String t = tab;
        Work.run(this, () -> {
            if ("pending".equals(t)) return Net.get(Net.api().approvals());
            List<AdminUser> all = new ArrayList<>();
            for (String role : Arrays.asList("designer", "atelier")) {
                Map<String, String> q = new HashMap<>();
                q.put("role", role);
                q.put("status", t);
                q.put("limit", "100");
                all.addAll(Net.get(Net.api().adminUsers(q)).items);
            }
            all.sort((a, b) -> (b.createdAt == null ? "" : b.createdAt).compareTo(a.createdAt == null ? "" : a.createdAt));
            return all;
        }, list -> {
            if (gen != generation) return;
            people = list == null ? new ArrayList<>() : list;
            refresh();
        }, m -> {
            if (gen != generation) return;
            error = m;
            people = new ArrayList<>();
            refresh();
        });
    }

    private void draft(AdminUser u, String kind) {
        drafting = true;
        refresh();
        String n = notes.trim();
        Work.run(this, () -> Net.get(Net.api().draftMessage(u.id, new DraftRequest(kind, n))), d -> {
            if (kind.equals(decision)) {
                reason = d.text;
                draftIsAi = d.ai;
                aiAvailable = d.aiAvailable;
            }
            drafting = false;
            refresh();
        }, m -> {
            messageOk = false;
            message = m;
            drafting = false;
            refresh();
        });
    }

    private void act(AdminUser u, String action) {
        busy = true;
        message = null;
        refresh();
        String clean = reason.trim();
        Reason body = new Reason("suspend".equals(action) || clean.isEmpty() ? null : clean);
        String currentTab = tab;
        Work.run(this, () -> Net.get(Net.api().userAction(u.id, action, body)), updated -> {
            List<AdminUser> next = new ArrayList<>();
            if (people != null) for (AdminUser p : people) {
                if (p.id == null || !p.id.equals(u.id)) next.add(p);
                else if (updated != null && currentTab.equals(updated.status)) next.add(updated);
            }
            people = next;
            String done;
            switch (action) {
                case "approve": done = "approved — they can use their space now"; break;
                case "reject": done = "rejected"; break;
                case "request_info": done = "asked for more — the application waits for their answer"; break;
                case "suspend": done = "suspended"; break;
                case "reactivate": done = "active again"; break;
                default: done = "null"; break;
            }
            messageOk = true;
            message = displayName(u) + " is " + done + ".";
            reset();
            busy = false;
            loadStats();
            refresh();
        }, m -> {
            messageOk = false;
            message = m;
            busy = false;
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

    private static String displayName(AdminUser u) {
        String n = "atelier".equals(u.role)
                ? (u.atelierProfile == null ? null : u.atelierProfile.shopName)
                : (u.designerProfile == null ? null : u.designerProfile.studioName);
        return blank(n) ? u.name : n;
    }

    private static String cityOf(AdminUser u) {
        String c = "atelier".equals(u.role)
                ? (u.atelierProfile == null ? null : u.atelierProfile.city)
                : (u.designerProfile == null ? null : u.designerProfile.city);
        return c == null ? "" : c;
    }

    private static String aboutOf(AdminUser u) {
        String a = "atelier".equals(u.role)
                ? (u.atelierProfile == null ? null : u.atelierProfile.description)
                : (u.designerProfile == null ? null : u.designerProfile.bio);
        return a == null ? "" : a;
    }
}
