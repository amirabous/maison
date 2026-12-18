package com.amy.app.ui.screens;

import android.content.Context;
import android.graphics.Color;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.amy.app.data.Models.AtelierProfile;
import com.amy.app.data.Models.Product;
import com.amy.app.data.Models.PublicAtelier;
import com.amy.app.data.Net;
import com.amy.app.data.Work;
import com.amy.app.ui.Nav;
import com.amy.app.ui.Screen;
import com.amy.app.ui.Shell;
import com.amy.app.ui.kit.Flow;
import com.amy.app.ui.kit.Mood;
import com.amy.app.ui.kit.Ui;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** An atelier's public page: who they are, their facts and their pieces. */
public class AtelierScreen extends Screen {

    private String id;
    private PublicAtelier atelier;
    private List<Product> pieces; // null while loading
    private LinearLayout content, piecesTitle, piecesBox;

    @Override
    protected View build() {
        id = param("id");
        Shell.Page page = Shell.page(this, "shop", false, true);
        content = page.content;
        piecesTitle = null;
        piecesBox = null;
        loadAtelier();
        loadPieces();
        return page.root;
    }

    private void loadAtelier() {
        content.removeAllViews();
        content.addView(Ui.loading(ctx()));
        Work.run(this, () -> Net.get(Net.api().atelier(id)), a -> {
            atelier = a;
            paint();
        }, message -> {
            Context c = ctx();
            content.removeAllViews();
            content.addView(Ui.problem(c, message, this::loadAtelier));
            LinearLayout back = Ui.lineLink(c, "Back to the collections", v -> Nav.go("shop"));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.setMargins(Ui.dp(c, Ui.GUTTER), 0, Ui.dp(c, Ui.GUTTER), 0);
            content.addView(back, lp);
        });
    }

    private void loadPieces() {
        Work.run(this, () -> {
            Map<String, String> q = new HashMap<>();
            q.put("atelier", id);
            q.put("limit", "50");
            return Net.get(Net.api().products(q)).items;
        }, list -> {
            pieces = list;
            paintPieces();
        }, null);
    }

    private void paint() {
        Context c = ctx();
        content.removeAllViews();
        PublicAtelier a = atelier;
        AtelierProfile ap = a.atelierProfile;
        int gutter = Ui.dp(c, Ui.GUTTER);

        LinearLayout hero = Ui.column(c, 24);
        hero.setPadding(gutter, Ui.dp(c, 48), gutter, Ui.dp(c, 32));
        if (!blank(a.avatarUrl)) {
            hero.addView(Ui.thumb(c, a.avatarUrl, "linen", 120));
        } else {
            FrameLayout box = new FrameLayout(c);
            box.setBackground(new Mood("walnut"));
            String name = a.shopName();
            TextView letter = Ui.display(c, name.isEmpty() ? "" : name.substring(0, 1), 48, Ui.BONE);
            box.addView(letter, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER));
            hero.addView(box, new LinearLayout.LayoutParams(Ui.dp(c, 120), Ui.dp(c, 120)));
        }
        String caption = "Atelier"
                + (ap != null && ap.city != null ? " · " + ap.city : "")
                + (ap != null && ap.foundedYear != null ? " · since " + ap.foundedYear : "");
        hero.addView(Ui.caps(c, caption, Ui.TEXT_MUTED));
        hero.addView(Ui.title(c, a.shopName(), "", 52));
        if (ap != null && !blank(ap.description)) hero.addView(Ui.paragraph(c, ap.description));
        content.addView(hero);

        Flow facts = Ui.flow(c, 32, 20);
        facts.setBackground(ShopScreen.lines(c, Ui.LINE, Color.TRANSPARENT));
        facts.setPadding(gutter, Ui.dp(c, 24), gutter, Ui.dp(c, 24));
        if (ap != null) {
            if (ap.craftspeople != null) facts.addView(Ui.fact(c, "Craftspeople", ap.craftspeople.toString(), false));
            if (!blank(ap.leadTime)) facts.addView(Ui.fact(c, "Made in", ap.leadTime, false));
            if (!blank(ap.shipsTo)) facts.addView(Ui.fact(c, "Ships to", ap.shipsTo, false));
            if (!blank(ap.returnsPolicy)) facts.addView(Ui.fact(c, "Returns", ap.returnsPolicy, false));
            if (ap.ratingCount > 0) facts.addView(Ui.fact(c, "Rating", ap.ratingAvg + " / 5 · " + ap.ratingCount + " reviews", false));
        }
        content.addView(facts, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        piecesTitle = Ui.column(c, 0);
        piecesTitle.setPadding(gutter, Ui.dp(c, 40), gutter, Ui.dp(c, 40));
        content.addView(piecesTitle);
        piecesBox = Ui.column(c, 0);
        content.addView(piecesBox);
        paintPieces();
    }

    private void paintPieces() {
        if (piecesBox == null || getContext() == null) return;
        Context c = ctx();
        piecesTitle.removeAllViews();
        piecesTitle.addView(Ui.title(c, "The", "collection" + (pieces != null ? " · " + pieces.size() : ""), 40));
        piecesBox.removeAllViews();
        if (pieces == null) {
            piecesBox.addView(Ui.loading(c));
            return;
        }
        if (pieces.isEmpty()) {
            TextView none = Ui.muted(c, "No pieces in the shop right now.");
            none.setPadding(Ui.dp(c, Ui.GUTTER), 0, Ui.dp(c, Ui.GUTTER), 0);
            piecesBox.addView(none);
        }
        for (Product p : pieces) piecesBox.addView(ShopScreen.paddedCard(c, p, 480, false));
    }

    private static boolean blank(String s) {
        return s == null || s.trim().isEmpty();
    }
}
