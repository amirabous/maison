package com.amy.app.ui.screens;

import android.app.Activity;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.core.graphics.PathParser;

import com.amy.app.data.Models.AmyUser;
import com.amy.app.data.Session;
import com.amy.app.data.Session.AuthState;
import com.amy.app.data.Work;
import com.amy.app.ui.Nav;
import com.amy.app.ui.Screen;
import com.amy.app.ui.kit.Mood;
import com.amy.app.ui.kit.Ui;

import java.util.Locale;
import java.util.function.Consumer;
import java.util.regex.Pattern;

/**
 * Sign in (amy-web/src/app/features/auth). The shared pieces of the sign-in pages (the dark photo block,
 * the tabs, the Google button, the role picker, the password rules) live here as package-private helpers,
 * used by SignupScreen, WelcomeScreen and AccountScreen too.
 */
public class LoginScreen extends Screen {
    private boolean keep = true;
    private boolean tried = false;
    private boolean busy = false;

    private Ui.Field email, password;
    private TextView error, submit;
    private LinearLayout google;

    @Override
    protected View build() {
        Context c = ctx();
        statusIcons(true);
        LinearLayout column = Ui.column(c, 0);
        column.addView(authVisual(c, "walnut", "Welcome", "back.", "Photograph — library in walnut and brass"));
        LinearLayout form = formBody(c);
        form.addView(authTabs(c, "login"));
        form.addView(Ui.title(c, "Sign", "in", 60));

        email = Ui.field(c, "Email", "", "", Ui.EMAIL);
        email.onChange(this::validate);
        form.addView(email.view);
        password = Ui.field(c, "Password", "", "Your password", Ui.PASSWORD);
        password.onChange(this::validate);
        form.addView(password.view);

        LinearLayout keepRow = Ui.row(c, 0);
        Ui.Check check = Ui.check(c, "Keep me signed in", keep).onToggle(on -> keep = on);
        keepRow.addView(Ui.weight(check.view, 1f));
        TextView forgot = Ui.body(c, "Forgotten password?", 13, Ui.INK);
        forgot.setOnClickListener(v -> Nav.go("forgot-password"));
        keepRow.addView(forgot);
        form.addView(keepRow, matchWidth());

        error = Ui.error(c);
        form.addView(error);
        submit = Ui.height(Ui.button(c, "Sign in", v -> submit()), 58);
        form.addView(submit);
        form.addView(orLine(c));
        google = googleButton(c, "Continue with Google", v -> {
            Activity activity = requireActivity();
            run(() -> Session.signInWithGoogle(activity));
        });
        form.addView(google);
        form.addView(switchLine(c, "New to Amy? ", "Create an account", () -> Nav.replace("signup")));
        column.addView(form);
        return authColumn(c, column);
    }

    private void validate() {
        if (!tried) return;
        email.error(EMAIL.matcher(email.trimmed()).matches() ? null : "Please enter a valid email");
        password.error(password.text().isEmpty() ? "Please enter your password" : null);
    }

    private void submit() {
        tried = true;
        validate();
        if (!EMAIL.matcher(email.trimmed()).matches() || password.text().isEmpty()) return;
        String e = email.text(), p = password.text();
        run(() -> Session.signIn(e, p));
    }

    /** Runs a sign-in, then sends the person to the right page (like the website's login page). */
    private void run(Work.Action signIn) {
        setBusy(true);
        Ui.say(error, null);
        Work.action(this, signIn, () -> {
            setBusy(false);
            AuthState state = Session.currentState();
            if (state == AuthState.NEEDS_REGISTRATION) {
                Nav.replace("welcome");
            } else if (state == AuthState.READY) {
                AmyUser u = Session.currentUser();
                if (u != null && ("pending".equals(u.status) || "rejected".equals(u.status))) Nav.replace("pending");
                else Nav.home();
            } else {
                String problem = Session.problem().getValue();
                Ui.say(error, problem != null ? problem : "Something went wrong. Please try again.");
            }
        }, message -> {
            setBusy(false);
            Ui.say(error, message);
        });
    }

    private void setBusy(boolean on) {
        busy = on;
        submit.setText((on ? "Signing in…" : "Sign in").toUpperCase(Locale.ROOT));
        Ui.enable(submit, !on);
        googleEnabled(google, !on);
    }

    // ── Shared pieces of the sign-in pages ───────────────────────────────────────

    static final Pattern EMAIL = Pattern.compile("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$");

    static final String[] PASSWORD_RULES = {"10+ characters", "One number", "One capital letter"};

    static boolean passwordRule(int i, String v) {
        switch (i) {
            case 0: return v.length() >= 10;
            case 1:
                for (char ch : v.toCharArray()) if (Character.isDigit(ch)) return true;
                return false;
            default:
                for (char ch : v.toCharArray()) if (Character.isUpperCase(ch)) return true;
                return false;
        }
    }

    static boolean passwordOk(String v) {
        for (int i = 0; i < PASSWORD_RULES.length; i++) if (!passwordRule(i, v)) return false;
        return true;
    }

    static LinearLayout.LayoutParams matchWidth() {
        return new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
    }

    /** The whole sign-in page: a bone background that scrolls. */
    static ScrollView authColumn(Context c, LinearLayout column) {
        ScrollView scroll = new ScrollView(c);
        scroll.setBackgroundColor(Ui.BONE);
        scroll.setFillViewport(true);
        scroll.addView(column, new ScrollView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return scroll;
    }

    /** The form under the photo: page padding, 32 dp between blocks. */
    static LinearLayout formBody(Context c) {
        LinearLayout col = Ui.column(c, 32);
        col.setPadding(Ui.dp(c, Ui.GUTTER), Ui.dp(c, 48), Ui.dp(c, Ui.GUTTER), Ui.dp(c, 64) + Nav.navBar);
        col.setLayoutParams(matchWidth());
        return col;
    }

    /** The dark photo block on top of the sign-in pages, with AMY and a short sentence. */
    static FrameLayout authVisual(Context c, String mood, String plain, String italic, String credit) {
        FrameLayout box = new FrameLayout(c);
        box.setBackground(new Mood(mood));
        box.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(c, 420)));
        TextView amy = Ui.display(c, "AMY", 30, Ui.BONE);
        amy.setLetterSpacing(0.45f);
        amy.setOnClickListener(v -> Nav.home());
        FrameLayout.LayoutParams top = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP | Gravity.START);
        top.leftMargin = Ui.dp(c, Ui.GUTTER);
        top.topMargin = Nav.statusBar + Ui.dp(c, Ui.GUTTER + 40);
        box.addView(amy, top);
        LinearLayout bottom = Ui.column(c, 24);
        TextView title = Ui.display(c, Ui.withItalic(plain, italic, false), 40, Ui.BONE);
        title.setLineSpacing(0, 1.1f);
        bottom.addView(title);
        TextView caption = Ui.caps(c, credit, Ui.BONE_SOFT, 10);
        caption.setLetterSpacing(0.24f);
        bottom.addView(caption);
        FrameLayout.LayoutParams low = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM | Gravity.START);
        low.leftMargin = Ui.dp(c, Ui.GUTTER);
        low.rightMargin = Ui.dp(c, Ui.GUTTER);
        low.bottomMargin = Ui.dp(c, Ui.GUTTER + 36);
        box.addView(bottom, low);
        return box;
    }

    /** "Sign in · Join Amy" tabs. */
    static LinearLayout authTabs(Context c, String active) {
        LinearLayout row = Ui.row(c, 36);
        String[][] tabs = {{"login", "Sign in"}, {"signup", "Join Amy"}};
        for (String[] t : tabs) {
            boolean on = t[0].equals(active);
            TextView label = Ui.caps(c, t[1], on ? Ui.INK : Ui.TEXT_MUTED, 11);
            if (on) {
                label.setBackground(Ui.underline(c, Ui.INK, Color.TRANSPARENT));
                label.setPadding(0, 0, 0, Ui.dp(c, 10));
            }
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.topMargin = Ui.dp(c, 12);
            lp.bottomMargin = Ui.dp(c, 12);
            label.setOnClickListener(v -> {
                if (!on) Nav.replace(t[0]);
            });
            row.addView(label, lp);
        }
        return row;
    }

    /** "New to Amy? Create an account" (centered, the link underlined). */
    static LinearLayout switchLine(Context c, String text, String link, Runnable onClick) {
        LinearLayout row = Ui.row(c, 0);
        row.setGravity(Gravity.CENTER);
        row.addView(Ui.body(c, text, 14, Ui.TEXT_BODY));
        TextView l = Ui.body(c, link, 14, Ui.INK);
        l.setBackground(Ui.underline(c, Ui.INK, Color.TRANSPARENT));
        l.setOnClickListener(v -> onClick.run());
        row.addView(l);
        row.setLayoutParams(matchWidth());
        return row;
    }

    /** The thin "—— or ——" line between the two ways to sign in. */
    static LinearLayout orLine(Context c) {
        LinearLayout row = Ui.row(c, 16);
        View left = new View(c);
        left.setBackgroundColor(Ui.alpha(Ui.INK, 0.15f));
        row.addView(left, new LinearLayout.LayoutParams(0, Ui.dp(c, 1), 1f));
        row.addView(Ui.caps(c, "or", Ui.TEXT_MUTED));
        View right = new View(c);
        right.setBackgroundColor(Ui.alpha(Ui.INK, 0.15f));
        row.addView(right, new LinearLayout.LayoutParams(0, Ui.dp(c, 1), 1f));
        row.setLayoutParams(matchWidth());
        return row;
    }

    // ── "Continue with Google" (the website's google-button.ts) ──

    private static final String[] LOGO_PATHS = {
            "M24 9.5c3.5 0 6.6 1.2 9.1 3.6l6.8-6.8C35.8 2.4 30.3 0 24 0 14.6 0 6.6 5.4 2.7 13.3l7.9 6.1C12.5 13.6 17.8 9.5 24 9.5z",
            "M46.1 24.5c0-1.6-.1-3.1-.4-4.5H24v9h12.4c-.5 2.9-2.2 5.3-4.6 7l7.1 5.5c4.2-3.9 7.2-9.6 7.2-17z",
            "M10.6 28.6c-.5-1.4-.8-3-.8-4.6s.3-3.2.8-4.6l-7.9-6.1C1 16.6 0 20.2 0 24s1 7.4 2.7 10.7l7.9-6.1z",
            "M24 48c6.5 0 11.9-2.1 15.9-5.8l-7.1-5.5c-2 1.4-4.6 2.2-8.8 2.2-6.2 0-11.5-4.1-13.4-9.9l-7.9 6.1C6.6 42.6 14.6 48 24 48z",
    };
    private static final int[] LOGO_COLORS = {0xFFEA4335, 0xFF4285F4, 0xFFFBBC05, 0xFF34A853};

    private static View googleLogo(Context c) {
        Path[] paths = new Path[LOGO_PATHS.length];
        for (int i = 0; i < paths.length; i++) paths[i] = PathParser.createPathFromPathData(LOGO_PATHS[i]);
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        paint.setStyle(Paint.Style.FILL);
        View v = new View(c) {
            @Override
            protected void onDraw(Canvas canvas) {
                float k = getWidth() / 48f;
                canvas.save();
                canvas.scale(k, k);
                for (int i = 0; i < paths.length; i++) {
                    paint.setColor(LOGO_COLORS[i]);
                    canvas.drawPath(paths[i], paint);
                }
                canvas.restore();
            }
        };
        v.setLayoutParams(new LinearLayout.LayoutParams(Ui.dp(c, 16), Ui.dp(c, 16)));
        return v;
    }

    static LinearLayout googleButton(Context c, String label, View.OnClickListener onClick) {
        LinearLayout row = Ui.row(c, 12);
        row.setGravity(Gravity.CENTER);
        row.addView(googleLogo(c));
        TextView text = Ui.caps(c, label, Ui.INK, 11);
        text.setLetterSpacing(0.32f);
        row.addView(text);
        row.setOnClickListener(onClick);
        row.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(c, 58)));
        googleEnabled(row, true);
        return row;
    }

    static void googleEnabled(LinearLayout button, boolean enabled) {
        Context c = button.getContext();
        float a = enabled ? 1f : 0.4f;
        button.setEnabled(enabled);
        button.setClickable(enabled);
        button.setBackground(Ui.border(c, Ui.alpha(Ui.INK, a), Color.TRANSPARENT));
        ((TextView) button.getChildAt(1)).setTextColor(Ui.alpha(Ui.INK, a));
    }

    // ── The role picker of Join and One last step ──

    static final String[][] ROLES = {
            {"client", "I", "Client", "Plan projects, compose moodboards, acquire pieces and book designers."},
            {"designer", "II", "Interior designer", "Present your work and receive consultation requests."},
            {"atelier", "III", "Atelier or brand", "Show your collection and fulfil orders from Amy clients."},
    };

    /** "I am joining as": three rows with a round dot. Repaints itself when a role is chosen. */
    static LinearLayout rolePicker(Context c, String role, Consumer<String> onRole) {
        LinearLayout col = Ui.column(c, 0);
        col.setLayoutParams(matchWidth());
        paintRoles(c, col, role, onRole);
        return col;
    }

    private static void paintRoles(Context c, LinearLayout col, String role, Consumer<String> onRole) {
        col.removeAllViews();
        TextView head = Ui.caps(c, "I am joining as", Ui.TEXT_MUTED);
        head.setPadding(0, 0, 0, Ui.dp(c, 16));
        col.addView(head);
        for (String[] r : ROLES) {
            boolean on = r[0].equals(role);
            LinearLayout row = Ui.row(c, 20);
            row.setGravity(Gravity.TOP);
            row.setBackground(Ui.overline(c, Ui.LINE, Color.TRANSPARENT));
            row.setPadding(0, Ui.dp(c, 20), 0, Ui.dp(c, 20));
            View dot = new View(c);
            GradientDrawable circle = new GradientDrawable();
            circle.setShape(GradientDrawable.OVAL);
            circle.setColor(on ? Ui.INK : Ui.BONE);
            circle.setStroke(Ui.dp(c, 1), Ui.INK);
            dot.setBackground(circle);
            LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(Ui.dp(c, 14), Ui.dp(c, 14));
            dlp.topMargin = Ui.dp(c, 8);
            row.addView(dot, dlp);
            TextView n = Ui.displayItalic(c, r[1], 18, Ui.TEXT_MUTED);
            row.addView(n, new LinearLayout.LayoutParams(Ui.dp(c, 24), ViewGroup.LayoutParams.WRAP_CONTENT));
            LinearLayout text = Ui.column(c, 6);
            text.addView(Ui.display(c, r[2], 26, on ? Ui.INK : Ui.TEXT_BODY));
            TextView about = Ui.body(c, r[3], 13, Ui.TEXT_BODY);
            about.setLineSpacing(0, 1.6f);
            text.addView(about);
            row.addView(text, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            row.setOnClickListener(v -> {
                paintRoles(c, col, r[0], onRole);
                onRole.accept(r[0]);
            });
            col.addView(row, matchWidth());
        }
    }
}
