package com.amy.app.ui.screens;

import android.content.Context;
import android.graphics.Color;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.amy.app.data.Models.Designer;
import com.amy.app.data.Models.DesignerProfile;
import com.amy.app.data.Models.Paged;
import com.amy.app.data.Models.PortfolioItem;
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
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** "An expert eye": the designers, with filters by city, style and rate (amy-web features/designers). */
public class DesignersScreen extends Screen {

    private static final String[] CITIES = {"Tunis", "Sousse", "Sfax", "Hammamet", "Nabeul", "Bizerte"};
    private static final String[] DESIGN_STYLES = {"Classic", "Art Deco", "Modern", "Scandinavian", "Mediterranean"};
    private static final int[] RATES = {120, 150, 180};
    private static final int PAGE_SIZE = 10;

    /** "Selma Gharbi" → {"Selma", "Gharbi"}; the last name is shown in italics. */
    static String[] splitName(String name) {
        String[] parts = (name == null ? "" : name).trim().split(" ");
        String rest = String.join(" ", Arrays.asList(parts).subList(1, parts.length));
        return new String[]{parts[0], rest};
    }

    private String city = "", style = "", rate = "";
    private final List<Designer> designers = new ArrayList<>();
    private int total = 0;
    private int page = 1;
    private boolean loading = true;
    private String error;
    private int generation = 0;

    private TextView count;
    private LinearLayout list;

    @Override
    protected View build() {
        Context c = ctx();
        Shell.Page shell = Shell.page(this, "designers", false, true);
        LinearLayout content = shell.content;
        int gutter = Ui.dp(c, Ui.GUTTER);

        LinearLayout intro = Ui.column(c, 20);
        intro.setPadding(gutter, Ui.dp(c, 56), gutter, Ui.dp(c, 40));
        intro.addView(Ui.caps(c, "The designers", Ui.TEXT_MUTED));
        intro.addView(Ui.title(c, "An expert", "eye", 58));
        intro.addView(Ui.paragraph(c, "Every designer on Amy is reviewed by our team. Compare their work, then request a first consultation online or at home."));
        content.addView(intro);

        LinearLayout bar = Ui.column(c, 16);
        bar.setBackground(ShopScreen.lines(c, Ui.LINE, Color.TRANSPARENT));
        bar.setPadding(gutter, Ui.dp(c, 20), gutter, Ui.dp(c, 20));
        LinearLayout first = Ui.row(c, 16);
        first.setGravity(Gravity.TOP);
        Ui.Select citySelect = Ui.select(c, "City", options("All cities", CITIES), city, false).onPick(v -> {
            city = v;
            load(1);
        });
        Ui.Select styleSelect = Ui.select(c, "Style", options("All styles", DESIGN_STYLES), style, false).onPick(v -> {
            style = v;
            load(1);
        });
        first.addView(citySelect.view, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        first.addView(styleSelect.view, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        bar.addView(first);
        LinearLayout second = Ui.row(c, 16);
        second.setGravity(Gravity.BOTTOM);
        String[][] rates = new String[RATES.length + 1][];
        rates[0] = new String[]{"", "Any rate"};
        for (int i = 0; i < RATES.length; i++) rates[i + 1] = new String[]{String.valueOf(RATES[i]), "Up to " + RATES[i] + " TND"};
        Ui.Select rateSelect = Ui.select(c, "Rate per hour", rates, rate, false).onPick(v -> {
            rate = v;
            load(1);
        });
        second.addView(rateSelect.view, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        count = Ui.muted(c, "", 13);
        count.setPadding(0, 0, 0, Ui.dp(c, 14));
        second.addView(count);
        bar.addView(second);
        content.addView(bar);

        list = Ui.column(c, 0);
        content.addView(list);
        paint();
        load(1);
        return shell.root;
    }

    private static String[][] options(String all, String[] values) {
        String[][] out = new String[values.length + 1][];
        out[0] = new String[]{"", all};
        for (int i = 0; i < values.length; i++) out[i + 1] = new String[]{values[i], values[i]};
        return out;
    }

    private void load(int p) {
        loading = true;
        error = null;
        int gen = ++generation;
        Map<String, String> q = new LinkedHashMap<>();
        if (!city.isEmpty()) q.put("city", city);
        if (!style.isEmpty()) q.put("specialty", style);
        if (!rate.isEmpty()) q.put("maxRate", String.valueOf(Integer.parseInt(rate) * 100));
        q.put("page", String.valueOf(p));
        q.put("limit", String.valueOf(PAGE_SIZE));
        paint();
        Work.run(this, () -> Net.get(Net.api().designers(q)), (Paged<Designer> result) -> {
            if (gen != generation) return;
            if (p == 1) designers.clear();
            designers.addAll(result.items);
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

    private void paint() {
        if (list == null || getContext() == null) return;
        Context c = ctx();
        boolean showCount = error == null && (!loading || !designers.isEmpty());
        count.setText(total + " " + (total == 1 ? "designer" : "designers"));
        Ui.show(count, showCount);

        list.removeAllViews();
        if (error != null) list.addView(Ui.problem(c, error, () -> load(1)));
        if (designers.isEmpty() && error == null) {
            if (loading) list.addView(Ui.loading(c));
            else {
                LinearLayout none = Ui.column(c, 12);
                Ui.pad(none, Ui.GUTTER);
                none.addView(Ui.paragraph(c, "No designer matches these filters yet."));
                none.addView(Ui.lineLink(c, "See all designers", v -> {
                    city = "";
                    style = "";
                    rate = "";
                    rebuild();
                }));
                list.addView(none);
            }
        }
        for (Designer d : designers) list.addView(designerRow(c, d));
        if (designers.size() < total) {
            LinearLayout more = Ui.column(c, 0);
            more.setGravity(Gravity.CENTER_HORIZONTAL);
            Ui.pad(more, 32);
            TextView button = Ui.button(c, loading ? "Loading…" : "Show more designers", Ui.Kind.GHOST, true, v -> load(page + 1));
            Ui.enable(button, !loading);
            more.addView(button);
            list.addView(more);
        }
    }

    private static View designerRow(Context c, Designer d) {
        String[] name = splitName(d.name);
        DesignerProfile p = d.profile();
        LinearLayout outer = Ui.column(c, 0);
        outer.setPadding(Ui.dp(c, Ui.GUTTER), 0, Ui.dp(c, Ui.GUTTER), 0);
        LinearLayout col = Ui.column(c, 16);
        col.setBackground(Ui.underline(c, Ui.LINE, Color.TRANSPARENT));
        col.setPadding(0, Ui.dp(c, 40), 0, Ui.dp(c, 40));

        PhotoView photo = new PhotoView(c).mood(Mood.moodFor(d.id));
        photo.url(d.avatarUrl);
        photo.setOnClickListener(v -> Nav.go("designers/" + d.id));
        col.addView(photo, new LinearLayout.LayoutParams(Ui.dp(c, 170), Ui.dp(c, 210)));

        List<String> where = new ArrayList<>();
        if (p.city != null) where.add(p.city);
        String specialties = p.specialties == null ? "" : String.join(", ", p.specialties);
        if (!specialties.isEmpty()) where.add(specialties);
        col.addView(Ui.caps(c, String.join(" · ", where), Ui.TEXT_MUTED));

        TextView title = Ui.title(c, name[0], name[1], 40, Ui.INK, false);
        title.setOnClickListener(v -> Nav.go("designers/" + d.id));
        col.addView(title);
        if (p.bio != null && !p.bio.trim().isEmpty()) col.addView(Ui.paragraph(c, p.bio));

        Flow facts = Ui.flow(c, 28, 0);
        facts.addView(Ui.muted(c, p.ratingCount > 0
                ? String.format("%.1f — %d %s", p.ratingAvg, p.ratingCount, p.ratingCount == 1 ? "review" : "reviews")
                : "New on Amy", 13));
        facts.addView(Ui.muted(c, p.hourlyRateCents != null ? "From " + Fmt.price(p.hourlyRateCents) + " / hour" : "Rate on request", 13));
        if (p.studioName != null && !p.studioName.trim().isEmpty()) facts.addView(Ui.muted(c, p.studioName, 13));
        col.addView(facts);

        if (p.portfolio != null && !p.portfolio.isEmpty()) {
            LinearLayout works = Ui.row(c, 6);
            for (int i = 0; i < Math.min(3, p.portfolio.size()); i++) {
                PortfolioItem w = p.portfolio.get(i);
                PhotoView wp = new PhotoView(c).mood(Mood.moodFor(w.id));
                wp.url(w.imageUrls == null || w.imageUrls.isEmpty() ? null : w.imageUrls.get(0));
                works.addView(wp, new LinearLayout.LayoutParams(0, Ui.dp(c, 120), 1f));
            }
            col.addView(works);
        }
        outer.addView(col);
        return outer;
    }
}
