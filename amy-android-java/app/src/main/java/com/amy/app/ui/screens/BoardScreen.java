package com.amy.app.ui.screens;

import android.app.AlertDialog;
import android.content.Context;
import android.graphics.Color;
import android.net.Uri;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import com.amy.app.data.Cutout;
import com.amy.app.data.AmyError;
import com.amy.app.data.Models.AmyUser;
import com.amy.app.data.Models.BoardItem;
import com.amy.app.data.Models.Category;
import com.amy.app.data.Models.Expense;
import com.amy.app.data.Models.ExpenseInput;
import com.amy.app.data.Models.Favorite;
import com.amy.app.data.Models.Look;
import com.amy.app.data.Models.Product;
import com.amy.app.data.Models.Project;
import com.amy.app.data.Models.ProjectInput;
import com.amy.app.data.Net;
import com.amy.app.data.Session;
import com.amy.app.data.Studio;
import com.amy.app.data.Uploads;
import com.amy.app.data.Work;
import com.amy.app.ui.Nav;
import com.amy.app.ui.Screen;
import com.amy.app.ui.kit.Flow;
import com.amy.app.ui.kit.Fmt;
import com.amy.app.ui.kit.Mood;
import com.amy.app.ui.kit.PhotoView;
import com.amy.app.ui.kit.Ui;

import java.time.Instant;
import java.time.format.DateTimeFormatter;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/** The moodboard of one project ("studio/{id}"), with its library and its budget. */
public class BoardScreen extends Screen {

    private static final double BOARD_WIDTH = 1000.0;
    private static final double MIN_SIZE = 80.0;
    private static final String[][] TOOLS = {{"pieces", "Pieces"}, {"photos", "My photos"}, {"images", "Images"}, {"colors", "Colors"}, {"notes", "Notes"}};
    private static final String[] EXPENSE_KINDS = {"furniture", "paint", "labor", "decor", "other"};
    private static final String[][] STATUS_LABELS = {{"planning", "Planning"}, {"in_progress", "In progress"}, {"done", "Completed"}};
    private static final Object[][] TONES = {
            {"Bone", 0xFFEFE9DF}, {"Sand", 0xFFCFC4B2}, {"Walnut", 0xFF4A3528},
            {"Moss", 0xFF3D4033}, {"Clay", 0xFF9C6A4F}, {"Ink", 0xFF14120F},
    };

    // ── State ──
    private String id;
    private boolean started = false;
    private Project project;
    private boolean notFound = false;
    private final List<BoardItem> items = new ArrayList<>();
    private final List<Expense> expenses = new ArrayList<>();
    private Integer selected = null;
    private String saveState = "saved";
    private Boolean messageOk = null;
    private String message = null;
    private final ArrayDeque<List<BoardItem>> history = new ArrayDeque<>();
    private Runnable pendingSave = null;

    // Background removal (✂): which pieces/photos the AI is working on, and cut-outs already made in this visit.
    private final Set<String> cutting = new HashSet<>();
    private final Map<String, String> cutouts = new HashMap<>();

    // Library
    private String tool = "pieces";
    private String search = "";
    private String shelf = "all";
    private List<Category> categories = null;
    private Set<String> favorites = null;
    private List<Product> library = null;
    private List<Look> looks = null;
    private String note = "";
    private String custom = "#9c6a4f";
    private boolean photoBusy = false;
    private String photoError = null;
    private boolean cutBackground = true;
    private Runnable libraryJob = null;
    private int libraryRequest = 0;
    private boolean libraryStarted = false;

    // Money
    private boolean editingBudget = false;
    private String amount = null;
    private boolean adding = false;
    private String label = "";
    private String kind = "other";
    private String cost = "";
    private boolean paid = true;
    private String expenseError = null;

    // Views
    private TextView nameView, statusView;
    private TextView undoButton;
    private LinearLayout actionsRow, messageBox;
    private FrameLayout body;
    private BoardCanvas canvas;
    private LinearLayout libraryBox, toolTabs, toolBox, moneyBox;
    private LinearLayout shelvesBox, resultsBox;

    @Override
    protected View build() {
        Context c = ctx();
        id = param("id");
        statusIcons(true);
        LinearLayout root = Ui.column(c, 0);
        root.setBackgroundColor(Ui.BONE);

        // ── Dark top bar ──
        LinearLayout top = Ui.column(c, 10);
        top.setBackgroundColor(Ui.NIGHT);
        top.setPadding(Ui.dp(c, Ui.GUTTER), Nav.statusBar + Ui.dp(c, 14), Ui.dp(c, Ui.GUTTER), Ui.dp(c, 14));
        LinearLayout first = Ui.row(c, 14);
        TextView amy = Ui.display(c, "AMY", 20, Ui.BONE);
        amy.setLetterSpacing(0.45f);
        amy.setOnClickListener(v -> Nav.home());
        first.addView(amy);
        View divider = new View(c);
        divider.setBackgroundColor(Ui.BONE_FAINT);
        first.addView(divider, new LinearLayout.LayoutParams(Ui.dp(c, 1), Ui.dp(c, 26)));
        LinearLayout names = Ui.column(c, 0);
        TextView mine = Ui.caps(c, "My projects", Ui.BONE_SOFT, 9);
        mine.setOnClickListener(v -> Nav.go("studio"));
        names.addView(Ui.wrap(mine));
        nameView = Ui.displayItalic(c, "", 20, Ui.BONE);
        nameView.setMaxLines(1);
        nameView.setEllipsize(TextUtils.TruncateAt.END);
        names.addView(nameView);
        first.addView(names, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        top.addView(first);
        actionsRow = Ui.row(c, 8);
        top.addView(actionsRow);
        root.addView(top, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        messageBox = Ui.column(c, 0);
        root.addView(messageBox, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        body = new FrameLayout(c);
        root.addView(body, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        paintTop();
        paintMessage();
        paintBody();

        if (!started) {
            started = true;
            Work.run(this, () -> Net.get(Net.api().project(id)), p -> {
                project = p;
                items.clear();
                if (p.moodboard != null) items.addAll(p.moodboard);
                expenses.clear();
                if (p.expenses != null) expenses.addAll(p.expenses);
                amount = p.budgetCents > 0 ? String.valueOf(p.budgetCents / 100) : "";
                paintTop();
                paintBody();
            }, m -> {
                notFound = true;
                paintBody();
            });
        }
        return root;
    }

    @Override
    public void onDestroyView() {
        // Saves that must finish even when the page closes.
        if (pendingSave != null) {
            Work.cancel(pendingSave);
            pendingSave = null;
            List<BoardItem> snapshot = new ArrayList<>(items);
            String projectId = id;
            Work.quietly(() -> Studio.saveBoard(projectId, snapshot));
        }
        if (libraryJob != null) Work.cancel(libraryJob);
        super.onDestroyView();
    }

    private boolean readOnly() {
        if (project == null) return true;
        AmyUser user = Session.currentUser();
        String owner = Studio.ownerId(project);
        return user == null || owner == null || !owner.equals(user.id);
    }

    // ── Board state ──

    private void save() {
        pendingSave = null;
        List<BoardItem> snapshot = new ArrayList<>(items);
        Work.run(this, () -> Studio.saveBoard(id, snapshot), r -> {
            if (pendingSave == null) saveState = "saved";
            paintTop();
        }, m -> {
            saveState = "error";
            paintTop();
        });
    }

    private void scheduleSave() {
        saveState = "saving";
        if (pendingSave != null) Work.cancel(pendingSave);
        Runnable job = new Runnable() {
            @Override
            public void run() {
                if (pendingSave == this) save();
            }
        };
        pendingSave = job;
        Work.later(job, 1200);
        paintTop();
    }

    private void keepHistory() {
        history.addLast(new ArrayList<>(items));
        if (history.size() > 50) history.removeFirst();
        paintTop();
    }

    private void change(List<BoardItem> next, boolean keep) {
        if (keep) keepHistory();
        List<BoardItem> copy = new ArrayList<>(next);
        items.clear();
        items.addAll(copy);
        scheduleSave();
        paintBoard();
        paintMoney();
    }

    private int topZ() {
        int z = 0;
        boolean any = false;
        for (BoardItem it : items) {
            z = any ? Math.max(z, it.z) : it.z;
            any = true;
        }
        return z;
    }

    private BoardItem placed(BoardItem item, double w, double h) {
        int n = items.size();
        BoardItem c = item.copy();
        c.x = 40.0 + (n % 4) * 60;
        c.y = 40.0 + (n % 6) * 50;
        c.width = w;
        c.height = h;
        c.z = topZ() + 1;
        return c;
    }

    private void add(BoardItem item) {
        List<BoardItem> next = new ArrayList<>(items);
        next.add(item);
        selected = next.size() - 1;
        change(next, true);
    }

    private void say(boolean ok, String text) {
        messageOk = ok;
        message = text;
        paintMessage();
    }

    private static String stripCutout(String label) {
        String l = label == null ? "photo" : label;
        return l.startsWith("cutout:") ? l.substring("cutout:".length()) : l;
    }

    private static String firstPhoto(Product p) {
        return p != null && p.imageUrls != null && !p.imageUrls.isEmpty() ? p.imageUrls.get(0) : null;
    }

    private void cut(int i) {
        if (i < 0 || i >= items.size()) return;
        BoardItem item = items.get(i);
        Product piece = Studio.product(item.product);
        message = null;
        paintMessage();
        Context app = ctx().getApplicationContext();
        if (piece != null) {
            // A shop piece: every copy of it on the board that still shows the original photo gets the cut-out.
            String photo = firstPhoto(piece);
            if (photo == null) return;
            String pieceId = piece.id;
            if (cutting.contains(pieceId)) return;
            cutting.add(pieceId);
            paintBoard();
            String known = cutouts.get(pieceId);
            Work.run(this, () -> {
                if (known != null) return known;
                Cutout.Result r = Cutout.fromUrl(app, photo, "piece-" + pieceId);
                if (r == null) throw new AmyError("The AI could not find the piece in its photo, so the original photo stays.");
                return r.url;
            }, url -> {
                cutouts.put(pieceId, url);
                cutting.remove(pieceId);
                List<BoardItem> next = new ArrayList<>();
                for (BoardItem it : items) {
                    Product p = Studio.product(it.product);
                    if (p != null && pieceId.equals(p.id) && it.imageUrl == null) {
                        BoardItem c = it.copy();
                        c.imageUrl = url;
                        next.add(c);
                    } else next.add(it);
                }
                change(next, true);
            }, m -> {
                cutting.remove(pieceId);
                paintBoard();
                say(false, m);
            });
        } else {
            // Your own photo already on the board, cut out afterwards.
            String original = item.imageUrl;
            if (original == null) return;
            if (cutting.contains(original)) return;
            cutting.add(original);
            paintBoard();
            String name = stripCutout(item.label);
            Work.run(this, () -> {
                Cutout.Result r = Cutout.fromUrl(app, original, name);
                if (r == null) throw new AmyError("The AI could not find a piece in this photo, so it stays as it is.");
                return r;
            }, result -> {
                cutting.remove(original);
                List<BoardItem> next = new ArrayList<>();
                for (BoardItem it : items) {
                    if (original.equals(it.imageUrl) && it.design == null) {
                        double s = Math.max(it.width, it.height) / Math.max(result.width, result.height);
                        BoardItem c = it.copy();
                        c.imageUrl = result.url;
                        c.label = "cutout:" + stripCutout(it.label);
                        c.width = Math.max(MIN_SIZE, result.width * s);
                        c.height = Math.max(MIN_SIZE, result.height * s);
                        next.add(c);
                    } else next.add(it);
                }
                change(next, true);
            }, m -> {
                cutting.remove(original);
                paintBoard();
                say(false, m);
            });
        }
    }

    // ── Top bar ──

    private void paintTop() {
        if (nameView == null || getContext() == null) return;
        Context c = ctx();
        nameView.setText(project == null ? "" : project.name);
        actionsRow.removeAllViews();
        undoButton = null;
        Ui.show(actionsRow, project != null);
        if (project == null) return;
        boolean ro = readOnly();
        String status = ro ? "Shared with you · view only"
                : "saving".equals(saveState) ? "Saving…"
                : "error".equals(saveState) ? "Not saved — check your connection" : "Saved";
        statusView = Ui.caps(c, status, "error".equals(saveState) ? Ui.ADMIN_GOLD : Ui.BONE_SOFT, 9);
        actionsRow.addView(statusView, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        if (!ro) {
            undoButton = topButton(c, "Undo", false, !history.isEmpty(), () -> {
                List<BoardItem> prev = history.pollLast();
                if (prev == null) return;
                selected = null;
                change(prev, false);
            });
            actionsRow.addView(undoButton);
            actionsRow.addView(topButton(c, "Designer", false, true, () -> Nav.go("designers")));
            actionsRow.addView(topButton(c, "Board to bag", true, true, this::boardToBag));
        }
    }

    private static TextView topButton(Context c, String text, boolean solid, boolean enabled, Runnable onClick) {
        TextView t = Ui.caps(c, text, solid ? Ui.INK : Ui.alpha(Ui.BONE, enabled ? 1f : 0.4f), 9);
        t.setBackground(Ui.border(c, Ui.alpha(Ui.BONE, enabled ? 0.5f : 0.2f), solid ? Ui.BONE : Color.TRANSPARENT));
        t.setPadding(Ui.dp(c, 10), Ui.dp(c, 8), Ui.dp(c, 10), Ui.dp(c, 8));
        t.setEnabled(enabled);
        t.setOnClickListener(v -> onClick.run());
        return t;
    }

    private void boardToBag() {
        message = null;
        paintMessage();
        boolean flush = pendingSave != null;
        if (flush) {
            Work.cancel(pendingSave);
            pendingSave = null;
        }
        List<BoardItem> snapshot = new ArrayList<>(items);
        Work.run(this, () -> {
            if (flush) Studio.saveBoard(id, snapshot);
            return Net.get(Net.api().boardToBag(id));
        }, r -> {
            if (flush) {
                saveState = "saved";
                paintTop();
            }
            Session.setCart(r.cart);
            if (r.added == 0) say(false, "There is no piece in stock on this board yet.");
            else if (r.skipped > 0) say(true, r.added + " added to your bag, " + r.skipped + " sold out.");
            else Nav.go("cart");
        }, m -> {
            if (flush) {
                saveState = "error";
                paintTop();
            }
            say(false, m);
        });
    }

    private void paintMessage() {
        if (messageBox == null || getContext() == null) return;
        Context c = ctx();
        messageBox.removeAllViews();
        if (message == null) return;
        boolean ok = Boolean.TRUE.equals(messageOk);
        LinearLayout row = Ui.row(c, 0);
        row.setBackgroundColor(ok ? Ui.CREAM : Ui.alpha(Ui.DANGER, 0.12f));
        row.setPadding(Ui.dp(c, Ui.GUTTER), Ui.dp(c, 12), Ui.dp(c, Ui.GUTTER), Ui.dp(c, 12));
        row.addView(Ui.body(c, message, 14, ok ? Ui.INK : Ui.DANGER), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView x = Ui.body(c, "×", 20, Ui.INK);
        Ui.pad(x, 6);
        x.setOnClickListener(v -> {
            message = null;
            paintMessage();
        });
        row.addView(x);
        messageBox.addView(row, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
    }

    // ── Body ──

    private void paintBody() {
        if (body == null || getContext() == null) return;
        Context c = ctx();
        body.removeAllViews();
        canvas = null;
        libraryBox = null;
        moneyBox = null;
        if (notFound) {
            LinearLayout col = Ui.column(c, 20);
            col.setPadding(Ui.dp(c, Ui.GUTTER), Ui.dp(c, Ui.GUTTER + 64), Ui.dp(c, Ui.GUTTER), Ui.dp(c, Ui.GUTTER));
            col.addView(Ui.title(c, "This project is", "not here", 40));
            col.addView(Ui.lineLink(c, "Back to your projects", v -> Nav.go("studio")));
            body.addView(col);
            return;
        }
        if (project == null) {
            TextView t = Ui.muted(c, "Opening the board…");
            Ui.pad(t, Ui.GUTTER);
            body.addView(t);
            return;
        }
        ScrollView scroll = new ScrollView(c);
        LinearLayout col = Ui.column(c, 0);
        col.setPadding(0, 0, 0, Nav.navBar);
        scroll.addView(col, new ScrollView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        body.addView(scroll, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        FrameLayout frame = new FrameLayout(c);
        frame.setBackgroundColor(Ui.CREAM);
        Ui.pad(frame, 8);
        canvas = new BoardCanvas(c);
        canvas.setBackgroundColor(Ui.PAPER);
        canvas.setOnClickListener(v -> {
            if (selected != null) {
                selected = null;
                paintBoard();
            }
        });
        frame.addView(canvas, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        col.addView(frame, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        paintBoard();

        if (!readOnly()) {
            libraryBox = Ui.column(c, 14);
            libraryBox.setPadding(Ui.dp(c, Ui.GUTTER), Ui.dp(c, Ui.GUTTER + 12), Ui.dp(c, Ui.GUTTER), Ui.dp(c, Ui.GUTTER));
            col.addView(libraryBox, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            buildLibrary();
        }

        moneyBox = Ui.column(c, 18);
        moneyBox.setBackground(Ui.overline(c, Ui.LINE, Color.TRANSPARENT));
        moneyBox.setPadding(Ui.dp(c, Ui.GUTTER), Ui.dp(c, Ui.GUTTER), Ui.dp(c, Ui.GUTTER), Ui.dp(c, Ui.GUTTER + 40));
        col.addView(moneyBox, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        paintMoney();
    }

    // ── The board itself: 1000 units wide like the website's, scaled to the phone. Tap to select, then drag to move, corner to resize. ──

    /** Lays every item out at its place on the board, scaled to the width of the phone. */
    private final class BoardCanvas extends ViewGroup {
        BoardCanvas(Context c) {
            super(c);
        }

        float scale() {
            int w = getWidth() > 0 ? getWidth() : getMeasuredWidth();
            if (w <= 0) w = getResources().getDisplayMetrics().widthPixels - Ui.dp(getContext(), 16);
            return (float) (w / BOARD_WIDTH);
        }

        @Override
        protected void onMeasure(int widthSpec, int heightSpec) {
            int w = MeasureSpec.getSize(widthSpec);
            float scale = (float) (w / BOARD_WIDTH);
            double height = 800.0;
            for (BoardItem it : items) height = Math.max(height, it.y + it.height + 80);
            int h = (int) Math.round(height * scale);
            for (int i = 0; i < getChildCount(); i++) {
                View child = getChildAt(i);
                Object tag = child.getTag();
                if (tag instanceof Integer) {
                    int index = (Integer) tag;
                    if (index < 0 || index >= items.size()) continue;
                    BoardItem it = items.get(index);
                    child.measure(MeasureSpec.makeMeasureSpec(Math.max(1, (int) Math.round(it.width * scale)), MeasureSpec.EXACTLY),
                            MeasureSpec.makeMeasureSpec(Math.max(1, (int) Math.round(it.height * scale)), MeasureSpec.EXACTLY));
                } else {
                    child.measure(MeasureSpec.makeMeasureSpec(w, MeasureSpec.AT_MOST), MeasureSpec.makeMeasureSpec(h, MeasureSpec.AT_MOST));
                }
            }
            setMeasuredDimension(w, h);
        }

        @Override
        protected void onLayout(boolean changed, int l, int t, int r, int b) {
            int w = r - l, h = b - t;
            float scale = (float) (w / BOARD_WIDTH);
            for (int i = 0; i < getChildCount(); i++) {
                View child = getChildAt(i);
                Object tag = child.getTag();
                int cw = child.getMeasuredWidth(), ch = child.getMeasuredHeight();
                if (tag instanceof Integer) {
                    int index = (Integer) tag;
                    if (index < 0 || index >= items.size()) continue;
                    BoardItem it = items.get(index);
                    int x = (int) Math.round(it.x * scale), y = (int) Math.round(it.y * scale);
                    child.layout(x, y, x + cw, y + ch);
                } else if ("tools".equals(tag) && selected != null && selected < items.size()) {
                    // The little toolbar sits above the top right corner of the chosen item.
                    BoardItem it = items.get(selected);
                    int right = (int) Math.round((it.x + it.width) * scale);
                    int y = Math.max(0, (int) Math.round(it.y * scale) - Ui.dp(getContext(), 34));
                    int x = Math.max(0, right - cw);
                    child.layout(x, y, x + cw, y + ch);
                } else {
                    int x = (w - cw) / 2, y = (h - ch) / 2;
                    child.layout(x, y, x + cw, y + ch);
                }
            }
        }
    }

    private void paintBoard() {
        if (canvas == null || getContext() == null) return;
        Context c = ctx();
        canvas.removeAllViews();
        boolean ro = readOnly();
        if (selected != null && (selected < 0 || selected >= items.size())) selected = null;
        float scale = canvas.scale();
        float density = c.getResources().getDisplayMetrics().density;
        float scaleDp = scale / density;
        float small = Math.max(9f, Math.min(12f, 11f / scaleDp * 0.5f));

        if (items.isEmpty()) {
            TextView empty = Ui.muted(c, ro ? "The board is empty." : "Your board is empty. Add a piece, a room from Discover, a color or a note.", 13);
            empty.setGravity(Gravity.CENTER);
            Ui.pad(empty, 32);
            empty.setTag("empty");
            canvas.addView(empty);
        }

        // Drawn from the lowest to the highest z; the chosen item on top of all.
        List<Integer> order = new ArrayList<>();
        for (int i = 0; i < items.size(); i++) order.add(i);
        Collections.sort(order, (a, b) -> {
            int za = items.get(a).z + (a.equals(selected) ? 10_000 : 0);
            int zb = items.get(b).z + (b.equals(selected) ? 10_000 : 0);
            return Integer.compare(za, zb);
        });

        for (int i : order) {
            BoardItem item = items.get(i);
            boolean isSelected = selected != null && selected == i;
            Product piece = Studio.product(item.product);
            FrameLayout box = new FrameLayout(c);
            box.setTag(i);
            if (isSelected) box.setForeground(Ui.border(c, Ui.INK, Color.TRANSPARENT));
            box.addView(itemView(c, item, piece, small), new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
            String key = piece != null ? piece.id : item.imageUrl;
            boolean busy = key != null && cutting.contains(key);
            if (busy) {
                TextView t = Ui.body(c, "Removing the background…", 11, Ui.BONE);
                t.setLineSpacing(0, 1f);
                t.setBackgroundColor(Ui.alpha(Ui.INK, 0.8f));
                t.setPadding(Ui.dp(c, 8), Ui.dp(c, 4), Ui.dp(c, 8), Ui.dp(c, 4));
                box.addView(t, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER));
            }
            int index = i;
            box.setOnTouchListener(new MoveTouch(index, isSelected && !ro, false));
            if (isSelected && !ro) {
                // The corner to resize.
                View corner = new View(c);
                corner.setBackgroundColor(Ui.alpha(Ui.INK, 0.85f));
                corner.setOnTouchListener(new MoveTouch(index, true, true));
                box.addView(corner, new FrameLayout.LayoutParams(Ui.dp(c, 26), Ui.dp(c, 26), Gravity.BOTTOM | Gravity.END));
            }
            canvas.addView(box);
        }

        if (selected != null && !ro) {
            int i = selected;
            BoardItem item = items.get(i);
            Product piece = Studio.product(item.product);
            String key = piece != null ? piece.id : item.imageUrl;
            boolean busy = key != null && cutting.contains(key);
            // ✂ = remove the background: a shop piece still showing its photo, or your own photo not cut out yet.
            boolean canCut = !busy && (piece != null
                    ? item.imageUrl == null && piece.imageUrls != null && !piece.imageUrls.isEmpty()
                    : "image".equals(item.type) && item.imageUrl != null && item.design == null && !(item.label == null ? "" : item.label).startsWith("cutout:"));
            LinearLayout tools = Ui.row(c, 2);
            tools.setBackgroundColor(Ui.INK);
            tools.setTag("tools");
            tools.addView(mini(c, "⧉", () -> {
                List<BoardItem> next = new ArrayList<>();
                int z = topZ() + 1;
                for (int j = 0; j < items.size(); j++) {
                    if (j == i) {
                        BoardItem cp = items.get(j).copy();
                        cp.z = z;
                        next.add(cp);
                    } else next.add(items.get(j));
                }
                change(next, true);
            }));
            if (canCut) tools.addView(mini(c, "✂", () -> cut(i)));
            if (piece != null && item.imageUrl != null) tools.addView(mini(c, "▢", () -> {
                List<BoardItem> next = new ArrayList<>();
                for (int j = 0; j < items.size(); j++) {
                    if (j == i) {
                        BoardItem cp = items.get(j).copy();
                        cp.imageUrl = null;
                        next.add(cp);
                    } else next.add(items.get(j));
                }
                change(next, true);
            }));
            if (piece != null) {
                String pid = piece.id;
                tools.addView(mini(c, "↗", () -> Nav.go("shop/" + pid)));
            }
            tools.addView(mini(c, "✕", () -> {
                selected = null;
                List<BoardItem> next = new ArrayList<>();
                for (int j = 0; j < items.size(); j++) if (j != i) next.add(items.get(j));
                change(next, true);
            }));
            canvas.addView(tools);
        }
        canvas.requestLayout();
    }

    /** Tap = choose the item; on the chosen item, drag = move it (or resize it, from the corner). */
    private final class MoveTouch implements View.OnTouchListener {
        final int index;
        final boolean movable;
        final boolean resize;
        float lastX, lastY, downX, downY;
        boolean dragging = false;
        BoardItem current;

        MoveTouch(int index, boolean movable, boolean resize) {
            this.index = index;
            this.movable = movable;
            this.resize = resize;
        }

        @Override
        public boolean onTouch(View v, MotionEvent e) {
            int slop = ViewConfiguration.get(v.getContext()).getScaledTouchSlop();
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    downX = lastX = e.getRawX();
                    downY = lastY = e.getRawY();
                    dragging = false;
                    // A chosen item takes the finger: the page does not scroll under it.
                    if (movable && v.getParent() != null) v.getParent().requestDisallowInterceptTouchEvent(true);
                    return true;
                case MotionEvent.ACTION_MOVE:
                    if (!movable || index >= items.size() || canvas == null) return true;
                    if (!dragging) {
                        if (Math.abs(e.getRawX() - downX) < slop && Math.abs(e.getRawY() - downY) < slop) return true;
                        dragging = true;
                        keepHistory();
                        current = items.get(index);
                        lastX = e.getRawX();
                        lastY = e.getRawY();
                        return true;
                    }
                    float scale = canvas.scale();
                    double dx = (e.getRawX() - lastX) / scale;
                    double dy = (e.getRawY() - lastY) / scale;
                    lastX = e.getRawX();
                    lastY = e.getRawY();
                    BoardItem next = current.copy();
                    if (resize) {
                        next.width = clamp(current.width + dx, MIN_SIZE, Math.max(MIN_SIZE, BOARD_WIDTH - current.x));
                        next.height = Math.max(MIN_SIZE, current.height + dy);
                    } else {
                        next.x = clamp(current.x + dx, 0.0, Math.max(0.0, BOARD_WIDTH - current.width));
                        next.y = Math.max(0.0, current.y + dy);
                    }
                    current = next;
                    items.set(index, next);
                    canvas.requestLayout();
                    return true;
                case MotionEvent.ACTION_UP:
                    if (dragging) {
                        dragging = false;
                        scheduleSave();
                    } else if (!resize) {
                        selected = index;
                        paintBoard();
                    }
                    return true;
                case MotionEvent.ACTION_CANCEL:
                    if (dragging) {
                        dragging = false;
                        scheduleSave();
                    }
                    return true;
                default:
                    return true;
            }
        }
    }

    private static double clamp(double v, double min, double max) {
        return Math.max(min, Math.min(max, v));
    }

    private static TextView mini(Context c, String text, Runnable onClick) {
        TextView t = Ui.body(c, text, 14, Ui.BONE);
        t.setLineSpacing(0, 1f);
        t.setPadding(Ui.dp(c, 10), Ui.dp(c, 6), Ui.dp(c, 10), Ui.dp(c, 6));
        t.setOnClickListener(v -> onClick.run());
        return t;
    }

    private static int parseHex(String hex) {
        try {
            return Color.parseColor(hex == null ? "#cccccc" : hex);
        } catch (Exception e) {
            return Ui.LINE;
        }
    }

    private View itemView(Context c, BoardItem item, Product piece, float small) {
        switch (item.type == null ? "" : item.type) {
            case "furniture": {
                LinearLayout col = Ui.column(c, 0);
                if (item.imageUrl == null) {
                    col.setBackgroundColor(Ui.BONE);
                    col.setElevation(Ui.dp(c, 2));
                }
                PhotoView photo = new PhotoView(c).mood(Mood.moodFor(piece != null ? piece.id : ""));
                photo.fit(item.imageUrl != null).backdrop(item.imageUrl == null);
                photo.url(item.imageUrl != null ? item.imageUrl : firstPhoto(piece));
                col.addView(photo, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
                // No caption once the background is removed: only the piece itself stays on the board (like the website).
                if (item.imageUrl == null) {
                    LinearLayout caption = Ui.column(c, 0);
                    Ui.pad(caption, 4);
                    TextView n = Ui.display(c, piece != null ? piece.name : "A piece", small);
                    n.setMaxLines(1);
                    n.setEllipsize(TextUtils.TruncateAt.END);
                    caption.addView(n);
                    TextView p = Ui.body(c, piece != null ? Fmt.price(piece.priceCents, piece.currency) : "", small, Ui.TEXT_MUTED);
                    p.setMaxLines(1);
                    caption.addView(p);
                    col.addView(caption);
                }
                return col;
            }
            case "image": {
                Look look = Studio.look(item.design);
                boolean cutout = item.imageUrl != null && item.design == null && (item.label == null ? "" : item.label).startsWith("cutout:");
                FrameLayout box = new FrameLayout(c);
                PhotoView photo = new PhotoView(c).mood(Studio.lookMood(look != null ? look.id : "x"));
                photo.fit(cutout).backdrop(!cutout);
                photo.url(item.imageUrl != null ? item.imageUrl : look != null ? look.firstPhoto() : null);
                box.addView(photo, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
                if (!cutout) {
                    String what = item.label != null ? item.label : look != null ? look.title : "";
                    TextView t = Ui.body(c, (item.design != null ? "Inspiration — " : "Your photo — ") + what, small, Ui.BONE);
                    t.setMaxLines(1);
                    t.setEllipsize(TextUtils.TruncateAt.END);
                    Ui.pad(t, 4);
                    box.addView(t, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM | Gravity.START));
                }
                return box;
            }
            case "color": {
                LinearLayout col = Ui.column(c, 4);
                col.setBackgroundColor(Ui.BONE);
                col.setElevation(Ui.dp(c, 2));
                Ui.pad(col, 6);
                col.addView(Ui.caps(c, "Color", Ui.INK, small));
                View swatch = new View(c);
                swatch.setBackgroundColor(parseHex(item.colorHex));
                col.addView(swatch, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
                TextView t = Ui.body(c, (item.label == null ? "" : item.label) + " · " + (item.colorHex == null ? "" : item.colorHex), small, Ui.TEXT_MUTED);
                t.setMaxLines(1);
                col.addView(t);
                return col;
            }
            case "note": {
                LinearLayout col = Ui.column(c, 4);
                col.setBackgroundColor(Ui.NIGHT);
                Ui.pad(col, 8);
                col.addView(Ui.caps(c, "Note", Ui.BONE_SOFT, small));
                col.addView(Ui.displayItalic(c, item.text == null ? "" : item.text, small * 1.4f, Ui.BONE));
                return col;
            }
            default:
                return Ui.muted(c, item.label != null ? item.label : item.type, small);
        }
    }

    // ── Things to add to the board (the website's left column) ──

    private void buildLibrary() {
        Context c = ctx();
        libraryBox.removeAllViews();
        libraryBox.addView(Ui.caps(c, "Add to the moodboard", Ui.TEXT_MUTED));
        HorizontalScrollView hs = new HorizontalScrollView(c);
        hs.setHorizontalScrollBarEnabled(false);
        hs.setBackground(Ui.underline(c, Ui.LINE, Color.TRANSPARENT));
        toolTabs = Ui.row(c, 20);
        hs.addView(toolTabs);
        libraryBox.addView(hs, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        toolBox = Ui.column(c, 14);
        libraryBox.addView(toolBox, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        libraryBox.addView(Ui.muted(c, "Press + to place it on the board. Tap an item to select it, then drag it where you like. ✂ removes the background of a piece or a photo.", 12));
        paintTabs();
        paintTool();

        if (!libraryStarted) {
            libraryStarted = true;
            Work.run(this, () -> Net.get(Net.api().categories()), list -> {
                categories = list;
                paintShelves();
            }, m -> { });
            Work.run(this, () -> {
                Set<String> ids = new HashSet<>();
                try {
                    List<Favorite> favs = Net.get(Net.api().favorites("product"));
                    if (favs != null) for (Favorite f : favs) ids.add(f.targetId);
                } catch (Exception ignored) {
                    // no favorites: an empty shelf
                }
                return ids;
            }, ids -> {
                favorites = ids;
                loadLibrary();
            }, m -> { });
            Work.run(this, () -> Net.get(Net.api().looks(Collections.singletonMap("limit", "30"))).items, list -> {
                looks = list;
                if ("images".equals(tool)) paintTool();
            }, m -> { });
        }
    }

    private void paintTabs() {
        if (toolTabs == null) return;
        Context c = ctx();
        toolTabs.removeAllViews();
        for (String[] t : TOOLS) {
            boolean on = t[0].equals(tool);
            TextView tab = Ui.caps(c, t[1], on ? Ui.INK : Ui.TEXT_MUTED, 10);
            tab.setPadding(0, Ui.dp(c, 12), 0, Ui.dp(c, 12));
            if (on) {
                tab.setPadding(0, Ui.dp(c, 12), 0, Ui.dp(c, 4));
                tab.setBackground(Ui.underline(c, Ui.INK, Color.TRANSPARENT));
            }
            tab.setOnClickListener(v -> {
                tool = t[0];
                paintTabs();
                paintTool();
            });
            toolTabs.addView(tab);
        }
    }

    private void paintTool() {
        if (toolBox == null || getContext() == null) return;
        Context c = ctx();
        toolBox.removeAllViews();
        shelvesBox = null;
        resultsBox = null;
        switch (tool) {
            case "pieces": {
                Ui.Field field = Ui.field(c, "", search, "Search the collection", Ui.TEXT);
                field.onChange(() -> {
                    search = field.text();
                    loadLibrary();
                });
                toolBox.addView(field.view);
                HorizontalScrollView hs = new HorizontalScrollView(c);
                hs.setHorizontalScrollBarEnabled(false);
                shelvesBox = Ui.row(c, 8);
                hs.addView(shelvesBox);
                toolBox.addView(hs);
                resultsBox = Ui.column(c, 0);
                toolBox.addView(resultsBox, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
                paintShelves();
                paintResults();
                break;
            }
            case "photos": {
                toolBox.addView(Ui.muted(c, "Photograph a piece you own or saw in a shop. Amy removes the background so it sits on your board like a cut-out.", 13));
                Ui.Check check = Ui.check(c, "Remove the background automatically", cutBackground);
                check.onToggle(on -> {
                    if (photoBusy) check.set(cutBackground);
                    else cutBackground = on;
                });
                toolBox.addView(check.view);
                String text = photoBusy ? (cutBackground ? "Removing the background…" : "Sending…") : "Choose a photo";
                TextView choose = Ui.button(c, text, Ui.Kind.SOLID, true, v -> pickImage(this::addPhoto));
                Ui.enable(choose, !photoBusy);
                toolBox.addView(choose);
                TextView err = Ui.error(c);
                Ui.say(err, photoError);
                toolBox.addView(err);
                toolBox.addView(Ui.muted(c, "JPG, PNG or WebP.", 12));
                break;
            }
            case "images": {
                toolBox.addView(Ui.muted(c, "Rooms from Discover, to set the mood.", 13));
                if (looks != null) for (Look l : looks) {
                    toolBox.addView(libRow(c, null, Studio.lookMood(l.id), l.title, l.style == null ? "" : l.style, () -> {
                        BoardItem item = new BoardItem("image");
                        item.design = Studio.lookJson(l);
                        item.label = l.title;
                        add(placed(item, 400.0, 300.0));
                    }));
                }
                break;
            }
            case "colors": {
                Flow flow = Ui.flow(c, 10, 10);
                for (Object[] tone : TONES) {
                    String name = (String) tone[0];
                    int color = (Integer) tone[1];
                    String hex = String.format(Locale.ROOT, "#%06x", color & 0xFFFFFF);
                    LinearLayout r = Ui.row(c, 8);
                    r.setBackground(Ui.border(c, Ui.LINE, Color.TRANSPARENT));
                    Ui.pad(r, 8);
                    View sw = new View(c);
                    sw.setBackgroundColor(color);
                    r.addView(sw, new LinearLayout.LayoutParams(Ui.dp(c, 22), Ui.dp(c, 22)));
                    r.addView(Ui.body(c, name, 13, Ui.INK));
                    r.setOnClickListener(v -> addColor(hex, name));
                    flow.addView(r);
                }
                toolBox.addView(flow, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
                LinearLayout own = Ui.row(c, 12);
                own.setGravity(Gravity.BOTTOM);
                View swatch = new View(c);
                swatch.setBackgroundColor(parseHex(custom));
                own.addView(swatch, new LinearLayout.LayoutParams(Ui.dp(c, 40), Ui.dp(c, 40)));
                Ui.Field field = Ui.field(c, "Your own color", custom, null, Ui.TEXT).maxLength(7);
                field.onChange(() -> {
                    custom = field.text();
                    swatch.setBackgroundColor(parseHex(custom));
                });
                own.addView(field.view, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
                own.addView(Ui.button(c, "Add", Ui.Kind.GHOST, true, v -> {
                    if (custom.matches("^#[0-9a-fA-F]{6}$")) addColor(custom, custom);
                }));
                toolBox.addView(own, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
                break;
            }
            case "notes": {
                Ui.Field field = Ui.field(c, "A note for the board", note, "Keep the mouldings white…", Ui.TEXT, true, null).maxLength(2000);
                toolBox.addView(field.view);
                TextView addNote = Ui.button(c, "Add the note", Ui.Kind.SOLID, true, null);
                addNote.setOnClickListener(v -> {
                    if (note.trim().isEmpty()) return;
                    BoardItem item = new BoardItem("note");
                    item.text = note.trim();
                    note = "";
                    field.set("");
                    add(placed(item, 220.0, 160.0));
                });
                Ui.enable(addNote, !note.trim().isEmpty());
                field.onChange(() -> {
                    note = field.text();
                    Ui.enable(addNote, !note.trim().isEmpty());
                });
                toolBox.addView(addNote);
                break;
            }
            default:
                break;
        }
    }

    private void addColor(String hex, String name) {
        BoardItem item = new BoardItem("color");
        item.colorHex = hex;
        item.label = name;
        add(placed(item, 160.0, 160.0));
    }

    private void paintShelves() {
        if (shelvesBox == null || getContext() == null) return;
        Context c = ctx();
        shelvesBox.removeAllViews();
        List<String[]> list = new ArrayList<>();
        list.add(new String[]{"all", "All"});
        list.add(new String[]{"favorites", "Favorites"});
        if (categories != null) for (Category cat : categories) list.add(new String[]{cat.id, cat.name});
        for (String[] s : list) {
            boolean on = s[0].equals(shelf);
            TextView t = Ui.body(c, s[1], 12, on ? Ui.BONE : Ui.INK);
            t.setLineSpacing(0, 1f);
            t.setPadding(Ui.dp(c, 12), Ui.dp(c, 7), Ui.dp(c, 12), Ui.dp(c, 7));
            t.setBackground(Ui.border(c, on ? Ui.INK : Ui.LINE, on ? Ui.INK : Color.TRANSPARENT));
            t.setOnClickListener(v -> {
                shelf = s[0];
                paintShelves();
                loadLibrary();
            });
            shelvesBox.addView(t);
        }
    }

    /** Waits a little after each key, then asks the API for the pieces of the shelf. */
    private void loadLibrary() {
        if (libraryJob != null) Work.cancel(libraryJob);
        library = null;
        paintResults();
        int request = ++libraryRequest;
        String q = search.trim();
        String s = shelf;
        Set<String> favs = favorites == null ? new HashSet<>() : new HashSet<>(favorites);
        libraryJob = () -> {
            libraryJob = null;
            Work.run(this, () -> {
                List<Product> page;
                try {
                    Map<String, String> filters = new LinkedHashMap<>();
                    if (!q.isEmpty()) filters.put("q", q);
                    if (!"all".equals(s) && !"favorites".equals(s)) filters.put("category", s);
                    filters.put("limit", "40");
                    page = Net.get(Net.api().products(filters)).items;
                } catch (Exception e) {
                    page = new ArrayList<>();
                }
                if (page == null) page = new ArrayList<>();
                if ("favorites".equals(s)) {
                    List<Product> kept = new ArrayList<>();
                    for (Product p : page) if (favs.contains(p.id)) kept.add(p);
                    return kept;
                }
                return page;
            }, list -> {
                if (request != libraryRequest) return;
                library = list;
                paintResults();
            }, m -> { });
        };
        Work.later(libraryJob, 250);
    }

    private void paintResults() {
        if (resultsBox == null || getContext() == null) return;
        Context c = ctx();
        resultsBox.removeAllViews();
        if (library == null) {
            resultsBox.addView(Ui.loading(c));
        } else if (library.isEmpty()) {
            resultsBox.addView(Ui.muted(c, "Nothing here yet.", 13));
        } else {
            int n = 0;
            for (Product p : library) {
                if (n++ >= 40) break;
                resultsBox.addView(libRow(c, firstPhoto(p), Mood.moodFor(p.id), p.name, Fmt.price(p.priceCents, p.currency), () -> {
                    BoardItem item = new BoardItem("furniture");
                    item.product = Studio.pieceJson(p);
                    add(placed(item, 220.0, 270.0));
                }));
            }
        }
    }

    private static View libRow(Context c, String image, String mood, String name, String sub, Runnable onAdd) {
        LinearLayout r = Ui.row(c, 12);
        r.setBackground(Ui.underline(c, Ui.LINE, Color.TRANSPARENT));
        r.setPadding(0, Ui.dp(c, 8), 0, Ui.dp(c, 8));
        r.addView(Ui.thumb(c, image, mood, 52));
        LinearLayout mid = Ui.column(c, 0);
        TextView n = Ui.display(c, name, 16);
        n.setMaxLines(1);
        n.setEllipsize(TextUtils.TruncateAt.END);
        mid.addView(n);
        mid.addView(Ui.muted(c, sub, 12));
        r.addView(mid, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView plus = Ui.body(c, "+", 20, Ui.INK);
        plus.setLineSpacing(0, 1f);
        plus.setGravity(Gravity.CENTER);
        plus.setBackground(Ui.border(c, Ui.INK, Color.TRANSPARENT));
        plus.setOnClickListener(v -> onAdd.run());
        r.addView(plus, new LinearLayout.LayoutParams(Ui.dp(c, 38), Ui.dp(c, 38)));
        r.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return r;
    }

    /** A photo from the phone: with the box ticked, the AI removes the background first (like the website). */
    private void addPhoto(Uri uri) {
        if (uri == null || photoBusy) return;
        photoBusy = true;
        photoError = null;
        if ("photos".equals(tool)) paintTool();
        Context app = ctx().getApplicationContext();
        boolean cutIt = cutBackground;
        Work.run(this, () -> {
            Cutout.Result cut = cutIt ? Cutout.fromUri(app, uri, "photo") : null;
            // Otherwise big phone photos are made smaller, then sent.
            if (cut != null) return new Object[]{cut.url, cut.width, cut.height, true, false};
            Uploads.SentPhoto sent = Uploads.shrunkPhoto(app, uri, "photo");
            return new Object[]{sent.url, sent.width, sent.height, false, cutIt};
        }, r -> {
            photoBusy = false;
            String url = (String) r[0];
            int w = (Integer) r[1], h = (Integer) r[2];
            boolean isCut = (Boolean) r[3];
            boolean warn = (Boolean) r[4];
            if (warn) say(false, "The AI could not find a piece in this photo, so we kept the whole photo. Try a photo with the piece in the middle.");
            double s = 280.0 / Math.max(w, h);
            BoardItem item = new BoardItem("image");
            item.imageUrl = url;
            item.label = isCut ? "cutout:photo" : "photo";
            add(placed(item, Math.max(60.0, w * s), Math.max(60.0, h * s)));
            if ("photos".equals(tool)) paintTool();
        }, m -> {
            photoBusy = false;
            photoError = m;
            if ("photos".equals(tool)) paintTool();
        });
    }

    // ── Budget, status and expenses (the website's right column) ──

    private void paintMoney() {
        if (moneyBox == null || project == null || getContext() == null) return;
        Context c = ctx();
        moneyBox.removeAllViews();
        boolean ro = readOnly();
        String currency = project.currency;
        long spent = 0;
        for (Expense e : expenses) spent += e.amountCents;
        long onBoard = 0;
        for (BoardItem it : items) {
            Product p = Studio.product(it.product);
            if (p != null) onBoard += p.priceCents;
        }
        long budget = project.budgetCents;
        long remaining = budget - spent - onBoard;
        float total = Math.max(Math.max(budget, spent + onBoard), 1);
        if (amount == null) amount = budget > 0 ? String.valueOf(budget / 100) : "";

        LinearLayout head = Ui.row(c, 0);
        head.addView(Ui.caps(c, "Budget"), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        if (!ro) {
            TextView edit = Ui.body(c, editingBudget ? "Close" : "Edit", 13, Ui.INK);
            edit.setLineSpacing(0, 1f);
            edit.setBackground(Ui.underline(c, Ui.INK, Color.TRANSPARENT));
            edit.setOnClickListener(v -> {
                editingBudget = !editingBudget;
                paintMoney();
            });
            head.addView(edit);
        }
        moneyBox.addView(head);

        if (editingBudget) {
            LinearLayout r = Ui.row(c, 12);
            r.setGravity(Gravity.BOTTOM);
            Ui.Field field = Ui.field(c, "Planned for this room (" + currency + ")", amount, null, Ui.NUMBER);
            field.onChange(() -> amount = field.text());
            r.addView(field.view, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            r.addView(Ui.button(c, "Save", Ui.Kind.SOLID, true, v -> {
                String digits = amount.replace(" ", "");
                if (!digits.isEmpty() && !digits.matches("[0-9]+")) return;
                long cents;
                try {
                    cents = digits.isEmpty() ? 0 : Long.parseLong(digits) * 100;
                } catch (NumberFormatException e) {
                    return;
                }
                ProjectInput input = new ProjectInput(project.name);
                input.budgetCents = cents;
                String pid = project.id;
                Work.run(this, () -> Net.get(Net.api().updateProject(pid, input)), updated -> {
                    project.budgetCents = updated.budgetCents;
                    editingBudget = false;
                    paintMoney();
                }, m -> say(false, m));
            }));
            moneyBox.addView(r);
        } else {
            LinearLayout col = Ui.column(c, 0);
            col.addView(Ui.display(c, budget > 0 ? Fmt.price(budget, currency) : "—", 38));
            col.addView(Ui.muted(c, "Planned for this room", 12));
            moneyBox.addView(col);
        }

        LinearLayout bar = new LinearLayout(c);
        bar.setBackgroundColor(Ui.LINE);
        if (spent > 0) {
            View v = new View(c);
            v.setBackgroundColor(Ui.INK);
            bar.addView(v, new LinearLayout.LayoutParams(0, Ui.dp(c, 6), spent));
        }
        if (onBoard > 0) {
            View v = new View(c);
            v.setBackgroundColor(Ui.CLAY);
            bar.addView(v, new LinearLayout.LayoutParams(0, Ui.dp(c, 6), onBoard));
        }
        float rest = total - spent - onBoard;
        if (rest > 0) bar.addView(new View(c), new LinearLayout.LayoutParams(0, Ui.dp(c, 6), rest));
        moneyBox.addView(bar, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(c, 6)));

        LinearLayout sums = Ui.column(c, 8);
        sums.addView(sumRow(c, Ui.INK, "Spent", Fmt.price(spent, currency)));
        sums.addView(sumRow(c, Ui.CLAY, "On the board", Fmt.price(onBoard, currency)));
        LinearLayout rem = Ui.row(c, 0);
        rem.setBackground(Ui.overline(c, Ui.LINE, Color.TRANSPARENT));
        rem.setPadding(0, Ui.dp(c, 10), 0, 0);
        int remColor = remaining < 0 ? Ui.DANGER : Ui.INK;
        rem.addView(Ui.body(c, remaining < 0 ? "Over budget" : "Remaining", 14, remColor), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        rem.addView(Ui.display(c, Fmt.price(remaining, currency), 24, remColor));
        sums.addView(rem, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        moneyBox.addView(sums);

        if (!ro) {
            Ui.Select status = Ui.select(c, "Status", STATUS_LABELS, project.status, false);
            status.onPick(s -> {
                ProjectInput input = new ProjectInput(project.name);
                input.status = s;
                String pid = project.id;
                Work.run(this, () -> Net.get(Net.api().updateProject(pid, input)), updated -> {
                    project.status = updated.status;
                    paintMoney();
                }, m -> {
                    say(false, m);
                    paintMoney();
                });
            });
            moneyBox.addView(status.view);
        }

        LinearLayout expHead = Ui.row(c, 0);
        expHead.setPadding(0, Ui.dp(c, 10), 0, 0);
        expHead.addView(Ui.caps(c, "Expenses"), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        if (!ro) {
            TextView toggle = Ui.caps(c, adding ? "Close" : "+ Add");
            Ui.pad(toggle, 6);
            toggle.setOnClickListener(v -> {
                adding = !adding;
                paintMoney();
            });
            expHead.addView(toggle);
        }
        moneyBox.addView(expHead);

        if (adding) {
            LinearLayout form = Ui.column(c, 14);
            form.setBackground(Ui.border(c, Ui.LINE, Color.TRANSPARENT));
            Ui.pad(form, 16);
            Ui.Field what = Ui.field(c, "What", label, "Plaster repair", Ui.TEXT).maxLength(150);
            what.onChange(() -> label = what.text());
            form.addView(what.view);
            String[][] kinds = new String[EXPENSE_KINDS.length][];
            for (int i = 0; i < EXPENSE_KINDS.length; i++) kinds[i] = new String[]{EXPENSE_KINDS[i], Fmt.capitalize(EXPENSE_KINDS[i])};
            Ui.Select kindSelect = Ui.select(c, "Kind", kinds, kind, false);
            kindSelect.onPick(v -> kind = v);
            form.addView(kindSelect.view);
            Ui.Field amountField = Ui.field(c, "Amount (" + currency + ")", cost, null, Ui.DECIMAL);
            amountField.onChange(() -> cost = amountField.text());
            form.addView(amountField.view);
            Ui.Check paidCheck = Ui.check(c, "Already paid", paid);
            paidCheck.onToggle(on -> paid = on);
            form.addView(paidCheck.view);
            TextView err = Ui.error(c);
            Ui.say(err, expenseError);
            form.addView(err);
            form.addView(Ui.button(c, "Add the expense", Ui.Kind.SOLID, true, v -> {
                String clean = cost.replace(" ", "").replace(",", ".");
                Double value;
                try {
                    value = Double.parseDouble(clean);
                } catch (NumberFormatException e) {
                    value = null;
                }
                if (label.trim().isEmpty() || value == null || value <= 0) {
                    expenseError = "Please fill in what it is and the amount.";
                    Ui.say(err, expenseError);
                    return;
                }
                expenseError = null;
                Ui.say(err, null);
                ExpenseInput input = new ExpenseInput(label.trim(), kind, Math.round(value * 100), paid);
                String pid = project.id;
                Work.run(this, () -> Net.get(Net.api().addExpense(pid, input)), e -> {
                    expenses.add(e);
                    label = "";
                    kind = "other";
                    cost = "";
                    paid = true;
                    adding = false;
                    paintMoney();
                }, m -> say(false, m));
            }));
            moneyBox.addView(form);
        }

        if (expenses.isEmpty()) moneyBox.addView(Ui.muted(c, "No expense yet.", 13));
        for (Expense e : new ArrayList<>(expenses)) {
            LinearLayout r = Ui.row(c, 0);
            r.setBackground(Ui.underline(c, Ui.LINE, Color.TRANSPARENT));
            r.setPadding(0, Ui.dp(c, 10), 0, Ui.dp(c, 10));
            LinearLayout mid = Ui.column(c, 0);
            mid.addView(Ui.body(c, e.label, 14, Ui.INK));
            mid.addView(Ui.muted(c, Fmt.capitalize(e.category) + " · " + shortDay(e.date) + (e.paid ? "" : " · to pay"), 12));
            r.addView(mid, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            r.addView(Ui.body(c, Fmt.price(e.amountCents, currency), 14, Ui.INK));
            if (!ro) {
                TextView x = Ui.body(c, "×", 18, Ui.INK);
                x.setPadding(Ui.dp(c, 10), 0, Ui.dp(c, 10), 0);
                x.setOnClickListener(v -> confirmRemove(e));
                r.addView(x);
            }
            moneyBox.addView(r, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        }
    }

    private void confirmRemove(Expense e) {
        String pid = project.id;
        new AlertDialog.Builder(ctx())
                .setMessage("Remove “" + e.label + "”?")
                .setPositiveButton("Remove", (d, w) -> Work.run(this, () -> Net.get(Net.api().deleteExpense(pid, e.id)), ok -> {
                    expenses.remove(e);
                    paintMoney();
                }, m -> say(false, m)))
                .setNegativeButton("Cancel", null)
                .show();
    }

    private static String shortDay(String iso) {
        Instant at = Fmt.instant(iso);
        return at == null ? "" : at.atZone(Fmt.TUNIS).format(DateTimeFormatter.ofPattern("d MMM", Locale.ENGLISH));
    }

    private static View sumRow(Context c, int color, String label, String value) {
        LinearLayout r = Ui.row(c, 8);
        View dot = new View(c);
        dot.setBackgroundColor(color);
        r.addView(dot, new LinearLayout.LayoutParams(Ui.dp(c, 8), Ui.dp(c, 8)));
        r.addView(Ui.body(c, label, 14, Ui.INK), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        r.addView(Ui.body(c, value, 14, Ui.INK));
        r.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return r;
    }
}
