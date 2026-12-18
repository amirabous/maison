package com.amy.app.ui.screens;

import android.content.Context;
import android.graphics.Color;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import com.amy.app.data.Models.AmyUser;
import com.amy.app.data.Models.Order;
import com.amy.app.data.Models.OrderItem;
import com.amy.app.data.Models.ShippingAddress;
import com.amy.app.data.Net;
import com.amy.app.data.Session;
import com.amy.app.ui.Nav;
import com.amy.app.ui.Screen;
import com.amy.app.ui.kit.Fmt;
import com.amy.app.ui.kit.PhotoView;
import com.amy.app.ui.kit.Ui;

/** "Thank you" after checkout (amy-web features/orders confirmation). */
public class ConfirmationScreen extends Screen {
    @Override
    protected View build() {
        Context c = ctx();
        String id = param("id");
        ScrollView scroll = new ScrollView(c);
        scroll.setBackgroundColor(Ui.NIGHT);
        scroll.setFillViewport(true);
        LinearLayout column = Ui.column(c, 0);
        column.setBackgroundColor(Ui.NIGHT);
        column.setPadding(0, Nav.statusBar, 0, Nav.navBar);
        scroll.addView(column, new ScrollView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        FrameLayout bar = new FrameLayout(c);
        bar.setBackground(Ui.underline(c, Ui.BONE_FAINT, Color.TRANSPARENT));
        TextView amy = Ui.display(c, "AMY", 24, Ui.BONE);
        amy.setLetterSpacing(0.45f);
        amy.setOnClickListener(v -> Nav.home());
        bar.addView(amy, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER));
        column.addView(bar, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(c, 72)));

        LinearLayout content = Ui.column(c, 0);
        column.addView(content, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        statusIcons(true);
        load(content, () -> Net.get(Net.api().order(id)), o -> content.addView(render(c, o)), true);
        return scroll;
    }

    private View render(Context c, Order o) {
        LinearLayout col = Ui.gutter(Ui.column(c, 28), 56, 56);
        col.addView(Ui.caps(c, "Order " + o.number() + " · " + Fmt.day(o.createdAt), Ui.BONE_SOFT));
        AmyUser user = Session.currentUser();
        String firstName = (user == null || user.name == null ? "" : user.name).split(" ")[0];
        TextView thanks = Ui.title(c, "Thank you,", firstName + ".", 56, Ui.BONE, true);
        col.addView(thanks);
        col.addView(Ui.paragraph(c, "Your order is confirmed. Each atelier now prepares its own pieces and will tell you when they leave the workshop.",
                Ui.alpha(Ui.BONE, 0.75f), 15));

        for (OrderItem item : o.items) {
            LinearLayout r = Ui.row(c, 16);
            r.setGravity(Gravity.TOP);
            r.setBackground(Ui.overline(c, Ui.BONE_FAINT, Color.TRANSPARENT));
            r.setPadding(0, Ui.dp(c, 16), 0, Ui.dp(c, 16));
            r.addView(new PhotoView(c).url(item.imageUrl), new LinearLayout.LayoutParams(Ui.dp(c, 72), Ui.dp(c, 88)));
            LinearLayout text = Ui.column(c, 6);
            text.addView(Ui.display(c, item.name + (item.quantity > 1 ? " × " + item.quantity : ""), 22, Ui.BONE));
            text.addView(Ui.caps(c, Fmt.price(item.priceCents * item.quantity, o.currency), Ui.BONE_SOFT));
            r.addView(text, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            col.addView(r, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        }

        LinearLayout totals = Ui.row(c, 32);
        totals.setGravity(Gravity.TOP);
        totals.setBackground(Ui.overline(c, Ui.BONE_FAINT, Color.TRANSPARENT));
        totals.setPadding(0, Ui.dp(c, 20), 0, 0);
        LinearLayout total = Ui.column(c, 6);
        total.addView(Ui.caps(c, "Total", Ui.BONE_SOFT));
        total.addView(Ui.display(c, Fmt.price(o.totalCents, o.currency), 30, Ui.BONE));
        totals.addView(total);
        LinearLayout to = Ui.column(c, 6);
        to.addView(Ui.caps(c, "Delivered to", Ui.BONE_SOFT));
        ShippingAddress a = o.shippingAddress;
        String where = (a == null ? null : a.line1) + ", " + (a == null || a.postalCode == null ? "" : a.postalCode) + " " + (a == null ? null : a.city);
        to.addView(Ui.body(c, where, 14, Ui.BONE));
        totals.addView(to, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        col.addView(totals, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        LinearLayout buttons = Ui.row(c, 12);
        buttons.addView(Ui.button(c, "Follow my order", Ui.Kind.LIGHT, true, v -> Nav.replace("orders")));
        TextView keep = Ui.button(c, "Keep browsing", Ui.Kind.GHOST, true, v -> Nav.go("shop"));
        keep.setBackground(Ui.border(c, Ui.BONE, Color.TRANSPARENT));
        keep.setTextColor(Ui.BONE);
        buttons.addView(keep);
        col.addView(buttons);
        return col;
    }
}
