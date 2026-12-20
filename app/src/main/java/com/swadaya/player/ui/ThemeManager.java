package com.swadaya.player.ui;

import android.content.Context;
import android.graphics.Color;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.StateListDrawable;
import android.util.TypedValue;
import android.view.View;

import com.swadaya.player.data.AppPrefs;

/**
 * Warm Twilight Swadaya design tokens, live accent theme switching, and tactile D-pad focus choreography.
 */
public final class ThemeManager {
    // Base Warm Twilight palette
    public static final int COLOR_BG = 0xFF17121F;
    public static final int COLOR_BG_DEEP = 0xFF110D18;
    public static final int COLOR_SURFACE = 0xFF221A2E;
    public static final int COLOR_SURFACE_GLASS = 0xE6251C33;
    public static final int COLOR_SURFACE_ELEVATED = 0xFF2D233D;
    public static final int COLOR_SURFACE_ACTIVE = 0xFF382B4C;
    public static final int COLOR_BORDER = 0xFF3D3052;
    public static final int COLOR_BORDER_SUBTLE = 0xFF2F2440;

    public static final int COLOR_TEXT_PRIMARY = 0xFFFFFBF7;
    public static final int COLOR_TEXT_SECONDARY = 0xFFD4C8E2;
    public static final int COLOR_TEXT_MUTED = 0xFF9D8FB0;
    public static final int COLOR_TEXT_ON_ACCENT = 0xFF17121F;

    public static final int COLOR_DANGER = 0xFFFF6B6B;
    public static final int COLOR_SUCCESS = 0xFF4ECDC4;
    public static final int COLOR_GOLD_STAR = 0xFFFFD166;

    // Monogram tile palette (harmonious Warm Twilight jewel tones with high contrast for #FFFBF7)
    private static final int[] MONOGRAM_COLORS = new int[]{
            0xFF5A336E,
            0xFF7A3B4E,
            0xFF34506B,
            0xFF4A3D78,
            0xFF6B482B,
            0xFF2D5958
    };

    private ThemeManager() {
    }

    public static int getAccentColor(Context context) {
        String theme = new AppPrefs(context).getAccentTheme();
        return getAccentColorForKey(theme);
    }

    public static int getAccentColorForKey(String themeKey) {
        if (AppPrefs.THEME_GOLD.equals(themeKey)) {
            return 0xFFFFD166;
        }
        if (AppPrefs.THEME_MINT.equals(themeKey)) {
            return 0xFF4ECDC4;
        }
        return 0xFFFF9F1C; // Default: Oranye Senja
    }

    public static int getAccentSoftBg(Context context) {
        int accent = getAccentColor(context);
        return Color.argb(42, Color.red(accent), Color.green(accent), Color.blue(accent));
    }

    public static int withAlpha(int rgb, int alpha255) {
        return Color.argb(
                Math.max(0, Math.min(255, alpha255)),
                Color.red(rgb),
                Color.green(rgb),
                Color.blue(rgb));
    }

    public static int dp(Context context, float dpVal) {
        return Math.round(TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP,
                dpVal,
                context.getResources().getDisplayMetrics()));
    }

    public static GradientDrawable createRoundedRect(int fillColor, int strokeColor, int strokePx, float radiusPx) {
        GradientDrawable d = new GradientDrawable();
        d.setShape(GradientDrawable.RECTANGLE);
        d.setCornerRadius(radiusPx);
        d.setColor(fillColor);
        if (strokePx > 0) {
            d.setStroke(strokePx, strokeColor);
        }
        return d;
    }

    public static Drawable createFocusableCardDrawable(Context context, float radiusDp, boolean selected) {
        int accent = getAccentColor(context);
        float radiusPx = dp(context, radiusDp);
        int focusStroke = dp(context, 3f);
        int normalStroke = dp(context, 1.5f);

        GradientDrawable focused = createRoundedRect(
                COLOR_SURFACE_ACTIVE,
                accent,
                focusStroke,
                radiusPx);

        GradientDrawable pressed = createRoundedRect(
                withAlpha(accent, 55),
                accent,
                focusStroke,
                radiusPx);

        GradientDrawable activeSelected = createRoundedRect(
                withAlpha(accent, 38),
                withAlpha(accent, 160),
                dp(context, 1.5f),
                radiusPx);

        GradientDrawable normal = createRoundedRect(
                selected ? withAlpha(accent, 32) : COLOR_SURFACE,
                selected ? withAlpha(accent, 150) : COLOR_BORDER_SUBTLE,
                normalStroke,
                radiusPx);

        StateListDrawable states = new StateListDrawable();
        states.addState(new int[]{android.R.attr.state_pressed}, pressed);
        states.addState(new int[]{android.R.attr.state_focused}, focused);
        if (selected) {
            states.addState(new int[]{android.R.attr.state_selected}, activeSelected);
        }
        states.addState(new int[]{}, normal);
        return states;
    }

    public static Drawable createPrimaryButtonDrawable(Context context, float radiusDp) {
        int accent = getAccentColor(context);
        float radiusPx = dp(context, radiusDp);
        int focusStroke = dp(context, 3f);

        GradientDrawable focused = createRoundedRect(accent, COLOR_TEXT_PRIMARY, focusStroke, radiusPx);
        GradientDrawable pressed = createRoundedRect(withAlpha(accent, 210), COLOR_TEXT_PRIMARY, focusStroke, radiusPx);
        GradientDrawable normal = createRoundedRect(withAlpha(accent, 230), accent, dp(context, 1f), radiusPx);

        StateListDrawable states = new StateListDrawable();
        states.addState(new int[]{android.R.attr.state_pressed}, pressed);
        states.addState(new int[]{android.R.attr.state_focused}, focused);
        states.addState(new int[]{}, normal);
        return states;
    }

    public static Drawable createSecondaryButtonDrawable(Context context, float radiusDp) {
        int accent = getAccentColor(context);
        float radiusPx = dp(context, radiusDp);
        int focusStroke = dp(context, 2.5f);

        GradientDrawable focused = createRoundedRect(COLOR_SURFACE_ACTIVE, accent, focusStroke, radiusPx);
        GradientDrawable pressed = createRoundedRect(withAlpha(accent, 50), accent, focusStroke, radiusPx);
        GradientDrawable normal = createRoundedRect(COLOR_SURFACE_ELEVATED, COLOR_BORDER, dp(context, 1f), radiusPx);

        StateListDrawable states = new StateListDrawable();
        states.addState(new int[]{android.R.attr.state_pressed}, pressed);
        states.addState(new int[]{android.R.attr.state_focused}, focused);
        states.addState(new int[]{}, normal);
        return states;
    }

    public static Drawable createInputDrawable(Context context, float radiusDp) {
        int accent = getAccentColor(context);
        float radiusPx = dp(context, radiusDp);
        GradientDrawable focused = createRoundedRect(COLOR_BG_DEEP, accent, dp(context, 2.5f), radiusPx);
        GradientDrawable normal = createRoundedRect(COLOR_BG_DEEP, COLOR_BORDER, dp(context, 1.5f), radiusPx);
        StateListDrawable states = new StateListDrawable();
        states.addState(new int[]{android.R.attr.state_focused}, focused);
        states.addState(new int[]{}, normal);
        return states;
    }

    /**
     * Attaches smooth D-pad focus scale-up animation (1.03x) + elevation boost for 10-foot TV visibility.
     */
    public static void attachTvFocusScale(final View view, final float focusedScale) {
        view.setFocusable(true);
        view.setClickable(true);
        final View.OnFocusChangeListener existing = view.getOnFocusChangeListener();
        view.setOnFocusChangeListener(new View.OnFocusChangeListener() {
            @Override
            public void onFocusChange(View v, boolean hasFocus) {
                float target = hasFocus ? focusedScale : 1.0f;
                v.animate()
                        .scaleX(target)
                        .scaleY(target)
                        .translationZ(hasFocus ? dp(v.getContext(), 6f) : 0f)
                        .setDuration(130L)
                        .start();
                if (existing != null) {
                    existing.onFocusChange(v, hasFocus);
                }
            }
        });
    }

    public static int getMonogramColor(String seed) {
        int h = seed == null ? 0 : Math.abs(seed.hashCode());
        return MONOGRAM_COLORS[h % MONOGRAM_COLORS.length];
    }
}
