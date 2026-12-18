package com.amy.app.ui.screens;

import android.content.Context;
import android.graphics.Paint;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.amy.app.data.Models.AmyUser;
import com.amy.app.data.Models.AtelierProfile;
import com.amy.app.data.Models.Category;
import com.amy.app.data.Models.ItemUpdate;
import com.amy.app.data.Models.MyPiece;
import com.amy.app.data.Models.OrderItem;
import com.amy.app.data.Models.Sale;
import com.amy.app.data.Net;
import com.amy.app.data.Session;
import com.amy.app.data.Work;
import com.amy.app.ui.Nav;
import com.amy.app.ui.Screen;
import com.amy.app.ui.Shell;
import com.amy.app.ui.kit.Fmt;
import com.amy.app.ui.kit.Mood;
import com.amy.app.ui.kit.Ui;

import java.time.Instant;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.function.IntConsumer;

/**
 * The atelier space overview (Kotlin: AtelierSpace.kt → AtelierDashScreen).
 * Also holds the small helpers shared by the other atelier screens of this package (links, rows, labels).
 */
public class AtelierDashScreen extends Screen {
    private List<Sale> sales; // null while loading
    private List<MyPiece> pieces = new ArrayList<>();
    private List<Category> categories;
    private String error;
    private String busy;
    private boolean started = false;
    private Shell.Page page;

    @Override
    protected View build() {
        Context c = ctx();
        if (!started) {
            started = true;
            Work.run(this, () -> Net.get(Net.api().sales(100)).items, list -> {
                sales = list;
                refresh();
                Work.run(this, () -> Net.get(Net.api().myPieces(100)).items, p -> {
                    pieces = p;
                    refresh();
                }, m -> {
                    error = m;
                    refresh();
                });
            }, m -> {
                error = m;
                if (sales == null) sales = new ArrayList<>();
                refresh();
            });
            loadCategories(this, list -> {
                categories = list;
                refresh();
            });
        }
        AmyUser user = Session.currentUser();
        List<Sale> all = sales == null ? new ArrayList<>() : sales;
        boolean loading = sales == null;
        List<Sale> paid = new ArrayList<>();
        for (Sale s : all) if ("paid".equals(s.orderStatus)) paid.add(s);
        List<SaleRow> open = new ArrayList<>();
        for (SaleRow r : saleRows(paid)) if ("pending".equals(r.item.status) || "shipped".equals(r.item.status)) open.add(r);
        LocalDate today = LocalDate.now(Fmt.TUNIS);
        long sold = 0;
        int count = 0;
        for (SaleRow r : saleRows(all)) {
            Instant t = Fmt.instant(r.sale.createdAt);
            if (t == null || "cancelled".equals(r.item.status)) continue;
            LocalDate d = t.atZone(Fmt.TUNIS).toLocalDate();
            if (d.getMonth() == today.getMonth() && d.getYear() == today.getYear()) {
                sold += r.item.priceCents * r.item.quantity;
                count += r.item.quantity;
            }
        }
        int toPrepare = countToPrepare(all);
        int published = 0, drafts = 0;
        for (MyPiece p : pieces) {
            if ("active".equals(p.status)) published++;
            if ("archived".equals(p.status)) drafts++;
        }
        AtelierProfile profile = user == null ? null : user.atelierProfile;
        String shopName = profile != null && profile.shopName != null && !profile.shopName.trim().isEmpty() ? profile.shopName : user != null ? user.name : "";

        page = Shell.space(this, "Atelier", atelierLinks(toPrepare), "atelier", false);

        LinearLayout head = Shell.block(c);
        head.addView(Ui.caps(c, Fmt.today(), Ui.TEXT_MUTED));
        head.addView(Ui.display(c, Ui.withItalic(Fmt.greeting() + ",", shopName, true), 40));
        head.addView(Ui.button(c, "Add a piece", Ui.Kind.SOLID, true, v -> Nav.go("atelier/pieces/new")));
        if (error != null) head.addView(notice(c, false, error));
        int ratingCount = profile == null ? 0 : profile.ratingCount;
        head.addView(Ui.kpis(c, Arrays.asList(
                new Ui.Kpi("Sales — " + today.format(DateTimeFormatter.ofPattern("MMMM", Locale.ENGLISH)), Fmt.price(sold), count + " " + (count == 1 ? "piece" : "pieces"), false),
                new Ui.Kpi("To prepare", String.valueOf(toPrepare), toPrepare > 0 ? "Ship them soon" : "All shipped", toPrepare > 0),
                new Ui.Kpi("Published", String.valueOf(published), drafts > 0 ? drafts + " hidden from the shop" : "Every piece is online", false),
                new Ui.Kpi("Rating", ratingCount > 0 ? String.format("%.1f", profile.ratingAvg) : "—", ratingCount + " verified reviews", false))));
        page.content.addView(head);

        LinearLayout prepare = Shell.block(c, 0);
        prepare.addView(head(c, "To", "prepare", "All orders", () -> Nav.go("atelier/orders")));
        if (open.isEmpty()) prepare.addView(Ui.pad(Ui.muted(c, loading ? "Loading…" : "Nothing to prepare. New orders appear here as soon as they are paid."), 0, 12, 0, 12));
        for (SaleRow r : open) {
            boolean pending = "pending".equals(r.item.status);
            TextView action = underlined(c, pending ? "Mark shipped" : "Mark delivered", 13);
            boolean enabled = !r.item.id.equals(busy);
            action.setEnabled(enabled);
            if (enabled) action.setOnClickListener(v -> {
                busy = r.item.id;
                error = null;
                refresh();
                ItemUpdate body = new ItemUpdate(pending ? "shipped" : "delivered", null, null);
                Work.run(this, () -> {
                    Net.get(Net.api().updateItem(r.sale.orderId, r.item.id, body));
                    return Net.get(Net.api().sales(100)).items;
                }, list -> {
                    sales = list;
                    busy = null;
                    refresh();
                }, m -> {
                    error = m;
                    busy = null;
                    refresh();
                });
            });
            prepare.addView(saleRowView(c, r, action));
        }
        page.content.addView(prepare);

        LinearLayout collection = Shell.block(c, 0);
        collection.addView(head(c, "The", "collection", "All pieces", () -> Nav.go("atelier/pieces")));
        if (pieces.isEmpty()) collection.addView(Ui.pad(Ui.muted(c, loading ? "Loading…" : "Your collection is empty. Add your first piece."), 0, 12, 0, 12));
        for (int i = 0; i < Math.min(6, pieces.size()); i++) {
            MyPiece p = pieces.get(i);
            collection.addView(pieceRow(c, p, categoryName(categories, p.category), false));
        }
        page.content.addView(collection);
        return page.root;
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

    // ── Helpers shared by the atelier screens (package-private) ─────────────────

    static final List<String> STYLES = Arrays.asList("Modern", "Scandinavian", "Art Deco", "Classic", "Mediterranean");
    static final List<String> MATERIALS = Arrays.asList("Solid wood", "Bouclé & wool", "Leather", "Stone", "Brass");
    static final List<String> TONES = Arrays.asList("Bone", "Sand", "Walnut", "Moss", "Clay", "Ink");

    static List<Shell.SpaceLink> atelierLinks(int toPrepare) {
        List<Shell.SpaceLink> l = new ArrayList<>();
        l.add(new Shell.SpaceLink("atelier", "Overview"));
        l.add(new Shell.SpaceLink("atelier/pieces", "Pieces"));
        l.add(new Shell.SpaceLink("atelier/orders", "Orders", toPrepare));
        l.add(new Shell.SpaceLink("atelier/profile", "Atelier profile"));
        return l;
    }

    static int countToPrepare(List<Sale> sales) {
        int n = 0;
        if (sales == null) return 0;
        for (Sale s : sales) {
            if (!"paid".equals(s.orderStatus)) continue;
            for (OrderItem i : s.items) if ("pending".equals(i.status)) n++;
        }
        return n;
    }

    /** The sales, loaded once, for the "Orders" count in the menu. */
    static void loadToPrepare(Screen screen, IntConsumer done) {
        Work.run(screen, () -> Net.get(Net.api().sales(100)).items, list -> done.accept(countToPrepare(list)), m -> { });
    }

    static void loadCategories(Screen screen, Work.Done<List<Category>> done) {
        Work.run(screen, () -> Net.get(Net.api().categories()), done, m -> { });
    }

    static String categoryName(List<Category> categories, String id) {
        if (categories == null) return "";
        for (Category cat : categories) if (cat.id != null && cat.id.equals(id)) return cat.name == null ? "" : cat.name;
        return "";
    }

    static final class SaleRow {
        final Sale sale;
        final OrderItem item;
        final String client;

        SaleRow(Sale sale, OrderItem item, String client) {
            this.sale = sale;
            this.item = item;
            this.client = client;
        }
    }

    static List<SaleRow> saleRows(List<Sale> sales) {
        List<SaleRow> rows = new ArrayList<>();
        for (Sale s : sales) for (OrderItem i : s.items) rows.add(new SaleRow(s, i, shortName(s.customer == null ? null : s.customer.name)));
        return rows;
    }

    /** "Camille Rousseau" → "Camille R." */
    static String shortName(String name) {
        String[] parts = (name == null ? "A client" : name).split(" ", -1);
        return parts.length > 1 && !parts[1].isEmpty() ? parts[0] + " " + parts[1].charAt(0) + "." : parts[0];
    }

    /** { label, tone } of an order line. */
    static String[] itemBadge(String status) {
        switch (status == null ? "" : status) {
            case "pending": return new String[]{"Confirmed — to prepare", "gold"};
            case "shipped": return new String[]{"Shipped", "wait"};
            case "delivered": return new String[]{"Delivered", "ok"};
            case "cancelled": return new String[]{"Cancelled", "off"};
            default: return new String[]{status, "wait"};
        }
    }

    static String pieceStatus(MyPiece p) {
        return "active".equals(p.status) ? "Published" : "hidden".equals(p.status) ? "Hidden by Amy" : "Draft";
    }

    static String stockText(int stock) {
        return stock + (stock == 0 ? " — sold out" : stock <= 2 ? " — low" : "");
    }

    static String at(String iso, String pattern) {
        return DesignerDashScreen.at(iso, pattern);
    }

    static TextView notice(Context c, boolean ok, String message) {
        return DesignerDashScreen.notice(c, ok, message);
    }

    static TextView underlined(Context c, String text, float sp) {
        TextView t = Ui.body(c, text, sp, Ui.INK);
        t.setPaintFlags(t.getPaintFlags() | Paint.UNDERLINE_TEXT_FLAG);
        return t;
    }

    /** "← All pieces" */
    static TextView backLink(Context c, String text, String path) {
        TextView t = Ui.body(c, text, 13, Ui.TEXT_MUTED);
        t.setOnClickListener(v -> Nav.go(path));
        t.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return t;
    }

    static LinearLayout head(Context c, String plain, String italic, String link, Runnable onLink) {
        return DesignerDashScreen.sectionHead(c, plain, italic, link, onLink);
    }

    static LinearLayout pieceRow(Context c, MyPiece p, String category, boolean showStyle) {
        String cover = p.imageUrls.isEmpty() ? null : p.imageUrls.get(0);
        View left = Ui.thumb(c, cover, Mood.moodFor(p.id, p.color), 56);
        LinearLayout middle = Ui.column(c, 0);
        middle.addView(Ui.display(c, p.name, 18));
        List<String> line = new ArrayList<>();
        for (String s : new String[]{category, showStyle && p.style != null ? p.style : "", Fmt.price(p.priceCents, p.currency)}) if (s != null && !s.trim().isEmpty()) line.add(s);
        middle.addView(Ui.muted(c, String.join(" · ", line), 12));
        LinearLayout r = Ui.row(c, 10);
        r.addView(Ui.body(c, "Stock " + stockText(p.stock), 12, p.stock <= 2 ? Ui.DANGER : Ui.TEXT_BODY));
        String tone = "active".equals(p.status) ? "ok" : "hidden".equals(p.status) && showStyle ? "bad" : "off";
        r.addView(Ui.badge(c, pieceStatus(p), tone));
        middle.addView(r);
        LinearLayout row = Ui.listRow(c, left, underlined(c, "Edit", 13), middle);
        String id = p.id;
        row.setOnClickListener(v -> Nav.go("atelier/pieces/" + id));
        return row;
    }

    static LinearLayout saleRowView(Context c, SaleRow r, View action) {
        String[] badge = itemBadge(r.item.status);
        LinearLayout middle = Ui.column(c, 0);
        LinearLayout top = Ui.row(c, 0);
        top.addView(Ui.weight(Ui.body(c, r.sale.number(), 13, Ui.INK), 1f));
        top.addView(Ui.muted(c, at(r.sale.createdAt, "d MMM"), 12));
        middle.addView(top);
        middle.addView(Ui.display(c, r.item.name, 18));
        middle.addView(Ui.muted(c, r.client + " · Qty " + r.item.quantity + " · " + Fmt.price(r.item.priceCents * r.item.quantity), 12));
        middle.addView(Ui.badge(c, badge[0], badge[1]));
        LinearLayout row = Ui.listRow(c, null, action, middle);
        String orderId = r.sale.orderId;
        row.setOnClickListener(v -> Nav.go("atelier/orders/" + orderId));
        return row;
    }
}
