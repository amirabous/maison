package com.amy.app.ui.screens;

import android.content.Context;
import android.graphics.Color;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.amy.app.data.Models.AddToCart;
import com.amy.app.data.Models.CartView;
import com.amy.app.data.Models.Dimensions;
import com.amy.app.data.Models.Favorite;
import com.amy.app.data.Models.Product;
import com.amy.app.data.Models.Review;
import com.amy.app.data.Net;
import com.amy.app.data.Session;
import com.amy.app.data.Session.AuthState;
import com.amy.app.data.Work;
import com.amy.app.ui.Nav;
import com.amy.app.ui.Screen;
import com.amy.app.ui.Shell;
import com.amy.app.ui.kit.Fmt;
import com.amy.app.ui.kit.Mood;
import com.amy.app.ui.kit.PhotoView;
import com.amy.app.ui.kit.Ui;

import java.time.Instant;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** One piece: gallery, price, add to bag, favorites, details, reviews and "complete the room". */
public class ProductScreen extends Screen {

    private String id;
    private Product p;
    private List<Review> reviews;
    private List<Product> related;
    private int quantity = 1;
    private boolean busy = false;
    private Boolean messageOk;
    private String message;
    private boolean favorite = false;
    private String open;
    private AuthState state;

    private LinearLayout infoBox, reviewsBox, relatedBox;

    @Override
    protected View build() {
        id = param("id");
        Shell.Page page = Shell.page(this, "shop", false, true);
        LinearLayout content = page.content;
        infoBox = null;
        state = Session.currentState();
        observe(Session.state(), s -> {
            state = s;
            if (s == AuthState.READY) checkFavorite();
        });
        load(content, () -> Net.get(Net.api().product(id)), product -> {
            p = product;
            paint(content);
            loadReviews();
            loadRelated();
        });
        return page.root;
    }

    private void checkFavorite() {
        Work.run(this, () -> {
            try {
                List<Favorite> list = Net.get(Net.api().favorites("product"));
                if (list != null) for (Favorite f : list) if (id.equals(f.targetId)) return true;
            } catch (Exception ignored) {
                // not known: keep "not saved"
            }
            return false;
        }, on -> {
            favorite = on;
            paintInfo();
        }, null);
    }

    private void loadReviews() {
        Work.run(this, () -> Net.get(Net.api().reviews("product", id, 5)).items, list -> {
            reviews = list;
            paintReviews();
        }, null);
    }

    private void loadRelated() {
        if (p.category == null || p.category.id == null || p.category.id.isEmpty()) return;
        String cat = p.category.id;
        Work.run(this, () -> {
            Map<String, String> q = new HashMap<>();
            q.put("category", cat);
            q.put("limit", "5");
            List<Product> out = new ArrayList<>();
            for (Product x : Net.get(Net.api().products(q)).items) {
                if (out.size() >= 4) break;
                if (!id.equals(x.id)) out.add(x);
            }
            return out;
        }, list -> {
            related = list;
            paintRelated();
        }, null);
    }

    private String atelierName() {
        return p.atelier == null ? "" : p.atelier.shopName();
    }

    private void paint(LinearLayout content) {
        Context c = ctx();
        String mood = Mood.moodFor(p.id, p.color);

        // Gallery
        LinearLayout gallery = Ui.column(c, 4);
        if (p.imageUrls != null && !p.imageUrls.isEmpty()) {
            for (String url : p.imageUrls) gallery.addView(Ui.photo(c, url, mood, 520));
        } else {
            gallery.addView(Ui.photo(c, null, mood, 520).credit("Photograph — " + p.name + ", three-quarter view"));
            LinearLayout pair = Ui.row(c, 4);
            PhotoView macro = new PhotoView(c).mood("stone").credit((p.material != null ? p.material : "Material") + ", macro");
            macro.url(null);
            PhotoView detail = new PhotoView(c).mood("walnut").credit("Detail");
            detail.url(null);
            pair.addView(macro, new LinearLayout.LayoutParams(0, Ui.dp(c, 260), 1f));
            pair.addView(detail, new LinearLayout.LayoutParams(0, Ui.dp(c, 260), 1f));
            gallery.addView(pair);
            gallery.addView(Ui.photo(c, null, "salon", 360).credit("In situ"));
        }
        content.addView(gallery);

        infoBox = Ui.column(c, 28);
        infoBox.setPadding(Ui.dp(c, Ui.GUTTER), Ui.dp(c, 48), Ui.dp(c, Ui.GUTTER), Ui.dp(c, 48));
        content.addView(infoBox);
        reviewsBox = Ui.column(c, 0);
        content.addView(reviewsBox);
        relatedBox = Ui.column(c, 0);
        content.addView(relatedBox);
        paintInfo();
        paintReviews();
        paintRelated();
    }

    private void paintInfo() {
        if (infoBox == null || p == null || getContext() == null) return;
        Context c = ctx();
        infoBox.removeAllViews();
        String atelierName = atelierName();

        LinearLayout crumbs = Ui.row(c, 0);
        TextView collections = Ui.caps(c, "Collections", Ui.TEXT_MUTED);
        collections.setOnClickListener(v -> Nav.go("shop"));
        crumbs.addView(collections);
        crumbs.addView(Ui.caps(c, " — ", Ui.TEXT_MUTED));
        TextView cat = Ui.caps(c, p.category == null ? "" : p.category.name, Ui.TEXT_MUTED);
        cat.setOnClickListener(v -> Nav.go("shop?category=" + (p.category == null ? null : p.category.slug)));
        crumbs.addView(cat);
        infoBox.addView(crumbs);

        LinearLayout head = Ui.column(c, 16);
        LinearLayout maker = Ui.row(c, 10);
        maker.setOnClickListener(v -> {
            if (p.atelier != null) Nav.go("ateliers/" + p.atelier.id);
        });
        if (p.atelier != null && !blank(p.atelier.avatarUrl)) maker.addView(Ui.thumb(c, p.atelier.avatarUrl, "linen", 28));
        maker.addView(Ui.caps(c, atelierName));
        maker.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        head.addView(maker);
        String[] words = p.name.split(" ");
        String rest = String.join(" ", Arrays.asList(words).subList(1, words.length));
        head.addView(Ui.title(c, words[0], rest, 52, Ui.INK, true));
        infoBox.addView(head);

        LinearLayout priceRow = Ui.row(c, 0);
        priceRow.setBackground(ShopScreen.lines(c, Ui.LINE, Color.TRANSPARENT));
        priceRow.setPadding(0, Ui.dp(c, 18), 0, Ui.dp(c, 18));
        priceRow.addView(Ui.display(c, Fmt.price(p.priceCents, p.currency), 28), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        if (p.ratingCount > 0) {
            priceRow.addView(Ui.muted(c, String.format("%.1f — %d %s", p.ratingAvg, p.ratingCount, p.ratingCount == 1 ? "review" : "reviews"), 13));
        } else {
            priceRow.addView(Ui.muted(c, "No reviews yet", 13));
        }
        infoBox.addView(priceRow);

        if (!blank(p.description)) infoBox.addView(Ui.paragraph(c, p.description));

        if (p.stock > 0) {
            LinearLayout q = Ui.row(c, 0);
            q.addView(Ui.caps(c, "Quantity"), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            LinearLayout stepper = Ui.row(c, 0);
            stepper.setBackground(Ui.border(c, Ui.LINE, Color.TRANSPARENT));
            TextView minus = Ui.body(c, "−", 16, Ui.INK);
            minus.setPadding(Ui.dp(c, 18), Ui.dp(c, 10), Ui.dp(c, 18), Ui.dp(c, 10));
            minus.setOnClickListener(v -> {
                if (quantity > 1) {
                    quantity--;
                    paintInfo();
                }
            });
            TextView n = Ui.body(c, String.valueOf(quantity), 16, Ui.INK);
            n.setPadding(Ui.dp(c, 12), 0, Ui.dp(c, 12), 0);
            TextView plus = Ui.body(c, "+", 16, Ui.INK);
            plus.setPadding(Ui.dp(c, 18), Ui.dp(c, 10), Ui.dp(c, 18), Ui.dp(c, 10));
            plus.setOnClickListener(v -> {
                if (quantity < p.stock) {
                    quantity++;
                    paintInfo();
                }
            });
            stepper.addView(minus);
            stepper.addView(n);
            stepper.addView(plus);
            q.addView(stepper);
            infoBox.addView(q);
        }

        LinearLayout actions = Ui.column(c, 12);
        TextView add = Ui.button(c, p.stock == 0 ? "Sold out" : busy ? "Adding…" : "Add to bag", Ui.Kind.SOLID, false, v -> addToBag());
        add.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(c, 58)));
        Ui.enable(add, !busy && p.stock > 0);
        actions.addView(add);
        if (message != null) {
            LinearLayout r = Ui.row(c, 12);
            r.addView(Ui.body(c, message, 14, Boolean.TRUE.equals(messageOk) ? Ui.SUCCESS : Ui.DANGER));
            if (Boolean.TRUE.equals(messageOk)) {
                TextView bag = Ui.body(c, "View my bag", 14, Ui.INK);
                bag.setBackground(Ui.underline(c, Ui.INK, Color.TRANSPARENT));
                bag.setOnClickListener(v -> Nav.go("cart"));
                r.addView(bag);
            }
            actions.addView(r);
        }
        TextView project = Ui.button(c, "Add to a project", Ui.Kind.GHOST, false, v -> Nav.go("studio"));
        project.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(c, 58)));
        actions.addView(project);
        actions.addView(Ui.lineLink(c, favorite ? "Saved to favorites" : "Save to favorites", v -> toggleFavorite()));
        infoBox.addView(actions);

        String stockLine = p.stock == 0 ? "Sold out for now"
                : p.stock <= 3 ? "Only " + p.stock + " left · made by " + atelierName
                : "In stock · made by " + atelierName;
        infoBox.addView(Ui.muted(c, stockLine, 13));

        LinearLayout details = Ui.column(c, 0);
        Dimensions d = p.dimensionsCm;
        details.addView(accordion(c, "Dimensions", "dimensions", false, body -> {
            if (d != null && d.width != null) body.addView(spec(c, "Width", clean(d.width) + " cm"));
            if (d != null && d.depth != null) body.addView(spec(c, "Depth", clean(d.depth) + " cm"));
            if (d != null && d.height != null) body.addView(spec(c, "Height", clean(d.height) + " cm"));
            if ((d == null || d.width == null) && (d == null || d.height == null)) body.addView(Ui.paragraph(c, "Ask the atelier for the exact size."));
        }));
        details.addView(accordion(c, "Materials & care", "materials", false, body -> {
            if (p.material != null) body.addView(spec(c, "Material", p.material));
            if (p.color != null) body.addView(spec(c, "Tone", p.color));
            if (p.style != null) body.addView(spec(c, "Style", p.style));
            body.addView(Ui.paragraph(c, "Dust with a soft dry cloth. Keep away from direct sun and heat."));
        }));
        details.addView(accordion(c, "Delivery & returns", "delivery", false, body ->
                body.addView(Ui.paragraph(c, "Shipped by " + atelierName + ". You can follow each piece in your orders, and cancel free of charge until it leaves the workshop."))));
        details.addView(accordion(c, "The atelier", "atelier", true, body -> {
            if (p.atelier != null && !blank(p.atelier.avatarUrl)) body.addView(Ui.thumb(c, p.atelier.avatarUrl, "linen", 72));
            String city = p.atelier != null && p.atelier.atelierProfile != null ? p.atelier.atelierProfile.city : null;
            body.addView(Ui.paragraph(c, atelierName + (city != null ? " · " + city : "")));
            String about = p.atelier != null && p.atelier.atelierProfile != null ? p.atelier.atelierProfile.description : null;
            if (!blank(about)) body.addView(Ui.paragraph(c, about));
            TextView visit = Ui.body(c, "Visit " + atelierName, 14, Ui.INK);
            visit.setBackground(Ui.underline(c, Ui.INK, Color.TRANSPARENT));
            visit.setOnClickListener(v -> {
                if (p.atelier != null) Nav.go("ateliers/" + p.atelier.id);
            });
            visit.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            body.addView(visit);
        }));
        infoBox.addView(details);
    }

    private void addToBag() {
        if (state != AuthState.READY) {
            Nav.go("login");
            return;
        }
        busy = true;
        message = null;
        paintInfo();
        String pid = p.id;
        int qty = quantity;
        Work.run(this, () -> Net.get(Net.api().addToCart(new AddToCart(pid, qty))), (CartView cart) -> {
            Session.setCart(cart);
            messageOk = true;
            message = "Added to your bag.";
            busy = false;
            paintInfo();
        }, problem -> {
            messageOk = false;
            message = problem;
            busy = false;
            paintInfo();
        });
    }

    private void toggleFavorite() {
        if (state != AuthState.READY) {
            Nav.go("login");
            return;
        }
        boolean on = !favorite;
        favorite = on;
        paintInfo();
        String pid = p.id;
        Work.action(this, () -> {
            if (on) Net.get(Net.api().addFavorite("product", pid));
            else Net.get(Net.api().removeFavorite("product", pid));
        }, null, problem -> {
            favorite = !on;
            paintInfo();
        });
    }

    private interface Fill {
        void fill(LinearLayout body);
    }

    private View accordion(Context c, String title, String key, boolean last, Fill fill) {
        boolean isOpen = key.equals(open);
        LinearLayout col = Ui.column(c, 0);
        col.setBackground(last ? ShopScreen.lines(c, Ui.LINE, Color.TRANSPARENT) : Ui.overline(c, Ui.LINE, Color.TRANSPARENT));
        LinearLayout head = Ui.row(c, 0);
        head.setPadding(0, Ui.dp(c, 18), 0, Ui.dp(c, 18));
        head.addView(Ui.caps(c, title, Ui.INK, 11), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        head.addView(Ui.body(c, isOpen ? "−" : "+", 16, Ui.INK));
        head.setOnClickListener(v -> {
            open = isOpen ? null : key;
            paintInfo();
        });
        col.addView(head);
        if (isOpen) {
            LinearLayout body = Ui.column(c, 10);
            body.setPadding(0, 0, 0, Ui.dp(c, 20));
            fill.fill(body);
            col.addView(body);
        }
        return col;
    }

    private static View spec(Context c, String label, String value) {
        LinearLayout r = Ui.row(c, 0);
        r.addView(Ui.body(c, label, 14, Ui.TEXT_MUTED), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        r.addView(Ui.body(c, value, 14, Ui.INK));
        return r;
    }

    private void paintReviews() {
        if (reviewsBox == null || p == null || getContext() == null) return;
        Context c = ctx();
        reviewsBox.removeAllViews();
        LinearLayout col = Ui.column(c, 20);
        col.setBackgroundColor(Ui.NIGHT);
        col.setPadding(Ui.dp(c, Ui.GUTTER), Ui.dp(c, 64), Ui.dp(c, Ui.GUTTER), Ui.dp(c, 64));
        col.addView(Ui.caps(c, "From those who live with it", Ui.BONE_SOFT));
        col.addView(Ui.display(c, p.ratingCount > 0 ? String.format("%.1f", p.ratingAvg) : "—", 96, Ui.BONE));
        col.addView(Ui.paragraph(c, p.ratingCount > 0
                        ? p.ratingCount + " " + (p.ratingCount == 1 ? "review" : "reviews") + ", each from a client who received this piece."
                        : "No reviews yet. Only clients who received this piece can write one.",
                Ui.alpha(Ui.BONE, 0.7f), 15));
        if (reviews != null) {
            for (Review r : reviews) {
                LinearLayout item = Ui.column(c, 14);
                item.setBackground(Ui.overline(c, Ui.BONE_FAINT, Color.TRANSPARENT));
                item.setPadding(0, Ui.dp(c, 24), 0, Ui.dp(c, 24));
                String words = blank(r.comment) ? stars(r.rating) : r.comment;
                TextView quote = Ui.displayItalic(c, "“" + words + "”", 24, Ui.BONE);
                ShopScreen.lineHeight(quote, 30);
                item.addView(quote);
                item.addView(Ui.caps(c, (r.author != null ? r.author.name : "A client") + " — " + monthYear(r.createdAt), Ui.BONE_SOFT));
                col.addView(item);
            }
        }
        reviewsBox.addView(col);
    }

    private void paintRelated() {
        if (relatedBox == null || getContext() == null) return;
        relatedBox.removeAllViews();
        if (related == null || related.isEmpty()) return;
        Context c = ctx();
        LinearLayout col = Ui.column(c, 32);
        col.setPadding(Ui.dp(c, Ui.GUTTER), Ui.dp(c, 64), Ui.dp(c, Ui.GUTTER), Ui.dp(c, 64));
        col.addView(Ui.title(c, "Complete", "the room", 44, Ui.INK, true));
        col.addView(Ui.lineLink(c, "View the collection", v -> Nav.go("shop")));
        for (Product x : related) col.addView(ShopScreen.productCard(c, x, 400, false));
        relatedBox.addView(col);
    }

    private static String stars(int n) {
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < n; i++) b.append('★');
        return b.toString();
    }

    private static String clean(double d) {
        return d % 1.0 == 0.0 ? String.valueOf((int) d) : String.valueOf(d);
    }

    /** "November 2026" */
    static String monthYear(String iso) {
        Instant i = Fmt.instant(iso);
        return i == null ? "" : i.atZone(Fmt.TUNIS).format(DateTimeFormatter.ofPattern("MMMM yyyy", Locale.ENGLISH));
    }

    private static boolean blank(String s) {
        return s == null || s.trim().isEmpty();
    }
}
