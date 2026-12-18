package com.amy.app.ui.screens;

import android.content.Context;
import android.graphics.Color;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import com.amy.app.data.Models.AmyUser;
import com.amy.app.data.Models.CartLine;
import com.amy.app.data.Models.CartView;
import com.amy.app.data.Models.CheckoutRequest;
import com.amy.app.data.Models.Order;
import com.amy.app.data.Models.Product;
import com.amy.app.data.Models.Quantity;
import com.amy.app.data.Models.ShippingAddress;
import com.amy.app.data.Net;
import com.amy.app.data.Session;
import com.amy.app.data.Work;
import com.amy.app.ui.Nav;
import com.amy.app.ui.Screen;
import com.amy.app.ui.Shell;
import com.amy.app.ui.kit.Fmt;
import com.amy.app.ui.kit.Mood;
import com.amy.app.ui.kit.PhotoView;
import com.amy.app.ui.kit.Ui;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** The bag, with the delivery form and the test payment (amy-web features/cart). */
public class CartScreen extends Screen {
    private static final List<String> COUNTRIES = Arrays.asList("Tunisia", "Algeria", "Morocco", "Libya", "France", "Italy");

    private CartView cart;
    private String lineBusy;
    private boolean placing = false;
    private String orderError;
    private boolean decline = false;
    private boolean tried = false;

    private boolean filled = false;
    private String first = "", last = "", line1 = "", postal = "", city = "", country = "Tunisia", phone = "", line2 = "";

    private LinearLayout steps;
    private LinearLayout area;
    private LinearLayout bagBox;
    private TextView errorLine;
    private TextView placeButton;
    private Ui.Field firstField, line1Field, cityField, phoneField;

    /** What checkout gave back: the order, or the problem and its code. */
    private static final class Outcome {
        final Order order;
        final String message, code;

        Outcome(Order order, String message, String code) {
            this.order = order;
            this.message = message;
            this.code = code;
        }
    }

    @Override
    protected View build() {
        Context c = ctx();
        if (!filled) {
            filled = true;
            AmyUser user = Session.currentUser();
            String[] names = (user == null || user.name == null ? "" : user.name).split(" ", 2);
            first = names.length > 0 ? names[0] : "";
            last = names.length > 1 ? names[1] : "";
            phone = user == null || user.phone == null ? "" : user.phone;
        }
        Shell.Page page = Shell.bare(this, "Continue browsing", false, false, () -> Nav.go("shop"), null);
        ScrollView scroll = new ScrollView(c);
        LinearLayout column = Ui.column(c, 0);
        scroll.addView(column, new ScrollView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        page.body.addView(scroll, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        steps = Ui.row(c, 20);
        steps.setBackground(Ui.underline(c, Ui.LINE, Color.TRANSPARENT));
        Ui.gutter(steps, 14, 14);
        column.addView(steps, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        area = Ui.column(c, 0);
        column.addView(area, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        paintSteps();
        if (cart == null) reload();
        else paint();
        return page.root;
    }

    private void reload() {
        cart = null;
        paintSteps();
        load(area, () -> {
            CartView v = Net.get(Net.api().cart());
            Session.setCart(v);
            return v;
        }, v -> {
            cart = v;
            paint();
        });
    }

    private void paintSteps() {
        Context c = ctx();
        steps.removeAllViews();
        int count = cart == null ? 0 : cart.count();
        steps.addView(Ui.caps(c, "I · Bag", count == 0 ? Ui.INK : Ui.TEXT_MUTED, 9));
        steps.addView(Ui.caps(c, "II · Delivery", count > 0 ? Ui.INK : Ui.TEXT_MUTED, 9));
        steps.addView(Ui.caps(c, "III · Confirmation", Ui.TEXT_MUTED, 9));
    }

    private void paint() {
        if (getContext() == null || area == null) return;
        Context c = ctx();
        paintSteps();
        area.removeAllViews();
        if (cart.items == null || cart.items.isEmpty()) {
            LinearLayout empty = Ui.gutter(Ui.column(c, 24), 72, 72);
            empty.addView(Ui.title(c, "Your bag is", "empty", 44));
            empty.addView(Ui.paragraph(c, "Pieces you add from the collections wait for you here."));
            empty.addView(Ui.button(c, "Explore the collections", v -> Nav.go("shop")));
            area.addView(empty);
            return;
        }

        LinearLayout main = Ui.gutter(Ui.column(c, 28), 40, 40);
        main.addView(Ui.title(c, "Your", "bag", 52));
        bagBox = Ui.column(c, 28);
        main.addView(bagBox);
        paintBag();

        TextView delivery = Ui.display(c, "Delivery", 36);
        delivery.setPadding(0, Ui.dp(c, 24), 0, 0);
        main.addView(delivery);

        LinearLayout names = Ui.row(c, 16);
        names.setGravity(Gravity.TOP);
        firstField = Ui.field(c, "First name", first, null, Ui.NAME).onChange(() -> {
            first = firstField.text();
            checkFields();
        });
        Ui.Field lastField = Ui.field(c, "Last name", last, null, Ui.NAME);
        lastField.onChange(() -> last = lastField.text());
        names.addView(firstField.view, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        names.addView(lastField.view, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        main.addView(names);

        line1Field = Ui.field(c, "Address", line1, null, Ui.TEXT).onChange(() -> {
            line1 = line1Field.text();
            checkFields();
        });
        main.addView(line1Field.view);

        LinearLayout town = Ui.row(c, 16);
        town.setGravity(Gravity.TOP);
        Ui.Field postalField = Ui.field(c, "Postal code", postal, null, Ui.NUMBER);
        postalField.onChange(() -> postal = postalField.text());
        cityField = Ui.field(c, "City", city, null, Ui.NAME).onChange(() -> {
            city = cityField.text();
            checkFields();
        });
        town.addView(postalField.view, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        town.addView(cityField.view, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        main.addView(town);

        Ui.Select countrySelect = Ui.select(c, "Country", Ui.pairs(COUNTRIES), country, false);
        countrySelect.onPick(v -> country = v);
        main.addView(countrySelect.view);

        phoneField = Ui.field(c, "Phone", phone, "For the delivery team", Ui.PHONE).onChange(() -> {
            phone = phoneField.text();
            checkFields();
        });
        main.addView(phoneField.view);

        Ui.Field notesField = Ui.field(c, "Notes for the delivery team", line2, "Floor, lift, access code", Ui.TEXT);
        notesField.onChange(() -> line2 = notesField.text());
        main.addView(notesField.view);
        checkFields();
        area.addView(main);

        area.addView(summary(c), new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
    }

    /** The red lines under the required fields (only after a first try). */
    private void checkFields() {
        if (firstField == null) return;
        firstField.error(tried && first.trim().isEmpty() ? "Required" : null);
        line1Field.error(tried && line1.trim().isEmpty() ? "Please enter the street and number" : null);
        cityField.error(tried && city.trim().isEmpty() ? "Please enter the city" : null);
        phoneField.error(tried && phone.trim().isEmpty() ? "Required for the delivery" : null);
    }

    private void paintBag() {
        if (bagBox == null || cart == null) return;
        Context c = ctx();
        bagBox.removeAllViews();
        Map<String, List<CartLine>> groups = new LinkedHashMap<>();
        for (CartLine line : cart.items) {
            String vendor = line.product != null && line.product.atelier != null ? line.product.atelier.shopName() : "Amy";
            groups.computeIfAbsent(vendor, k -> new ArrayList<>()).add(line);
        }
        for (Map.Entry<String, List<CartLine>> group : groups.entrySet()) {
            LinearLayout box = Ui.column(c, 0);
            box.setBackground(Ui.border(c, Ui.LINE, Color.TRANSPARENT));
            box.setPadding(Ui.dp(c, 1), Ui.dp(c, 1), Ui.dp(c, 1), Ui.dp(c, 1));
            LinearLayout head = Ui.row(c, 8);
            head.setBackground(Ui.underline(c, Ui.LINE, Ui.PAPER));
            Ui.pad(head, 16);
            head.addView(Ui.caps(c, "Shipped by " + group.getKey(), Ui.TEXT_MUTED, 9), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            head.addView(Ui.muted(c, "Prepared by the atelier", 12));
            box.addView(head, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            for (CartLine line : group.getValue()) {
                box.addView(bagLine(c, line, lineBusy != null), new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            }
            bagBox.addView(box, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        }
    }

    private View bagLine(Context c, CartLine line, boolean busy) {
        Product p = line.product;
        LinearLayout r = Ui.row(c, 16);
        r.setGravity(Gravity.TOP);
        r.setBackground(Ui.overline(c, Ui.LINE, Color.TRANSPARENT));
        Ui.pad(r, 16);
        if (p == null) {
            LinearLayout col = Ui.column(c, 8);
            col.addView(Ui.display(c, "A piece that is no longer sold", 20));
            TextView remove = Ui.caps(c, "Remove", Ui.INK);
            Ui.pad(remove, 0, 6, 0, 6);
            remove.setOnClickListener(v -> setQuantity(line, 0));
            col.addView(Ui.wrap(remove));
            r.addView(col);
            return r;
        }
        PhotoView photo = new PhotoView(c).mood(Mood.moodFor(p.id, p.color)).url(p.firstPhoto());
        r.addView(photo, new LinearLayout.LayoutParams(Ui.dp(c, 96), Ui.dp(c, 120)));
        LinearLayout col = Ui.column(c, 6);
        TextView name = Ui.display(c, p.name, 22);
        name.setOnClickListener(v -> Nav.go("shop/" + p.id));
        col.addView(name);
        List<String> facts = new ArrayList<>();
        if (p.material != null) facts.add(p.material);
        if (p.color != null) facts.add(p.color);
        String joined = String.join(" · ", facts);
        if (!joined.isEmpty()) col.addView(Ui.muted(c, joined, 13));
        if ("unavailable".equals(line.problem)) {
            col.addView(Ui.body(c, "No longer available — please remove it.", 14, Ui.DANGER));
        } else if ("not_enough_stock".equals(line.problem)) {
            col.addView(Ui.body(c, "Only " + p.stock + " left — lower the quantity.", 14, Ui.DANGER));
        } else {
            col.addView(Ui.muted(c, p.stock <= 3 ? "Only " + p.stock + " left" : "In stock", 12));
        }

        LinearLayout qtyRow = Ui.row(c, 0);
        LinearLayout stepper = Ui.row(c, 0);
        stepper.setBackground(Ui.border(c, Ui.LINE, Color.TRANSPARENT));
        TextView minus = Ui.body(c, "−", 16, Ui.INK);
        Ui.pad(minus, 12, 6, 12, 6);
        boolean canLess = !busy && line.quantity > 1;
        minus.setEnabled(canLess);
        if (canLess) minus.setOnClickListener(v -> setQuantity(line, line.quantity - 1));
        TextView qty = Ui.body(c, String.valueOf(line.quantity), 16, Ui.INK);
        Ui.pad(qty, 6, 0, 6, 0);
        TextView plus = Ui.body(c, "+", 16, Ui.INK);
        Ui.pad(plus, 12, 6, 12, 6);
        boolean canMore = !busy && line.quantity < p.stock;
        plus.setEnabled(canMore);
        if (canMore) plus.setOnClickListener(v -> setQuantity(line, line.quantity + 1));
        stepper.addView(minus);
        stepper.addView(qty);
        stepper.addView(plus);
        qtyRow.addView(stepper);
        qtyRow.addView(Ui.grow(c));
        TextView remove = Ui.caps(c, "Remove", Ui.TEXT_MUTED);
        Ui.pad(remove, 6);
        if (!busy) remove.setOnClickListener(v -> setQuantity(line, 0));
        qtyRow.addView(remove);
        col.addView(qtyRow, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        col.addView(Ui.display(c, Fmt.price(line.lineTotalCents, p.currency), 20));
        if (line.quantity > 1) col.addView(Ui.muted(c, Fmt.price(p.priceCents, p.currency) + " each", 12));
        r.addView(col, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        return r;
    }

    /** The dark summary with the test payment and the "Place order" button. */
    private View summary(Context c) {
        LinearLayout col = Ui.column(c, 18);
        col.setBackgroundColor(Ui.NIGHT);
        col.setPadding(Ui.dp(c, Ui.GUTTER), Ui.dp(c, 48), Ui.dp(c, Ui.GUTTER), Ui.dp(c, 48) + Nav.navBar);
        col.addView(Ui.caps(c, "Summary", Ui.BONE_SOFT));
        int count = cart.count();
        col.addView(summaryRow(c, count + " " + (count == 1 ? "piece" : "pieces"), Fmt.price(cart.totalCents, cart.currency)));
        col.addView(summaryRow(c, "Delivery", "Included"));

        LinearLayout total = Ui.row(c, 8);
        total.setBackground(Ui.overline(c, Ui.BONE_FAINT, Color.TRANSPARENT));
        total.setPadding(0, Ui.dp(c, 18), 0, 0);
        total.addView(Ui.caps(c, "Total", Ui.BONE_SOFT), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        total.addView(Ui.display(c, Fmt.price(cart.totalCents, cart.currency), 32, Ui.BONE));
        col.addView(total, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        LinearLayout pay = Ui.column(c, 10);
        pay.setBackground(Ui.border(c, Ui.BONE_FAINT, Color.TRANSPARENT));
        Ui.pad(pay, 18);
        pay.addView(Ui.caps(c, "Payment — test mode", Ui.BONE_SOFT));
        TextView explain = Ui.body(c, "No card is charged in this version. Placing the order confirms it so the ateliers can begin.", 13, Ui.alpha(Ui.BONE, 0.75f));
        explain.setLineSpacing(0, 1.6f);
        pay.addView(explain);
        LinearLayout toggle = Ui.row(c, 10);
        View box = new View(c);
        box.setBackground(Ui.border(c, Ui.BONE, decline ? Ui.BONE : Ui.NIGHT));
        toggle.addView(box, new LinearLayout.LayoutParams(Ui.dp(c, 14), Ui.dp(c, 14)));
        toggle.addView(Ui.body(c, "Pretend the card is declined (to test)", 13, Ui.BONE));
        toggle.setOnClickListener(v -> {
            decline = !decline;
            box.setBackground(Ui.border(c, Ui.BONE, decline ? Ui.BONE : Ui.NIGHT));
        });
        pay.addView(Ui.wrap(toggle));
        col.addView(pay, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        errorLine = Ui.body(c, "", 14, Ui.ADMIN_GOLD);
        Ui.say(errorLine, orderError);
        col.addView(errorLine);

        placeButton = Ui.button(c, placing ? "Placing your order…" : "Place order", Ui.Kind.LIGHT, false, v -> placeOrder());
        placeButton.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(c, 58)));
        Ui.enable(placeButton, !placing && cart.canCheckout);
        col.addView(placeButton);

        TextView note = Ui.body(c, "Prices are confirmed again when you place the order. Each atelier ships its own pieces; you can follow them in your orders.", 12, Ui.BONE_SOFT);
        note.setLineSpacing(0, 1.55f);
        col.addView(note);
        return col;
    }

    private static View summaryRow(Context c, String left, String right) {
        LinearLayout r = Ui.row(c, 8);
        r.addView(Ui.body(c, left, 14, Ui.alpha(Ui.BONE, 0.8f)), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        r.addView(Ui.body(c, right, 14, Ui.BONE));
        r.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return r;
    }

    private void showError(String message) {
        orderError = message;
        if (errorLine != null) Ui.say(errorLine, message);
    }

    private void setQuantity(CartLine line, int quantity) {
        lineBusy = line.productId;
        showError(null);
        paintBag();
        Work.run(this, () -> {
            CartView v = quantity <= 0
                    ? Net.get(Net.api().removeFromCart(line.productId))
                    : Net.get(Net.api().setQuantity(line.productId, new Quantity(quantity)));
            Session.setCart(v);
            return v;
        }, v -> {
            lineBusy = null;
            cart = v;
            paint();
        }, message -> {
            lineBusy = null;
            paintBag();
            showError(message);
        });
    }

    private void placeOrder() {
        tried = true;
        checkFields();
        if (first.trim().isEmpty() || line1.trim().isEmpty() || city.trim().isEmpty() || phone.trim().isEmpty()) {
            showError("Please complete the delivery details.");
            return;
        }
        placing = true;
        showError(null);
        paintButton();
        ShippingAddress a = new ShippingAddress();
        a.fullName = (first + " " + last).trim();
        a.phone = phone.trim();
        a.line1 = line1.trim();
        a.line2 = line2.trim().isEmpty() ? null : line2.trim();
        a.city = city.trim();
        a.postalCode = postal.trim().isEmpty() ? null : postal.trim();
        a.country = country;
        CheckoutRequest request = new CheckoutRequest(a);
        request.simulatePayment = decline ? "failure" : "success";
        Work.run(this, () -> {
            try {
                return new Outcome(Net.get(Net.api().checkout(request)), null, null);
            } catch (Exception e) {
                String code = Net.code(e);
                return new Outcome(null, Net.message(e), code);
            }
        }, out -> {
            placing = false;
            if (out.order != null) {
                Session.clearCart();
                Nav.replace("orders/" + out.order.id + "/confirmed");
                return;
            }
            paintButton();
            if ("PAYMENT_FAILED".equals(out.code)) {
                showError("The payment was declined (test mode). Nothing was charged and your bag is kept.");
            } else {
                showError(out.message);
                if ("CART_PROBLEM".equals(out.code) || "CONFLICT".equals(out.code)) {
                    String keep = out.message;
                    reloadKeeping(keep);
                }
            }
        }, message -> {
            placing = false;
            paintButton();
            showError(message);
        });
    }

    /** Reloads the bag after a stock problem, keeping the message on show. */
    private void reloadKeeping(String message) {
        load(area, () -> {
            CartView v = Net.get(Net.api().cart());
            Session.setCart(v);
            return v;
        }, v -> {
            cart = v;
            orderError = message;
            paint();
        });
    }

    private void paintButton() {
        if (placeButton == null || cart == null) return;
        placeButton.setText((placing ? "Placing your order…" : "Place order").toUpperCase(java.util.Locale.ROOT));
        Ui.enable(placeButton, !placing && cart.canCheckout);
    }
}
