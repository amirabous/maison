package com.amy.app.ui.screens;

import android.content.Context;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.amy.app.data.Models.AmyUser;
import com.amy.app.data.Models.AtelierProfile;
import com.amy.app.data.Session;
import com.amy.app.data.Work;
import com.amy.app.ui.Nav;
import com.amy.app.ui.Parts;
import com.amy.app.ui.Screen;
import com.amy.app.ui.Shell;
import com.amy.app.ui.kit.Ui;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;

import static com.amy.app.ui.screens.AtelierDashScreen.atelierLinks;
import static com.amy.app.ui.screens.AtelierDashScreen.loadToPrepare;
import static com.amy.app.ui.screens.AtelierDashScreen.notice;

/** The atelier's storefront form (Kotlin: AtelierSpace.kt → AtelierProfileScreen). */
public class AtelierProfileScreen extends Screen {
    private static final String[][] RETURNS = {
            {"", "—"},
            {"14 days, in-stock pieces only", "14 days, in-stock pieces only"},
            {"30 days, all pieces", "30 days, all pieces"},
            {"No returns on made-to-order pieces", "No returns on made-to-order pieces"},
    };

    private boolean filled = false;
    private String shopName = "", founded = "", city = "", craftspeople = "", description = "", shipsTo = "", returns = "", leadTime = "";
    private int toPrepare = 0;
    private boolean busy = false;
    private Boolean messageOk;
    private String message;
    private boolean started = false;
    private Shell.Page page;

    @Override
    protected View build() {
        Context c = ctx();
        AmyUser user = Session.currentUser();
        if (!filled) {
            filled = true;
            AtelierProfile p = user == null ? null : user.atelierProfile;
            if (p != null) {
                shopName = p.shopName == null ? "" : p.shopName;
                founded = p.foundedYear == null ? "" : String.valueOf(p.foundedYear);
                city = p.city == null ? "" : p.city;
                craftspeople = p.craftspeople == null ? "" : String.valueOf(p.craftspeople);
                description = p.description == null ? "" : p.description;
                shipsTo = p.shipsTo == null ? "" : p.shipsTo;
                returns = p.returnsPolicy == null ? "" : p.returnsPolicy;
                leadTime = p.leadTime == null ? "" : p.leadTime;
            }
        }
        if (!started) {
            started = true;
            loadToPrepare(this, n -> {
                toPrepare = n;
                refresh();
            });
        }
        page = Shell.space(this, "Atelier", atelierLinks(toPrepare), "atelier/profile", false);

        LinearLayout head = Shell.block(c);
        head.addView(Ui.title(c, "Atelier", "profile", 40));
        LinearLayout buttons = Ui.row(c, 10);
        if (user != null) {
            String id = user.id;
            buttons.addView(Ui.button(c, "View storefront", Ui.Kind.GHOST, true, v -> Nav.go("ateliers/" + id)));
        }
        buttons.addView(saveButton(c));
        head.addView(buttons);
        if (message != null) head.addView(notice(c, messageOk != null && messageOk, message));
        page.content.addView(head);

        LinearLayout logo = Shell.block(c);
        LinearLayout logoForm = Ui.formSection(c, "Logo", "Shown on your atelier page, on each of your pieces, and in your space. Saved as soon as you choose it.");
        logoForm.addView(Parts.avatarEditor(this, "Your logo", "Your logo or a photo of the workshop. JPG, PNG or WebP, up to 8 MB.", false));
        logo.addView(logoForm);
        page.content.addView(logo);

        LinearLayout workshop = Shell.block(c);
        LinearLayout workshopForm = Ui.formSection(c, "The workshop", null);
        Ui.Field nameField = Ui.field(c, "Atelier name", shopName, null, Ui.TEXT).maxLength(100);
        nameField.error(nameError());
        nameField.onChange(() -> {
            shopName = nameField.text();
            nameField.error(nameError());
        });
        workshopForm.addView(nameField.view);
        Ui.Field foundedField = Ui.field(c, "Founded", founded, "2011", Ui.NUMBER).maxLength(4);
        foundedField.onChange(() -> founded = foundedField.text());
        workshopForm.addView(foundedField.view);
        Ui.Field cityField = Ui.field(c, "Workshop location", city, "Nabeul", Ui.TEXT);
        cityField.onChange(() -> city = cityField.text());
        workshopForm.addView(cityField.view);
        Ui.Field craftField = Ui.field(c, "Craftspeople", craftspeople, null, Ui.NUMBER);
        craftField.onChange(() -> craftspeople = craftField.text());
        workshopForm.addView(craftField.view);
        Ui.Field storyField = Ui.field(c, "Our story", description, null, Ui.TEXT, true, null).maxLength(2000);
        storyField.onChange(() -> description = storyField.text());
        workshopForm.addView(storyField.view);
        workshop.addView(workshopForm);
        page.content.addView(workshop);

        LinearLayout shipping = Shell.block(c);
        LinearLayout shippingForm = Ui.formSection(c, "Shipping & returns", "Shown on every product page.");
        Ui.Field shipsField = Ui.field(c, "Ships to", shipsTo, "All of Tunisia", Ui.TEXT);
        shipsField.onChange(() -> shipsTo = shipsField.text());
        shippingForm.addView(shipsField.view);
        shippingForm.addView(Ui.select(c, "Returns", RETURNS, returns, false).onPick(v -> returns = v).view);
        Ui.Field leadField = Ui.field(c, "Usual lead time", leadTime, "3 to 4 weeks", Ui.TEXT);
        leadField.onChange(() -> leadTime = leadField.text());
        shippingForm.addView(leadField.view);
        shipping.addView(shippingForm);
        page.content.addView(shipping);

        LinearLayout payouts = Shell.block(c);
        LinearLayout payoutsForm = Ui.formSection(c, "Payouts", "Paid every Monday for delivered orders.");
        payoutsForm.addView(Ui.muted(c, "Payments are simulated in this first version of Amy, so there is no bank account to fill in yet.", 13));
        payoutsForm.addView(saveButton(c));
        payouts.addView(payoutsForm);
        page.content.addView(payouts);
        return page.root;
    }

    private String nameError() {
        return !shopName.isEmpty() && shopName.trim().length() < 2 ? "At least 2 letters" : null;
    }

    private TextView saveButton(Context c) {
        TextView b = Ui.button(c, busy ? "Saving…" : "Save changes", Ui.Kind.SOLID, true, v -> save());
        Ui.enable(b, !busy);
        return b;
    }

    private void save() {
        if (shopName.trim().length() < 2 || !founded.matches("^(\\d{4})?$") || !craftspeople.matches("^\\d*$")) {
            setMessage(false, "Please check the name, the year (4 digits) and the number of craftspeople.");
            refresh();
            return;
        }
        Map<String, Object> profile = new LinkedHashMap<>();
        profile.put("shopName", shopName.trim());
        Integer year = toInt(founded);
        if (year != null) profile.put("foundedYear", year);
        profile.put("city", city.trim());
        Integer people = toInt(craftspeople);
        if (people != null) profile.put("craftspeople", people);
        profile.put("description", description.trim());
        profile.put("shipsTo", shipsTo.trim());
        profile.put("returnsPolicy", returns);
        profile.put("leadTime", leadTime.trim());
        Map<String, Object> change = new HashMap<>();
        change.put("atelierProfile", profile);
        busy = true;
        setMessage(null, null);
        refresh();
        Work.action(this, () -> Session.updateMe(change), () -> {
            setMessage(true, "Saved — your storefront is up to date.");
            busy = false;
            refresh();
        }, m -> {
            setMessage(false, m);
            busy = false;
            refresh();
        });
    }

    private static Integer toInt(String s) {
        try {
            return Integer.parseInt(s);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private void setMessage(Boolean ok, String text) {
        messageOk = ok;
        message = text;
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
