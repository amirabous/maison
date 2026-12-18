package com.amy.app.ui;

import android.content.Context;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.amy.app.data.Models.AmyUser;
import com.amy.app.data.Models.DiaryEntry;
import com.amy.app.data.Session;
import com.amy.app.data.Uploads;
import com.amy.app.data.Work;
import com.amy.app.ui.kit.Flow;
import com.amy.app.ui.kit.Fmt;
import com.amy.app.ui.kit.Fonts;
import com.amy.app.ui.kit.PhotoView;
import com.amy.app.ui.kit.Ui;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/** Pieces shared by several screens: the workshop diary, the avatar editor and the photo list. */
public final class Parts {
    private Parts() {}

    // ── Workshop diary ──

    /** The steps an atelier can post, in the order a piece is made (same as the website's diary.ts). */
    public static final String[][] DIARY_STEPS = {
            {"started", "Work has started"},
            {"making", "Taking shape"},
            {"finishing", "The finishing touches"},
            {"ready", "Ready to leave the workshop"},
            {"note", "A word from the workshop"},
    };

    public static String diaryLabel(String step) {
        for (String[] s : DIARY_STEPS) if (s[0].equals(step)) return s[1];
        return step;
    }

    /** The workshop diary of one piece, as a vertical timeline with photos (newest first). */
    public static View diary(Context c, List<DiaryEntry> entries) {
        LinearLayout col = Ui.column(c, 18);
        if (entries == null || entries.isEmpty()) return col;
        List<DiaryEntry> list = new ArrayList<>(entries);
        Collections.sort(list, (a, b) -> (b.at == null ? "" : b.at).compareTo(a.at == null ? "" : a.at));
        for (int i = 0; i < list.size(); i++) {
            DiaryEntry e = list.get(i);
            LinearLayout r = Ui.row(c, 14);
            r.setGravity(Gravity.TOP);
            // The newest entry has a gold dot.
            View dot = new View(c);
            GradientDrawable circle = new GradientDrawable();
            circle.setShape(GradientDrawable.OVAL);
            circle.setColor(i == 0 ? Ui.ADMIN_GOLD : Ui.BONE);
            circle.setStroke(Ui.dp(c, 1), i == 0 ? Ui.ADMIN_GOLD : Ui.INK);
            dot.setBackground(circle);
            LinearLayout.LayoutParams dp = new LinearLayout.LayoutParams(Ui.dp(c, 11), Ui.dp(c, 11));
            dp.topMargin = Ui.dp(c, 4);
            r.addView(dot, dp);
            LinearLayout text = Ui.column(c, 6);
            text.addView(Ui.caps(c, Fmt.diaryStamp(e.at), Ui.TEXT_MUTED, 9));
            text.addView(Ui.display(c, diaryLabel(e.step), 19));
            if (e.note != null && !e.note.trim().isEmpty()) {
                TextView note = Ui.body(c, "“" + e.note + "”", 14, Ui.INK);
                note.setTypeface(Fonts.jost(), android.graphics.Typeface.ITALIC);
                text.addView(note);
            }
            if (e.imageUrl != null) {
                PhotoView p = new PhotoView(c).ratio(4f / 3f).url(e.imageUrl);
                text.addView(p, new LinearLayout.LayoutParams(Math.min(Ui.dp(c, 320), ViewGroup.LayoutParams.MATCH_PARENT), ViewGroup.LayoutParams.WRAP_CONTENT));
            }
            r.addView(text, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            col.addView(r);
        }
        return col;
    }

    // ── Avatar editor ──

    /** The person's own photo (designer portrait, atelier logo): upload, change or remove. Saved at once. */
    public static View avatarEditor(Screen screen, String label, String hint, boolean round) {
        Context c = screen.ctx();
        LinearLayout r = Ui.row(c, 20);
        FrameLayout picture = new FrameLayout(c);
        r.addView(picture, new LinearLayout.LayoutParams(Ui.dp(c, 96), Ui.dp(c, 96)));
        LinearLayout col = Ui.column(c, 6);
        col.addView(Ui.caps(c, label));
        col.addView(Ui.muted(c, hint, 13));
        LinearLayout buttons = Ui.row(c, 18);
        TextView upload = Ui.button(c, "Upload a photo", Ui.Kind.GHOST, true, null);
        TextView remove = Ui.body(c, "Remove", 13, Ui.DANGER);
        buttons.addView(upload);
        buttons.addView(remove);
        col.addView(buttons);
        TextView error = Ui.error(c);
        col.addView(error);
        r.addView(col, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        boolean[] busy = {false};
        Runnable paint = () -> {
            AmyUser u = Session.currentUser();
            String url = u == null ? null : u.avatarUrl;
            picture.removeAllViews();
            if (round) picture.addView(PhotoView.avatar(c, url, u == null ? "?" : u.name, 96, false));
            else picture.addView(new PhotoView(c).mood("linen").url(url), new FrameLayout.LayoutParams(Ui.dp(c, 96), Ui.dp(c, 96)));
            upload.setText((busy[0] ? "Sending…" : url != null ? "Change" : "Upload a photo").toUpperCase(java.util.Locale.ROOT));
            Ui.enable(upload, !busy[0]);
            Ui.show(remove, url != null && !busy[0]);
        };
        Consumer<Work.Action> run = job -> {
            busy[0] = true;
            Ui.say(error, null);
            paint.run();
            Work.action(screen, job, () -> {
                busy[0] = false;
                paint.run();
            }, message -> {
                busy[0] = false;
                Ui.say(error, message);
                paint.run();
            });
        };
        upload.setOnClickListener(v -> screen.pickImage(uri -> run.accept(() -> {
            Map<String, Object> change = new HashMap<>();
            change.put("avatarUrl", Uploads.image(c, uri));
            Session.updateMe(change);
        })));
        remove.setOnClickListener(v -> run.accept(() -> {
            Map<String, Object> change = new HashMap<>();
            change.put("avatarUrl", null);
            Session.updateMe(change);
        }));
        screen.observe(Session.user(), u -> paint.run());
        return r;
    }

    // ── Photo list ──

    /**
     * A list of photos, the first one is the cover (portfolio projects, atelier pieces).
     * photos is changed in place; onChange is called after every change.
     */
    public static final class PhotoList {
        public final LinearLayout view;
        private final Screen screen;
        private final List<String> photos;
        private final int max;
        private final Runnable onChange;
        private final Consumer<String> onError;
        private final Flow grid;
        private final TextView title;
        private int sending = 0;

        public PhotoList(Screen screen, List<String> photos, int max, Runnable onChange, Consumer<String> onError) {
            this.screen = screen;
            this.photos = photos;
            this.max = max;
            this.onChange = onChange;
            this.onError = onError;
            Context c = screen.ctx();
            view = Ui.column(c, 12);
            title = Ui.caps(c, "", Ui.TEXT_MUTED);
            view.addView(title);
            view.addView(Ui.muted(c, "JPG, PNG or WebP, up to 8 MB each. The first photo is the cover.", 12));
            grid = Ui.flow(c, 10, 14);
            view.addView(grid);
            paint();
        }

        /** True while photos are still being sent (do not save yet). */
        public boolean busy() {
            return sending > 0;
        }

        private void paint() {
            Context c = view.getContext();
            title.setText(("Photos · " + photos.size() + " of " + max).toUpperCase(java.util.Locale.ROOT));
            grid.removeAllViews();
            for (int i = 0; i < photos.size(); i++) {
                String url = photos.get(i);
                LinearLayout cell = Ui.column(c, 6);
                FrameLayout box = new FrameLayout(c);
                box.addView(new PhotoView(c).mood("linen").url(url), new FrameLayout.LayoutParams(Ui.dp(c, 140), Ui.dp(c, 140)));
                if (i == 0) {
                    TextView cover = Ui.caps(c, "Cover", Ui.INK, 8);
                    cover.setBackgroundColor(Ui.BONE);
                    cover.setPadding(Ui.dp(c, 6), Ui.dp(c, 3), Ui.dp(c, 6), Ui.dp(c, 3));
                    FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                    lp.setMargins(Ui.dp(c, 6), Ui.dp(c, 6), 0, 0);
                    box.addView(cover, lp);
                }
                cell.addView(box);
                LinearLayout actions = Ui.row(c, 12);
                if (i > 0) {
                    TextView make = Ui.body(c, "Make cover", 12, Ui.INK);
                    make.setOnClickListener(v -> {
                        photos.remove(url);
                        photos.add(0, url);
                        changed();
                    });
                    actions.addView(make);
                }
                TextView remove = Ui.body(c, "Remove", 12, Ui.DANGER);
                remove.setOnClickListener(v -> {
                    photos.remove(url);
                    changed();
                });
                actions.addView(remove);
                cell.addView(actions);
                cell.setLayoutParams(new ViewGroup.LayoutParams(Ui.dp(c, 140), ViewGroup.LayoutParams.WRAP_CONTENT));
                grid.addView(cell);
            }
            for (int i = 0; i < sending; i++) {
                FrameLayout wait = new FrameLayout(c);
                wait.setBackgroundColor(Ui.PAPER);
                TextView t = Ui.muted(c, "Sending…", 12);
                wait.addView(t, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER));
                wait.setLayoutParams(new ViewGroup.LayoutParams(Ui.dp(c, 140), Ui.dp(c, 140)));
                grid.addView(wait);
            }
            if (photos.size() + sending < max) {
                LinearLayout add = Ui.column(c, 0);
                add.setGravity(Gravity.CENTER);
                add.setBackground(Ui.border(c, Ui.LINE, Color.TRANSPARENT));
                add.addView(Ui.display(c, "+", 30));
                add.addView(Ui.muted(c, "Add photos", 12));
                add.setLayoutParams(new ViewGroup.LayoutParams(Ui.dp(c, 140), Ui.dp(c, 140)));
                add.setOnClickListener(v -> screen.pickImages(this::send));
                grid.addView(add);
            }
        }

        private void changed() {
            paint();
            if (onChange != null) onChange.run();
        }

        private void send(List<Uri> uris) {
            int room = max - photos.size() - sending;
            for (Uri uri : uris.subList(0, Math.max(0, Math.min(room, uris.size())))) {
                sending++;
                paint();
                Work.run(screen, () -> Uploads.image(screen.ctx(), uri), url -> {
                    sending--;
                    photos.add(url);
                    changed();
                }, message -> {
                    sending--;
                    paint();
                    if (onError != null) onError.accept(message);
                });
            }
        }
    }
}
