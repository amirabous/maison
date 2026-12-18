package com.amy.app.ui.screens;

import android.app.Activity;
import android.content.Context;
import android.graphics.Color;
import android.graphics.Paint;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.amy.app.data.Models.AmyUser;
import com.amy.app.data.Session;
import com.amy.app.data.Work;
import com.amy.app.ui.Nav;
import com.amy.app.ui.Screen;
import com.amy.app.ui.Shell;
import com.amy.app.ui.kit.Flow;
import com.amy.app.ui.kit.Fmt;
import com.amy.app.ui.kit.Ui;

import java.time.Instant;
import java.time.format.DateTimeFormatter;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/** "Your account": Profile, Password, Addresses, Letters, Close the account (same sections as the website). */
public class AccountScreen extends Screen {
    private LinearLayout content;
    private String builtFor;

    // Profile
    private Ui.Field first, last, phone;
    private TextView profileMessage, profileButton;

    // Password
    private Ui.Field current, password, confirm;
    private TextView passwordLine, passwordButton;
    private boolean passwordShowsMessage = false;

    // Close the account
    private LinearLayout closeBox;
    private boolean confirmingDelete = false;
    private String deletePassword = "";
    private boolean deleteBusy = false;
    private String deleteError = null;

    @Override
    protected View build() {
        Shell.Page page = Shell.page(this, "account", false, true);
        content = page.content;
        builtFor = null;
        observe(Session.user(), u -> {
            String id = u == null ? null : u.id;
            if (builtFor != null && builtFor.equals(id)) return;
            builtFor = id;
            paint(u);
        });
        return page.root;
    }

    private static String roleLabel(String role) {
        if ("designer".equals(role)) return "Designer";
        if ("atelier".equals(role)) return "Atelier";
        if ("admin".equals(role)) return "Administrator";
        return "Client";
    }

    private void paint(AmyUser u) {
        Context c = getContext();
        if (c == null) return;
        content.removeAllViews();
        if (u == null) {
            content.addView(Ui.spacer(c, 200));
            return;
        }
        if ("client".equals(u.role)) content.addView(myAmyMenu(c, "account"));

        // Head
        LinearLayout head = Ui.column(c, 14);
        head.setPadding(Ui.dp(c, Ui.GUTTER), Ui.dp(c, 40), Ui.dp(c, Ui.GUTTER), 0);
        head.addView(Ui.title(c, "Your", "account", 48));
        Instant created = Fmt.instant(u.createdAt);
        String since = created == null ? "" : created.atZone(Fmt.TUNIS).format(DateTimeFormatter.ofPattern("MMMM yyyy", Locale.ENGLISH));
        head.addView(Ui.muted(c, roleLabel(u.role) + " since " + since + " · " + u.email, 14));
        if ("pending".equals(u.status)) {
            LinearLayout n = noticeBox(c, false);
            n.addView(Ui.paragraph(c, "Your application is being reviewed — usually two to three working days."));
            TextView see = Ui.body(c, "See where it stands", 14, Ui.INK);
            see.setPaintFlags(see.getPaintFlags() | Paint.UNDERLINE_TEXT_FLAG);
            see.setOnClickListener(v -> Nav.go("pending"));
            n.addView(see);
            head.addView(n, LoginScreen.matchWidth());
        } else if ("rejected".equals(u.status)) {
            LinearLayout n = noticeBox(c, true);
            n.addView(Ui.paragraph(c, "Your application was not approved. " + (u.rejectionReason != null ? u.rejectionReason : "Update your profile and we will look again."), Ui.DANGER, 15));
            head.addView(n, LoginScreen.matchWidth());
        }
        content.addView(head, LoginScreen.matchWidth());

        // Profile
        String[] parts = u.name.split(" ", -1);
        String firstName = parts.length > 0 ? parts[0] : "";
        StringBuilder rest = new StringBuilder();
        for (int i = 1; i < parts.length; i++) {
            if (i > 1) rest.append(' ');
            rest.append(parts[i]);
        }
        LinearLayout profile = section(c, "Profile", "How designers and ateliers see you.");
        first = Ui.field(c, "First name", firstName, "", Ui.NAME);
        first.onChange(() -> first.error(null));
        profile.addView(first.view);
        last = Ui.field(c, "Last name", rest.toString(), "", Ui.NAME);
        profile.addView(last.view);
        Ui.Field email = Ui.field(c, "Email", u.email, "", Ui.EMAIL).enabled(false);
        profile.addView(email.view);
        phone = Ui.field(c, "Phone", u.phone == null ? "" : u.phone, "", Ui.PHONE).maxLength(30);
        profile.addView(phone.view);
        profileMessage = Ui.body(c, "", 14, Ui.SUCCESS);
        profileMessage.setVisibility(View.GONE);
        profile.addView(profileMessage);
        profileButton = Ui.button(c, "Save profile", Ui.Kind.SOLID, true, v -> saveProfile());
        profile.addView(profileButton);

        // Password
        LinearLayout pw = section(c, "Password", "Changing it signs you out on every other device.");
        current = Ui.field(c, "Current password", "", "", Ui.PASSWORD);
        pw.addView(current.view);
        password = Ui.field(c, "New password", "", "", Ui.PASSWORD);
        password.onChange(() -> {
            if (!passwordShowsMessage) paintRulesLine();
        });
        pw.addView(password.view);
        confirm = Ui.field(c, "Repeat new password", "", "", Ui.PASSWORD);
        pw.addView(confirm.view);
        passwordLine = Ui.body(c, "", 13, Ui.TEXT_MUTED);
        pw.addView(passwordLine);
        passwordShowsMessage = false;
        paintRulesLine();
        passwordButton = Ui.button(c, "Update password", Ui.Kind.GHOST, true, v -> changePassword());
        pw.addView(passwordButton);

        // Addresses
        LinearLayout addresses = section(c, "Addresses", "Where your pieces are delivered.");
        LinearLayout add = Ui.column(c, 0);
        add.setGravity(Gravity.CENTER_HORIZONTAL);
        add.setBackground(Ui.border(c, Ui.LINE, Color.TRANSPARENT));
        Ui.pad(add, 24);
        add.addView(Ui.body(c, "+ Add an address", 14, Ui.TEXT_MUTED));
        add.addView(Ui.muted(c, "Coming soon", 12));
        addresses.addView(add, LoginScreen.matchWidth());

        // Letters (not chosen yet: the boxes do not change)
        LinearLayout letters = section(c, "Letters", "What we may write to you about.");
        letters.addView(fixedCheck(c, "Replies from my designer and ateliers", true));
        letters.addView(fixedCheck(c, "Order and delivery updates", true));
        letters.addView(fixedCheck(c, "New collections, once a month", false));
        letters.addView(Ui.muted(c, "Choosing your letters is coming soon.", 12));

        // Close the account
        LinearLayout close = section(c, "Close the account", null);
        close.addView(Ui.paragraph(c, "Your name, email, bag, favorites, projects and private documents will be removed. Past orders and reviews are kept without your name, because the ateliers need their sales records. This cannot be undone."));
        closeBox = Ui.column(c, 18);
        close.addView(closeBox, LoginScreen.matchWidth());
        confirmingDelete = false;
        deletePassword = "";
        deleteError = null;
        paintClose(u);

        content.addView(Ui.spacer(c, 48));
    }

    /** A titled part of the page: page padding, 48 dp above, a line, 28 dp, then the fields. Adds itself to content. */
    private LinearLayout section(Context c, String title, String text) {
        LinearLayout outer = Ui.column(c, 0);
        outer.setPadding(Ui.dp(c, Ui.GUTTER), Ui.dp(c, 48), Ui.dp(c, Ui.GUTTER), 0);
        LinearLayout col = Ui.column(c, 18);
        col.setBackground(Ui.overline(c, Ui.LINE, Color.TRANSPARENT));
        col.setPadding(0, Ui.dp(c, 28), 0, 0);
        LinearLayout head = Ui.column(c, 6);
        head.addView(Ui.display(c, title, 28));
        if (text != null) head.addView(Ui.muted(c, text, 13));
        col.addView(head);
        outer.addView(col, LoginScreen.matchWidth());
        content.addView(outer, LoginScreen.matchWidth());
        return col;
    }

    private static LinearLayout noticeBox(Context c, boolean danger) {
        LinearLayout box = Ui.column(c, 6);
        box.setBackground(Ui.border(c, danger ? Ui.alpha(Ui.DANGER, 0.5f) : Ui.LINE, Color.TRANSPARENT));
        Ui.pad(box, 16);
        return box;
    }

    private static View fixedCheck(Context c, String label, boolean checked) {
        Ui.Check check = Ui.check(c, label, checked);
        check.view.setOnClickListener(v -> { });
        return check.view;
    }

    /** The client's "My Amy" menu: projects, orders, appointments, favorites, account, sign out. */
    private static LinearLayout myAmyMenu(Context c, String currentPath) {
        String[][] links = {{"studio", "Projects"}, {"orders", "Orders"}, {"appointments", "Appointments"}, {"favorites", "Favorites"}, {"account", "Account"}};
        LinearLayout col = Ui.column(c, 0);
        col.setBackground(Ui.underline(c, Ui.LINE, Color.TRANSPARENT));
        col.setPadding(Ui.dp(c, Ui.GUTTER), Ui.dp(c, 32), Ui.dp(c, Ui.GUTTER), Ui.dp(c, 12));
        col.addView(Ui.caps(c, "My Amy", Ui.TEXT_MUTED));
        Flow flow = Ui.flow(c, 22, 0);
        for (String[] l : links) {
            boolean on = l[0].equals(currentPath);
            TextView t = Ui.body(c, l[1] + (on ? " —" : ""), 15, on ? Ui.INK : Ui.TEXT_MUTED);
            Ui.pad(t, 0, 12, 0, 12);
            t.setOnClickListener(v -> {
                if (!on) Nav.go(l[0]);
            });
            flow.addView(t);
        }
        TextView out = Ui.body(c, "Sign out", 15, Ui.TEXT_MUTED);
        Ui.pad(out, 0, 12, 0, 12);
        out.setOnClickListener(v -> {
            Session.signOut();
            Nav.home();
        });
        flow.addView(out);
        col.addView(flow, LoginScreen.matchWidth());
        col.setLayoutParams(LoginScreen.matchWidth());
        return col;
    }

    // ── Profile ──

    private void saveProfile() {
        if (first.trimmed().isEmpty()) {
            first.error("Please enter your first name");
            return;
        }
        setProfileBusy(true);
        showMessage(profileMessage, null, false);
        Map<String, Object> changes = new HashMap<>();
        changes.put("name", (first.text() + " " + last.text()).trim());
        changes.put("phone", phone.trimmed());
        Work.run(this, () -> Session.updateMe(changes), me -> {
            setProfileBusy(false);
            showMessage(profileMessage, "Profile saved.", true);
        }, problem -> {
            setProfileBusy(false);
            showMessage(profileMessage, problem, false);
        });
    }

    private void setProfileBusy(boolean on) {
        profileButton.setText((on ? "Saving…" : "Save profile").toUpperCase(Locale.ROOT));
        Ui.enable(profileButton, !on);
    }

    private static void showMessage(TextView line, String text, boolean ok) {
        line.setTextColor(ok ? Ui.SUCCESS : Ui.DANGER);
        Ui.say(line, text);
    }

    // ── Password ──

    private static String rulesText() {
        return String.join(" · ", LoginScreen.PASSWORD_RULES);
    }

    private void paintRulesLine() {
        boolean ok = LoginScreen.passwordOk(password.text());
        passwordLine.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 13);
        passwordLine.setTextColor(ok ? Ui.SUCCESS : Ui.TEXT_MUTED);
        passwordLine.setText((ok ? "✓ " : "") + rulesText());
        passwordLine.setVisibility(View.VISIBLE);
    }

    private void passwordMessage(String text, boolean ok) {
        if (text == null) {
            passwordShowsMessage = false;
            paintRulesLine();
            return;
        }
        passwordShowsMessage = true;
        passwordLine.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 14);
        passwordLine.setTextColor(ok ? Ui.SUCCESS : Ui.DANGER);
        passwordLine.setText(text);
        passwordLine.setVisibility(View.VISIBLE);
    }

    private void changePassword() {
        String problem = null;
        if (current.text().isEmpty()) problem = "Please fill in your current password.";
        else if (!LoginScreen.passwordOk(password.text())) problem = "Your new password needs: " + rulesText() + ".";
        else if (!password.text().equals(confirm.text())) problem = "The two new passwords are not the same.";
        if (problem != null) {
            passwordMessage(problem, false);
            return;
        }
        setPasswordBusy(true);
        passwordMessage(null, false);
        String now = current.text(), next = password.text();
        Work.action(this, () -> Session.changePassword(now, next), () -> {
            setPasswordBusy(false);
            current.set("");
            password.set("");
            confirm.set("");
            passwordMessage("Password updated.", true);
        }, message -> {
            setPasswordBusy(false);
            passwordMessage(message, false);
        });
    }

    private void setPasswordBusy(boolean on) {
        passwordButton.setText((on ? "Updating…" : "Update password").toUpperCase(Locale.ROOT));
        Ui.enable(passwordButton, !on);
    }

    // ── Close the account ──

    private void paintClose(AmyUser u) {
        Context c = getContext();
        if (c == null || closeBox == null) return;
        closeBox.removeAllViews();
        if ("admin".equals(u.role)) {
            closeBox.addView(Ui.muted(c, "Admin accounts cannot be deleted from the app.", 12));
            return;
        }
        if (!confirmingDelete) {
            closeBox.addView(Ui.button(c, "Delete my account", Ui.Kind.DANGER, true, v -> {
                confirmingDelete = true;
                deleteError = null;
                paintClose(u);
            }));
            return;
        }
        boolean hasPassword = Session.hasPassword();
        if (hasPassword) {
            Ui.Field typed = Ui.field(c, "Type your password to confirm", deletePassword, "", Ui.PASSWORD);
            typed.onChange(() -> deletePassword = typed.text());
            closeBox.addView(typed.view);
        } else {
            closeBox.addView(Ui.muted(c, "Google will ask you to confirm it is you.", 13));
        }
        if (deleteError != null) closeBox.addView(Ui.body(c, deleteError, 14, Ui.DANGER));
        LinearLayout row = Ui.row(c, 10);
        TextView keep = Ui.button(c, "Keep my account", Ui.Kind.GHOST, true, v -> {
            confirmingDelete = false;
            deletePassword = "";
            deleteError = null;
            paintClose(u);
        });
        Ui.enable(keep, !deleteBusy);
        row.addView(keep, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView delete = Ui.button(c, deleteBusy ? "Deleting…" : "Delete for good", Ui.Kind.DANGER, true, v -> deleteAccount(u, hasPassword));
        Ui.enable(delete, !deleteBusy);
        row.addView(delete, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        closeBox.addView(row, LoginScreen.matchWidth());
    }

    private void deleteAccount(AmyUser u, boolean hasPassword) {
        if (hasPassword && deletePassword.isEmpty()) {
            deleteError = "Please type your password to confirm.";
            paintClose(u);
            return;
        }
        deleteBusy = true;
        deleteError = null;
        paintClose(u);
        Activity activity = requireActivity();
        String typed = deletePassword;
        Work.action(this, () -> Session.deleteAccount(activity, typed), () -> {
            deleteBusy = false;
            Nav.go("home");
        }, problem -> {
            deleteBusy = false;
            deleteError = problem;
            paintClose(u);
        });
    }
}
