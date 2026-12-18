package com.amy.app.ui.screens;

import android.app.AlertDialog;
import android.content.Context;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.amy.app.data.Models.AmyUser;
import com.amy.app.data.Models.PortfolioInput;
import com.amy.app.data.Models.PortfolioItem;
import com.amy.app.data.Net;
import com.amy.app.data.Session;
import com.amy.app.data.Work;
import com.amy.app.ui.Parts;
import com.amy.app.ui.Screen;
import com.amy.app.ui.Shell;
import com.amy.app.ui.kit.Fmt;
import com.amy.app.ui.kit.Mood;
import com.amy.app.ui.kit.Ui;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import static com.amy.app.ui.screens.DesignerDashScreen.designerLinks;
import static com.amy.app.ui.screens.DesignerDashScreen.loadOpenRequests;
import static com.amy.app.ui.screens.DesignerDashScreen.notice;
import static com.amy.app.ui.screens.DesignerDashScreen.underlined;

/** The designer's portfolio: add, edit and remove finished rooms (Kotlin: DesignerSpace.kt → PortfolioScreen). */
public class PortfolioScreen extends Screen {
    private List<PortfolioItem> items;
    private int open = 0;
    private String editing; // null, "new" or an id
    private String title = "", room = "", style = "", year = "", story = "";
    private List<String> photos = new ArrayList<>();
    private Parts.PhotoList photoList;
    private boolean busy = false;
    private boolean titleError = false;
    private Boolean messageOk;
    private String message;
    private boolean started = false;
    private Shell.Page page;
    private TextView saveButton;

    @Override
    protected View build() {
        Context c = ctx();
        if (!started) {
            started = true;
            if (items == null) {
                AmyUser u = Session.currentUser();
                items = new ArrayList<>();
                if (u != null && u.designerProfile != null && u.designerProfile.portfolio != null) items.addAll(u.designerProfile.portfolio);
            }
            loadOpenRequests(this, n -> {
                open = n;
                refresh();
            });
        }
        page = Shell.space(this, "Designer studio", designerLinks(open), "designer/portfolio", false);

        LinearLayout head = Shell.block(c);
        head.addView(Ui.caps(c, items.size() + " " + (items.size() == 1 ? "project" : "projects") + " published", Ui.TEXT_MUTED));
        head.addView(Ui.title(c, "Your", "portfolio", 40));
        head.addView(Ui.button(c, "Add a project", Ui.Kind.SOLID, true, v -> startEdit(null)));
        if (message != null) head.addView(notice(c, messageOk != null && messageOk, message));
        page.content.addView(head);

        saveButton = null;
        if (editing != null) page.content.addView(editor(c));

        LinearLayout grid = Shell.block(c);
        if (items.isEmpty()) grid.addView(Ui.muted(c, "Your portfolio is empty. Add the rooms you are proud of — clients look at them before booking."));
        for (PortfolioItem item : items) {
            LinearLayout col = Ui.column(c, 8);
            FrameLayout box = new FrameLayout(c);
            String cover = item.imageUrls.isEmpty() ? null : item.imageUrls.get(0);
            box.addView(Ui.photo(c, cover, Mood.moodFor(item.id), 260), new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(c, 260)));
            if (item.imageUrls.isEmpty()) {
                TextView published = Ui.caps(c, "Published", Ui.INK, 8);
                published.setBackgroundColor(Ui.BONE);
                Ui.pad(published, 8, 4, 8, 4);
                FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                int m = Ui.dp(c, 12);
                lp.setMargins(m, m, m, m);
                box.addView(published, lp);
            }
            col.addView(box, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            col.addView(Ui.display(c, item.title, 22));
            String first = item.description == null ? "" : item.description.split("\n", -1)[0];
            col.addView(Ui.muted(c, first, 12));
            LinearLayout actions = Ui.row(c, 18);
            TextView edit = underlined(c, "Edit", 13);
            edit.setOnClickListener(v -> startEdit(item));
            actions.addView(edit);
            TextView remove = Ui.body(c, "Remove", 13, Ui.DANGER);
            remove.setOnClickListener(v -> confirmRemove(item));
            actions.addView(remove);
            col.addView(actions);
            grid.addView(col);
        }
        page.content.addView(grid);
        return page.root;
    }

    private LinearLayout editor(Context c) {
        LinearLayout block = Shell.block(c);
        LinearLayout card = Ui.card(c);
        card.addView(Ui.caps(c, "new".equals(editing) ? "New project" : "Editing", Ui.TEXT_MUTED, 9));
        TextView heading = Ui.display(c, title.trim().isEmpty() ? "A finished room" : title, 26);
        card.addView(heading);
        card.addView(Ui.muted(c, "The room, style and year appear under the title on your profile.", 12));

        Ui.Field titleField = Ui.field(c, "Title", title, "Lafayette apartment", Ui.TEXT).maxLength(150);
        if (titleError) titleField.error("Please give the project a title");
        titleField.onChange(() -> {
            title = titleField.text();
            heading.setText(title.trim().isEmpty() ? "A finished room" : title);
            if (titleError) {
                titleError = false;
                titleField.error(null);
            }
        });
        card.addView(titleField.view);

        LinearLayout pair = Ui.row(c, 12);
        Ui.Field roomField = Ui.field(c, "Room", room, "Living", Ui.TEXT);
        roomField.onChange(() -> room = roomField.text());
        Ui.Field styleField = Ui.field(c, "Style", style, "Classic", Ui.TEXT);
        styleField.onChange(() -> style = styleField.text());
        pair.addView(roomField.view, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        pair.addView(styleField.view, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        card.addView(pair);

        Ui.Field yearField = Ui.field(c, "Year", year, null, Ui.NUMBER).maxLength(4);
        yearField.onChange(() -> year = yearField.text());
        card.addView(yearField.view);

        Ui.Field storyField = Ui.field(c, "The story (optional)", story, null, Ui.TEXT, true, null).maxLength(1500);
        storyField.onChange(() -> story = storyField.text());
        card.addView(storyField.view);

        if (photoList == null) {
            photoList = new Parts.PhotoList(this, photos, 10, null, m -> {
                setMessage(false, m);
                refresh();
            });
        }
        ViewGroup old = (ViewGroup) photoList.view.getParent();
        if (old != null) old.removeView(photoList.view);
        card.addView(photoList.view);
        photoList.view.getViewTreeObserver().addOnGlobalLayoutListener(this::paintSave);

        LinearLayout buttons = Ui.row(c, 10);
        buttons.addView(Ui.button(c, "Cancel", Ui.Kind.GHOST, true, v -> {
            editing = null;
            photoList = null;
            refresh();
        }));
        saveButton = Ui.button(c, "new".equals(editing) ? "Publish" : "Save", Ui.Kind.SOLID, true, v -> save());
        buttons.addView(saveButton);
        card.addView(buttons);
        paintSave();
        block.addView(card);
        return block;
    }

    private void paintSave() {
        if (saveButton == null) return;
        boolean uploading = photoList != null && photoList.busy();
        boolean on = !busy && !uploading;
        if (saveButton.isEnabled() != on) Ui.enable(saveButton, on);
    }

    private void startEdit(PortfolioItem item) {
        String[] lines = (item == null || item.description == null ? "" : item.description).split("\n", -1);
        String[] parts = lines[0].split(" · ", -1);
        title = item == null ? "" : item.title;
        room = item != null && parts.length > 0 ? parts[0] : "";
        style = item != null && parts.length > 1 ? parts[1] : "";
        year = item != null ? (parts.length > 2 ? parts[2] : "") : String.valueOf(LocalDate.now().getYear());
        story = String.join("\n", Arrays.asList(lines).subList(1, lines.length)).trim();
        photos = new ArrayList<>();
        if (item != null && item.imageUrls != null) photos.addAll(item.imageUrls);
        photoList = null;
        editing = item == null ? "new" : item.id;
        setMessage(null, null);
        titleError = false;
        refresh();
    }

    private void save() {
        if (busy || (photoList != null && photoList.busy())) return;
        if (title.trim().length() < 2) {
            titleError = true;
            refresh();
            return;
        }
        List<String> lineParts = new ArrayList<>();
        for (String s : new String[]{room.trim(), style.trim(), year.trim()}) if (!s.isEmpty()) lineParts.add(s);
        String line = String.join(" · ", lineParts);
        List<String> descParts = new ArrayList<>();
        for (String s : new String[]{line, story.trim()}) if (!s.isEmpty()) descParts.add(s);
        PortfolioInput body = new PortfolioInput(title.trim(), String.join("\n", descParts), new ArrayList<>(photos));
        String id = editing;
        busy = true;
        refresh();
        Work.run(this, () -> {
            PortfolioItem saved;
            if ("new".equals(id)) saved = Net.get(Net.api().addPortfolio(body));
            else saved = Net.get(Net.api().updatePortfolio(id, body));
            try {
                Session.setUser(Net.get(Net.api().me()));
            } catch (Exception ignored) {
                // the list on this page is already right
            }
            return saved;
        }, saved -> {
            if ("new".equals(id)) items.add(saved);
            else for (int i = 0; i < items.size(); i++) if (items.get(i).id.equals(id)) items.set(i, saved);
            editing = null;
            photoList = null;
            setMessage(true, "Saved — it shows on your public profile.");
            busy = false;
            refresh();
        }, m -> {
            setMessage(false, m);
            busy = false;
            refresh();
        });
    }

    private void confirmRemove(PortfolioItem item) {
        new AlertDialog.Builder(ctx())
                .setMessage("Remove “" + item.title + "” from your portfolio?")
                .setPositiveButton("Remove", (d, w) -> Work.action(this, () -> {
                    Net.get(Net.api().removePortfolio(item.id));
                    try {
                        Session.setUser(Net.get(Net.api().me()));
                    } catch (Exception ignored) {
                        // the list on this page is already right
                    }
                }, () -> {
                    items.removeIf(x -> x.id.equals(item.id));
                    if (item.id.equals(editing)) {
                        editing = null;
                        photoList = null;
                    }
                    refresh();
                }, m -> {
                    setMessage(false, m);
                    refresh();
                }))
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void setMessage(Boolean ok, String text) {
        messageOk = ok;
        message = text;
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
        photoList = null;
    }
}
