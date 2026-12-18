package com.amy.app.ui.screens;

import android.content.Context;
import android.net.Uri;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.amy.app.data.Models.DiaryInput;
import com.amy.app.data.Models.ItemUpdate;
import com.amy.app.data.Models.OrderItem;
import com.amy.app.data.Models.Sale;
import com.amy.app.data.Models.ShippingAddress;
import com.amy.app.data.Net;
import com.amy.app.data.Uploads;
import com.amy.app.data.Work;
import com.amy.app.ui.Parts;
import com.amy.app.ui.Screen;
import com.amy.app.ui.Shell;
import com.amy.app.ui.kit.Fmt;
import com.amy.app.ui.kit.Mood;
import com.amy.app.ui.kit.Ui;
import com.bumptech.glide.Glide;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static com.amy.app.ui.screens.AtelierDashScreen.at;
import static com.amy.app.ui.screens.AtelierDashScreen.atelierLinks;
import static com.amy.app.ui.screens.AtelierDashScreen.backLink;
import static com.amy.app.ui.screens.AtelierDashScreen.countToPrepare;
import static com.amy.app.ui.screens.AtelierDashScreen.itemBadge;
import static com.amy.app.ui.screens.AtelierDashScreen.notice;
import static com.amy.app.ui.screens.AtelierDashScreen.shortName;

/** One order seen by the atelier: ship it, deliver it, keep the workshop diary (Kotlin: AtelierSpace.kt → SaleScreen). */
public class SaleScreen extends Screen {
    private List<Sale> sales; // null until loaded
    private String carrier = "", tracking = "";
    private boolean busy = false;
    private Boolean messageOk;
    private String message;
    private boolean started = false;
    private Shell.Page page;
    /** The "post to the diary" form of each order line, by item id. */
    private final Map<String, DiaryForm> forms = new HashMap<>();

    private static final class DiaryForm {
        String step = "started";
        String note = "";
        Uri photo;
        boolean busy = false;
        String error;
    }

    private String orderId() {
        return param("id");
    }

    @Override
    protected View build() {
        Context c = ctx();
        if (!started) {
            started = true;
            reload();
        }
        String orderId = orderId();
        Sale sale = null;
        if (sales != null) for (Sale s : sales) if (s.orderId != null && s.orderId.equals(orderId)) sale = s;
        page = Shell.space(this, "Atelier", atelierLinks(countToPrepare(sales)), "atelier/orders", false);

        LinearLayout head = Shell.block(c);
        head.addView(backLink(c, "← All orders", "atelier/orders"));
        page.content.addView(head);
        if (sale == null) {
            head.addView(Ui.muted(c, sales == null ? "Loading…" : "This order does not contain any of your pieces."));
            if (message != null) head.addView(notice(c, messageOk != null && messageOk, message));
            return page.root;
        }
        int stage = stage(sale);
        long total = 0;
        for (OrderItem i : sale.items) total += i.priceCents * i.quantity;

        boolean cancelled = "cancelled".equals(sale.orderStatus);
        head.addView(Ui.caps(c, "Placed " + at(sale.createdAt, "d MMMM yyyy, HH:mm") + " · " + (cancelled ? "cancelled" : "paid"), Ui.TEXT_MUTED));
        head.addView(Ui.title(c, "Order", sale.number(), 36));
        if (stage >= 0) head.addView(Ui.badge(c, new String[]{"To prepare", "Shipped", "Delivered"}[stage], stage == 2 ? "ok" : "gold"));
        LinearLayout steps = Ui.row(c, 6);
        steps.setGravity(Gravity.TOP);
        String[] labels = {"Confirmed", "Shipped", "Delivered"};
        String[] dates = {sale.createdAt, firstShipped(sale), firstDelivered(sale)};
        for (int n = 0; n < 3; n++) {
            boolean done = stage >= n;
            LinearLayout col = Ui.column(c, 6);
            View line = new View(c);
            line.setBackgroundColor(done ? Ui.INK : Ui.LINE);
            col.addView(line, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(c, 2)));
            col.addView(Ui.caps(c, labels[n], done ? Ui.INK : Ui.TEXT_MUTED, 9));
            col.addView(Ui.muted(c, done && dates[n] != null ? at(dates[n], "d MMM") : "", 11));
            steps.addView(col, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        }
        head.addView(steps, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        if (message != null) head.addView(notice(c, messageOk != null && messageOk, message));

        // The pieces
        LinearLayout items = Shell.block(c, 0);
        for (OrderItem item : sale.items) {
            String[] badge = itemBadge(item.status);
            LinearLayout middle = Ui.column(c, 0);
            middle.addView(Ui.display(c, item.name, 18));
            middle.addView(Ui.muted(c, "Quantity " + item.quantity + " · " + Fmt.price(item.priceCents) + " each", 12));
            middle.addView(Ui.badge(c, badge[0], badge[1]));
            if (item.trackingNumber != null || item.carrier != null) {
                middle.addView(Ui.muted(c, (item.carrier == null ? "" : item.carrier) + " " + (item.trackingNumber == null ? "" : "· " + item.trackingNumber), 12));
            }
            items.addView(Ui.listRow(c, Ui.thumb(c, item.imageUrl, Mood.moodFor(item.product), 64),
                    Ui.display(c, Fmt.price(item.priceCents * item.quantity), 18), middle));
        }
        items.addView(Ui.pad(Ui.muted(c, "If this order also contains pieces from other ateliers, you only see and ship your own; the client is told about each shipment separately.", 12), 0, 14, 0, 14));

        // The workshop diary: one per piece. The atelier can post until the piece is delivered.
        for (OrderItem item : sale.items) {
            if ("cancelled".equals(item.status)) continue;
            boolean open = "paid".equals(sale.orderStatus) && !"delivered".equals(item.status);
            if (item.diary.isEmpty() && !open) continue;
            LinearLayout card = Ui.card(c);
            card.addView(Ui.display(c, Ui.withItalic("Workshop", "diary", false), 24));
            card.addView(Ui.muted(c, item.name, 13));
            card.addView(Parts.diary(c, item.diary));
            if (open) diaryForm(c, card, orderId, item);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.bottomMargin = Ui.dp(c, 14);
            items.addView(card, lp);
        }

        boolean anyPending = false, anyShipped = false;
        for (OrderItem i : sale.items) {
            if ("pending".equals(i.status)) anyPending = true;
            if ("shipped".equals(i.status)) anyShipped = true;
        }
        if (anyPending) {
            LinearLayout card = Ui.card(c);
            card.addView(Ui.display(c, Ui.withItalic("Mark as", "shipped", false), 24));
            Ui.Field carrierField = Ui.field(c, "Carrier", carrier, "Aramex, Rapid-Poste…", Ui.TEXT);
            carrierField.onChange(() -> carrier = carrierField.text());
            card.addView(carrierField.view);
            Ui.Field trackingField = Ui.field(c, "Tracking number", tracking, "e.g. RP-88412-TN", Ui.TEXT);
            trackingField.onChange(() -> tracking = trackingField.text());
            card.addView(trackingField.view);
            Sale s = sale;
            TextView confirm = Ui.button(c, busy ? "Saving…" : "Confirm shipment", Ui.Kind.SOLID, true,
                    v -> move(s, "shipped", "Shipment confirmed — the client has been told."));
            Ui.enable(confirm, !busy);
            card.addView(confirm);
            items.addView(card);
        } else if (anyShipped) {
            LinearLayout card = Ui.card(c);
            card.addView(Ui.display(c, Ui.withItalic("On its", "way", false), 24));
            card.addView(Ui.muted(c, "When the client has received it, mark it as delivered.", 13));
            Sale s = sale;
            TextView deliver = Ui.button(c, "Mark as delivered", Ui.Kind.SOLID, true,
                    v -> move(s, "delivered", "Marked as delivered. The client can now review the piece."));
            Ui.enable(deliver, !busy);
            card.addView(deliver);
            items.addView(card);
        }
        page.content.addView(items);

        // The facts
        LinearLayout facts = Shell.block(c);
        LinearLayout card = Ui.card(c);
        ShippingAddress a = sale.shippingAddress;
        card.addView(Ui.fact(c, "Client", shortName(sale.customer == null ? null : sale.customer.name), false));
        if (a != null) {
            List<String> cityLine = new ArrayList<>();
            for (String s : new String[]{a.postalCode == null ? "" : a.postalCode, a.city}) if (s != null && !s.trim().isEmpty()) cityLine.add(s);
            List<String> address = new ArrayList<>();
            for (String s : new String[]{a.fullName, a.line1, a.line2 == null ? "" : a.line2, String.join(" ", cityLine), a.country}) {
                if (s != null && !s.trim().isEmpty()) address.add(s);
            }
            card.addView(Ui.fact(c, "Deliver to", String.join(", ", address), false));
            card.addView(Ui.fact(c, "Phone", a.phone, false));
        }
        card.addView(Ui.fact(c, "Payment", cancelled ? "Cancelled and refunded" : "Paid · " + Fmt.price(total), false));
        card.addView(Ui.fact(c, "Your payout", Fmt.price(Math.round(total * 0.85)) + " after 15% commission", false));
        card.addView(Ui.muted(c, "Payments are simulated in this first version.", 12));
        facts.addView(card);
        page.content.addView(facts);
        return page.root;
    }

    /** "Post to the diary": a step, a few words and/or a photo of the piece in the workshop. */
    private void diaryForm(Context c, LinearLayout card, String orderId, OrderItem item) {
        if (item.diary.size() >= 20) {
            card.addView(Ui.muted(c, "The diary is full (20 entries).", 12));
            return;
        }
        DiaryForm f = forms.get(item.id);
        if (f == null) {
            f = new DiaryForm();
            forms.put(item.id, f);
        }
        DiaryForm form = f;
        card.addView(Ui.select(c, "Step", Parts.DIARY_STEPS, form.step, false).onPick(v -> form.step = v).view);
        Ui.Field noteField = Ui.field(c, "A few words (optional)", form.note, "The walnut is chosen, the first cuts are made…", Ui.TEXT, true, null).maxLength(500);
        noteField.onChange(() -> form.note = noteField.text());
        card.addView(noteField.view);
        LinearLayout photoRow = Ui.row(c, 12);
        if (form.photo != null) {
            ImageView img = new ImageView(c);
            img.setScaleType(ImageView.ScaleType.CENTER_CROP);
            img.setContentDescription("Photo from the workshop");
            photoRow.addView(img, new LinearLayout.LayoutParams(Ui.dp(c, 56), Ui.dp(c, 56)));
            Glide.with(img).load(form.photo).into(img);
            TextView remove = Ui.button(c, "Remove photo", Ui.Kind.GHOST, true, v -> {
                form.photo = null;
                refresh();
            });
            Ui.enable(remove, !form.busy);
            photoRow.addView(remove);
        } else {
            TextView add = Ui.button(c, "Add a photo", Ui.Kind.GHOST, true, v -> pickImage(uri -> {
                form.photo = uri;
                refresh();
            }));
            Ui.enable(add, !form.busy);
            photoRow.addView(add);
        }
        card.addView(photoRow);
        if (form.error != null) card.addView(Ui.body(c, form.error, 14, Ui.DANGER));
        TextView post = Ui.button(c, form.busy ? "Posting…" : "Post to the diary", Ui.Kind.SOLID, true, v -> {
            if (form.note.trim().isEmpty() && form.photo == null) {
                form.error = "Add a photo or a few words.";
                refresh();
                return;
            }
            form.busy = true;
            form.error = null;
            refresh();
            Context app = ctx().getApplicationContext();
            Uri photo = form.photo;
            String step = form.step, words = form.note.trim();
            Work.run(this, () -> {
                String url = photo == null ? null : Uploads.shrunkPhoto(app, photo, "workshop").url;
                Net.get(Net.api().postDiary(orderId, item.id, new DiaryInput(step, words, url)));
                return Net.get(Net.api().sales(100)).items;
            }, list -> {
                form.note = "";
                form.photo = null;
                form.busy = false;
                sales = list;
                setMessage(true, "Posted — the client has been told.");
                refresh();
            }, m -> {
                form.error = m;
                form.busy = false;
                refresh();
            });
        });
        Ui.enable(post, !form.busy);
        card.addView(post);
    }

    private void move(Sale sale, String status, String done) {
        String from = "shipped".equals(status) ? "pending" : "shipped";
        List<OrderItem> toMove = new ArrayList<>();
        for (OrderItem i : sale.items) if (from.equals(i.status)) toMove.add(i);
        if (toMove.isEmpty()) return;
        busy = true;
        setMessage(null, null);
        refresh();
        String c = carrier.trim(), t = tracking.trim();
        String orderId = orderId();
        Work.run(this, () -> {
            for (OrderItem item : toMove) {
                ItemUpdate body = "shipped".equals(status)
                        ? new ItemUpdate(status, c.isEmpty() ? null : c, t.isEmpty() ? null : t)
                        : new ItemUpdate(status, null, null);
                Net.get(Net.api().updateItem(orderId, item.id, body));
            }
            return Net.get(Net.api().sales(100)).items;
        }, list -> {
            sales = list;
            setMessage(true, done);
            busy = false;
            refresh();
        }, m -> {
            setMessage(false, m);
            busy = false;
            refresh();
        });
    }

    private void reload() {
        Work.run(this, () -> Net.get(Net.api().sales(100)).items, list -> {
            sales = list;
            refresh();
        }, m -> {
            setMessage(false, m);
            refresh();
        });
    }

    /** 0 to prepare, 1 shipped, 2 delivered, -1 when every line is cancelled. */
    private static int stage(Sale sale) {
        int stage = Integer.MAX_VALUE;
        for (OrderItem i : sale.items) {
            if ("cancelled".equals(i.status)) continue;
            int s = "shipped".equals(i.status) ? 1 : "delivered".equals(i.status) ? 2 : 0;
            stage = Math.min(stage, s);
        }
        return stage == Integer.MAX_VALUE ? -1 : stage;
    }

    private static String firstShipped(Sale sale) {
        String first = null;
        for (OrderItem i : sale.items) if (i.shippedAt != null && (first == null || i.shippedAt.compareTo(first) < 0)) first = i.shippedAt;
        return first;
    }

    private static String firstDelivered(Sale sale) {
        String first = null;
        for (OrderItem i : sale.items) if (i.deliveredAt != null && (first == null || i.deliveredAt.compareTo(first) < 0)) first = i.deliveredAt;
        return first;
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
