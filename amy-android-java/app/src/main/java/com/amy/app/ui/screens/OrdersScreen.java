package com.amy.app.ui.screens;

import android.app.AlertDialog;
import android.app.Dialog;
import android.content.Context;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import com.amy.app.data.Models.AmyUser;
import com.amy.app.data.Models.Order;
import com.amy.app.data.Models.OrderItem;
import com.amy.app.data.Models.ReviewRequest;
import com.amy.app.data.Net;
import com.amy.app.data.Session;
import com.amy.app.data.Work;
import com.amy.app.ui.Nav;
import com.amy.app.ui.Parts;
import com.amy.app.ui.Screen;
import com.amy.app.ui.Shell;
import com.amy.app.ui.kit.Flow;
import com.amy.app.ui.kit.Fmt;
import com.amy.app.ui.kit.Mood;
import com.amy.app.ui.kit.PhotoView;
import com.amy.app.ui.kit.Ui;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;

/** The client's orders, with the delivery steps, the workshop diary and the review window (amy-web features/orders, reviews). */
public class OrdersScreen extends Screen {
    private static final Map<String, String> STATUS_LABELS = new HashMap<>();

    static {
        STATUS_LABELS.put("pending_payment", "Awaiting payment");
        STATUS_LABELS.put("paid", "In preparation");
        STATUS_LABELS.put("payment_failed", "Payment declined");
        STATUS_LABELS.put("cancelled", "Cancelled");
        STATUS_LABELS.put("completed", "Delivered");
    }

    private static final String[] WORDS = {"", "Disappointing", "Could be better", "Good", "Very good", "Exceptional"};

    private List<Order> orders;
    private String busy;
    private String error;
    private final Set<String> reviewed = new HashSet<>();

    private LinearLayout list;
    private TextView errorLine;

    @Override
    protected View build() {
        Context c = ctx();
        Shell.Page page = Shell.page(this, "orders", false, true);
        page.content.addView(myAmyMenu(this, "orders"));
        LinearLayout title = Ui.gutter(Ui.column(c, 16), 40, 40);
        title.addView(Ui.title(c, "Your", "orders", 52));
        errorLine = Ui.error(c);
        Ui.say(errorLine, error);
        title.addView(errorLine);
        page.content.addView(title);
        list = Ui.column(c, 0);
        page.content.addView(list, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        if (orders == null) reload();
        else paint();
        return page.root;
    }

    private void reload() {
        load(list, () -> {
            List<Order> out = new ArrayList<>();
            for (Order o : Net.get(Net.api().orders(50)).items) {
                if (!"payment_failed".equals(o.status) && !"pending_payment".equals(o.status)) out.add(o);
            }
            return out;
        }, value -> {
            orders = value;
            paint();
        });
    }

    private void setError(String message) {
        error = message;
        if (errorLine != null) Ui.say(errorLine, message);
    }

    private void paint() {
        if (getContext() == null || list == null || orders == null) return;
        Context c = ctx();
        list.removeAllViews();
        if (orders.isEmpty()) {
            LinearLayout empty = Ui.gutter(Ui.column(c, 16), 0, 0);
            empty.addView(Ui.paragraph(c, "You have not ordered anything yet."));
            empty.addView(Ui.lineLink(c, "Explore the collections", v -> Nav.go("shop")));
            list.addView(empty);
            return;
        }
        for (Order o : orders) {
            FrameLayout outer = Ui.gutter(new FrameLayout(c), 0, 28);
            LinearLayout card = Ui.column(c, 0);
            card.setBackground(Ui.border(c, Ui.LINE, "paid".equals(o.status) ? Ui.BONE : Ui.PAPER));
            card.setPadding(Ui.dp(c, 1), Ui.dp(c, 1), Ui.dp(c, 1), Ui.dp(c, 1));

            LinearLayout head = Ui.row(c, 8);
            head.setGravity(Gravity.TOP);
            head.setBackground(Ui.underline(c, Ui.LINE, Color.TRANSPARENT));
            Ui.pad(head, 18);
            LinearLayout left = Ui.column(c, 6);
            left.addView(Ui.display(c, o.number(), 24));
            int n = 0;
            for (OrderItem item : o.items) n += item.quantity;
            left.addView(Ui.muted(c, "Placed " + Fmt.day(o.createdAt) + " · " + n + " " + (n == 1 ? "piece" : "pieces") + " · " + Fmt.price(o.totalCents, o.currency), 12));
            head.addView(left, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            String label = STATUS_LABELS.containsKey(o.status) ? STATUS_LABELS.get(o.status) : o.status;
            int color = "completed".equals(o.status) ? Ui.SUCCESS : "cancelled".equals(o.status) ? Ui.DANGER : Ui.INK;
            head.addView(Ui.caps(c, label, color, 9));
            card.addView(head, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

            for (OrderItem item : o.items) {
                card.addView(shipment(c, o, item), new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            }

            boolean allPending = true;
            for (OrderItem item : o.items) if (!"pending".equals(item.status)) allPending = false;
            if ("paid".equals(o.status) && allPending) {
                TextView cancel = Ui.caps(c, o.id.equals(busy) ? "Cancelling…" : "Cancel this order", Ui.DANGER);
                Ui.pad(cancel, 18);
                if (busy == null) cancel.setOnClickListener(v -> confirmCancel(o));
                card.addView(Ui.wrap(cancel));
            }
            outer.addView(card, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            list.addView(outer, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        }
    }

    /** "28 Nov 2026" → "28 Nov" (Kotlin's substringBeforeLast(" ")). */
    private static String withoutYear(String day) {
        int i = day.lastIndexOf(' ');
        return i >= 0 ? day.substring(0, i) : day;
    }

    private View shipment(Context c, Order o, OrderItem item) {
        LinearLayout col = Ui.column(c, 14);
        Ui.pad(col, 18);
        LinearLayout top = Ui.row(c, 14);
        top.addView(new PhotoView(c).url(item.imageUrl), new LinearLayout.LayoutParams(Ui.dp(c, 64), Ui.dp(c, 76)));
        LinearLayout text = Ui.column(c, 4);
        TextView name = Ui.display(c, item.name + (item.quantity > 1 ? " × " + item.quantity : ""), 20);
        name.setOnClickListener(v -> Nav.go("shop/" + item.product));
        text.addView(name);
        text.addView(Ui.caps(c, Fmt.price(item.priceCents * item.quantity, o.currency), Ui.TEXT_MUTED));
        top.addView(text, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        col.addView(top);

        if ("cancelled".equals(item.status)) {
            col.addView(Ui.body(c, "Cancelled", 13, Ui.DANGER));
        } else if ("delivered".equals(item.status)) {
            if (reviewed.contains(item.product)) col.addView(Ui.muted(c, "Thank you for your review", 13));
            else col.addView(Ui.lineLink(c, "Write a review", v -> reviewDialog("product", item.product, item.name, "Your piece")));
        }
        if (!"cancelled".equals(item.status)) {
            int level = "shipped".equals(item.status) ? 1 : "delivered".equals(item.status) ? 2 : 0;
            String[] labels = {"Confirmed", "Shipped", "Delivered"};
            String[] dates = {o.paidAt != null ? o.paidAt : o.createdAt, item.shippedAt, item.deliveredAt};
            LinearLayout steps = Ui.row(c, 6);
            steps.setGravity(Gravity.TOP);
            for (int i = 0; i < 3; i++) {
                boolean done = level >= i;
                LinearLayout step = Ui.column(c, 6);
                View bar = new View(c);
                bar.setBackgroundColor(done ? Ui.INK : Ui.LINE);
                step.addView(bar, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(c, 2)));
                step.addView(Ui.caps(c, labels[i], done ? Ui.INK : Ui.TEXT_MUTED, 9));
                step.addView(Ui.muted(c, done ? withoutYear(Fmt.day(dates[i])) : "", 11));
                steps.addView(step, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            }
            col.addView(steps, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            if ("shipped".equals(item.status) && item.trackingNumber != null && !item.trackingNumber.trim().isEmpty()) {
                col.addView(Ui.muted(c, (item.carrier != null ? item.carrier : "Carrier") + " · " + item.trackingNumber, 12));
            }
            // What the atelier posted while making the piece.
            if (item.diary != null && !item.diary.isEmpty()) {
                col.addView(Ui.caps(c, "From the workshop", Ui.TEXT_MUTED));
                col.addView(Parts.diary(c, item.diary), new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            }
        }
        return col;
    }

    private void confirmCancel(Order o) {
        new AlertDialog.Builder(ctx())
                .setTitle("Cancel " + o.number() + "?")
                .setMessage("You will be refunded and the pieces go back to the ateliers.")
                .setPositiveButton("Cancel the order", (d, w) -> {
                    busy = o.id;
                    setError(null);
                    paint();
                    Work.action(this, () -> Net.get(Net.api().cancelOrder(o.id)), () -> {
                        busy = null;
                        reload();
                    }, message -> {
                        busy = null;
                        setError(message);
                        paint();
                    });
                })
                .setNegativeButton("Keep it", null)
                .show();
    }

    // ── Review window ──

    private void reviewDialog(String type, String id, String name, String caption) {
        openReview(this, type, id, name, caption, published -> {
            if (published) {
                reviewed.add(id);
                paint();
            }
        });
    }

    /** The review window: stars, a title, a few words; published under the first name and initial. */
    private static void openReview(Screen screen, String type, String id, String name, String caption, Consumer<Boolean> onClose) {
        Context c = screen.ctx();
        Dialog dialog = new Dialog(c);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        boolean[] closed = {false};
        Consumer<Boolean> close = published -> {
            if (closed[0]) return;
            closed[0] = true;
            dialog.dismiss();
            onClose.accept(published);
        };
        dialog.setOnDismissListener(d -> {
            if (!closed[0]) {
                closed[0] = true;
                onClose.accept(false);
            }
        });

        AmyUser user = Session.currentUser();
        String[] parts = (user == null || user.name == null ? "" : user.name).split(" ");
        String publicName = parts.length > 1 && !parts[1].isEmpty() ? parts[0] + " " + parts[1].charAt(0) + "." : parts.length > 0 ? parts[0] : "";

        int[] rating = {0};
        boolean[] busy = {false};

        FrameLayout frame = new FrameLayout(c);
        Ui.pad(frame, 16);
        ScrollView scroll = new ScrollView(c);
        LinearLayout col = Ui.column(c, 22);
        col.setBackgroundColor(Ui.BONE);
        Ui.pad(col, 24);
        scroll.addView(col, new ScrollView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        frame.addView(scroll, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        LinearLayout head = Ui.row(c, 14);
        View mood = new View(c);
        mood.setBackground(new Mood("designer".equals(type) ? "walnut" : "linen"));
        head.addView(mood, new LinearLayout.LayoutParams(Ui.dp(c, 48), Ui.dp(c, 48)));
        LinearLayout names = Ui.column(c, 4);
        names.addView(Ui.caps(c, caption, Ui.TEXT_MUTED));
        names.addView(Ui.display(c, name, 26));
        head.addView(names, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView x = Ui.body(c, "×", 24, Ui.INK);
        Ui.pad(x, 8);
        x.setOnClickListener(v -> close.accept(false));
        head.addView(x);
        col.addView(head, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        LinearLayout stars = Ui.column(c, 8);
        stars.addView(Ui.caps(c, "Your rating", Ui.TEXT_MUTED));
        LinearLayout starRow = Ui.row(c, 0);
        TextView[] starViews = new TextView[5];
        TextView word = Ui.displayItalic(c, "", 20, Ui.INK);
        Runnable paintStars = () -> {
            for (int i = 0; i < 5; i++) starViews[i].setTextColor(i + 1 <= rating[0] ? Ui.INK : Ui.LINE);
            word.setText(WORDS[rating[0]]);
        };
        for (int i = 0; i < 5; i++) {
            int n = i + 1;
            TextView star = Ui.body(c, "★", 30, Ui.LINE);
            star.setLineSpacing(0, 1f);
            star.setPadding(0, 0, Ui.dp(c, 6), 0);
            star.setOnClickListener(v -> {
                rating[0] = n;
                paintStars.run();
            });
            starViews[i] = star;
            starRow.addView(star);
        }
        View gap = new View(c);
        starRow.addView(gap, new LinearLayout.LayoutParams(Ui.dp(c, 12), 1));
        starRow.addView(word);
        stars.addView(starRow);
        col.addView(stars);
        paintStars.run();

        Ui.Field title = Ui.field(c, "A title", "", "In a few words", Ui.TEXT).maxLength(120);
        col.addView(title.view);
        LinearLayout words = Ui.column(c, 4);
        Ui.Field comment = Ui.field(c, "Your words", "", "What did you like? What should others know?", Ui.TEXT, true, null).maxLength(1000);
        TextView count = Ui.muted(c, "0 / 1 000", 11);
        comment.onChange(() -> count.setText(comment.text().length() + " / 1 000"));
        words.addView(comment.view);
        words.addView(count);
        col.addView(words);
        col.addView(Ui.muted(c, "Reviews are published under your first name and initial — “" + publicName
                + "”. Only clients who received an order or completed a consultation may review.", 12));
        TextView error = Ui.error(c);
        col.addView(error);

        LinearLayout buttons = Ui.row(c, 12);
        buttons.addView(Ui.button(c, "Later", Ui.Kind.GHOST, true, v -> close.accept(false)));
        TextView publish = Ui.button(c, "Publish the review", Ui.Kind.SOLID, true, null);
        publish.setOnClickListener(v -> {
            if (rating[0] == 0) {
                Ui.say(error, "Please choose a rating.");
                return;
            }
            if (comment.trimmed().length() < 10) {
                Ui.say(error, "Please write at least 10 characters.");
                return;
            }
            busy[0] = true;
            Ui.say(error, null);
            publish.setText("PUBLISHING…");
            Ui.enable(publish, false);
            ReviewRequest request = new ReviewRequest(type, id, rating[0], title.trimmed(), comment.trimmed());
            Work.action(screen, () -> Net.get(Net.api().writeReview(request)), () -> {
                busy[0] = false;
                close.accept(true);
            }, message -> {
                busy[0] = false;
                Ui.say(error, message);
                publish.setText("PUBLISH THE REVIEW");
                Ui.enable(publish, true);
            });
        });
        buttons.addView(publish);
        col.addView(buttons);

        dialog.setContentView(frame);
        Window window = dialog.getWindow();
        if (window != null) {
            window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            window.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        }
        dialog.show();
    }

    // ── My Amy (the client's menu: projects, orders, appointments, favorites, account) ──

    private static View myAmyMenu(Screen screen, String current) {
        Context c = screen.ctx();
        String[][] links = {{"studio", "Projects"}, {"orders", "Orders"}, {"appointments", "Appointments"}, {"favorites", "Favorites"}, {"account", "Account"}};
        LinearLayout col = Ui.column(c, 0);
        col.setBackground(Ui.underline(c, Ui.LINE, Color.TRANSPARENT));
        Ui.gutter(col, 32, 12);
        col.addView(Ui.caps(c, "My Amy", Ui.TEXT_MUTED));
        Flow flow = Ui.flow(c, 22, 0);
        for (String[] l : links) {
            boolean on = l[0].equals(current);
            TextView t = Ui.body(c, l[1] + (on ? " —" : ""), 15, on ? Ui.INK : Ui.TEXT_MUTED);
            t.setPadding(0, Ui.dp(c, 12), 0, Ui.dp(c, 12));
            t.setOnClickListener(v -> {
                if (!on) Nav.go(l[0]);
            });
            flow.addView(t);
        }
        TextView out = Ui.body(c, "Sign out", 15, Ui.TEXT_MUTED);
        out.setPadding(0, Ui.dp(c, 12), 0, Ui.dp(c, 12));
        out.setOnClickListener(v -> {
            Session.signOut();
            Nav.home();
        });
        flow.addView(out);
        col.addView(flow);
        return col;
    }
}
