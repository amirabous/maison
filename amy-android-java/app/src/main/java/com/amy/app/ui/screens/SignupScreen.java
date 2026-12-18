package com.amy.app.ui.screens;

import android.app.Activity;
import android.content.Context;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.amy.app.data.Models.AmyUser;
import com.amy.app.data.Models.RegisterAtelier;
import com.amy.app.data.Models.RegisterDesigner;
import com.amy.app.data.Models.RegisterRequest;
import com.amy.app.data.Session;
import com.amy.app.data.Work;
import com.amy.app.ui.Nav;
import com.amy.app.ui.Screen;
import com.amy.app.ui.kit.Ui;

import java.util.Locale;

/** Join Amy (signup?role=designer). */
public class SignupScreen extends Screen {
    private String role;
    private boolean terms = false;
    private boolean tried = false;
    private boolean busy = false;

    private Ui.Field first, last, email, password, business, city;
    private TextView proNote, error, termsError, submit;
    private LinearLayout rules, google;

    @Override
    protected View build() {
        Context c = ctx();
        String start = query("role");
        role = "designer".equals(start) || "atelier".equals(start) || "client".equals(start) ? start : "client";
        statusIcons(true);

        LinearLayout column = Ui.column(c, 0);
        column.addView(LoginScreen.authVisual(c, "salon", "A home designed slowly,", "with the people who make it.", "Photograph — evening light on a linen sofa"));
        LinearLayout form = LoginScreen.formBody(c);
        form.addView(LoginScreen.authTabs(c, "signup"));
        form.addView(Ui.title(c, "Welcome", "to the house", 52, Ui.INK, true));
        form.addView(LoginScreen.rolePicker(c, role, r -> {
            role = r;
            paintRole();
        }));
        proNote = Ui.paragraph(c, "Professional accounts are reviewed by our team, usually within two working days. You may complete your profile in the meantime.");
        form.addView(proNote);

        first = Ui.field(c, "First name", "", "", Ui.NAME);
        first.onChange(this::validate);
        form.addView(first.view);
        last = Ui.field(c, "Last name", "", "", Ui.NAME);
        form.addView(last.view);
        email = Ui.field(c, "Email", "", "", Ui.EMAIL);
        email.onChange(this::validate);
        form.addView(email.view);
        password = Ui.field(c, "Password", "", "At least 10 characters", Ui.PASSWORD);
        password.onChange(this::paintRules);
        form.addView(password.view);
        business = Ui.field(c, "Studio name", "", "", Ui.TEXT);
        form.addView(business.view);
        city = Ui.field(c, "City", "", "", Ui.TEXT);
        form.addView(city.view);

        rules = Ui.column(c, 6);
        form.addView(rules);
        paintRules();

        LinearLayout termsBox = Ui.column(c, 0);
        Ui.Check check = Ui.check(c, "I accept the terms of use and the privacy policy.", terms).onToggle(on -> {
            terms = on;
            validate();
        });
        termsBox.addView(check.view);
        termsError = Ui.error(c);
        termsBox.addView(termsError);
        form.addView(termsBox);

        error = Ui.error(c);
        form.addView(error);
        submit = Ui.height(Ui.button(c, "Create my account", v -> submit()), 58);
        form.addView(submit);
        form.addView(LoginScreen.orLine(c));
        google = LoginScreen.googleButton(c, "Join with Google", v -> google());
        form.addView(google);
        form.addView(LoginScreen.switchLine(c, "Already a member? ", "Sign in", () -> Nav.replace("login")));
        column.addView(form);
        paintRole();
        return LoginScreen.authColumn(c, column);
    }

    private void paintRole() {
        boolean pro = !"client".equals(role);
        Ui.show(proNote, pro);
        Ui.show(business.view, pro);
        Ui.show(city.view, pro);
        ((TextView) business.view.getChildAt(0)).setText(("designer".equals(role) ? "Studio name" : "Atelier or brand name").toUpperCase(Locale.ROOT));
    }

    private void paintRules() {
        Context c = getContext();
        if (c == null) return;
        rules.removeAllViews();
        String p = password.text();
        for (int i = 0; i < LoginScreen.PASSWORD_RULES.length; i++) {
            boolean ok = LoginScreen.passwordRule(i, p);
            rules.addView(Ui.body(c, (ok ? "✓ " : "") + LoginScreen.PASSWORD_RULES[i], 13, ok ? Ui.SUCCESS : Ui.TEXT_MUTED));
        }
    }

    private void validate() {
        if (!tried) return;
        first.error(first.trimmed().isEmpty() ? "Please enter your first name" : null);
        email.error(LoginScreen.EMAIL.matcher(email.trimmed()).matches() ? null : "Please enter a valid email");
        Ui.say(termsError, terms ? null : "Please accept the terms to continue");
    }

    private String fullName() {
        String a = first.trimmed(), b = last.trimmed();
        if (a.isEmpty()) return b;
        if (b.isEmpty()) return a;
        return a + " " + b;
    }

    private RegisterRequest request(String name) {
        RegisterRequest r = new RegisterRequest(name, role);
        String biz = business.text().trim().isEmpty() ? null : business.text();
        String town = city.text().trim().isEmpty() ? null : city.text();
        if ("designer".equals(role)) {
            RegisterDesigner d = new RegisterDesigner();
            d.studioName = biz;
            d.city = town;
            r.designerProfile = d;
        } else if ("atelier".equals(role)) {
            RegisterAtelier a = new RegisterAtelier();
            a.shopName = biz;
            a.city = town;
            r.atelierProfile = a;
        }
        return r;
    }

    /** Creates the account, then: designers and ateliers wait for approval; clients go straight in. */
    private void run(Work.Job<AmyUser> signUp) {
        setBusy(true);
        Ui.say(error, null);
        Work.run(this, signUp, user -> {
            setBusy(false);
            Nav.replace("pending".equals(user.status) ? "pending" : "account");
        }, message -> {
            setBusy(false);
            Ui.say(error, message);
        });
    }

    /** Google: only the role, terms and (optional) studio/city are needed; Google gives the name and email. */
    private void google() {
        if (!terms) {
            tried = true;
            validate();
            Ui.say(error, "Please accept the terms first.");
            return;
        }
        RegisterRequest r = request(fullName());
        Activity activity = requireActivity();
        run(() -> Session.signUpWithGoogle(activity, r));
    }

    private void submit() {
        tried = true;
        validate();
        boolean passwordOk = LoginScreen.passwordOk(password.text());
        if (first.trimmed().isEmpty() || !LoginScreen.EMAIL.matcher(email.trimmed()).matches() || !passwordOk || !terms) {
            if (!passwordOk) Ui.say(error, "Your password needs 10+ characters, one number and one capital letter.");
            return;
        }
        RegisterRequest r = request(fullName());
        String e = email.text(), p = password.text();
        run(() -> Session.signUp(e, p, r));
    }

    private void setBusy(boolean on) {
        busy = on;
        submit.setText((on ? "Creating your account…" : "Create my account").toUpperCase(Locale.ROOT));
        Ui.enable(submit, !on);
        LoginScreen.googleEnabled(google, !on);
    }
}
