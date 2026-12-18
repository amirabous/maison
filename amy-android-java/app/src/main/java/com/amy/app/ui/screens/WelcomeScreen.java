package com.amy.app.ui.screens;

import android.content.Context;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.amy.app.data.Models.RegisterAtelier;
import com.amy.app.data.Models.RegisterDesigner;
import com.amy.app.data.Models.RegisterRequest;
import com.amy.app.data.Session;
import com.amy.app.data.Work;
import com.amy.app.ui.Nav;
import com.amy.app.ui.Screen;
import com.amy.app.ui.kit.Ui;

import java.util.Locale;

/** One last step: signed in to Firebase, but no Amy account yet. */
public class WelcomeScreen extends Screen {
    private String role = "client";
    private boolean terms = false;
    private boolean busy = false;

    private Ui.Field name, business, city;
    private TextView proNote, error, submit;

    @Override
    protected View build() {
        Context c = ctx();
        statusIcons(true);
        LinearLayout column = Ui.column(c, 0);
        column.addView(LoginScreen.authVisual(c, "salon", "One last", "step.", "Photograph — evening light on a linen sofa"));
        LinearLayout form = LoginScreen.formBody(c);
        form.addView(Ui.title(c, "Welcome", "to the house", 52, Ui.INK, true));
        form.addView(LoginScreen.rolePicker(c, role, r -> {
            role = r;
            paintRole();
        }));
        proNote = Ui.paragraph(c, "Professional accounts are reviewed by our team, usually within two working days. You may complete your profile in the meantime.");
        form.addView(proNote);
        String fbName = Session.firebaseName();
        name = Ui.field(c, "Full name", fbName == null ? "" : fbName, "", Ui.NAME);
        form.addView(name.view);
        business = Ui.field(c, "Studio name", "", "", Ui.TEXT);
        form.addView(business.view);
        city = Ui.field(c, "City", "", "", Ui.TEXT);
        form.addView(city.view);
        Ui.Check check = Ui.check(c, "I accept the terms of use and the privacy policy.", terms).onToggle(on -> terms = on);
        form.addView(check.view);
        error = Ui.error(c);
        form.addView(error);
        submit = Ui.height(Ui.button(c, "Create my account", v -> submit()), 58);
        form.addView(submit);
        TextView cancel = Ui.body(c, "Cancel and sign out", 14, Ui.INK);
        cancel.setGravity(Gravity.CENTER);
        cancel.setOnClickListener(v -> {
            Session.signOut();
            Nav.home();
        });
        form.addView(cancel, LoginScreen.matchWidth());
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

    private void submit() {
        if (name.trimmed().isEmpty()) {
            Ui.say(error, "Please enter your name");
            return;
        }
        if (!terms) {
            Ui.say(error, "Please accept the terms to continue");
            return;
        }
        RegisterRequest r = new RegisterRequest(name.trimmed(), role);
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
        setBusy(true);
        Ui.say(error, null);
        Work.run(this, () -> Session.register(r), user -> {
            setBusy(false);
            Nav.replace("pending".equals(user.status) ? "pending" : "account");
        }, message -> {
            setBusy(false);
            Ui.say(error, message);
        });
    }

    private void setBusy(boolean on) {
        busy = on;
        submit.setText((on ? "Creating your account…" : "Create my account").toUpperCase(Locale.ROOT));
        Ui.enable(submit, !on);
    }
}
