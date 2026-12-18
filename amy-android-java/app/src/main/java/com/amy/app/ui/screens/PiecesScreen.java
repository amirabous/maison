package com.amy.app.ui.screens;

import android.content.Context;
import android.view.View;
import android.widget.LinearLayout;

import com.amy.app.data.Models.Category;
import com.amy.app.data.Models.MyPiece;
import com.amy.app.data.Net;
import com.amy.app.data.Work;
import com.amy.app.ui.Nav;
import com.amy.app.ui.Screen;
import com.amy.app.ui.Shell;
import com.amy.app.ui.kit.Ui;

import java.util.ArrayList;
import java.util.List;

import static com.amy.app.ui.screens.AtelierDashScreen.atelierLinks;
import static com.amy.app.ui.screens.AtelierDashScreen.categoryName;
import static com.amy.app.ui.screens.AtelierDashScreen.loadCategories;
import static com.amy.app.ui.screens.AtelierDashScreen.loadToPrepare;
import static com.amy.app.ui.screens.AtelierDashScreen.notice;
import static com.amy.app.ui.screens.AtelierDashScreen.pieceRow;

/** The atelier's pieces, with a filter (Kotlin: AtelierSpace.kt → PiecesScreen). */
public class PiecesScreen extends Screen {
    private List<MyPiece> pieces; // null until loaded
    private boolean loading = false;
    private String failed;
    private List<Category> categories;
    private int toPrepare = 0;
    private String filter = "all";
    private boolean started = false;
    private Shell.Page page;

    @Override
    protected View build() {
        Context c = ctx();
        if (!started) {
            started = true;
            loading = true;
            Work.run(this, () -> Net.get(Net.api().myPieces(100)).items, list -> {
                pieces = list;
                failed = null;
                loading = false;
                refresh();
            }, m -> {
                failed = m;
                loading = false;
                refresh();
            });
            loadCategories(this, list -> {
                categories = list;
                refresh();
            });
            loadToPrepare(this, n -> {
                toPrepare = n;
                refresh();
            });
        }
        List<MyPiece> all = pieces == null ? new ArrayList<>() : pieces;
        List<MyPiece> active = new ArrayList<>(), others = new ArrayList<>();
        for (MyPiece p : all) {
            if ("active".equals(p.status)) active.add(p);
            else others.add(p);
        }
        List<MyPiece> shown = "active".equals(filter) ? active : "archived".equals(filter) ? others : all;

        page = Shell.space(this, "Atelier", atelierLinks(toPrepare), "atelier/pieces", false);

        LinearLayout head = Shell.block(c);
        head.addView(Ui.title(c, "Your", "pieces", 40));
        head.addView(Ui.button(c, "Add a piece", Ui.Kind.SOLID, true, v -> Nav.go("atelier/pieces/new")));
        head.addView(Ui.capsTabs(c, new String[][]{
                {"all", "All " + all.size()},
                {"active", "Published " + active.size()},
                {"archived", "Drafts & hidden " + others.size()},
        }, filter, v -> {
            filter = v;
            refresh();
        }));
        if (failed != null) head.addView(notice(c, false, failed));
        page.content.addView(head);

        LinearLayout list = Shell.block(c, 0);
        if (pieces == null) {
            if (loading) list.addView(Ui.muted(c, "Loading…"));
        } else if (shown.isEmpty()) {
            list.addView(Ui.muted(c, !all.isEmpty() ? "Nothing in this list." : "Your collection is empty. Add your first piece — it appears in the shop as soon as you publish it."));
        } else {
            for (MyPiece p : shown) list.addView(pieceRow(c, p, categoryName(categories, p.category), true));
        }
        page.content.addView(list);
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
}
