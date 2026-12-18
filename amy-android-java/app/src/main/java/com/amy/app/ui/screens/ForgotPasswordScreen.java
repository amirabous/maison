package com.amy.app.ui.screens;

import android.content.Context;
import android.graphics.Color;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.amy.app.data.Session;
import com.amy.app.data.Work;
import com.amy.app.ui.Nav;
import com.amy.app.ui.Screen;
import com.amy.app.ui.kit.Ui;

import java.util.Locale;

/** Forgotten password: Firebase sends the reset link. */
public class ForgotPasswordScreen extends Screen {
    private boolean sending = false;
    private boolean sent = false;

    private Ui.Field email;
    private TextView success, error, submit;

    @Override
    protected View build() {
        Context c = ctx();
        LinearLayout column = Ui.column(c, 0);

        View status = new View(c);
        column.addView(status, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Nav.statusBar));
        FrameLayout bar = new FrameLayout(c);
        Ui.gutter(bar, 0, 0);
        bar.setBackground(Ui.underline(c, Ui.LINE, Color.TRANSPARENT));
        TextView back = Ui.caps(c, "← Back to sign in", Ui.INK);
        Ui.pad(back, 0, 12, 0, 12);
        back.setOnClickListener(v -> Nav.back());
        bar.addView(back, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER_VERTICAL | Gravity.START));
        TextView amy = Ui.display(c, "AMY", 24, Ui.INK);
        amy.setLetterSpacing(0.45f);
        bar.addView(amy, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER));
        column.addView(bar, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(c, 72)));

        LinearLayout body = Ui.column(c, 28);
        body.setPadding(Ui.dp(c, Ui.GUTTER), Ui.dp(c, 56), Ui.dp(c, Ui.GUTTER), Ui.dp(c, 56) + Nav.navBar);
        body.addView(Ui.caps(c, "Step 1 of 2", Ui.TEXT_MUTED));
        body.addView(Ui.title(c, "Forgotten", "password", 52, Ui.INK, true));
        body.addView(Ui.paragraph(c, "Enter the email of your account. We will send a link to choose a new password."));
        email = Ui.field(c, "Email", "", "", Ui.EMAIL);
        body.addView(email.view);
        success = Ui.success(c);
        body.addView(success);
        error = Ui.error(c);
        body.addView(error);
        submit = Ui.height(Ui.button(c, "Send the link", v -> send()), 58);
        body.addView(submit);

        LinearLayout step2 = Ui.column(c, 14);
        step2.setBackground(Ui.border(c, Ui.LINE, Color.TRANSPARENT));
        Ui.pad(step2, 24);
        step2.addView(Ui.caps(c, "Step 2 of 2 — from the email link", Ui.TEXT_MUTED));
        step2.addView(Ui.title(c, "A new", "password", 30));
        step2.addView(Ui.muted(c, "Open the link in the email to choose your new password, then come back and sign in.", 13));
        body.addView(step2, LoginScreen.matchWidth());
        column.addView(body, LoginScreen.matchWidth());
        paint();
        return LoginScreen.authColumn(c, column);
    }

    private void send() {
        if (!LoginScreen.EMAIL.matcher(email.trimmed()).matches()) {
            Ui.say(error, "Please enter a valid email");
            return;
        }
        sending = true;
        Ui.say(error, null);
        paint();
        String address = email.text();
        Work.action(this, () -> Session.sendPasswordReset(address), () -> {
            sending = false;
            sent = true;
            paint();
        }, message -> {
            sending = false;
            Ui.say(error, message);
            paint();
        });
    }

    private void paint() {
        Ui.say(success, sent ? "If an account exists for this email, the link is on its way. Check your inbox (and spam folder)." : null);
        submit.setText((sending ? "Sending…" : sent ? "Send it again" : "Send the link").toUpperCase(Locale.ROOT));
        Ui.enable(submit, !sending);
    }
}
