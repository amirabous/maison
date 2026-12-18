package com.amy.app.ui.kit;

import android.content.Context;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.TextView;

import com.amy.app.data.Urls;
import com.bumptech.glide.Glide;

import java.util.Locale;

/**
 * A photo from the Amy API, with the mood gradient behind it while it loads (or when there is none).
 * Photo links are fixed for the phone first (localhost → the Mac).
 * Give it a height (in the layout params) or a ratio (width / height).
 */
public class PhotoView extends FrameLayout {
    private final ImageView image;
    private TextView credit;
    private float ratio = 0;
    private String mood = "linen";
    private boolean backdrop = true;
    private boolean hasPhoto = false;

    public PhotoView(Context context) {
        super(context);
        image = new ImageView(context);
        image.setScaleType(ImageView.ScaleType.CENTER_CROP);
        addView(image, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));
        setBackground(new Mood(mood));
    }

    /** width / height, e.g. 4f / 3f. 0 = use the height of the layout params. */
    public PhotoView ratio(float value) {
        ratio = value;
        requestLayout();
        return this;
    }

    public PhotoView mood(String name) {
        mood = name == null ? "linen" : name;
        if (backdrop) setBackground(new Mood(mood));
        return this;
    }

    /** Fit = show the whole picture (cut-outs); otherwise it fills the frame. */
    public PhotoView fit(boolean fit) {
        image.setScaleType(fit ? ImageView.ScaleType.FIT_CENTER : ImageView.ScaleType.CENTER_CROP);
        return this;
    }

    /** false for cut-outs (transparent PNGs): no gradient behind them, only the piece. */
    public PhotoView backdrop(boolean value) {
        backdrop = value;
        setBackground(value ? new Mood(mood) : null);
        return this;
    }

    /** The small caption shown on the gradient when there is no photo ("PHOTOGRAPH — EVENING SALON"). */
    public PhotoView credit(String text) {
        if (credit == null) {
            credit = Ui.caps(getContext(), "", Mood.isDark(mood) ? Ui.BONE_SOFT : Ui.TEXT_MUTED, 10);
            LayoutParams lp = new LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT, Gravity.BOTTOM | Gravity.START);
            int m = Ui.dp(getContext(), 16);
            lp.setMargins(m, m, m, m);
            addView(credit, lp);
        }
        credit.setText(text == null ? "" : text.toUpperCase(Locale.ROOT));
        credit.setTextColor(Mood.isDark(mood) ? Ui.BONE_SOFT : Ui.TEXT_MUTED);
        credit.setVisibility(hasPhoto ? GONE : VISIBLE);
        return this;
    }

    public PhotoView url(String url) {
        boolean has = url != null && !url.trim().isEmpty();
        hasPhoto = has;
        if (credit != null) credit.setVisibility(has ? GONE : VISIBLE);
        if (!backdrop) setBackground(has ? null : new Mood(mood));
        if (has) {
            Glide.with(this).load(Urls.forPhone(url)).into(image);
        } else {
            Glide.with(this).clear(image);
            image.setImageDrawable(null);
        }
        return this;
    }

    public ImageView image() {
        return image;
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        if (ratio > 0 && MeasureSpec.getMode(widthMeasureSpec) != MeasureSpec.UNSPECIFIED) {
            int w = MeasureSpec.getSize(widthMeasureSpec);
            int h = Math.round(w / ratio);
            super.onMeasure(MeasureSpec.makeMeasureSpec(w, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(h, MeasureSpec.EXACTLY));
        } else {
            super.onMeasure(widthMeasureSpec, heightMeasureSpec);
        }
    }

    /** A round portrait, or the first letter of the name. */
    public static FrameLayout avatar(Context c, String url, String name, int sizeDp, boolean dark) {
        FrameLayout box = new FrameLayout(c);
        int size = Ui.dp(c, sizeDp);
        box.setLayoutParams(new LayoutParams(size, size));
        GradientDrawable circle = new GradientDrawable();
        circle.setShape(GradientDrawable.OVAL);
        circle.setColor(dark ? Ui.BONE_FAINT : Ui.PAPER);
        box.setBackground(circle);
        box.setClipToOutline(true);
        if (url != null && !url.trim().isEmpty()) {
            ImageView img = new ImageView(c);
            img.setScaleType(ImageView.ScaleType.CENTER_CROP);
            box.addView(img, new LayoutParams(size, size));
            Glide.with(img).load(Urls.forPhone(url)).circleCrop().into(img);
        } else {
            String letter = name == null || name.isEmpty() ? "?" : name.substring(0, 1).toUpperCase(Locale.ROOT);
            TextView t = Ui.text(c, letter, Fonts.bodoni(), sizeDp * 0.45f, dark ? Ui.BONE : Ui.INK);
            t.setGravity(Gravity.CENTER);
            box.addView(t, new LayoutParams(size, size));
        }
        return box;
    }
}
