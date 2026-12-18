package com.amy.app.ui.screens;

import android.app.AlertDialog;
import android.content.Context;
import android.graphics.drawable.ColorDrawable;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.amy.app.data.Models.AdminStats;
import com.amy.app.data.Models.CatalogUsage;
import com.amy.app.data.Models.Category;
import com.amy.app.data.Models.CategoryInput;
import com.amy.app.data.Models.CategoryName;
import com.amy.app.data.Net;
import com.amy.app.data.Studio;
import com.amy.app.data.Work;
import com.amy.app.ui.Screen;
import com.amy.app.ui.Shell;
import com.amy.app.ui.kit.Ui;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import static com.amy.app.ui.screens.AdminDashScreen.chips;
import static com.amy.app.ui.screens.AdminDashScreen.linkText;
import static com.amy.app.ui.screens.AdminDashScreen.notice;

/** The shop's categories (add, rename, delete), the styles in use and the rooms (Kotlin: AdminSpace.kt → CategoriesScreen). */
public class CategoriesScreen extends Screen {
    private static final class Data {
        final List<Category> categories;
        final CatalogUsage usage;

        Data(List<Category> categories, CatalogUsage usage) {
            this.categories = categories;
            this.usage = usage;
        }
    }

    private AdminStats stats;
    private Data data;
    private String loadError;
    private String editing;
    private String newName = "";
    private String renameTo = "";
    private String parent = "";
    private boolean nameError = false;
    private boolean busy = false;
    private String error;
    private String message;
    private boolean started = false;
    private Shell.Page page;

    @Override
    protected View build() {
        Context c = ctx();
        page = AdminDashScreen.shell(this, "admin/categories", stats);
        if (!started) {
            started = true;
            loadStats();
            loadData();
        }
        List<Category> categories = data == null || data.categories == null ? new ArrayList<>() : data.categories;
        CatalogUsage usage = data == null ? null : data.usage;
        List<Category> main = new ArrayList<>();
        for (Category cat : categories) if (cat.parent == null) main.add(cat);
        List<Category> ordered = new ArrayList<>();
        for (Category m : main) {
            ordered.add(m);
            for (Category cat : categories) if (m.id != null && m.id.equals(cat.parent)) ordered.add(cat);
        }

        LinearLayout head = Shell.block(c);
        head.addView(Ui.caps(c, "How the shop is organised", Ui.TEXT_MUTED));
        head.addView(Ui.display(c, Ui.withItalic("Categories", "& styles", false), 40));
        String problem = error != null ? error : loadError;
        if (problem != null) head.addView(notice(c, false, problem));
        if (message != null) head.addView(notice(c, true, message));
        page.content.addView(head);

        LinearLayout cats = Shell.block(c, 0);
        LinearLayout title = Ui.row(c, 0);
        title.setGravity(Gravity.BOTTOM);
        Ui.pad(title, 0, 0, 0, 8);
        title.addView(Ui.weight(Ui.display(c, "Categories", 28), 1f));
        title.addView(Ui.caps(c, String.valueOf(categories.size()), Ui.TEXT_MUTED));
        cats.addView(title);
        if (categories.isEmpty() && data != null) cats.addView(Ui.muted(c, "No categories yet."));
        for (Category cat : ordered) cats.addView(categoryRow(c, cat, categories, usage));

        LinearLayout card = Ui.card(c);
        LinearLayout.LayoutParams cardLp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        cardLp.topMargin = Ui.dp(c, 20);
        card.addView(Ui.caps(c, "New category"));
        Ui.Field name = Ui.field(c, "Name", newName, "Lighting", Ui.TEXT);
        name.maxLength(80);
        if (nameError) name.error("At least 2 letters.");
        name.onChange(() -> {
            newName = name.text();
            if (nameError) {
                nameError = false;
                name.error(null);
            }
        });
        card.addView(name.view);
        String[][] options = new String[main.size() + 1][];
        options[0] = new String[]{"", "— A main category —"};
        for (int i = 0; i < main.size(); i++) options[i + 1] = new String[]{main.get(i).id, main.get(i).name};
        Ui.Select inside = Ui.select(c, "Inside (optional)", options, parent, false);
        inside.onPick(value -> parent = value);
        card.addView(inside.view);
        TextView add = Ui.button(c, "Add the category", Ui.Kind.SOLID, true, v -> {
            String clean = newName.trim();
            if (clean.length() < 2) {
                nameError = true;
                name.error("At least 2 letters.");
                return;
            }
            String inParent = parent.isEmpty() ? null : parent;
            run("“" + clean + "” was added. Ateliers can choose it now.",
                    () -> Net.get(Net.api().createCategory(new CategoryInput(clean, slugify(clean), inParent))),
                    () -> {
                        newName = "";
                        parent = "";
                    });
        });
        Ui.enable(add, !busy);
        card.addView(add);
        cats.addView(card, cardLp);
        page.content.addView(cats);

        LinearLayout styles = Shell.block(c);
        styles.addView(Ui.display(c, "Styles", 28));
        styles.addView(Ui.muted(c, "The styles ateliers choose for their pieces, and how many pieces use each.", 13));
        List<Map.Entry<String, Integer>> used = new ArrayList<>();
        if (usage != null && usage.styles != null) used.addAll(usage.styles.entrySet());
        used.sort((a, b) -> Integer.compare(b.getValue() == null ? 0 : b.getValue(), a.getValue() == null ? 0 : a.getValue()));
        if (used.isEmpty()) styles.addView(Ui.muted(c, "No styles in use yet.", 13));
        else {
            List<String> labels = new ArrayList<>();
            List<Boolean> on = new ArrayList<>();
            for (Map.Entry<String, Integer> e : used) {
                labels.add(e.getKey() + " · " + e.getValue());
                on.add(false);
            }
            styles.addView(chips(c, labels, on, false, index -> { }));
        }
        TextView rooms = Ui.display(c, "Rooms", 28);
        Ui.pad(rooms, 0, 12, 0, 0);
        styles.addView(rooms);
        styles.addView(Ui.muted(c, "Used by the Discover looks and the clients' projects.", 13));
        StringBuilder roomNames = new StringBuilder();
        for (String[] r : Studio.ROOMS) {
            if (roomNames.length() > 0) roomNames.append(" · ");
            roomNames.append(r[1]);
        }
        styles.addView(Ui.paragraph(c, roomNames.toString()));
        page.content.addView(styles);
        return page.root;
    }

    private View categoryRow(Context c, Category cat, List<Category> categories, CatalogUsage usage) {
        LinearLayout row = Ui.row(c, 0);
        row.setPadding(cat.parent != null ? Ui.dp(c, 24) : 0, 0, 0, 0);
        row.setLayoutParams(new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        if (cat.id != null && cat.id.equals(editing)) {
            Ui.Field field = Ui.field(c, "", renameTo, null, Ui.TEXT);
            field.maxLength(80).onChange(() -> renameTo = field.text());
            row.addView(Ui.weight(field.view, 1f));
            row.addView(linkText(c, "Save", () -> {
                String clean = renameTo.trim();
                if (clean.length() < 2 || clean.equals(cat.name)) {
                    editing = null;
                    refresh();
                } else {
                    run("Renamed to “" + clean + "”.", () -> Net.get(Net.api().renameCategory(cat.id, new CategoryName(clean))), () -> editing = null);
                }
            }));
            row.addView(linkText(c, "Cancel", () -> {
                editing = null;
                refresh();
            }));
        } else {
            int count = count(usage, cat.id);
            boolean hasChildren = false;
            for (Category other : categories) if (cat.id != null && cat.id.equals(other.parent)) hasChildren = true;
            boolean canDelete = count == 0 && !hasChildren;
            LinearLayout links = Ui.row(c, 0);
            links.addView(linkText(c, "Rename", () -> {
                editing = cat.id;
                renameTo = cat.name;
                refresh();
            }));
            links.addView(linkText(c, "Delete", true, canDelete, () -> confirmDelete(c, cat)));
            LinearLayout middle = Ui.column(c, 4);
            middle.addView(Ui.display(c, cat.name, 18));
            middle.addView(Ui.muted(c, "/" + cat.slug + " · " + count + " pieces", 12));
            row.addView(Ui.weight(Ui.listRow(c, null, links, middle), 1f));
        }
        return row;
    }

    private void confirmDelete(Context c, Category cat) {
        LinearLayout box = Ui.column(c, 20);
        Ui.pad(box, 24);
        box.setBackgroundColor(Ui.BONE);
        box.addView(Ui.paragraph(c, "Delete the category “" + cat.name + "”?"));
        LinearLayout buttons = Ui.row(c, 10);
        buttons.setGravity(Gravity.END);
        box.addView(buttons, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        AlertDialog dialog = new AlertDialog.Builder(c).setView(box).create();
        buttons.addView(Ui.button(c, "Cancel", Ui.Kind.GHOST, true, v -> dialog.dismiss()));
        buttons.addView(Ui.button(c, "Delete", Ui.Kind.DANGER, true, v -> {
            dialog.dismiss();
            run("“" + cat.name + "” was deleted.", () -> Net.get(Net.api().deleteCategory(cat.id)), null);
        }));
        dialog.show();
        if (dialog.getWindow() != null) dialog.getWindow().setBackgroundDrawable(new ColorDrawable(Ui.BONE));
    }

    private static int count(CatalogUsage usage, String id) {
        if (usage == null || usage.categories == null || id == null) return 0;
        Integer n = usage.categories.get(id);
        return n == null ? 0 : n;
    }

    /** "Salle à manger" → "salle-a-manger" */
    private static String slugify(String text) {
        String plain = Normalizer.normalize(text, Normalizer.Form.NFD).replaceAll("\\p{M}", "");
        String s = plain.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", "-");
        return s.replaceAll("^-+", "").replaceAll("-+$", "");
    }

    /** Runs a change, then shows done and loads the list again. after runs once it worked. */
    private void run(String done, Work.Action job, Runnable after) {
        busy = true;
        error = null;
        message = null;
        refresh();
        Work.action(this, job, () -> {
            if (after != null) after.run();
            message = done;
            busy = false;
            loadData();
            refresh();
        }, m -> {
            error = m;
            busy = false;
            refresh();
        });
    }

    private void loadStats() {
        Work.run(this, () -> Net.get(Net.api().adminStats()), s -> {
            stats = s;
            refresh();
        }, m -> { });
    }

    private void loadData() {
        loadError = null;
        Work.run(this, () -> new Data(Net.get(Net.api().categories()), Net.get(Net.api().catalogUsage())), d -> {
            data = d;
            refresh();
        }, m -> {
            data = null;
            loadError = m;
            refresh();
        });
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
