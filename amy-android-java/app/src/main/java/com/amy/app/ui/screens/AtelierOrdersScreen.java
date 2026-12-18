package com.amy.app.ui.screens;

import android.content.Context;
import android.view.View;
import android.widget.LinearLayout;

import com.amy.app.data.Models.Sale;
import com.amy.app.data.Net;
import com.amy.app.data.Work;
import com.amy.app.ui.Screen;
import com.amy.app.ui.Shell;
import com.amy.app.ui.kit.Ui;

import java.util.ArrayList;
import java.util.List;

import static com.amy.app.ui.screens.AtelierDashScreen.SaleRow;
import static com.amy.app.ui.screens.AtelierDashScreen.atelierLinks;
import static com.amy.app.ui.screens.AtelierDashScreen.countToPrepare;
import static com.amy.app.ui.screens.AtelierDashScreen.notice;
import static com.amy.app.ui.screens.AtelierDashScreen.saleRowView;
import static com.amy.app.ui.screens.AtelierDashScreen.saleRows;
import static com.amy.app.ui.screens.AtelierDashScreen.underlined;

/** The atelier's order lines by status (Kotlin: AtelierSpace.kt → AtelierOrdersScreen). */
public class AtelierOrdersScreen extends Screen {
    private static final String[][] LABELS = {{"pending", "To prepare"}, {"shipped", "Shipped"}, {"delivered", "Delivered"}, {"cancelled", "Cancelled"}};

    private List<Sale> sales; // null until loaded
    private boolean loading = false;
    private String failed;
    private String tab = "pending";
    private boolean started = false;
    private Shell.Page page;

    @Override
    protected View build() {
        Context c = ctx();
        if (!started) {
            started = true;
            loading = true;
            Work.run(this, () -> Net.get(Net.api().sales(100)).items, list -> {
                sales = list;
                failed = null;
                loading = false;
                refresh();
            }, m -> {
                failed = m;
                loading = false;
                refresh();
            });
        }
        List<SaleRow> all = sales == null ? new ArrayList<>() : saleRows(sales);
        page = Shell.space(this, "Atelier", atelierLinks(countToPrepare(sales)), "atelier/orders", false);

        LinearLayout head = Shell.block(c);
        head.addView(Ui.title(c, "Your", "orders", 40));
        String[][] tabs = new String[LABELS.length][];
        for (int i = 0; i < LABELS.length; i++) {
            int n = 0;
            for (SaleRow r : all) if (LABELS[i][0].equals(r.item.status)) n++;
            tabs[i] = new String[]{LABELS[i][0], LABELS[i][1] + " · " + n};
        }
        head.addView(Ui.capsTabs(c, tabs, tab, v -> {
            tab = v;
            refresh();
        }));
        if (failed != null) head.addView(notice(c, false, failed));
        page.content.addView(head);

        LinearLayout rowsBlock = Shell.block(c, 0);
        List<SaleRow> rows = new ArrayList<>();
        for (SaleRow r : all) if (tab.equals(r.item.status)) rows.add(r);
        if (sales == null) {
            if (loading) rowsBlock.addView(Ui.muted(c, "Loading…"));
        } else if (rows.isEmpty()) {
            rowsBlock.addView(Ui.muted(c, "Nothing here yet."));
        } else {
            for (SaleRow r : rows) rowsBlock.addView(saleRowView(c, r, underlined(c, "Open", 13)));
        }
        page.content.addView(rowsBlock);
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
