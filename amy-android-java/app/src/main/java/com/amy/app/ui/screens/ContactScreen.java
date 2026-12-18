package com.amy.app.ui.screens;

import android.content.Context;
import android.graphics.Color;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.amy.app.data.Models.AmyUser;
import com.amy.app.data.Models.ContactInput;
import com.amy.app.data.Net;
import com.amy.app.data.Session;
import com.amy.app.data.Work;
import com.amy.app.ui.Screen;
import com.amy.app.ui.Shell;
import com.amy.app.ui.kit.Ui;

import java.util.Locale;
import java.util.regex.Pattern;

/** Contact: a message to the Amy team (the website's /contact). No sign-in needed; if signed in, name and email are filled in. */
public class ContactScreen extends Screen {
    /** The same topics as the website and the API (contact.routes.ts). */
    private static final String[][] TOPICS = {
            {"order", "An order"},
            {"delivery", "Delivery"},
            {"returns", "A return"},
            {"designer", "Working with a designer"},
            {"atelier", "Selling as an atelier"},
            {"other", "Something else"},
    };

    private static final Pattern EMAIL = Pattern.compile("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$");

    private String name = "";
    private String email = "";
    private String topic = "order";
    private String orderNumber = "";
    private String message = "";
    private boolean tried = false;
    private boolean busy = false;
    private String error = null;
    private String sentTo = null;
    private boolean filled = false;

    private LinearLayout form;
    private Ui.Field nameField, emailField, messageField;
    private TextView errorLine, sendButton;

    @Override
    protected View build() {
        Context c = ctx();
        if (!filled) {
            filled = true;
            AmyUser me = Session.currentUser();
            name = me != null && me.name != null ? me.name : "";
            String mail = me != null ? me.email : Session.email();
            email = mail != null ? mail : "";
        }
        Shell.Page page = Shell.page(this, "contact", false, true);
        LinearLayout head = Ui.column(c, 14);
        head.setPadding(Ui.dp(c, Ui.GUTTER), Ui.dp(c, 40), Ui.dp(c, Ui.GUTTER), 0);
        head.addView(Ui.caps(c, "Help · Contact", Ui.TEXT_MUTED));
        head.addView(Ui.title(c, "Write", "to us", 48));
        head.addView(Ui.paragraph(c, "A question about a piece, an order or a delivery? The Amy team reads every message and answers within one working day."));
        page.content.addView(head, LoginScreen.matchWidth());

        form = Ui.column(c, 18);
        form.setPadding(Ui.dp(c, Ui.GUTTER), Ui.dp(c, 32), Ui.dp(c, Ui.GUTTER), 0);
        page.content.addView(form, LoginScreen.matchWidth());
        page.content.addView(Ui.spacer(c, 48));
        paint();
        return page.root;
    }

    private void paint() {
        Context c = getContext();
        if (c == null || form == null) return;
        form.removeAllViews();
        if (sentTo != null) {
            LinearLayout done = Ui.column(c, 12);
            done.setBackground(Ui.border(c, Ui.LINE, Color.TRANSPARENT));
            Ui.pad(done, 20);
            done.addView(Ui.title(c, "Thank you,", sentTo + ".", 30));
            done.addView(Ui.paragraph(c, "Your message has reached the Amy team. We answer by email within one working day."));
            TextView again = Ui.caps(c, "Write another message");
            Ui.pad(again, 0, 8, 0, 8);
            again.setOnClickListener(v -> {
                sentTo = null;
                message = "";
                orderNumber = "";
                tried = false;
                paint();
            });
            done.addView(again);
            form.addView(done, LoginScreen.matchWidth());
            return;
        }
        form.addView(Ui.muted(c, "For an order, add its number (AMY-…): you find it in your orders.", 13));
        nameField = Ui.field(c, "Your name", name, "", Ui.NAME).maxLength(100);
        nameField.onChange(() -> {
            name = nameField.text();
            validate();
        });
        form.addView(nameField.view);
        emailField = Ui.field(c, "Email", email, "", Ui.EMAIL).maxLength(200);
        emailField.onChange(() -> {
            email = emailField.text();
            validate();
        });
        form.addView(emailField.view);
        Ui.Select about = Ui.select(c, "About", TOPICS, topic, false).onPick(v -> topic = v);
        form.addView(about.view, LoginScreen.matchWidth());
        Ui.Field order = Ui.field(c, "Order number (optional)", orderNumber, "AMY-4F2A9C", Ui.TEXT).maxLength(30);
        order.onChange(() -> orderNumber = order.text());
        form.addView(order.view);
        messageField = Ui.field(c, "Message", message, "Tell us how we can help…", Ui.TEXT, true, null).maxLength(3000);
        messageField.onChange(() -> {
            message = messageField.text();
            validate();
        });
        form.addView(messageField.view);
        errorLine = Ui.error(c);
        Ui.say(errorLine, error);
        form.addView(errorLine);
        sendButton = Ui.button(c, busy ? "Sending…" : "Send the message", v -> send());
        Ui.enable(sendButton, !busy);
        form.addView(sendButton);
        validate();
    }

    private boolean nameOk() {
        return name.trim().length() >= 2;
    }

    private boolean emailOk() {
        return EMAIL.matcher(email.trim()).matches();
    }

    private boolean messageOk() {
        return message.trim().length() >= 10;
    }

    private void validate() {
        if (nameField == null) return;
        nameField.error(tried && !nameOk() ? "Please write your name" : null);
        emailField.error(tried && !emailOk() ? "Please write a valid email" : null);
        messageField.error(tried && !messageOk() ? "A few more words, please (10 characters at least)" : null);
    }

    private void setBusy(boolean on) {
        busy = on;
        sendButton.setText((on ? "Sending…" : "Send the message").toUpperCase(Locale.ROOT));
        Ui.enable(sendButton, !on);
    }

    private void send() {
        tried = true;
        validate();
        if (!nameOk() || !emailOk() || !messageOk()) return;
        setBusy(true);
        error = null;
        Ui.say(errorLine, null);
        ContactInput input = new ContactInput();
        input.name = name.trim();
        input.email = email.trim();
        input.topic = topic;
        input.orderNumber = orderNumber.trim().isEmpty() ? null : orderNumber.trim();
        input.message = message.trim();
        Work.action(this, () -> Net.get(Net.api().contact(input)), () -> {
            busy = false;
            sentTo = name.trim().split(" ")[0];
            paint();
        }, problem -> {
            setBusy(false);
            error = problem;
            Ui.say(errorLine, problem);
        });
    }
}
