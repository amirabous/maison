package com.amy.app.ui.kit;

import android.content.Context;
import android.view.View;
import android.view.ViewGroup;

/**
 * Puts its children side by side and wraps to a new line when there is no more room
 * (like CSS "flex-wrap: wrap"): tabs, chips, the footer's link columns.
 */
public class Flow extends ViewGroup {
    private final int hGap;
    private final int vGap;

    public Flow(Context context, int hGapPx, int vGapPx) {
        super(context);
        this.hGap = hGapPx;
        this.vGap = vGapPx;
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        int maxWidth = MeasureSpec.getSize(widthMeasureSpec) - getPaddingLeft() - getPaddingRight();
        boolean unlimited = MeasureSpec.getMode(widthMeasureSpec) == MeasureSpec.UNSPECIFIED;
        int x = 0, y = 0, lineHeight = 0, widest = 0;
        for (int i = 0; i < getChildCount(); i++) {
            View child = getChildAt(i);
            if (child.getVisibility() == GONE) continue;
            LayoutParams lp = child.getLayoutParams();
            int childWidthSpec = lp != null && lp.width > 0
                    ? MeasureSpec.makeMeasureSpec(lp.width, MeasureSpec.EXACTLY)
                    : MeasureSpec.makeMeasureSpec(unlimited ? 0 : maxWidth, unlimited ? MeasureSpec.UNSPECIFIED : MeasureSpec.AT_MOST);
            int childHeightSpec = lp != null && lp.height > 0
                    ? MeasureSpec.makeMeasureSpec(lp.height, MeasureSpec.EXACTLY)
                    : MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED);
            child.measure(childWidthSpec, childHeightSpec);
            int w = child.getMeasuredWidth();
            if (!unlimited && x > 0 && x + w > maxWidth) {
                x = 0;
                y += lineHeight + vGap;
                lineHeight = 0;
            }
            x += w + hGap;
            widest = Math.max(widest, x - hGap);
            lineHeight = Math.max(lineHeight, child.getMeasuredHeight());
        }
        int height = y + lineHeight + getPaddingTop() + getPaddingBottom();
        int width = unlimited ? widest + getPaddingLeft() + getPaddingRight() : MeasureSpec.getSize(widthMeasureSpec);
        setMeasuredDimension(width, resolveSize(height, heightMeasureSpec));
    }

    @Override
    protected void onLayout(boolean changed, int l, int t, int r, int b) {
        int maxWidth = r - l - getPaddingLeft() - getPaddingRight();
        int x = 0, y = 0, lineHeight = 0;
        for (int i = 0; i < getChildCount(); i++) {
            View child = getChildAt(i);
            if (child.getVisibility() == GONE) continue;
            int w = child.getMeasuredWidth(), h = child.getMeasuredHeight();
            if (x > 0 && x + w > maxWidth) {
                x = 0;
                y += lineHeight + vGap;
                lineHeight = 0;
            }
            child.layout(getPaddingLeft() + x, getPaddingTop() + y, getPaddingLeft() + x + w, getPaddingTop() + y + h);
            x += w + hGap;
            lineHeight = Math.max(lineHeight, h);
        }
    }

    @Override
    protected LayoutParams generateDefaultLayoutParams() {
        return new LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT);
    }
}
