package com.amy.app.ui.screens;

import android.content.Context;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.amy.app.data.Models.Category;
import com.amy.app.data.Models.Dimensions;
import com.amy.app.data.Models.MyPiece;
import com.amy.app.data.Models.PieceInput;
import com.amy.app.data.Models.PieceStatus;
import com.amy.app.data.Net;
import com.amy.app.data.Work;
import com.amy.app.ui.Nav;
import com.amy.app.ui.Parts;
import com.amy.app.ui.Screen;
import com.amy.app.ui.Shell;
import com.amy.app.ui.kit.Flow;
import com.amy.app.ui.kit.Ui;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import static com.amy.app.ui.screens.AtelierDashScreen.MATERIALS;
import static com.amy.app.ui.screens.AtelierDashScreen.STYLES;
import static com.amy.app.ui.screens.AtelierDashScreen.TONES;
import static com.amy.app.ui.screens.AtelierDashScreen.at;
import static com.amy.app.ui.screens.AtelierDashScreen.atelierLinks;
import static com.amy.app.ui.screens.AtelierDashScreen.backLink;
import static com.amy.app.ui.screens.AtelierDashScreen.loadCategories;
import static com.amy.app.ui.screens.AtelierDashScreen.loadToPrepare;
import static com.amy.app.ui.screens.AtelierDashScreen.notice;
import static com.amy.app.ui.screens.AtelierDashScreen.pieceStatus;

/** Add or edit one piece; the address "atelier/pieces/new" creates one (Kotlin: AtelierSpace.kt → PieceEditScreen). */
public class PieceEditScreen extends Screen {
    private static final String NUMBER = "^\\d+([.,]\\d+)?$";

    private List<Category> categories;
    private int toPrepare = 0;
    private MyPiece piece;
    private boolean notFound = false;
    private String name = "", category = "", style = "", material = "", color = "", description = "";
    private String priceText = "", stock = "1", width = "", depth = "", height = "", status = "active";
    private List<String> photos = new ArrayList<>();
    private Parts.PhotoList photoList;
    private boolean busy = false;
    private Boolean messageOk;
    private String message;
    private boolean tried = false;
    private boolean started = false;
    private Shell.Page page;
    private final List<TextView> saveButtons = new ArrayList<>();

    private String id() {
        String id = param("id");
        return id == null ? "new" : id;
    }

    @Override
    protected View build() {
        Context c = ctx();
        String id = id();
        boolean isNew = "new".equals(id);
        if (!started) {
            started = true;
            loadCategories(this, list -> {
                categories = list;
                refresh();
            });
            loadToPrepare(this, n -> {
                toPrepare = n;
                refresh();
            });
            if (!isNew && piece == null && !notFound) {
                Work.run(this, () -> {
                    for (MyPiece p : Net.get(Net.api().myPieces(100)).items) if (id.equals(p.id)) return p;
                    return null;
                }, p -> {
                    if (p == null) notFound = true;
                    else fill(p);
                    refresh();
                }, m -> {
                    setMessage(false, m);
                    refresh();
                });
            }
        }
        page = Shell.space(this, "Atelier", atelierLinks(toPrepare), "atelier/pieces", false);
        saveButtons.clear();

        LinearLayout head = Shell.block(c);
        head.addView(backLink(c, "← All pieces", "atelier/pieces"));
        page.content.addView(head);
        if (notFound) {
            head.addView(Ui.muted(c, "This piece is not in your collection."));
            return page.root;
        }
        MyPiece p = piece;
        head.addView(Ui.caps(c, p != null ? pieceStatus(p) + " · last edited " + at(p.updatedAt, "d MMM") : "New piece", Ui.TEXT_MUTED));
        String[] words = (p != null ? p.name : "A new piece").split(" ", -1);
        head.addView(Ui.title(c, words[0], String.join(" ", Arrays.asList(words).subList(1, words.length)), 40));
        LinearLayout buttons = Ui.row(c, 10);
        if (p != null && "active".equals(p.status)) {
            String pid = p.id;
            buttons.addView(Ui.button(c, "Preview", Ui.Kind.GHOST, true, v -> Nav.go("shop/" + pid)));
        }
        buttons.addView(saveButton(c));
        head.addView(buttons);
        if (message != null) head.addView(notice(c, messageOk != null && messageOk, message));
        if (p != null && "hidden".equals(p.status)) head.addView(notice(c, false, "The Amy team has hidden this piece from the shop. Contact us to know why."));

        // Photographs
        LinearLayout photosBlock = Shell.block(c);
        LinearLayout photosForm = Ui.formSection(c, "Photographs", "Clear photos on a plain background sell best. The original files are kept as they are. Press Save after adding them.");
        if (photoList == null) {
            photoList = new Parts.PhotoList(this, photos, 10, null, m -> {
                setMessage(false, m);
                refresh();
            });
        }
        ViewGroup old = (ViewGroup) photoList.view.getParent();
        if (old != null) old.removeView(photoList.view);
        photosForm.addView(photoList.view);
        photoList.view.getViewTreeObserver().addOnGlobalLayoutListener(this::paintSave);
        photosBlock.addView(photosForm);
        page.content.addView(photosBlock);

        // The piece
        LinearLayout pieceBlock = Shell.block(c);
        LinearLayout pieceForm = Ui.formSection(c, "The piece", null);
        Ui.Field nameField = Ui.field(c, "Name", name, null, Ui.TEXT).maxLength(150);
        nameField.error(tried && !nameOk() ? "Please name the piece" : null);
        nameField.onChange(() -> {
            name = nameField.text();
            nameField.error(tried && !nameOk() ? "Please name the piece" : null);
        });
        pieceForm.addView(nameField.view);
        List<String[]> catOptions = new ArrayList<>();
        catOptions.add(new String[]{"", "Choose…"});
        if (categories != null) for (Category cat : categories) catOptions.add(new String[]{cat.id, cat.name});
        TextView categoryError = Ui.body(c, "Please choose a category", 12, Ui.DANGER);
        Ui.show(categoryError, tried && category.isEmpty());
        Ui.Select categorySelect = Ui.select(c, "Category", catOptions.toArray(new String[0][]), category, false).onPick(v -> {
            category = v;
            Ui.show(categoryError, tried && category.isEmpty());
        });
        pieceForm.addView(categorySelect.view);
        pieceForm.addView(categoryError);
        pieceForm.addView(Ui.select(c, "Style", withDash(STYLES), style, false).onPick(v -> style = v).view);
        pieceForm.addView(Ui.select(c, "Tone", withDash(TONES), color, false).onPick(v -> color = v).view);
        Ui.Field descField = Ui.field(c, "Description", description, null, Ui.TEXT, true, null).maxLength(5000);
        descField.onChange(() -> description = descField.text());
        pieceForm.addView(descField.view);
        pieceBlock.addView(pieceForm);
        page.content.addView(pieceBlock);

        // Price & stock
        LinearLayout priceBlock = Shell.block(c);
        LinearLayout priceForm = Ui.formSection(c, "Price & stock", null);
        Ui.Field priceField = Ui.field(c, "Price (TND)", priceText, null, Ui.DECIMAL);
        priceField.error(tried && !priceOk() ? "A number, e.g. 2480" : null);
        priceField.onChange(() -> {
            priceText = priceField.text();
            priceField.error(tried && !priceOk() ? "A number, e.g. 2480" : null);
        });
        priceForm.addView(priceField.view);
        Ui.Field stockField = Ui.field(c, "In stock", stock, null, Ui.NUMBER);
        stockField.error(tried && !stockOk() ? "A whole number" : null);
        stockField.onChange(() -> {
            stock = stockField.text();
            stockField.error(tried && !stockOk() ? "A whole number" : null);
        });
        priceForm.addView(stockField.view);
        priceBlock.addView(priceForm);
        page.content.addView(priceBlock);

        // Dimensions & materials
        LinearLayout dimsBlock = Shell.block(c);
        LinearLayout dimsForm = Ui.formSection(c, "Dimensions & materials", null);
        LinearLayout dims = Ui.row(c, 12);
        Ui.Field widthField = Ui.field(c, "Width (cm)", width, null, Ui.DECIMAL);
        widthField.onChange(() -> width = widthField.text());
        Ui.Field depthField = Ui.field(c, "Depth (cm)", depth, null, Ui.DECIMAL);
        depthField.onChange(() -> depth = depthField.text());
        Ui.Field heightField = Ui.field(c, "Height (cm)", height, null, Ui.DECIMAL);
        heightField.onChange(() -> height = heightField.text());
        dims.addView(widthField.view, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        dims.addView(depthField.view, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        dims.addView(heightField.view, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        dimsForm.addView(dims);
        dimsForm.addView(Ui.select(c, "Main material", withDash(MATERIALS), material, false).onPick(v -> material = v).view);
        dimsBlock.addView(dimsForm);
        page.content.addView(dimsBlock);

        // Status
        LinearLayout statusBlock = Shell.block(c);
        LinearLayout statusForm = Ui.formSection(c, "Status", "A draft stays hidden from the shop until you publish it.");
        Flow chips = Ui.flow(c, 8, 8);
        paintStatus(c, chips);
        statusForm.addView(chips);
        statusForm.addView(saveButton(c));
        statusBlock.addView(statusForm);
        page.content.addView(statusBlock);
        paintSave();
        return page.root;
    }

    private void paintStatus(Context c, Flow chips) {
        chips.removeAllViews();
        for (String label : new String[]{"Draft", "Published"}) {
            boolean on = "Published".equals(label) == "active".equals(status);
            chips.addView(Ui.chip(c, label, on, true, v -> {
                status = "Published".equals(label) ? "active" : "archived";
                paintStatus(c, chips);
            }));
        }
    }

    private TextView saveButton(Context c) {
        TextView b = Ui.button(c, "Save", Ui.Kind.SOLID, true, v -> save());
        saveButtons.add(b);
        return b;
    }

    /** "Saving…" / "Sending photos…" / "Save", greyed out while busy. */
    private void paintSave() {
        boolean uploading = photoList != null && photoList.busy();
        String label = (busy ? "Saving…" : uploading ? "Sending photos…" : "Save").toUpperCase(java.util.Locale.ROOT);
        boolean on = !busy && !uploading;
        for (TextView b : saveButtons) {
            if (!label.contentEquals(b.getText())) b.setText(label);
            if (b.isEnabled() != on) Ui.enable(b, on);
        }
    }

    private static String[][] withDash(List<String> values) {
        String[][] out = new String[values.size() + 1][];
        out[0] = new String[]{"", "—"};
        for (int i = 0; i < values.size(); i++) out[i + 1] = new String[]{values.get(i), values.get(i)};
        return out;
    }

    private void fill(MyPiece p) {
        piece = p;
        photos.clear();
        photos.addAll(p.imageUrls);
        photoList = null;
        name = p.name;
        category = p.category;
        style = p.style == null ? "" : p.style;
        material = p.material == null ? "" : p.material;
        color = p.color == null ? "" : p.color;
        description = p.description;
        priceText = n(p.priceCents / 100.0);
        stock = String.valueOf(p.stock);
        width = n(p.dimensionsCm == null ? null : p.dimensionsCm.width);
        depth = n(p.dimensionsCm == null ? null : p.dimensionsCm.depth);
        height = n(p.dimensionsCm == null ? null : p.dimensionsCm.height);
        status = "active".equals(p.status) ? "active" : "archived";
    }

    private static String n(Double v) {
        if (v == null) return "";
        return v % 1.0 == 0.0 ? String.valueOf(v.longValue()) : String.valueOf(v);
    }

    private static Double num(String s) {
        if (s == null || s.trim().isEmpty()) return null;
        try {
            return Double.parseDouble(s.replace(",", "."));
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private boolean nameOk() {
        return name.trim().length() >= 2;
    }

    private boolean priceOk() {
        return priceText.matches(NUMBER);
    }

    private boolean stockOk() {
        return stock.matches("^\\d+$");
    }

    private boolean dimsOk() {
        for (String d : new String[]{width, depth, height}) if (!d.trim().isEmpty() && !d.matches(NUMBER)) return false;
        return true;
    }

    private void save() {
        if (busy || (photoList != null && photoList.busy())) return;
        tried = true;
        if (!nameOk() || category.isEmpty() || !priceOk() || !stockOk() || !dimsOk()) {
            setMessage(false, "Please fill in the name, the category, the price and the stock.");
            refresh();
            return;
        }
        int stockValue;
        try {
            stockValue = Integer.parseInt(stock);
        } catch (NumberFormatException e) {
            setMessage(false, "Please fill in the name, the category, the price and the stock.");
            refresh();
            return;
        }
        Dimensions dims = new Dimensions();
        dims.width = num(width);
        dims.height = num(height);
        dims.depth = num(depth);
        PieceInput input = new PieceInput();
        input.category = category;
        input.name = name.trim();
        input.description = description.trim();
        input.priceCents = Math.round(num(priceText) * 100);
        input.stock = stockValue;
        input.style = style.isEmpty() ? null : style;
        input.material = material.isEmpty() ? null : material;
        input.color = color.isEmpty() ? null : color;
        input.dimensionsCm = dims;
        input.status = status;
        input.imageUrls = new ArrayList<>(photos);
        String id = id();
        boolean isNew = "new".equals(id);
        String wanted = status;
        busy = true;
        setMessage(null, null);
        refresh();
        if (isNew) {
            input.status = null;
            Work.run(this, () -> {
                MyPiece created = Net.get(Net.api().createPiece(input));
                if ("archived".equals(wanted)) created = Net.get(Net.api().setPieceStatus(created.id, new PieceStatus("archived")));
                return created;
            }, created -> {
                busy = false;
                Nav.replace("atelier/pieces/" + created.id);
            }, m -> {
                setMessage(false, m);
                busy = false;
                refresh();
            });
        } else {
            Work.run(this, () -> Net.get(Net.api().updatePiece(id, input)), updated -> {
                piece = updated;
                setMessage(true, "Saved.");
                busy = false;
                refresh();
            }, m -> {
                setMessage(false, m);
                busy = false;
                refresh();
            });
        }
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
