package com.amy.app.ui.kit;

import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.text.Editable;
import android.text.InputType;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.TextPaint;
import android.text.TextWatcher;
import android.text.style.MetricAffectingSpan;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.PopupMenu;
import android.widget.ProgressBar;
import android.widget.TextView;

import java.util.List;
import java.util.Locale;

/**
 * The small pieces every screen is made of — the Android twins of the website's
 * global classes in styles.scss (.caption, .display, .btn, .field, .line…).
 * Colors are the AMY design tokens (same values as res/values/colors.xml and _tokens.scss).
 */
public final class Ui {
    private Ui() {}

    // ── Colors ──
    public static final int BONE = 0xFFECE8E1;
    public static final int PAPER = 0xFFF4F1EC;
    public static final int CREAM = 0xFFFFFAF0;
    public static final int CLAY = 0xFF8D8170;
    public static final int INK = 0xFF14120F;
    public static final int NIGHT = 0xFF0E0D0C;
    public static final int TEXT_BODY = 0xFF4A443C;
    public static final int TEXT_MUTED = 0xFF6A6258;
    public static final int SUCCESS = 0xFF4F6B4A;
    public static final int DANGER = 0xFF8A3B2F;
    public static final int ADMIN_GOLD = 0xFFC9A77A;
    public static final int LINE_STRONG = 0x5914120F;
    public static final int LINE = 0x2614120F;
    public static final int LINE_SOFT = 0x1414120F;
    public static final int FIELD_LINE = 0x4D14120F;
    public static final int BONE_SOFT = 0x99ECE8E1;
    public static final int BONE_FAINT = 0x1FECE8E1;

    /** The side padding of pages on phones. */
    public static final int GUTTER = 16;

    public static int alpha(int color, float alpha) {
        return Color.argb(Math.round(alpha * 255), Color.red(color), Color.green(color), Color.blue(color));
    }

    public static int dp(Context c, float value) {
        return Math.round(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value, c.getResources().getDisplayMetrics()));
    }

    // ── Layout helpers ──

    /** A vertical list with the same space between every child (Compose's spacedBy). */
    public static LinearLayout column(Context c, int gapDp) {
        LinearLayout l = new LinearLayout(c);
        l.setOrientation(LinearLayout.VERTICAL);
        gap(l, c, gapDp, true);
        return l;
    }

    /** A horizontal row, children centered vertically. */
    public static LinearLayout row(Context c, int gapDp) {
        LinearLayout l = new LinearLayout(c);
        l.setOrientation(LinearLayout.HORIZONTAL);
        l.setGravity(Gravity.CENTER_VERTICAL);
        gap(l, c, gapDp, false);
        return l;
    }

    private static void gap(LinearLayout l, Context c, int gapDp, boolean vertical) {
        if (gapDp <= 0) return;
        GradientDrawable space = new GradientDrawable();
        space.setColor(Color.TRANSPARENT);
        if (vertical) space.setSize(1, dp(c, gapDp));
        else space.setSize(dp(c, gapDp), 1);
        l.setDividerDrawable(space);
        l.setShowDividers(LinearLayout.SHOW_DIVIDER_MIDDLE);
    }

    public static Flow flow(Context c, int hGapDp, int vGapDp) {
        return new Flow(c, dp(c, hGapDp), dp(c, vGapDp));
    }

    public static <T extends View> T pad(T v, int leftDp, int topDp, int rightDp, int bottomDp) {
        Context c = v.getContext();
        v.setPadding(dp(c, leftDp), dp(c, topDp), dp(c, rightDp), dp(c, bottomDp));
        return v;
    }

    public static <T extends View> T pad(T v, int allDp) {
        return pad(v, allDp, allDp, allDp, allDp);
    }

    /** The page padding: 16 on the sides. */
    public static <T extends View> T gutter(T v, int topDp, int bottomDp) {
        return pad(v, GUTTER, topDp, GUTTER, bottomDp);
    }

    /** Takes only the room it needs (buttons, links), instead of the whole width. */
    public static <T extends View> T wrap(T v) {
        v.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return v;
    }

    /** Full width, a fixed height. */
    public static <T extends View> T height(T v, int heightDp) {
        v.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(v.getContext(), heightDp)));
        return v;
    }

    public static <T extends View> T size(T v, int widthDp, int heightDp) {
        v.setLayoutParams(new LinearLayout.LayoutParams(dp(v.getContext(), widthDp), dp(v.getContext(), heightDp)));
        return v;
    }

    /** Shares the row's free room (Compose's weight). */
    public static <T extends View> T weight(T v, float weight) {
        v.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, weight));
        return v;
    }

    public static View spacer(Context c, int heightDp) {
        View v = new View(c);
        v.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(c, heightDp)));
        return v;
    }

    /** A space in a row that pushes what follows to the right. */
    public static View grow(Context c) {
        View v = new View(c);
        v.setLayoutParams(new LinearLayout.LayoutParams(0, 1, 1f));
        return v;
    }

    public static void show(View v, boolean visible) {
        v.setVisibility(visible ? View.VISIBLE : View.GONE);
    }

    // ── Backgrounds and lines ──

    /** A box with a thin border all around (cards on the website). */
    public static GradientDrawable border(Context c, int color, int fill) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(fill);
        d.setStroke(dp(c, 1), color);
        return d;
    }

    /** A line only under the element. */
    public static Drawable underline(Context c, int color, int fill) {
        return sideLine(c, color, fill, false);
    }

    /** A line only above the element. */
    public static Drawable overline(Context c, int color, int fill) {
        return sideLine(c, color, fill, true);
    }

    private static Drawable sideLine(Context c, int color, int fill, boolean top) {
        GradientDrawable back = new GradientDrawable();
        back.setColor(fill);
        GradientDrawable line = new GradientDrawable();
        line.setColor(color);
        LayerDrawable layers = new LayerDrawable(new Drawable[]{back, line});
        int w = dp(c, 1);
        layers.setLayerHeight(1, w);
        layers.setLayerGravity(1, top ? Gravity.TOP : Gravity.BOTTOM);
        return layers;
    }

    public static View hline(Context c, int color) {
        View v = new View(c);
        v.setBackgroundColor(color);
        v.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(c, 1)));
        return v;
    }

    // ── Text ──

    /** Line height in em, like CSS line-height: 1.6. */
    public static void lineHeight(TextView t, float em) {
        float px = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, 1, t.getResources().getDisplayMetrics()) * em
                * t.getTextSize() / TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, 1, t.getResources().getDisplayMetrics());
        androidx.core.widget.TextViewCompat.setLineHeight(t, Math.round(px));
    }

    public static TextView text(Context c, CharSequence s, Typeface font, float sp, int color) {
        TextView t = new TextView(c);
        t.setText(s);
        t.setTypeface(font);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        t.setTextColor(color);
        t.setIncludeFontPadding(false);
        return t;
    }

    /** Body text: Jost light, line height 1.6. */
    public static TextView body(Context c, CharSequence s, float sp, int color) {
        TextView t = text(c, s, Fonts.jost(), sp, color);
        lineHeight(t, 1.6f);
        return t;
    }

    public static TextView body(Context c, CharSequence s) {
        return body(c, s, 16, INK);
    }

    /** Paragraph in the softer body color (line height 1.8). */
    public static TextView paragraph(Context c, CharSequence s) {
        return paragraph(c, s, TEXT_BODY, 15);
    }

    public static TextView paragraph(Context c, CharSequence s, int color, float sp) {
        TextView t = text(c, s, Fonts.jost(), sp, color);
        lineHeight(t, 1.8f);
        return t;
    }

    public static TextView muted(Context c, CharSequence s, float sp) {
        TextView t = text(c, s, Fonts.jost(), sp, TEXT_MUTED);
        lineHeight(t, 1.5f);
        return t;
    }

    public static TextView muted(Context c, CharSequence s) {
        return muted(c, s, 14);
    }

    /** Small uppercase label (.caption / .cap): Jost 10, spaced very wide. */
    public static TextView caps(Context c, String s, int color, float sp) {
        TextView t = text(c, s == null ? "" : s.toUpperCase(Locale.ROOT), Fonts.jostRegular(), sp, color);
        t.setLetterSpacing(0.3f);
        t.setAllCaps(true);
        lineHeight(t, 1.6f);
        return t;
    }

    public static TextView caps(Context c, String s, int color) {
        return caps(c, s, color, 10);
    }

    public static TextView caps(Context c, String s) {
        return caps(c, s, INK, 10);
    }

    /** Bodoni title, any size. */
    public static TextView display(Context c, CharSequence s, float sp, int color) {
        TextView t = text(c, s, Fonts.bodoni(), sp, color);
        t.setLetterSpacing(-0.01f);
        t.setLineSpacing(0, 1.0f);
        return t;
    }

    public static TextView display(Context c, CharSequence s, float sp) {
        return display(c, s, sp, INK);
    }

    public static TextView displayItalic(Context c, CharSequence s, float sp, int color) {
        TextView t = display(c, s, sp, color);
        t.setTypeface(Fonts.bodoniItalic());
        return t;
    }

    /** A Bodoni title where part of it is in italics: "An expert *eye*". */
    public static TextView title(Context c, String plain, String italic, float sp, int color, boolean newLine) {
        return display(c, withItalic(plain, italic, newLine), sp, color);
    }

    public static TextView title(Context c, String plain, String italic, float sp) {
        return title(c, plain, italic, sp, INK, false);
    }

    /** Draws part of a text with another font (the italic Bodoni inside a title). */
    public static class FontSpan extends MetricAffectingSpan {
        private final Typeface font;

        public FontSpan(Typeface font) {
            this.font = font;
        }

        @Override public void updateDrawState(TextPaint p) { p.setTypeface(font); }
        @Override public void updateMeasureState(TextPaint p) { p.setTypeface(font); }
    }

    public static CharSequence withItalic(String plain, String italic, boolean newLine) {
        SpannableStringBuilder b = new SpannableStringBuilder(plain == null ? "" : plain);
        if (italic != null && !italic.isEmpty()) {
            b.append(newLine ? "\n" : b.length() == 0 ? "" : " ");
            int start = b.length();
            b.append(italic);
            b.setSpan(new FontSpan(Fonts.bodoniItalic()), start, b.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        }
        return b;
    }

    /** "A home is never bought… It is *gathered* — piece by piece…" */
    public static CharSequence italicMiddle(String a, String italic, String b) {
        SpannableStringBuilder s = new SpannableStringBuilder(a);
        int start = s.length();
        s.append(italic);
        s.setSpan(new FontSpan(Fonts.bodoniItalic()), start, s.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        s.append(b);
        return s;
    }

    /** The page opening: "AMY — COLLECTIONS", a big title, one paragraph (the website's page intro). */
    public static LinearLayout pageIntro(Context c, String caption, String title, String italic, String text) {
        LinearLayout col = gutter(column(c, 20), 56, 40);
        col.addView(caps(c, caption, TEXT_MUTED));
        col.addView(title(c, title, italic, 52));
        if (text != null) col.addView(paragraph(c, text));
        return col;
    }

    // ── Buttons and links ──

    public enum Kind { SOLID, GHOST, LIGHT, DANGER }

    /** The .btn of the website: ink block, Jost 11 capitals, very wide letter spacing. */
    public static TextView button(Context c, String text, Kind kind, boolean small, View.OnClickListener onClick) {
        TextView b = caps(c, text, INK, small ? 10 : 11);
        b.setLetterSpacing(0.32f);
        b.setGravity(Gravity.CENTER);
        b.setMinHeight(dp(c, small ? 44 : 52));
        b.setPadding(dp(c, small ? 22 : 32), dp(c, 8), dp(c, small ? 22 : 32), dp(c, 8));
        b.setTag(kind);
        styleButton(b, kind, true);
        b.setOnClickListener(onClick);
        b.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return b;
    }

    public static TextView button(Context c, String text, View.OnClickListener onClick) {
        return button(c, text, Kind.SOLID, false, onClick);
    }

    private static void styleButton(TextView b, Kind kind, boolean active) {
        Context c = b.getContext();
        int bg, fg, line;
        switch (kind) {
            case GHOST: bg = Color.TRANSPARENT; fg = INK; line = INK; break;
            case LIGHT: bg = BONE; fg = INK; line = BONE; break;
            case DANGER: bg = Color.TRANSPARENT; fg = DANGER; line = DANGER; break;
            default: bg = INK; fg = BONE; line = INK; break;
        }
        float a = active ? 1f : 0.4f;
        b.setBackground(border(c, alpha(line, a), bg == Color.TRANSPARENT ? bg : alpha(bg, a)));
        b.setTextColor(alpha(fg, a));
    }

    /** Greys the button out (and stops clicks) when it cannot be used yet. */
    public static void enable(TextView button, boolean enabled) {
        button.setEnabled(enabled);
        Object kind = button.getTag();
        styleButton(button, kind instanceof Kind ? (Kind) kind : Kind.SOLID, enabled);
    }

    /** The ".line" link: "DISCOVER THE COLLECTION ———". */
    public static LinearLayout lineLink(Context c, String text, int color, View.OnClickListener onClick) {
        LinearLayout r = row(c, 18);
        r.setPadding(0, dp(c, 14), 0, dp(c, 14));
        TextView t = caps(c, text, color, 11);
        t.setLetterSpacing(0.32f);
        r.addView(t);
        View line = new View(c);
        line.setBackgroundColor(color);
        r.addView(line, new LinearLayout.LayoutParams(dp(c, 56), dp(c, 1)));
        r.setOnClickListener(onClick);
        r.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return r;
    }

    public static LinearLayout lineLink(Context c, String text, View.OnClickListener onClick) {
        return lineLink(c, text, INK, onClick);
    }

    /** The ".link-caps" link: small capitals with a line under them. */
    public static TextView capsLink(Context c, String text, int color, View.OnClickListener onClick) {
        TextView t = caps(c, text, color, 10);
        t.setPadding(0, dp(c, 10), 0, dp(c, 6));
        t.setBackground(underline(c, color, Color.TRANSPARENT));
        t.setOnClickListener(onClick);
        t.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return t;
    }

    /** A plain text link (Jost 13). */
    public static TextView link(Context c, String text, int color, View.OnClickListener onClick) {
        TextView t = body(c, text, 13, color);
        t.setPadding(0, dp(c, 6), 0, dp(c, 6));
        t.setOnClickListener(onClick);
        t.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return t;
    }

    // ── Forms ──

    /** The .field of the website: a caps label, then an input with only a line under it. */
    public static class Field {
        public final LinearLayout view;
        public final EditText input;
        private final TextView error;
        private final TextView hint;

        Field(LinearLayout view, EditText input, TextView error, TextView hint) {
            this.view = view;
            this.input = input;
            this.error = error;
            this.hint = hint;
        }

        public String text() {
            return input.getText().toString();
        }

        public String trimmed() {
            return text().trim();
        }

        public Field set(String value) {
            input.setText(value == null ? "" : value);
            return this;
        }

        public Field error(String message) {
            error.setText(message == null ? "" : message);
            show(error, message != null);
            if (hint != null) show(hint, message == null && hint.length() > 0);
            if (input.getBackground() != null && input.getMinLines() <= 1) {
                input.setBackground(underline(input.getContext(), message != null ? DANGER : FIELD_LINE, Color.TRANSPARENT));
            }
            return this;
        }

        public Field onChange(Runnable r) {
            input.addTextChangedListener(new TextWatcher() {
                @Override public void beforeTextChanged(CharSequence s, int a, int b, int d) {}
                @Override public void onTextChanged(CharSequence s, int a, int b, int d) {}
                @Override public void afterTextChanged(Editable s) { r.run(); }
            });
            return this;
        }

        public Field maxLength(int max) {
            input.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(max)});
            return this;
        }

        public Field enabled(boolean on) {
            input.setEnabled(on);
            return this;
        }
    }

    public static final int TEXT = InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES;
    public static final int EMAIL = InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS;
    public static final int PASSWORD = InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD;
    public static final int NUMBER = InputType.TYPE_CLASS_NUMBER;
    public static final int DECIMAL = InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL;
    public static final int PHONE = InputType.TYPE_CLASS_PHONE;
    public static final int NAME = InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_WORDS;

    public static Field field(Context c, String label, String value, String placeholder, int inputType) {
        return field(c, label, value, placeholder, inputType, false, null);
    }

    public static Field field(Context c, String label, String value, String placeholder, int inputType, boolean multiline, String hintText) {
        LinearLayout col = column(c, 4);
        if (label != null && !label.isEmpty()) col.addView(caps(c, label, TEXT_MUTED));
        EditText input = new EditText(c);
        input.setTypeface(Fonts.jost());
        input.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        input.setTextColor(INK);
        input.setHintTextColor(TEXT_MUTED);
        input.setHint(placeholder == null ? "" : placeholder);
        input.setText(value == null ? "" : value);
        if (multiline) {
            input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
            input.setMinLines(4);
            input.setGravity(Gravity.TOP | Gravity.START);
            input.setLineSpacing(0, 1.5f);
            input.setBackground(border(c, FIELD_LINE, Color.TRANSPARENT));
            input.setPadding(dp(c, 14), dp(c, 14), dp(c, 14), dp(c, 14));
            col.addView(input, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        } else {
            input.setInputType(inputType);
            input.setSingleLine(true);
            input.setBackground(underline(c, FIELD_LINE, Color.TRANSPARENT));
            input.setPadding(0, 0, 0, 0);
            input.setGravity(Gravity.CENTER_VERTICAL);
            col.addView(input, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(c, 48)));
        }
        TextView hint = null;
        if (hintText != null) {
            hint = muted(c, hintText, 12);
            col.addView(hint);
        }
        TextView error = body(c, "", 12, DANGER);
        error.setVisibility(View.GONE);
        col.addView(error);
        return new Field(col, input, error, hint);
    }

    /** A select with the same underline look (the website's <select class="field__input">). */
    public static class Select {
        public final LinearLayout view;
        private final TextView current;
        private final String[][] options;
        private String value;
        private OnPick onPick;

        public interface OnPick {
            void picked(String value);
        }

        Select(LinearLayout view, TextView current, String[][] options, String value) {
            this.view = view;
            this.current = current;
            this.options = options;
            set(value);
        }

        public String value() {
            return value;
        }

        public void set(String v) {
            value = v;
            String label = "";
            for (String[] o : options) if (o[0].equals(v)) label = o[1];
            current.setText(label);
        }

        public Select onPick(OnPick listener) {
            onPick = listener;
            return this;
        }

        void open(View anchor) {
            PopupMenu menu = new PopupMenu(anchor.getContext(), anchor);
            for (int i = 0; i < options.length; i++) menu.getMenu().add(0, i, i, options[i][1]);
            menu.setOnMenuItemClickListener(item -> {
                set(options[item.getItemId()][0]);
                if (onPick != null) onPick.picked(value);
                return true;
            });
            menu.show();
        }
    }

    /** options: { {value, label}, … } */
    public static Select select(Context c, String label, String[][] options, String value, boolean inline) {
        LinearLayout box = inline ? row(c, 18) : column(c, 4);
        TextView name = caps(c, label, inline ? INK : TEXT_MUTED);
        if (label != null && !label.isEmpty()) box.addView(name);
        LinearLayout field = row(c, 0);
        field.setBackground(underline(c, FIELD_LINE, Color.TRANSPARENT));
        field.setPadding(dp(c, 4), 0, dp(c, 4), 0);
        TextView current = body(c, "", 15, INK);
        field.addView(current, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        field.addView(body(c, "⌄", 14, INK));
        box.addView(field, new LinearLayout.LayoutParams(inline ? dp(c, 140) : ViewGroup.LayoutParams.MATCH_PARENT, dp(c, 48)));
        Select s = new Select(box, current, options, value);
        field.setOnClickListener(s::open);
        return s;
    }

    public static String[][] pairs(List<String> values) {
        String[][] out = new String[values.size()][2];
        for (int i = 0; i < values.size(); i++) out[i] = new String[]{values.get(i), values.get(i)};
        return out;
    }

    /** A small square checkbox with a label. */
    public static class Check {
        public final LinearLayout view;
        private final TextView box;
        private boolean checked;
        private OnToggle listener;

        public interface OnToggle {
            void toggled(boolean checked);
        }

        Check(LinearLayout view, TextView box, boolean checked) {
            this.view = view;
            this.box = box;
            set(checked);
        }

        public boolean checked() {
            return checked;
        }

        public void set(boolean on) {
            checked = on;
            box.setText(on ? "✓" : "");
            box.setBackground(border(box.getContext(), INK, on ? INK : Color.TRANSPARENT));
        }

        public Check onToggle(OnToggle l) {
            listener = l;
            return this;
        }
    }

    public static Check check(Context c, String label, boolean checked) {
        LinearLayout r = row(c, 12);
        r.setPadding(0, dp(c, 10), 0, dp(c, 10));
        TextView box = body(c, "", 11, BONE);
        box.setGravity(Gravity.CENTER);
        box.setLineSpacing(0, 1f);
        r.addView(box, new LinearLayout.LayoutParams(dp(c, 16), dp(c, 16)));
        r.addView(body(c, label, 14, INK));
        Check check = new Check(r, box, checked);
        r.setOnClickListener(v -> {
            check.set(!check.checked);
            if (check.listener != null) check.listener.toggled(check.checked);
        });
        r.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return check;
    }

    /** A red line of text under a form; hidden while there is no problem. Use say(view, message). */
    public static TextView error(Context c) {
        TextView t = body(c, "", 14, DANGER);
        t.setVisibility(View.GONE);
        return t;
    }

    public static TextView success(Context c) {
        TextView t = body(c, "", 14, SUCCESS);
        t.setVisibility(View.GONE);
        return t;
    }

    /** Shows the message (or hides the line when it is null). */
    public static void say(TextView line, String message) {
        line.setText(message == null ? "" : message);
        show(line, message != null);
    }

    /** Green or red framed line under a form (the website's .notice). Use notice(view, ok, message). */
    public static TextView noticeLine(Context c) {
        TextView t = body(c, "", 14, SUCCESS);
        pad(t, 14);
        t.setVisibility(View.GONE);
        return t;
    }

    public static void notice(TextView line, boolean ok, String message) {
        if (message == null) {
            line.setVisibility(View.GONE);
            return;
        }
        line.setText(message);
        line.setTextColor(ok ? SUCCESS : DANGER);
        line.setBackground(border(line.getContext(), alpha(ok ? SUCCESS : DANGER, 0.4f), Color.TRANSPARENT));
        line.setVisibility(View.VISIBLE);
    }

    // ── Page states ──

    public static View loading(Context c, boolean dark) {
        FrameLayout box = new FrameLayout(c);
        box.setPadding(0, dp(c, 80), 0, dp(c, 80));
        ProgressBar spinner = new ProgressBar(c);
        spinner.setIndeterminateTintList(android.content.res.ColorStateList.valueOf(dark ? BONE : INK));
        box.addView(spinner, new FrameLayout.LayoutParams(dp(c, 24), dp(c, 24), Gravity.CENTER));
        return box;
    }

    public static View loading(Context c) {
        return loading(c, false);
    }

    /** "The Amy server is not reachable" with a Try again button. */
    public static View problem(Context c, String message, Runnable retry) {
        LinearLayout col = gutter(column(c, 20), 56, 56);
        col.addView(body(c, message, 16, DANGER));
        if (retry != null) col.addView(button(c, "Try again", Kind.GHOST, true, v -> retry.run()));
        return col;
    }

    /** An empty list: a short Bodoni sentence, a line of help, maybe a button. */
    public static View empty(Context c, String title, String text, String action, Runnable onAction) {
        LinearLayout col = gutter(column(c, 18), 56, 56);
        col.addView(displayItalic(c, title, 30, INK));
        if (text != null) col.addView(paragraph(c, text));
        if (action != null) col.addView(button(c, action, Kind.SOLID, true, v -> onAction.run()));
        return col;
    }

    /** A row of caps tabs with a line under the chosen one (shop categories, Discover rooms). options: { {value, label} } */
    public static Flow capsTabs(Context c, String[][] options, String selected, Select.OnPick onSelect) {
        Flow f = flow(c, 24, 0);
        for (String[] o : options) {
            boolean active = o[0].equals(selected);
            TextView t = caps(c, o[1], active ? INK : TEXT_MUTED, 11);
            t.setPadding(0, dp(c, 14), 0, dp(c, 8));
            if (active) t.setBackground(underline(c, INK, Color.TRANSPARENT));
            t.setOnClickListener(v -> onSelect.picked(o[0]));
            f.addView(t);
        }
        return f;
    }

    /** Label + value in two lines (the "dl" facts of product and designer pages). */
    public static LinearLayout fact(Context c, String label, String value, boolean dark) {
        LinearLayout col = column(c, 6);
        col.addView(caps(c, label, dark ? BONE_SOFT : TEXT_MUTED));
        col.addView(body(c, value, 15, dark ? BONE : INK));
        return col;
    }

    /** A small framed label: "DELIVERED", "PENDING". */
    public static TextView statusTag(Context c, String text, int color) {
        TextView t = caps(c, text, color, 9);
        t.setPadding(dp(c, 8), dp(c, 3), dp(c, 8), dp(c, 3));
        t.setBackground(border(c, alpha(color, 0.5f), Color.TRANSPARENT));
        t.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return t;
    }

    /** A small framed status: tone ok · bad · wait · off · gold (the website's .badge). */
    public static TextView badge(Context c, String text, String tone) {
        int color;
        switch (tone) {
            case "ok": color = SUCCESS; break;
            case "bad": color = DANGER; break;
            case "off": color = TEXT_MUTED; break;
            case "gold": color = 0xFF9A7A4C; break;
            default: color = INK; break;
        }
        return statusTag(c, text, color);
    }

    /** A card with a thin frame (the website's .card). */
    public static LinearLayout card(Context c) {
        LinearLayout col = column(c, 12);
        col.setBackground(border(c, LINE, PAPER));
        pad(col, 18);
        return col;
    }

    /** A titled part of a long form: "About you", "Fees"… Add the fields to the returned column. */
    public static LinearLayout formSection(Context c, String title, String intro) {
        LinearLayout col = column(c, 18);
        col.setBackground(overline(c, LINE, Color.TRANSPARENT));
        col.setPadding(0, dp(c, 24), 0, 0);
        LinearLayout head = column(c, 6);
        head.addView(display(c, title, 26));
        if (intro != null) head.addView(muted(c, intro, 13));
        col.addView(head);
        return col;
    }

    /** One figure at the top of a space: label, big number, small note. */
    public static class Kpi {
        final String label, value, note;
        final boolean alert;

        public Kpi(String label, String value, String note, boolean alert) {
            this.label = label;
            this.value = value;
            this.note = note;
            this.alert = alert;
        }
    }

    /** The row of figures at the top of a space (2 per line on a phone). */
    public static LinearLayout kpis(Context c, List<Kpi> list) {
        LinearLayout col = column(c, 0);
        col.setBackground(overline(c, LINE, Color.TRANSPARENT));
        for (int i = 0; i < list.size(); i += 2) {
            LinearLayout r = new LinearLayout(c);
            r.setBackground(underline(c, LINE, Color.TRANSPARENT));
            for (int j = i; j < i + 2; j++) {
                LinearLayout cell = column(c, 8);
                cell.setPadding(0, dp(c, 22), dp(c, 12), dp(c, 22));
                if (j < list.size()) {
                    Kpi k = list.get(j);
                    cell.addView(caps(c, k.label, TEXT_MUTED, 9));
                    cell.addView(display(c, k.value, 34, k.alert ? ADMIN_GOLD : INK));
                    cell.addView(muted(c, k.note, 12));
                }
                r.addView(cell, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            }
            col.addView(r);
        }
        return col;
    }

    /** Choices shown as frames (styles, status). */
    public static TextView chip(Context c, String text, boolean on, boolean enabled, View.OnClickListener onClick) {
        TextView t = body(c, text, 13, on ? BONE : enabled ? INK : TEXT_MUTED);
        t.setLineSpacing(0, 1f);
        t.setPadding(dp(c, 14), dp(c, 9), dp(c, 14), dp(c, 9));
        t.setBackground(border(c, on ? INK : LINE, on ? INK : Color.TRANSPARENT));
        t.setEnabled(enabled);
        t.setOnClickListener(onClick);
        return t;
    }

    /** A row in a space list: picture, two lines, and something on the right. Add lines to the returned middle column. */
    public static LinearLayout listRow(Context c, View left, View right, LinearLayout middle) {
        LinearLayout r = row(c, 14);
        r.setBackground(underline(c, LINE, Color.TRANSPARENT));
        r.setPadding(0, dp(c, 14), 0, dp(c, 14));
        if (left != null) r.addView(left);
        r.addView(middle, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        if (right != null) r.addView(right);
        return r;
    }

    /** A photo with a fixed height (dp). */
    public static PhotoView photo(Context c, String url, String mood, int heightDp) {
        PhotoView p = new PhotoView(c).mood(mood);
        p.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(c, heightDp)));
        p.url(url);
        return p;
    }

    /** A photo with a fixed shape (width / height). */
    public static PhotoView photoRatio(Context c, String url, String mood, float ratio) {
        PhotoView p = new PhotoView(c).mood(mood).ratio(ratio);
        p.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        p.url(url);
        return p;
    }

    /** A square photo of a given size (thumbnails in lists). */
    public static PhotoView thumb(Context c, String url, String mood, int sizeDp) {
        PhotoView p = new PhotoView(c).mood(mood);
        p.setLayoutParams(new LinearLayout.LayoutParams(dp(c, sizeDp), dp(c, sizeDp)));
        p.url(url);
        return p;
    }
}
