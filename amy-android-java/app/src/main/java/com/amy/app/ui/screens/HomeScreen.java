package com.amy.app.ui.screens;

import android.content.Context;
import android.graphics.Color;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.core.widget.TextViewCompat;

import com.amy.app.data.Models.Designer;
import com.amy.app.data.Models.DesignerProfile;
import com.amy.app.data.Models.PortfolioItem;
import com.amy.app.data.Models.Product;
import com.amy.app.data.Models.PublicAtelier;
import com.amy.app.data.Net;
import com.amy.app.data.Work;
import com.amy.app.ui.Nav;
import com.amy.app.ui.Screen;
import com.amy.app.ui.Shell;
import com.amy.app.ui.kit.Fmt;
import com.amy.app.ui.kit.Fonts;
import com.amy.app.ui.kit.Mood;
import com.amy.app.ui.kit.PhotoView;
import com.amy.app.ui.kit.Ui;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** The home page — the same blocks as amy-web/src/app/features/home, filled with real pieces, ateliers and designers from the API. */
public class HomeScreen extends Screen {

    private static final class Way {
        final String n, title, link, cta, mood, photo, text;

        Way(String n, String title, String link, String cta, String mood, String photo, String text) {
            this.n = n; this.title = title; this.link = link; this.cta = cta; this.mood = mood; this.photo = photo; this.text = text;
        }
    }

    /** One project from a designer's portfolio, with who made it. */
    private static final class Project {
        final String title, image, caption, designer, designerId;

        Project(String title, String image, String caption, String designer, String designerId) {
            this.title = title; this.image = image; this.caption = caption; this.designer = designer; this.designerId = designerId;
        }
    }

    /** Everything the home page shows from the API. Each list loads on its own: if one fails, the rest still fills in. */
    private static final class HomeData {
        final List<Product> withPhoto = new ArrayList<>();
        final List<Designer> designers;
        final List<String> ateliers;
        final List<Project> projects = new ArrayList<>();
        final String heroPhoto;
        final List<Project> rooms = new ArrayList<>();
        final Product season;
        final List<Product> pieces = new ArrayList<>();
        final Designer featured;
        final List<Way> ways = new ArrayList<>();

        HomeData(List<Product> products, List<Designer> designers, List<String> ateliers) {
            this.designers = designers;
            this.ateliers = ateliers;
            // Pieces that have a photo, newest first.
            for (Product p : products) if (p.imageUrls != null && !p.imageUrls.isEmpty()) withPhoto.add(p);

            // Every portfolio project, taking one from each designer in turn so the page mixes them.
            List<List<Project>> lists = new ArrayList<>();
            for (Designer d : designers) {
                List<Project> l = new ArrayList<>();
                for (PortfolioItem it : d.profile().portfolio) {
                    if (it.imageUrls == null || it.imageUrls.isEmpty()) continue;
                    l.add(new Project(it.title, it.imageUrls.get(0), captionOf(it.description == null ? "" : it.description), d.name, d.id));
                }
                lists.add(l);
            }
            int i = 0;
            while (true) {
                boolean any = false;
                for (List<Project> l : lists) {
                    if (i < l.size()) {
                        any = true;
                        projects.add(l.get(i));
                    }
                }
                if (!any) break;
                i++;
            }

            // Each section uses different photos, so nothing appears twice.
            heroPhoto = projects.size() > 0 ? projects.get(0).image : null;
            for (int k = 3; k < projects.size() && rooms.size() < 2; k++) rooms.add(projects.get(k));

            // The most precious piece with a photo becomes "piece of the season".
            Product best = null;
            for (Product p : withPhoto) if (best == null || p.priceCents > best.priceCents) best = p;
            season = best;
            for (Product p : withPhoto) {
                if (pieces.size() >= 4) break;
                if (season == null || !eq(p.id, season.id)) pieces.add(p);
            }

            // A designer with a portrait and words of their own, for the quote.
            List<Designer> withPortrait = new ArrayList<>();
            for (Designer d : designers) if (!blank(d.avatarUrl)) withPortrait.add(d);
            Designer f = null;
            for (Designer d : withPortrait) {
                DesignerProfile pr = d.profile();
                if (!blank(pr.tagline) || !blank(pr.bio)) {
                    f = d;
                    break;
                }
            }
            if (f == null && !withPortrait.isEmpty()) f = withPortrait.get(0);
            featured = f;

            String ateliersPhoto = null;
            for (Product p : withPhoto) {
                if (season == null || !eq(p.id, season.id)) {
                    ateliersPhoto = p.firstPhoto();
                    break;
                }
            }
            ways.add(new Way("I", "The Studio", "studio", "Begin a project", "stone", projects.size() > 1 ? projects.get(1).image : null,
                    "Compose each room on a moodboard — pieces, materials, colors and notes — with your budget kept beside it."));
            ways.add(new Way("II", "The Ateliers", "shop", "Explore the collection", "walnut", ateliersPhoto,
                    "Furniture from independent makers, with exact dimensions, materials and the hands behind each piece."));
            ways.add(new Way("III", "The Designers", "designers", "Meet the designers", "linen", projects.size() > 2 ? projects.get(2).image : null,
                    "Choose an interior designer by style and city, and request a consultation online or at home."));
        }
    }

    private static boolean eq(String a, String b) {
        return a == null ? b == null : a.equals(b);
    }

    private static boolean blank(String s) {
        return s == null || s.trim().isEmpty();
    }

    private static HomeData loadHome() {
        List<Product> products = new ArrayList<>();
        List<Designer> designers = new ArrayList<>();
        List<String> ateliers = new ArrayList<>();
        try {
            Map<String, String> q = new HashMap<>();
            q.put("sort", "newest");
            q.put("limit", "24");
            products = Net.get(Net.api().products(q)).items;
        } catch (Exception ignored) {
            // the rest still fills in
        }
        try {
            Map<String, String> q = new HashMap<>();
            q.put("limit", "12");
            designers = Net.get(Net.api().designers(q)).items;
        } catch (Exception ignored) {
            // the rest still fills in
        }
        try {
            for (PublicAtelier a : Net.get(Net.api().ateliers(50, "name")).items) {
                String name = a.shopName();
                if (name != null && !name.trim().isEmpty()) ateliers.add(name);
            }
        } catch (Exception ignored) {
            // the rest still fills in
        }
        return new HomeData(products == null ? new ArrayList<>() : products, designers == null ? new ArrayList<>() : designers, ateliers);
    }

    /** "bedroom · Modern Luxury · 2026\n…" → "Bedroom · Modern Luxury" */
    private static String captionOf(String description) {
        String first = description.split("\\r?\\n", -1)[0];
        if (!first.contains("·")) return "";
        StringBuilder b = new StringBuilder();
        for (String part : first.split("·")) {
            String t = part.trim();
            if (t.isEmpty() || t.matches("^\\d{4}$")) continue;
            if (b.length() > 0) b.append(" · ");
            b.append(t.substring(0, 1).toUpperCase(Locale.ROOT)).append(t.substring(1));
        }
        return b.toString();
    }

    private static String firstSentence(String text) {
        String[] parts = text.trim().split("(?<=[.!?])\\s");
        String s = parts.length > 0 ? parts[0] : "";
        return s.length() > 180 ? "" : s;
    }

    private static void lineHeight(TextView t, float sp) {
        int px = Math.round(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, sp, t.getResources().getDisplayMetrics()));
        TextViewCompat.setLineHeight(t, px);
    }

    private LinearLayout content;

    @Override
    protected View build() {
        Shell.Page page = Shell.page(this, "home", true, true);
        content = page.content;
        // While it loads (or if the API has nothing yet) the soft gradient "photos" stay in their place.
        paint(new HomeData(new ArrayList<>(), new ArrayList<>(), new ArrayList<>()));
        Work.run(this, HomeScreen::loadHome, this::paint, null);
        return page.root;
    }

    private void paint(HomeData data) {
        Context c = ctx();
        content.removeAllViews();
        int gutter = Ui.dp(c, Ui.GUTTER);

        // Hero: the header floats over this "photo".
        FrameLayout hero = new FrameLayout(c);
        hero.setBackground(new Mood("salon"));
        if (data.heroPhoto != null) {
            PhotoView photo = new PhotoView(c).mood("salon");
            photo.url(data.heroPhoto);
            hero.addView(photo, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
            View shade = new View(c);
            shade.setBackgroundColor(Ui.alpha(Ui.NIGHT, 0.45f));
            hero.addView(shade, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        }
        LinearLayout heroText = Ui.column(c, 28);
        heroText.setPadding(gutter, 0, gutter, Ui.dp(c, 72));
        heroText.addView(Ui.caps(c, "Autumn – Winter 2026 · The Quiet Collection", Ui.alpha(Ui.BONE, 0.75f), 11));
        TextView heroTitle = Ui.display(c, Ui.withItalic("The art of living,", "composed.", true), 58, Ui.BONE);
        lineHeight(heroTitle, 53);
        heroText.addView(heroTitle);
        heroText.addView(Ui.paragraph(c, "Furniture from independent ateliers, the eye of leading interior designers, and a studio to compose every room.",
                Ui.alpha(Ui.BONE, 0.8f), 15));
        heroText.addView(Ui.lineLink(c, "Discover the collection", Ui.BONE, v -> Nav.go("shop")));
        hero.addView(heroText, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM | Gravity.START));
        if (data.heroPhoto == null) {
            TextView credit = Ui.caps(c, "Photograph — evening salon", Ui.BONE_SOFT);
            FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM | Gravity.START);
            int m = Ui.dp(c, 20);
            lp.setMargins(m, m, m, m);
            hero.addView(credit, lp);
        }
        content.addView(hero, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(c, 780)));

        // Statement
        LinearLayout statement = Ui.column(c, 40);
        statement.setGravity(Gravity.CENTER_HORIZONTAL);
        statement.setPadding(gutter, Ui.dp(c, 96), gutter, Ui.dp(c, 96));
        statement.addView(Ui.caps(c, "Amy — Est. 2026", Ui.TEXT_MUTED));
        TextView words = Ui.display(c, Ui.italicMiddle("A home is never bought in one afternoon. It is ", "gathered", " — piece by piece, room by room — with the people who make it."), 32, Ui.INK);
        lineHeight(words, 39);
        words.setGravity(Gravity.CENTER_HORIZONTAL);
        statement.addView(words);
        View rule = new View(c);
        rule.setBackgroundColor(Ui.INK);
        statement.addView(rule, new LinearLayout.LayoutParams(Ui.dp(c, 1), Ui.dp(c, 96)));
        content.addView(statement);

        // Three ways in
        for (Way w : data.ways) {
            LinearLayout col = Ui.column(c, 24);
            col.setPadding(gutter, 0, gutter, Ui.dp(c, 64));
            col.setOnClickListener(v -> Nav.go(w.link));
            col.addView(Ui.photo(c, w.photo, w.mood, 440));
            LinearLayout r = Ui.row(c, 20);
            r.setGravity(Gravity.TOP);
            r.addView(Ui.displayItalic(c, w.n, 22, Ui.TEXT_MUTED));
            LinearLayout text = Ui.column(c, 16);
            text.addView(Ui.display(c, w.title, 40));
            text.addView(Ui.paragraph(c, w.text));
            text.addView(Ui.lineLink(c, w.cta, v -> Nav.go(w.link)));
            r.addView(text, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            col.addView(r);
            content.addView(col);
        }

        // Piece of the season: the most precious piece in the shop
        Product p = data.season;
        if (p != null) {
            LinearLayout season = Ui.column(c, 0);
            season.setBackgroundColor(Ui.NIGHT);
            season.setOnClickListener(v -> Nav.go("shop/" + p.id));
            season.addView(Ui.photo(c, p.firstPhoto(), "walnut", 480));
            LinearLayout inner = Ui.column(c, 28);
            inner.setPadding(gutter, Ui.dp(c, 56), gutter, Ui.dp(c, 56));
            inner.addView(Ui.caps(c, "Piece of the season", Ui.BONE_SOFT));
            TextView name = Ui.display(c, p.name, 56, Ui.BONE);
            lineHeight(name, 53);
            inner.addView(name);
            if (!blank(p.description)) inner.addView(Ui.paragraph(c, p.description, Ui.alpha(Ui.BONE, 0.75f), 15));
            LinearLayout facts = Ui.row(c, 32);
            facts.setGravity(Gravity.TOP);
            facts.setBackground(Ui.overline(c, Ui.BONE_FAINT, Color.TRANSPARENT));
            facts.setPadding(0, Ui.dp(c, 20), 0, 0);
            facts.addView(Ui.fact(c, "Atelier", p.atelier == null ? "" : p.atelier.shopName(), true));
            facts.addView(Ui.fact(c, "Price", Fmt.price(p.priceCents, p.currency), true));
            if (!blank(p.material)) facts.addView(Ui.fact(c, "Material", p.material, true));
            inner.addView(facts, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            inner.addView(Ui.lineLink(c, "Discover the piece", Ui.BONE, v -> Nav.go("shop/" + p.id)));
            season.addView(inner);
            content.addView(season);
        }

        // New from the ateliers
        LinearLayout fresh = Ui.column(c, 36);
        fresh.setBackground(Ui.overline(c, Ui.BONE_FAINT, Ui.NIGHT));
        fresh.setPadding(gutter, Ui.dp(c, 64), gutter, Ui.dp(c, 64));
        fresh.addView(Ui.title(c, "New from", "the ateliers", 44, Ui.BONE, true));
        fresh.addView(Ui.lineLink(c, "View all pieces", Ui.BONE, v -> Nav.go("shop")));
        if (data.pieces.isEmpty()) {
            fresh.addView(Ui.paragraph(c, "The first pieces from the ateliers arrive soon.", Ui.alpha(Ui.BONE, 0.7f), 15));
        }
        for (Product piece : data.pieces) {
            LinearLayout card = Ui.column(c, 14);
            card.setOnClickListener(v -> Nav.go("shop/" + piece.id));
            card.addView(Ui.photo(c, piece.firstPhoto(), "linen", 360));
            LinearLayout r = Ui.row(c, 0);
            r.setGravity(Gravity.BOTTOM);
            r.addView(Ui.display(c, piece.name, 22, Ui.BONE), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            r.addView(Ui.body(c, Fmt.price(piece.priceCents, piece.currency), 13, Ui.alpha(Ui.BONE, 0.7f)));
            card.addView(r);
            card.addView(Ui.caps(c, piece.atelier == null ? "" : piece.atelier.shopName(), Ui.alpha(Ui.BONE, 0.5f)));
            fresh.addView(card);
        }
        content.addView(fresh);

        if (!data.ateliers.isEmpty()) {
            HorizontalScrollView marquee = new HorizontalScrollView(c);
            marquee.setHorizontalScrollBarEnabled(false);
            marquee.setBackground(Ui.overline(c, Ui.BONE_FAINT, Ui.NIGHT));
            marquee.setPadding(0, Ui.dp(c, 40), 0, Ui.dp(c, 40));
            List<String> twice = new ArrayList<>(data.ateliers);
            twice.addAll(data.ateliers);
            TextView names = Ui.displayItalic(c, String.join("  ✦  ", twice), 48, Ui.alpha(Ui.BONE, 0.85f));
            names.setSingleLine(true);
            names.setPadding(gutter, 0, gutter, 0);
            marquee.addView(names);
            content.addView(marquee);
        }

        // A designer's word
        Designer d = data.featured;
        if (d != null) {
            DesignerProfile profile = d.profile();
            String quote = !blank(profile.tagline) ? profile.tagline : firstSentence(profile.bio == null ? "" : profile.bio);
            if (blank(quote)) quote = "Rooms that feel collected over time, never bought in one go.";
            LinearLayout col = Ui.column(c, 28);
            col.setPadding(gutter, Ui.dp(c, 80), gutter, Ui.dp(c, 80));
            PhotoView portrait = Ui.photo(c, d.avatarUrl, "linen", 440);
            portrait.setOnClickListener(v -> Nav.go("designers/" + d.id));
            col.addView(portrait);
            col.addView(Ui.caps(c, "The designers", Ui.TEXT_MUTED));
            TextView q = Ui.displayItalic(c, "“" + quote + "”", 36, Ui.INK);
            lineHeight(q, 41);
            col.addView(q);
            LinearLayout who = Ui.column(c, 6);
            TextView name = Ui.body(c, d.name, 15, Ui.INK);
            name.setTypeface(Fonts.jostRegular());
            who.addView(name);
            List<String> where = new ArrayList<>();
            if (!blank(profile.studioName)) where.add(profile.studioName);
            if (!blank(profile.city)) where.add(profile.city);
            who.addView(Ui.caps(c, String.join(" · ", where), Ui.TEXT_MUTED));
            col.addView(who);
            col.addView(Ui.lineLink(c, "Meet our designers", v -> Nav.go("designers")));
            content.addView(col);
        }

        // Rooms to return to
        if (!data.rooms.isEmpty()) {
            LinearLayout col = Ui.column(c, 32);
            col.setPadding(gutter, 0, gutter, Ui.dp(c, 96));
            col.addView(Ui.title(c, "Rooms to", "return to", 44, Ui.INK, true));
            col.addView(Ui.lineLink(c, "All designers", v -> Nav.go("designers")));
            for (Project r : data.rooms) col.addView(room(c, r));
            content.addView(col);
        }
    }

    private static View room(Context c, Project r) {
        LinearLayout col = Ui.column(c, 18);
        col.setOnClickListener(v -> Nav.go("designers/" + r.designerId));
        col.addView(Ui.photo(c, r.image, "dusk", 480));
        col.addView(Ui.caps(c, "By " + r.designer, Ui.TEXT_MUTED));
        if (!blank(r.caption)) col.addView(Ui.caps(c, r.caption, Ui.TEXT_MUTED));
        col.addView(Ui.display(c, r.title, 30));
        col.addView(Ui.spacer(c, 8));
        return col;
    }
}
