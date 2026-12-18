package com.amy.app.ui.screens;

import android.content.Context;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.text.SpannableStringBuilder;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import com.amy.app.data.Models.AmyUser;
import com.amy.app.data.Models.NoticeList;
import com.amy.app.data.Models.SubmitVerification;
import com.amy.app.data.Models.VerificationDocument;
import com.amy.app.data.Net;
import com.amy.app.data.Session;
import com.amy.app.data.Uploads;
import com.amy.app.data.Work;
import com.amy.app.ui.Nav;
import com.amy.app.ui.Screen;
import com.amy.app.ui.Shell;
import com.amy.app.ui.kit.Fmt;
import com.amy.app.ui.kit.Ui;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

import okhttp3.MediaType;
import okhttp3.MultipartBody;
import okhttp3.RequestBody;

/** Application under review (designers and ateliers): the steps, and the proof to send. */
public class PendingScreen extends Screen {
    private static final String[][] DOC_KINDS = {
            {"id", "Identity document", "ID card or passport"},
            {"business", "Business registration", "Registre de commerce, patente or tax number"},
            {"work", "Photos of your work", "Finished rooms or pieces"},
            {"other", "Something else", "Diploma, press, certificate…"},
    };

    private String kind = "id";
    private boolean busy = false;
    private Boolean noticeOk = null;
    private String noticeText = null;
    private boolean bellOpen = false;

    private TextView noticesLabel;
    private LinearLayout bellBox, top, proof;
    private Ui.Field message;

    static String documentKindLabel(String kind) {
        for (String[] k : DOC_KINDS) if (k[0].equals(kind)) return k[1];
        return kind;
    }

    static String sizeLabel(Long bytes) {
        if (bytes == null) return "";
        if (bytes >= 1024 * 1024) return String.format(Locale.getDefault(), "%.1f MB", bytes / 1024.0 / 1024.0);
        return Math.max(1, bytes / 1024) + " KB";
    }

    @Override
    protected View build() {
        Context c = ctx();
        statusIcons(true);
        ScrollView scroll = new ScrollView(c);
        scroll.setBackgroundColor(Ui.NIGHT);
        scroll.setFillViewport(true);
        LinearLayout column = Ui.column(c, 0);
        scroll.addView(column, new ScrollView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        View status = new View(c);
        column.addView(status, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Nav.statusBar));
        LinearLayout bar = Ui.row(c, 0);
        Ui.gutter(bar, 0, 0);
        bar.setBackground(Ui.underline(c, Ui.BONE_FAINT, Color.TRANSPARENT));
        TextView amy = Ui.display(c, "AMY", 24, Ui.BONE);
        amy.setLetterSpacing(0.45f);
        amy.setOnClickListener(v -> Nav.home());
        bar.addView(amy);
        bar.addView(Ui.grow(c));
        noticesLabel = Ui.caps(c, "Notices", Ui.BONE);
        Ui.pad(noticesLabel, 12);
        noticesLabel.setOnClickListener(v -> {
            bellOpen = !bellOpen;
            paintBell();
        });
        bar.addView(noticesLabel);
        TextView signOut = Ui.caps(c, "Sign out", Ui.BONE);
        Ui.pad(signOut, 0, 12, 0, 12);
        signOut.setOnClickListener(v -> {
            Session.signOut();
            Nav.home();
        });
        bar.addView(signOut);
        column.addView(bar, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(c, 72)));

        bellBox = Ui.column(c, 0);
        Ui.gutter(bellBox, 0, 0);
        column.addView(bellBox, LoginScreen.matchWidth());

        top = Ui.column(c, 28);
        top.setPadding(Ui.dp(c, Ui.GUTTER), Ui.dp(c, 56), Ui.dp(c, Ui.GUTTER), Ui.dp(c, 56));
        column.addView(top, LoginScreen.matchWidth());

        proof = Ui.column(c, 24);
        proof.setBackgroundColor(Ui.BONE);
        proof.setPadding(Ui.dp(c, Ui.GUTTER), Ui.dp(c, 56), Ui.dp(c, Ui.GUTTER), Ui.dp(c, 56) + Nav.navBar);
        column.addView(proof, LoginScreen.matchWidth());

        message = Ui.field(c, "A word for our team (optional)", "", "Here is my registration, and three recent projects.", Ui.TEXT, true, null).maxLength(1000);

        observe(Session.user(), u -> paint());
        observe(Session.notices(), n -> paintBell());
        Work.quietly(Session::loadProfile);
        return scroll;
    }

    private void paintBell() {
        Context c = getContext();
        if (c == null || bellBox == null) return;
        NoticeList list = Session.notices().getValue();
        int unread = list == null ? 0 : list.unread;
        noticesLabel.setText((unread > 0 ? "Notices " + unread : "Notices").toUpperCase(Locale.ROOT));
        bellBox.removeAllViews();
        Ui.show(bellBox, bellOpen && list != null);
        if (bellOpen && list != null) bellBox.addView(Shell.noticeList(c, list, true, () -> {
            bellOpen = false;
            paintBell();
        }));
    }

    private void paint() {
        paintTop();
        paintProof();
    }

    private void paintTop() {
        Context c = getContext();
        if (c == null || top == null) return;
        top.removeAllViews();
        AmyUser u = Session.currentUser();
        Ui.show(top, u != null);
        if (u == null) return;
        boolean rejected = "rejected".equals(u.status);
        boolean sent = sent(u);
        String firstName = firstName(u);
        int soft = Ui.alpha(Ui.BONE, 0.7f);

        top.addView(Ui.caps(c, ("atelier".equals(u.role) ? "Atelier" : "Designer") + " application · received " + Fmt.day(u.createdAt), Ui.BONE_SOFT));
        if (rejected) {
            top.addView(Ui.display(c, Ui.withItalic("Not this time,", firstName + ".", false), 46, Ui.BONE));
            top.addView(Ui.paragraph(c, "Our team could not approve your application yet. Update your profile or your documents, then send it again — we read every new application.", soft, 15));
        } else {
            SpannableStringBuilder t = new SpannableStringBuilder(Ui.withItalic("Thank you,", firstName + ".", false));
            t.append("\nWe are reading.");
            top.addView(Ui.display(c, t, 46, Ui.BONE));
            top.addView(Ui.paragraph(c, "Every designer and atelier on Amy is checked by a person. Send us your proof below; the review usually takes two to three working days. Your profile stays private until you are approved.", soft, 15));
        }
        LinearLayout buttons = Ui.row(c, 12);
        buttons.addView(Ui.button(c, "Complete my profile", Ui.Kind.LIGHT, true, v -> Nav.go("account")));
        TextView browse = Ui.button(c, "Browse Amy", Ui.Kind.GHOST, true, v -> Nav.home());
        browse.setBackground(Ui.border(c, Ui.BONE, Color.TRANSPARENT));
        browse.setTextColor(Ui.BONE);
        buttons.addView(browse);
        top.addView(buttons);

        String[][] steps = {
                {"Account created", "Your profile is with us", "done"},
                {"Send your proof", "An ID and photos of your work", sent ? "done" : "current"},
                {"Under review", "A member of our team looks at everything", sent ? "current" : "later"},
                {"Decision by email", "Approved, or a note on what to add", "later"},
                {"Your profile goes live", "atelier".equals(u.role) ? "Clients can find and buy your pieces" : "Clients can find and book you", "later"},
        };
        LinearLayout list = Ui.column(c, 0);
        list.setPadding(0, Ui.dp(c, 16), 0, 0);
        for (String[] s : steps) {
            LinearLayout row = Ui.row(c, 16);
            row.setGravity(Gravity.TOP);
            row.setBackground(Ui.overline(c, Ui.BONE_FAINT, Color.TRANSPARENT));
            row.setPadding(0, Ui.dp(c, 16), 0, Ui.dp(c, 16));
            View dot = new View(c);
            GradientDrawable circle = new GradientDrawable();
            circle.setShape(GradientDrawable.OVAL);
            circle.setColor("done".equals(s[2]) ? Ui.BONE : "current".equals(s[2]) ? Ui.ADMIN_GOLD : Ui.NIGHT);
            circle.setStroke(Ui.dp(c, 1), Ui.BONE);
            dot.setBackground(circle);
            LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(Ui.dp(c, 10), Ui.dp(c, 10));
            dlp.topMargin = Ui.dp(c, 6);
            row.addView(dot, dlp);
            LinearLayout text = Ui.column(c, 4);
            text.addView(Ui.body(c, s[0], 15, "later".equals(s[2]) ? Ui.BONE_SOFT : Ui.BONE));
            text.addView(Ui.body(c, s[1], 13, Ui.BONE_SOFT));
            row.addView(text);
            list.addView(row, LoginScreen.matchWidth());
        }
        top.addView(list, LoginScreen.matchWidth());
    }

    private void paintProof() {
        Context c = getContext();
        if (c == null || proof == null) return;
        proof.removeAllViews();
        AmyUser u = Session.currentUser();
        Ui.show(proof, u != null);
        if (u == null) return;
        boolean rejected = "rejected".equals(u.status);
        List<VerificationDocument> docs = u.verification != null && u.verification.documents != null ? u.verification.documents : new ArrayList<>();
        String ask = u.verification != null ? u.verification.infoRequest : null;
        String submittedAt = u.verification != null ? u.verification.submittedAt : null;
        boolean sent = sent(u);

        proof.addView(Ui.caps(c, "Verification", Ui.TEXT_MUTED));
        proof.addView(Ui.title(c, "Your", "proof", 44));
        proof.addView(Ui.paragraph(c, "Only our team can see these files. PDF or photos, up to 8 MB each."));

        List<String> needed = "atelier".equals(u.role) ? Arrays.asList("id", "business", "work") : Arrays.asList("id", "work");
        LinearLayout checklist = Ui.column(c, 6);
        for (String k : needed) {
            boolean ok = false;
            for (VerificationDocument d : docs) if (k.equals(d.kind)) ok = true;
            checklist.addView(Ui.body(c, (ok ? "✓ " : "○ ") + documentKindLabel(k), 14, ok ? Ui.SUCCESS : Ui.TEXT_BODY));
        }
        proof.addView(checklist);

        if (rejected && u.rejectionReason != null && !u.rejectionReason.trim().isEmpty()) {
            LinearLayout note = Ui.column(c, 8);
            note.setBackground(Ui.border(c, Ui.LINE, Color.TRANSPARENT));
            Ui.pad(note, 20);
            note.addView(Ui.caps(c, "Our note"));
            note.addView(Ui.paragraph(c, u.rejectionReason));
            proof.addView(note, LoginScreen.matchWidth());
        }
        if (ask != null) {
            LinearLayout more = Ui.column(c, 8);
            more.setBackground(Ui.border(c, Ui.ADMIN_GOLD, Ui.PAPER));
            Ui.pad(more, 20);
            more.addView(Ui.caps(c, "We need a little more · " + Fmt.day(u.verification.infoRequestedAt)));
            more.addView(Ui.paragraph(c, ask));
            proof.addView(more, LoginScreen.matchWidth());
        }

        String[][] options = new String[DOC_KINDS.length][2];
        for (int i = 0; i < DOC_KINDS.length; i++) options[i] = new String[]{DOC_KINDS[i][0], DOC_KINDS[i][1] + " — " + DOC_KINDS[i][2]};
        Ui.Select select = Ui.select(c, "What is it?", options, kind, false).onPick(v -> kind = v);
        proof.addView(select.view, LoginScreen.matchWidth());

        TextView choose = Ui.button(c, busy ? "Sending…" : "Choose a file", v -> pickFile("*/*", this::upload));
        choose.setLayoutParams(LoginScreen.matchWidth());
        Ui.enable(choose, !busy);
        proof.addView(choose);

        LinearLayout docList = Ui.column(c, 0);
        if (docs.isEmpty()) docList.addView(Ui.muted(c, "No documents yet.", 13));
        for (VerificationDocument d : docs) {
            LinearLayout row = Ui.row(c, 12);
            row.setBackground(Ui.overline(c, Ui.LINE, Color.TRANSPARENT));
            row.setPadding(0, Ui.dp(c, 14), 0, Ui.dp(c, 14));
            LinearLayout text = Ui.column(c, 2);
            text.addView(Ui.body(c, d.name, 14, Ui.INK));
            text.addView(Ui.muted(c, documentKindLabel(d.kind) + " · " + sizeLabel(d.size) + " · " + Fmt.day(d.uploadedAt), 12));
            row.addView(text, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            TextView open = Ui.caps(c, "Open");
            Ui.pad(open, 6);
            open.setOnClickListener(v -> openDocument(d));
            row.addView(open);
            TextView remove = Ui.caps(c, "Remove", Ui.DANGER);
            Ui.pad(remove, 6);
            remove.setEnabled(!busy);
            remove.setOnClickListener(v -> removeDocument(d));
            row.addView(remove);
            docList.addView(row, LoginScreen.matchWidth());
        }
        proof.addView(docList, LoginScreen.matchWidth());

        if (message.view.getParent() != null) ((ViewGroup) message.view.getParent()).removeView(message.view);
        proof.addView(message.view, LoginScreen.matchWidth());

        if (noticeText != null) {
            proof.addView(Ui.body(c, noticeText, 14, Boolean.TRUE.equals(noticeOk) ? Ui.SUCCESS : Ui.DANGER));
        }
        TextView send = Ui.button(c, sent ? "Send again" : "Send for review", v -> submit());
        send.setLayoutParams(LoginScreen.matchWidth());
        Ui.enable(send, !busy && !docs.isEmpty());
        proof.addView(send);
        if (sent) proof.addView(Ui.muted(c, "Sent on " + Fmt.shortStamp(submittedAt), 13));
    }

    private static boolean sent(AmyUser u) {
        if (u.verification == null) return false;
        List<VerificationDocument> docs = u.verification.documents;
        return docs != null && !docs.isEmpty() && u.verification.submittedAt != null && u.verification.infoRequest == null;
    }

    private static String firstName(AmyUser u) {
        String[] parts = u.name.split(" ");
        return parts.length > 0 ? parts[0] : u.name;
    }

    private void say(boolean ok, String text) {
        noticeOk = ok;
        noticeText = text;
    }

    private void upload(Uri uri) {
        busy = true;
        noticeText = null;
        paintProof();
        Context app = ctx().getApplicationContext();
        String k = kind;
        Work.run(this, () -> {
            MultipartBody.Part part = Uploads.part(app, uri, Uploads.DOCUMENT_TYPES);
            return Net.get(Net.api().addDocument(part, RequestBody.create(k, (MediaType) null)));
        }, user -> {
            Session.setUser(user);
            busy = false;
            say(true, "Added. Send it for review when everything is there.");
            paintProof();
        }, problem -> {
            busy = false;
            say(false, problem);
            paintProof();
        });
    }

    private void openDocument(VerificationDocument d) {
        Context context = ctx();
        Work.action(this, () -> Uploads.openPrivate(context, d.file, d.name), null, problem -> {
            say(false, problem);
            paintProof();
        });
    }

    private void removeDocument(VerificationDocument d) {
        if (busy) return;
        busy = true;
        paintProof();
        Work.run(this, () -> Net.get(Net.api().removeDocument(d.id)), user -> {
            Session.setUser(user);
            busy = false;
            paintProof();
        }, problem -> {
            busy = false;
            say(false, problem);
            paintProof();
        });
    }

    private void submit() {
        busy = true;
        noticeText = null;
        paintProof();
        String text = message.text().trim().isEmpty() ? null : message.text();
        Work.run(this, () -> Net.get(Net.api().submitVerification(new SubmitVerification(text))), user -> {
            Session.setUser(user);
            busy = false;
            say(true, "Sent. We will write to you here and by email.");
            paintProof();
        }, problem -> {
            busy = false;
            say(false, problem);
            paintProof();
        });
    }
}
