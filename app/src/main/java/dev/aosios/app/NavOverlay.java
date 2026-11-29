package dev.aosios.app;

import android.content.Context;
import android.content.res.Configuration;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
import android.graphics.RenderEffect;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;

import java.util.ArrayList;
import java.util.List;

/** Minimal liquid-glass bottom bar built from the host app's own tab drawables. */
final class NavOverlay {

    private static final String TAG = "aosios_overlay";

    private NavOverlay() {
    }

    static void tryInject(View view, String pkg) {
        try {
            if (!isStockNav(view, pkg)) return;
            view.setAlpha(0f);

            View root = view.getRootView();
            if (!(root instanceof ViewGroup)) return;
            ViewGroup decor = (ViewGroup) root;
            if (decor.findViewWithTag(TAG) != null) return;

            List<Tab> tabs = collect(view);
            if (tabs.isEmpty()) return;

            FrameLayout overlay = build(decor.getContext(), tabs, isDark(decor.getContext()));
            decor.addView(overlay, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    Gravity.BOTTOM));
        } catch (Throwable ignored) {
            // Never break the host app because of a cosmetic hook.
        }
    }

    private static boolean isStockNav(View v, String pkg) {
        String cls = v.getClass().getName();
        if (pkg.equals("com.whatsapp") && cls.contains("WDSBottomBar")) return true;

        if (v.getId() == -1 || v.getResources() == null) return false;
        try {
            String name = v.getResources().getResourceEntryName(v.getId());
            if (name == null) return false;
            if (pkg.equals("com.google.android.youtube")) {
                return name.equals("bottom_bar_container") || name.equals("pivot_bar");
            }
            if (pkg.equals("com.whatsapp")) return name.contains("bottom");
            if (pkg.equals("com.instagram.android")) return name.equals("tab_bar");
        } catch (Throwable ignored) {
        }
        return false;
    }

    private static List<Tab> collect(View stock) {
        List<Tab> out = new ArrayList<>();
        if (!(stock instanceof ViewGroup)) return out;

        ViewGroup row = (ViewGroup) stock;
        if (row.getChildCount() > 0 && row.getChildAt(0) instanceof ViewGroup) {
            row = (ViewGroup) row.getChildAt(0);
        }
        for (int i = 0; i < row.getChildCount(); i++) {
            View child = row.getChildAt(i);
            if (child.getVisibility() == View.GONE) continue;
            ImageView icon = findImageView(child);
            if (icon == null || icon.getDrawable() == null) continue;
            out.add(new Tab(child, icon.getDrawable()));
        }
        return out;
    }

    private static ImageView findImageView(View v) {
        if (v instanceof ImageView) return (ImageView) v;
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                ImageView found = findImageView(g.getChildAt(i));
                if (found != null) return found;
            }
        }
        return null;
    }

    private static FrameLayout build(Context c, List<Tab> tabs, boolean dark) {
        FrameLayout overlay = new FrameLayout(c);
        overlay.setTag(TAG);
        overlay.setClipChildren(false);
        overlay.setClipToPadding(false);

        View glass = new View(c);
        GradientDrawable shape = new GradientDrawable();
        shape.setShape(GradientDrawable.RECTANGLE);
        shape.setCornerRadius(dp(c, 26));
        shape.setColor(dark ? 0x33FFFFFF : 0x33000000);
        shape.setStroke(1, dark ? 0x22FFFFFF : 0x22000000);
        glass.setBackground(shape);
        if (android.os.Build.VERSION.SDK_INT >= 31) {
            glass.setRenderEffect(RenderEffect.createBlurEffect(16f, 16f, Shader.TileMode.CLAMP));
        }
        overlay.addView(glass, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(c, 64), Gravity.BOTTOM));

        LinearLayout bar = new LinearLayout(c);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER);
        bar.setPadding(dp(c, 10), dp(c, 8), dp(c, 10), dp(c, 8));
        bar.setTag(0);

        for (int i = 0; i < tabs.size(); i++) {
            final Tab tab = tabs.get(i);
            final int index = i;
            ImageView iv = new ImageView(c);
            iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
            iv.setImageBitmap(render(tab.drawable, i == 0, dark));
            iv.setContentDescription("tab " + i);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(c, 56), dp(c, 48));
            lp.weight = 1;
            iv.setLayoutParams(lp);
            iv.setOnClickListener(v -> {
                for (int j = 0; j < bar.getChildCount(); j++) {
                    ((ImageView) bar.getChildAt(j)).setImageBitmap(render(tabs.get(j).drawable, j == index, dark));
                }
                bar.setTag(index);
                tab.target.performClick();
            });
            bar.addView(iv);
        }

        overlay.addView(bar, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL));
        return overlay;
    }

    private static Bitmap render(Drawable source, boolean active, boolean dark) {
        Drawable d = source;
        Drawable.ConstantState state = source.getConstantState();
        if (state != null) {
            Drawable copy = state.newDrawable();
            if (copy != null) d = copy;
        }
        d = d.mutate();
        int w = Math.max(1, d.getIntrinsicWidth());
        int h = Math.max(1, d.getIntrinsicHeight());
        Bitmap bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        d.setBounds(0, 0, w, h);
        int color;
        if (dark) color = active ? Color.WHITE : 0x99FFFFFF;
        else color = active ? Color.BLACK : 0x99000000;
        d.setColorFilter(new PorterDuffColorFilter(color, PorterDuff.Mode.SRC_IN));
        d.draw(new Canvas(bmp));
        return bmp;
    }

    private static boolean isDark(Context c) {
        return (c.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK)
                == Configuration.UI_MODE_NIGHT_YES;
    }

    private static int dp(Context c, float value) {
        return Math.round(TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP, value, c.getResources().getDisplayMetrics()));
    }

    private static final class Tab {
        final View target;
        final Drawable drawable;

        Tab(View target, Drawable drawable) {
            this.target = target;
            this.drawable = drawable;
        }
    }
}
