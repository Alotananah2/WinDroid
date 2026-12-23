package com.winlator.windroid;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.text.TextUtils;
import android.view.Gravity;
import android.widget.TextView;

final class Ui {
    static final int TEXT = 0xffffffff;
    static final int TEXT_DIM = 0xffb9bdd3;
    static final int PANEL = 0xf21b1e35;
    static final int BAR = 0xff15182b;
    static final int CARD = 0x1affffff;
    static final int ACCENT = 0xffff9d6b;

    private Ui() {}

    static int dp(Context context, float value) {
        return Math.round(value * context.getResources().getDisplayMetrics().density);
    }

    static GradientDrawable rounded(Context context, int color, float radius) {
        GradientDrawable drawable = new GradientDrawable();
        drawable.setColor(color);
        drawable.setCornerRadius(dp(context, radius));
        return drawable;
    }

    static Drawable pressable(Context context, int color, float radius) {
        return new RippleDrawable(ColorStateList.valueOf(0x44ffffff), rounded(context, color, radius), rounded(context, 0xffffffff, radius));
    }

    static TextView text(Context context, String value, float size, int color, boolean bold) {
        TextView view = new TextView(context);
        view.setText(value);
        view.setTextSize(size);
        view.setTextColor(color);
        view.setSingleLine(true);
        view.setEllipsize(TextUtils.TruncateAt.END);
        view.setGravity(Gravity.CENTER_VERTICAL);
        if (bold) view.setTypeface(Typeface.DEFAULT_BOLD);
        return view;
    }

    /** A colored tile with one or two letters. Used for apps that have no icon of their own. */
    static final class Tile extends Drawable {
        private static final int[] COLORS = {0xff4f7cff, 0xff13a89e, 0xffe0567a, 0xff9159e6, 0xffd98324, 0xff3f9b4b};
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF rect = new RectF();
        private final String label;
        private final int color;

        Tile(String label, String title) {
            this.label = label;
            this.color = COLORS[(title.hashCode() & 0x7fffffff) % COLORS.length];
            paint.setTextAlign(Paint.Align.CENTER);
            paint.setTypeface(Typeface.DEFAULT_BOLD);
        }

        @Override
        public void draw(Canvas canvas) {
            rect.set(getBounds());
            paint.setColor(color);
            canvas.drawRoundRect(rect, rect.width() * 0.24f, rect.width() * 0.24f, paint);
            paint.setColor(TEXT);
            paint.setTextSize(rect.height() * (label.length() > 1 ? 0.40f : 0.52f));
            canvas.drawText(label, rect.centerX(), rect.centerY() - (paint.ascent() + paint.descent()) / 2f, paint);
        }

        @Override
        public void setAlpha(int alpha) {
            paint.setAlpha(alpha);
        }

        @Override
        public void setColorFilter(ColorFilter colorFilter) {
            paint.setColorFilter(colorFilter);
        }

        @Override
        public int getOpacity() {
            return PixelFormat.TRANSLUCENT;
        }
    }
}
