package com.amy.app.ui.screens;

import android.content.Context;
import android.graphics.Color;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.core.widget.TextViewCompat;

import com.amy.app.data.Models.Category;
import com.amy.app.data.Models.Paged;
import com.amy.app.data.Models.Product;
import com.amy.app.data.Net;
import com.amy.app.data.Work;
import com.amy.app.ui.Nav;
import com.amy.app.ui.Screen;
import com.amy.app.ui.Shell;
import com.amy.app.ui.kit.Flow;
import com.amy.app.ui.kit.Fmt;
import com.amy.app.ui.kit.Mood;
import com.amy.app.ui.kit.PhotoView;
import com.amy.app.ui.kit.Ui;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The shop: collections (list + filters). Same lists, texts and order as amy-web/src/app/features/shop.
 * Also holds the product card shared with the piece and atelier pages.
 */
public class ShopScreen extends Screen {

    static final String[] STYLES = {"Modern", "Scandinavian", "Art Deco", "Classic", "Mediterranean"};
    static final String[] MATERIALS = {"Solid wood", "Bouclé & wool", "Leather", "Stone", "Brass"};
    static final String[] TONE_NAMES = {"Bone", "Sand", "Walnut", "Moss", "Clay", "Ink"};
    static final int[] TONE_COLORS = {0xFFEFE9DF, 0xFFCFC4B2, 0xFF4A3528, 0xFF3D4033, 0xFF9C6A4F, 0xFF14120F};

    private static final class PriceRange {
        final String key, label;
        final Long min, max;

        PriceRange(String key, String label, Long min, Long max) {
            this.key = key; this.label = label; this.min = min; this.max = max;
        }
    }

    private static final PriceRange[] PRICES = {
            new PriceRange("under-1000", "Under 1 000 TND", null, 100_000L),
            new PriceRange("1000-3000", "1 000 — 3 000 TND", 100_000L, 300_000L),
            new PriceRange("3000-5000", "3 000 — 5 000 TND", 300_000L, 500_000L),
            new PriceRange("over-5000", "Over 5 000 TND", 500_000L, null),
    };
    private static final String[][] SORTS = {{"newest", "Newest"}, {"price_asc", "Price, ascending"}, {"price_desc", "Price, descending"}, {"rating", "Best rated"}};
    private static final Map<String, String> INTROS = new HashMap<>();

    static {
        INTROS.put("", "Furniture and objects from independent ateliers — each piece with the name of the hands behind it.");
        INTROS.put("seating", "Lounge chairs, sofas and daybeds from independent ateliers — each made to order, each with the name of the hands behind it.");
        INTROS.put("tables", "Dining, coffee and side tables in solid wood, stone and brass.");
        INTROS.put("storage", "Sideboards and cabinets built to last for generations.");
        INTROS.put("lighting", "Pendants and lamps in blown glass, brass and ceramic, for warm evenings.");
        INTROS.put("decor", "Bowls, vases and small objects to finish a room.");
    }

    private static final int PAGE = 12;

    // ── Shared pieces (also used by ProductScreen and AtelierScreen) ──

    /** One piece in a list: photo (or its gradient), name and price, atelier. */
    static LinearLayout productCard(Context c, Product p, int heightDp, boolean showAtelier) {
        String mood = Mood.moodFor(p.id, p.color);
        LinearLayout col = Ui.column(c, 12);
        col.setOnClickListener(v -> Nav.go("shop/" + p.id));
        FrameLayout box = new FrameLayout(c);
        PhotoView photo = new PhotoView(c).mood(mood);
        photo.url(p.firstPhoto());
        box.addView(photo, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(c, heightDp)));
        String badge = p.stock == 0 ? "Sold out" : p.stock <= 3 ? "Last pieces" : null;
        if (badge != null) {
            TextView b = Ui.caps(c, badge, Ui.INK, 9);
            b.setBackgroundColor(Ui.BONE);
            b.setPadding(Ui.dp(c, 10), Ui.dp(c, 5), Ui.dp(c, 10), Ui.dp(c, 5));
            FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP | Gravity.START);
            lp.setMargins(Ui.dp(c, 16), Ui.dp(c, 16), 0, 0);
            box.addView(b, lp);
        }
        col.addView(box, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        LinearLayout r = Ui.row(c, 0);
        r.setGravity(Gravity.BOTTOM);
        TextView name = Ui.display(c, p.name, 24);
        lineHeight(name, 26);
        r.addView(name, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        r.addView(Ui.body(c, Fmt.price(p.priceCents, p.currency), 13, Ui.INK));
        col.addView(r);
        if (showAtelier) col.addView(Ui.caps(c, p.atelier == null ? "" : p.atelier.shopName(), Ui.TEXT_MUTED));
        return col;
    }

    /** The product card with the page padding around it (16 on the sides, 48 under). */
    static View paddedCard(Context c, Product p, int heightDp, boolean showAtelier) {
        LinearLayout card = productCard(c, p, heightDp, showAtelier);
        card.setPadding(Ui.dp(c, Ui.GUTTER), 0, Ui.dp(c, Ui.GUTTER), Ui.dp(c, 48));
        return card;
    }

    static void lineHeight(TextView t, float sp) {
        int px = Math.round(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, sp, t.getResources().getDisplayMetrics()));
        TextViewCompat.setLineHeight(t, px);
    }

    /** A line above and a line under (Compose's overline().underline()). */
    static Drawable lines(Context c, int color, int fill) {
        GradientDrawable back = new GradientDrawable();
        back.setColor(fill);
        GradientDrawable top = new GradientDrawable();
        top.setColor(color);
        GradientDrawable bottom = new GradientDrawable();
        bottom.setColor(color);
        LayerDrawable layers = new LayerDrawable(new Drawable[]{back, top, bottom});
        int w = Ui.dp(c, 1);
        layers.setLayerHeight(1, w);
        layers.setLayerGravity(1, Gravity.TOP);
        layers.setLayerHeight(2, w);
        layers.setLayerGravity(2, Gravity.BOTTOM);
        return layers;
    }

    // ── State ──

    private String category = "";
    private String sort = "newest";
    private String style, material, color, priceKey;
    private boolean panelOpen = false;

    private List<Category> categories; // null while loading
    private final List<Product> products = new ArrayList<>();
    private int total = 0;
    private int page = 1;
    private boolean loading = true;
    private String error;
    private int generation = 0;
    private boolean started = false;

    private LinearLayout content;

    @Override
    protected View build() {
        if (!started) {
            started = true;
            String start = query("category");
            category = start == null ? "" : start;
        }
        Shell.Page shell = Shell.page(this, "shop", false, true);
        content = shell.content;
        paint();
        if (categories == null) {
            Work.run(this, () -> {
                List<Category> all = Net.get(Net.api().categories());
                List<Category> top = new ArrayList<>();
                if (all != null) for (Category c : all) if (c.parent == null) top.add(c);
                return top;
            }, list -> {
                categories = list;
                if (!category.isEmpty()) load(1);
                else paint();
            }, message -> {
                // The categories could not load: show the pieces without the category filter.
                categories = new ArrayList<>();
                if (!category.isEmpty()) load(1);
                else paint();
            });
        }
        filtersChanged();
        return shell.root;
    }

    private PriceRange priceRange() {
        for (PriceRange r : PRICES) if (r.key.equals(priceKey)) return r;
        return null;
    }

    private Category currentCategory() {
        if (categories == null || category.isEmpty()) return null;
        for (Category c : categories) if (category.equals(c.slug)) return c;
        return null;
    }

    private Map<String, String> filters(int p) {
        Map<String, String> m = new LinkedHashMap<>();
        Category cat = currentCategory();
        if (cat != null) m.put("category", cat.id);
        m.put("sort", sort);
        if (style != null) m.put("style", style);
        if (material != null) m.put("material", material);
        if (color != null) m.put("color", color);
        PriceRange r = priceRange();
        if (r != null) {
            if (r.min != null) m.put("minPrice", r.min.toString());
            if (r.max != null) m.put("maxPrice", r.max.toString());
        }
        m.put("page", String.valueOf(p));
        m.put("limit", String.valueOf(PAGE));
        return m;
    }

    /** A filter changed: start again from the first page (once the categories are known, when one is chosen). */
    private void filtersChanged() {
        if (!category.isEmpty() && categories == null) {
            paint();
            return;
        }
        load(1);
    }

    private void load(int p) {
        loading = true;
        error = null;
        int gen = ++generation;
        Map<String, String> f = filters(p);
        paint();
        Work.run(this, () -> Net.get(Net.api().products(f)), (Paged<Product> result) -> {
            if (gen != generation) return;
            if (p == 1) products.clear();
            products.addAll(result.items);
            total = result.total;
            page = p;
            loading = false;
            paint();
        }, message -> {
            if (gen != generation) return;
            error = message;
            loading = false;
            paint();
        });
    }

    private void remove(String key) {
        switch (key) {
            case "category": category = ""; break;
            case "style": style = null; break;
            case "material": material = null; break;
            case "color": color = null; break;
            default: priceKey = null; break;
        }
        filtersChanged();
    }

    private void clearAll() {
        category = "";
        style = null;
        material = null;
        color = null;
        priceKey = null;
        filtersChanged();
    }

    private void paint() {
        if (content == null || getContext() == null) return;
        Context c = ctx();
        content.removeAllViews();
        int gutter = Ui.dp(c, Ui.GUTTER);
        Category cat = currentCategory();
        String categoryName = cat == null ? null : cat.name;

        // Intro
        LinearLayout intro = Ui.column(c, 20);
        intro.setPadding(gutter, Ui.dp(c, 56), gutter, Ui.dp(c, 40));
        TextView caption = Ui.caps(c, "Amy — Collections" + (categoryName != null ? " — " + categoryName : ""), Ui.TEXT_MUTED);
        caption.setOnClickListener(v -> {
            category = "";
            filtersChanged();
        });
        intro.addView(caption);
        intro.addView(Ui.title(c, categoryName != null ? categoryName : "Collections", "", 58));
        String introText = INTROS.get(category);
        intro.addView(Ui.paragraph(c, introText != null ? introText : INTROS.get("")));
        content.addView(intro);

        // Bar: filter, categories, sort
        LinearLayout bar = Ui.column(c, 0);
        bar.setBackground(lines(c, Ui.LINE, Color.TRANSPARENT));
        bar.setPadding(gutter, Ui.dp(c, 8), gutter, Ui.dp(c, 8));
        Flow tabs = Ui.flow(c, 24, 0);
        TextView filter = Ui.caps(c, "Filter " + (panelOpen ? "⌃" : "⌄"), Ui.INK, 11);
        filter.setPadding(0, Ui.dp(c, 14), 0, Ui.dp(c, 14));
        filter.setOnClickListener(v -> {
            panelOpen = !panelOpen;
            paint();
        });
        tabs.addView(filter);
        if (categories != null) {
            for (Category k : categories) {
                boolean on = k.slug.equals(category);
                TextView t = Ui.caps(c, k.name, Ui.INK, 11);
                if (on) {
                    // 14 dp of the row around a line drawn 4 dp under the text
                    LinearLayout wrap = Ui.column(c, 0);
                    wrap.setPadding(0, Ui.dp(c, 14), 0, Ui.dp(c, 14));
                    t.setPadding(0, 0, 0, Ui.dp(c, 4));
                    t.setBackground(Ui.underline(c, Ui.INK, Color.TRANSPARENT));
                    wrap.addView(t);
                    wrap.setOnClickListener(v -> {
                        category = "";
                        filtersChanged();
                    });
                    tabs.addView(wrap);
                } else {
                    t.setPadding(0, Ui.dp(c, 14), 0, Ui.dp(c, 14));
                    t.setOnClickListener(v -> {
                        category = k.slug;
                        filtersChanged();
                    });
                    tabs.addView(t);
                }
            }
        }
        bar.addView(tabs);
        Ui.Select sortSelect = Ui.select(c, "Sort", SORTS, sort, true).onPick(v -> {
            sort = v;
            filtersChanged();
        });
        sortSelect.view.setPadding(0, Ui.dp(c, 8), 0, Ui.dp(c, 8));
        bar.addView(sortSelect.view);
        content.addView(bar);

        // Filter panel
        if (panelOpen) {
            LinearLayout panel = Ui.column(c, 24);
            panel.setBackground(Ui.underline(c, Ui.LINE, Ui.PAPER));
            Ui.pad(panel, Ui.GUTTER);
            panel.addView(filterChecks(c, "Style", STYLES, style, it -> {
                style = it.equals(style) ? null : it;
                filtersChanged();
            }));
            panel.addView(filterChecks(c, "Material", MATERIALS, material, it -> {
                material = it.equals(material) ? null : it;
                filtersChanged();
            }));
            LinearLayout tone = Ui.column(c, 12);
            tone.addView(Ui.caps(c, "Tone", Ui.TEXT_MUTED));
            LinearLayout swatches = Ui.row(c, 12);
            for (int i = 0; i < TONE_NAMES.length; i++) {
                String name = TONE_NAMES[i];
                boolean on = name.equals(color);
                View dot = new View(c);
                GradientDrawable circle = new GradientDrawable();
                circle.setShape(GradientDrawable.OVAL);
                circle.setColor(TONE_COLORS[i]);
                circle.setStroke(Ui.dp(c, on ? 2 : 1), on ? Ui.INK : Ui.LINE);
                dot.setBackground(circle);
                dot.setOnClickListener(v -> {
                    color = name.equals(color) ? null : name;
                    filtersChanged();
                });
                swatches.addView(dot, new LinearLayout.LayoutParams(Ui.dp(c, 32), Ui.dp(c, 32)));
            }
            tone.addView(swatches);
            panel.addView(tone);
            String[] priceLabels = new String[PRICES.length];
            for (int i = 0; i < PRICES.length; i++) priceLabels[i] = PRICES[i].label;
            PriceRange chosen = priceRange();
            panel.addView(filterChecks(c, "Price", priceLabels, chosen == null ? null : chosen.label, label -> {
                for (PriceRange r : PRICES) {
                    if (r.label.equals(label)) {
                        priceKey = r.key.equals(priceKey) ? null : r.key;
                        break;
                    }
                }
                filtersChanged();
            }));
            content.addView(panel);
        }

        // Status: the chosen filters and the count
        List<String[]> chips = new ArrayList<>();
        if (categoryName != null) chips.add(new String[]{"category", categoryName});
        if (style != null) chips.add(new String[]{"style", style});
        if (material != null) chips.add(new String[]{"material", material});
        if (color != null) chips.add(new String[]{"color", color});
        PriceRange range = priceRange();
        if (range != null) chips.add(new String[]{"price", range.label});

        LinearLayout status = Ui.row(c, 0);
        status.setPadding(gutter, Ui.dp(c, 20), gutter, Ui.dp(c, 20));
        Flow chipRow = Ui.flow(c, 8, 8);
        for (String[] chip : chips) {
            TextView t = Ui.body(c, chip[1] + "  ×", 13, Ui.INK);
            t.setLineSpacing(0, 1f);
            t.setBackground(Ui.border(c, Ui.LINE, Color.TRANSPARENT));
            t.setPadding(Ui.dp(c, 12), Ui.dp(c, 6), Ui.dp(c, 12), Ui.dp(c, 6));
            t.setOnClickListener(v -> remove(chip[0]));
            chipRow.addView(t);
        }
        if (chips.size() > 1) {
            TextView clear = Ui.caps(c, "Clear all");
            Ui.pad(clear, 8);
            clear.setOnClickListener(v -> clearAll());
            chipRow.addView(clear);
        }
        status.addView(chipRow, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        status.addView(Ui.caps(c, loading && products.isEmpty() ? "Loading…" : total + " " + (total == 1 ? "piece" : "pieces"), Ui.TEXT_MUTED));
        content.addView(status);

        // The pieces
        if (error != null) {
            content.addView(Ui.problem(c, error, () -> load(1)));
        } else if (!loading && products.isEmpty()) {
            content.addView(Ui.empty(c, "Nothing here yet.", "No piece matches these filters. Try removing one.",
                    chips.isEmpty() ? null : "Clear the filters", this::clearAll));
        } else {
            for (int i = 0; i < products.size(); i++) {
                if (i == 2) content.addView(quietEdit(c));
                content.addView(paddedCard(c, products.get(i), 480, true));
            }
            if (total > 0) {
                LinearLayout more = Ui.column(c, 16);
                more.setGravity(Gravity.CENTER_HORIZONTAL);
                more.setPadding(gutter, gutter, gutter, gutter + Ui.dp(c, 48));
                more.addView(Ui.muted(c, "Showing " + products.size() + " of " + total, 13));
                FrameLayout track = new FrameLayout(c);
                track.setBackgroundColor(Ui.LINE);
                View fill = new View(c);
                fill.setBackgroundColor(Ui.INK);
                float share = Math.min(1f, products.size() / (float) total);
                track.addView(fill, new FrameLayout.LayoutParams(Math.round(Ui.dp(c, 200) * share), Ui.dp(c, 1)));
                more.addView(track, new LinearLayout.LayoutParams(Ui.dp(c, 200), Ui.dp(c, 1)));
                if (products.size() < total) {
                    more.addView(Ui.lineLink(c, loading ? "Loading…" : "Load more pieces", v -> {
                        if (!loading) load(page + 1);
                    }));
                }
                content.addView(more);
            }
        }
    }

    private interface OnToggle {
        void toggle(String value);
    }

    private static View filterChecks(Context c, String title, String[] options, String selected, OnToggle onToggle) {
        LinearLayout col = Ui.column(c, 0);
        TextView t = Ui.caps(c, title, Ui.TEXT_MUTED);
        t.setPadding(0, 0, 0, Ui.dp(c, 4));
        col.addView(t);
        for (String o : options) {
            Ui.Check check = Ui.check(c, o, o.equals(selected)).onToggle(on -> onToggle.toggle(o));
            col.addView(check.view);
        }
        return col;
    }

    private static View quietEdit(Context c) {
        int gutter = Ui.dp(c, Ui.GUTTER);
        FrameLayout outer = new FrameLayout(c);
        outer.setPadding(gutter, 0, gutter, Ui.dp(c, 48));
        LinearLayout box = Ui.column(c, 20);
        box.setGravity(Gravity.BOTTOM);
        box.setBackground(new Mood("salon"));
        Ui.pad(box, 28);
        box.setOnClickListener(v -> Nav.home());
        box.addView(Ui.caps(c, "The Quiet Collection", Ui.BONE_SOFT));
        box.addView(Ui.title(c, "Twelve pieces for", "slow evenings", 36, Ui.BONE, false));
        box.addView(Ui.lineLink(c, "Discover the edit", Ui.BONE, v -> Nav.home()));
        outer.addView(box, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(c, 460)));
        return outer;
    }
}
