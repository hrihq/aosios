package dev.aosios.app;

import android.content.Context;
import android.content.res.Configuration;
import android.graphics.Bitmap;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.Insets;
import android.graphics.LinearGradient;
import android.graphics.Outline;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.os.Handler;
import android.os.Looper;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewOutlineProvider;
import android.view.ViewParent;
import android.view.WindowInsets;
import android.view.animation.OvershootInterpolator;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.WeakHashMap;

/**
 * Floating "liquid glass" bottom bar. Tab icons are rasterized from the host app's own
 * drawables at runtime and taps are forwarded to the original tab views.
 */
final class NavOverlay {

    private static final String TAG = "aosios_overlay";

    private static final Map<String, int[]> ID_CACHE = new HashMap<>();
    private static final Map<View, Boolean> RETRIED =
            Collections.synchronizedMap(new WeakHashMap<View, Boolean>());

    private NavOverlay() {
    }

    static void tryInject(View view, String pkg) {
        try {
            if (!isStockNav(view, pkg)) return;
            View root = view.getRootView();
            if (!(root instanceof ViewGroup)) return;
            final ViewGroup decor = (ViewGroup) root;
            if (decor.findViewWithTag(TAG) != null) return;

            List<Tab> tabs = collect(view, pkg, decor);
            if (tabs.size() < 2) {
                // The nav is often attached before its tabs are populated; retry once.
                if (RETRIED.put(view, Boolean.TRUE) == null) {
                    decor.postDelayed(() -> tryInject(view, pkg), 400L);
                }
                return;
            }

            Bar bar = build(decor, tabs);
            if (bar == null) return;
            android.util.Log.i("AOSiOS", pkg + " injecting, tabs=" + tabs.size());

            decor.addView(bar.root, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    Gravity.BOTTOM));

            hideStock(view, pkg, decor);
            keepHidden(view, pkg, decor);
        } catch (Throwable ignored) {
            // A cosmetic hook must never break the host app.
        }
    }

    // ---------------------------------------------------------------- detection

    private static boolean isStockNav(View v, String pkg) {
        if (pkg.equals("com.whatsapp") && v.getClass().getName().contains("WDSBottomBar")) {
            return true;
        }
        int id = v.getId();
        if (id == View.NO_ID) return false;
        for (int candidate : navIds(v.getContext(), pkg)) {
            if (candidate != 0 && candidate == id) return true;
        }
        return false;
    }

    private static int[] navIds(Context c, String pkg) {
        synchronized (ID_CACHE) {
            int[] cached = ID_CACHE.get(pkg);
            if (cached != null) return cached;

            String[] names;
            if (pkg.equals("com.google.android.youtube")) {
                names = new String[]{"bottom_bar_container", "pivot_bar"};
            } else if (pkg.equals("com.instagram.android")) {
                names = new String[]{"tab_bar"};
            } else {
                names = new String[]{"bottom_bar_container", "bottom_bar"};
            }
            int[] ids = new int[names.length];
            for (int i = 0; i < names.length; i++) {
                ids[i] = c.getResources().getIdentifier(names[i], "id", pkg);
            }
            ID_CACHE.put(pkg, ids);
            return ids;
        }
    }

    private static void hideStock(View view, String pkg, ViewGroup decor) {
        fade(view);

        // Some apps wrap the tabs in a row inside the nav container; fade the whole chain so the
        // selection pill and background go too.
        ViewGroup row = rowFor(view, pkg, decor);
        if (row != null) {
            View cursor = row;
            for (int depth = 0; depth < 4 && cursor != null && cursor != decor; depth++) {
                fade(cursor);
                if (cursor == view) break;
                ViewParent parent = cursor.getParent();
                cursor = parent instanceof View ? (View) parent : null;
            }
        }

        if (pkg.equals("com.google.android.youtube")) {
            fadeById(decor, pkg, "bottom_bar_container");
            fadeById(decor, pkg, "pivot_bar");
        } else if (pkg.equals("com.instagram.android")) {
            fadeById(decor, pkg, "tab_bar");
        }
    }

    /**
     * Instagram (and others) re-inflate their tab bar on fragment changes and reset alpha, which
     * leaves the stock bar visible under the overlay. Re-assert the hide for a while.
     */
    private static void keepHidden(final View original, final String pkg, final ViewGroup decor) {
        final Handler handler = new Handler(Looper.getMainLooper());
        handler.postDelayed(new Runnable() {
            int ticks;

            @Override
            public void run() {
                if (ticks++ > 240) return;
                if (decor.findViewWithTag(TAG) == null || !original.isAttachedToWindow()) return;

                fade(original);
                ViewGroup row = rowFor(original, pkg, decor);
                if (row != null) fade(row);
                for (int id : navIds(decor.getContext(), pkg)) {
                    if (id == 0) continue;
                    View v = decor.findViewById(id);
                    if (v != null) fade(v);
                }
                handler.postDelayed(this, 250L);
            }
        }, 250L);
    }

    private static void fadeById(ViewGroup decor, String pkg, String name) {
        int id = decor.getResources().getIdentifier(name, "id", pkg);
        if (id == 0) return;
        View v = decor.findViewById(id);
        if (v != null) fade(v);
    }

    private static void fade(View v) {
        if (v == null) return;
        v.setAlpha(0f);
        v.setClickable(false);
        v.setFocusable(false);
    }

    // ---------------------------------------------------------------- tab discovery

    private static List<Tab> collect(View stock, String pkg, ViewGroup decor) {
        List<Tab> out = new ArrayList<>();

        if (pkg.equals("com.instagram.android")) {
            String[] names = {"feed_tab", "clips_tab", "direct_tab", "search_tab", "profile_tab"};
            for (String name : names) {
                int id = decor.getResources().getIdentifier(name, "id", pkg);
                if (id == 0) continue;
                View v = decor.findViewById(id);
                if (v == null || v.getVisibility() == View.GONE) continue;
                Drawable icon = findIcon(v);
                if (icon != null) out.add(new Tab(v, findIconView(v), icon));
            }
            if (out.size() >= 2) return out;
            out.clear();
        }

        ViewGroup row = rowFor(stock, pkg, decor);
        if (row == null) return out;

        for (int i = 0; i < row.getChildCount(); i++) {
            View child = row.getChildAt(i);
            if (child.getVisibility() != View.VISIBLE) continue;
            Drawable icon = findIcon(child);
            if (icon == null) continue;
            out.add(new Tab(child, findIconView(child), icon));
        }
        return out;
    }

    /** Finds the group whose children are the individual tabs (not the first tab itself). */
    private static ViewGroup rowFor(View stock, String pkg, ViewGroup decor) {
        if (pkg.equals("com.google.android.youtube")) {
            for (String name : new String[]{"pivot_bar", "bottom_bar_container"}) {
                int id = decor.getResources().getIdentifier(name, "id", pkg);
                if (id == 0) continue;
                View v = decor.findViewById(id);
                ViewGroup row = findRow(v);
                if (row != null) return row;
            }
        }
        return findRow(stock);
    }

    private static ViewGroup findRow(View stock) {
        if (!(stock instanceof ViewGroup)) return null;

        ViewGroup best = null;
        int bestCount = 0;
        ArrayDeque<View> queue = new ArrayDeque<>();
        queue.add(stock);
        int guard = 0;

        while (!queue.isEmpty() && guard++ < 400) {
            View v = queue.poll();
            if (!(v instanceof ViewGroup)) continue;
            ViewGroup g = (ViewGroup) v;

            int count = 0;
            for (int i = 0; i < g.getChildCount(); i++) {
                View child = g.getChildAt(i);
                if (child.getVisibility() == View.VISIBLE && findIcon(child) != null) count++;
            }
            if (count >= 2 && count > bestCount) {
                best = g;
                bestCount = count;
            }
            for (int i = 0; i < g.getChildCount(); i++) {
                queue.add(g.getChildAt(i));
            }
        }
        return best;
    }

    private static Drawable findIcon(View v) {
        if (v instanceof ImageView) {
            Drawable d = ((ImageView) v).getDrawable();
            if (d != null) return d;
        }
        if (v instanceof TextView) {
            for (Drawable d : ((TextView) v).getCompoundDrawables()) {
                if (d != null) return d;
            }
        }
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                Drawable d = findIcon(g.getChildAt(i));
                if (d != null) return d;
            }
        }
        return null;
    }

    private static View findIconView(View v) {
        if (v instanceof ImageView && ((ImageView) v).getDrawable() != null) return v;
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                View found = findIconView(g.getChildAt(i));
                if (found != null) return found;
            }
        }
        return null;
    }

    // ---------------------------------------------------------------- rendering

    private static Bar build(ViewGroup decor, List<Tab> tabs) {
        Context c = decor.getContext();
        boolean dark = isDark(c);

        int itemW = dp(c, 52);
        int itemH = dp(c, 44);
        int pad = dp(c, 6);
        int iconPx = dp(c, 24);
        int pillRadius = dp(c, 17);
        int barRadius = dp(c, 28);

        FrameLayout root = new FrameLayout(c);
        root.setTag(TAG);
        root.setClipChildren(false);
        root.setClipToPadding(false);
        root.setPadding(dp(c, 16), 0, dp(c, 16), bottomInset(decor) + dp(c, 10));

        FrameLayout host = new FrameLayout(c);
        host.setClipChildren(false);
        host.setClipToPadding(false);
        host.setElevation(dp(c, 14));
        host.setOutlineProvider(rounded(barRadius));
        // Glass is the host background: a MATCH_PARENT child would be measured against the
        // screen and cover the whole window.
        host.setBackground(new GlassDrawable(barRadius, dp(c, 1), dark));

        // Real backdrop: records the app's own view tree, blurs and refracts it with the AGSL
        // shader. The gradient above stays as the fallback if the shader cannot run.
        GlassLayer glassLayer = new GlassLayer(c, barRadius);
        glassLayer.setSource(sourceView(decor));
        host.addView(glassLayer, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        View indicator = new View(c);
        GradientDrawable pill = new GradientDrawable();
        pill.setShape(GradientDrawable.RECTANGLE);
        pill.setCornerRadius(pillRadius);
        pill.setColor(dark ? 0x26FFFFFF : 0x14000000);
        pill.setStroke(dp(c, 1), dark ? 0x24FFFFFF : 0x10000000);
        indicator.setBackground(pill);
        FrameLayout.LayoutParams ilp = new FrameLayout.LayoutParams(itemW, itemH);
        ilp.gravity = Gravity.START | Gravity.CENTER_VERTICAL;
        ilp.leftMargin = pad;
        host.addView(indicator, ilp);

        LinearLayout content = new LinearLayout(c);
        content.setOrientation(LinearLayout.HORIZONTAL);
        content.setGravity(Gravity.CENTER_VERTICAL);
        content.setPadding(pad, pad, pad, pad);
        host.addView(content, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        List<ImageView> icons = new ArrayList<>(tabs.size());
        int initial = 0;
        for (int i = 0; i < tabs.size(); i++) {
            Tab tab = tabs.get(i);
            if (tab.target.isSelected() || tab.target.isActivated()) initial = i;

            ImageView iv = new ImageView(c);
            iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
            iv.setPadding(dp(c, 14), dp(c, 10), dp(c, 14), dp(c, 10));
            iv.setImageBitmap(tab.bitmap(iconPx, i == initial, dark));
            iv.setContentDescription("aosios tab " + i);
            content.addView(iv, new LinearLayout.LayoutParams(itemW, itemH));
            icons.add(iv);
        }

        int hostW = tabs.size() * itemW + pad * 2;
        int hostH = itemH + pad * 2;
        int maxW = c.getResources().getDisplayMetrics().widthPixels - dp(c, 32);
        if (hostW > maxW) hostW = maxW;
        FrameLayout.LayoutParams hostLp = new FrameLayout.LayoutParams(hostW, hostH);
        hostLp.gravity = Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL;
        root.addView(host, hostLp);
        android.util.Log.i("AOSiOS", "bar " + hostW + "x" + hostH + " tabs=" + tabs.size());

        Bar bar = new Bar(root, indicator, icons, tabs, itemW, iconPx, dark, initial);
        for (int i = 0; i < icons.size(); i++) {
            final int index = i;
            icons.get(i).setOnClickListener(v -> {
                v.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
                bar.select(index);
            });
        }
        bar.applyIcons();
        return bar;
    }

    private static View sourceView(ViewGroup decor) {
        try {
            View content = decor.findViewById(android.R.id.content);
            if (content != null) return content;
        } catch (Throwable ignored) {
        }
        return decor.getChildCount() > 0 ? decor.getChildAt(0) : decor;
    }

    private static ViewOutlineProvider rounded(final int radius) {
        return new ViewOutlineProvider() {
            @Override
            public void getOutline(View v, Outline o) {
                o.setRoundRect(0, 0, v.getWidth(), v.getHeight(), radius);
            }
        };
    }

    /**
     * Layered frosted glass: translucent vertical gradient, micro-frost noise, a rim that fades
     * from bright at the top to dim at the bottom, and a horizontal specular sheen band.
     * Android exposes no public backdrop blur, so depth comes from these layers.
     */
    private static final class GlassDrawable extends Drawable {

        private final float radius;
        private final float strokeWidth;
        private final boolean dark;

        private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint rim = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint sheen = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint frostPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path clip = new Path();
        private final RectF rect = new RectF();

        GlassDrawable(float radius, float strokeWidth, boolean dark) {
            this.radius = radius;
            this.strokeWidth = strokeWidth;
            this.dark = dark;
            rim.setStyle(Paint.Style.STROKE);
            rim.setStrokeWidth(strokeWidth);
        }

        @Override
        protected void onBoundsChange(Rect bounds) {
            rect.set(bounds);
            clip.reset();
            clip.addRoundRect(rect, radius, radius, Path.Direction.CW);

            fill.setShader(new LinearGradient(0, rect.top, 0, rect.bottom,
                    dark
                            ? new int[]{0x38FFFFFF, 0x1CFFFFFF, 0x0FFFFFFF}
                            : new int[]{0xE8FFFFFF, 0xDAFFFFFF, 0xC7FFFFFF},
                    new float[]{0f, 0.55f, 1f}, Shader.TileMode.CLAMP));

            rim.setShader(new LinearGradient(0, rect.top, 0, rect.bottom,
                    dark
                            ? new int[]{0x5CFFFFFF, 0x26FFFFFF, 0x0DFFFFFF}
                            : new int[]{0x80FFFFFF, 0x26000000, 0x14000000},
                    new float[]{0f, 0.5f, 1f}, Shader.TileMode.CLAMP));

            sheen.setShader(new LinearGradient(rect.left, 0, rect.right, 0,
                    new int[]{0x00FFFFFF, dark ? 0x33FFFFFF : 0x8CFFFFFF, 0x00FFFFFF},
                    new float[]{0f, 0.5f, 1f}, Shader.TileMode.CLAMP));

            frostPaint.setShader(new BitmapShader(frost(),
                    Shader.TileMode.REPEAT, Shader.TileMode.REPEAT));
        }

        private static Bitmap frost() {
            int size = 64;
            Bitmap bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
            Random rnd = new Random(7L);
            int[] px = new int[size * size];
            for (int i = 0; i < px.length; i++) {
                int alpha = rnd.nextInt(100) < 34 ? 6 + rnd.nextInt(10) : 0;
                px[i] = (alpha << 24) | 0x00FFFFFF;
            }
            bmp.setPixels(px, 0, size, 0, 0, size, size);
            return bmp;
        }

        @Override
        public void draw(Canvas canvas) {
            if (rect.isEmpty()) return;

            canvas.save();
            canvas.clipPath(clip);

            canvas.drawRect(rect, fill);
            canvas.drawRect(rect, frostPaint);

            float band = Math.max(strokeWidth * 2.5f, rect.height() * 0.2f);
            canvas.drawRect(rect.left, rect.top, rect.right, rect.top + band, sheen);

            canvas.restore();
            canvas.drawPath(clip, rim);
        }

        @Override
        public void setAlpha(int alpha) {
            fill.setAlpha(alpha);
            rim.setAlpha(alpha);
            sheen.setAlpha(alpha);
            frostPaint.setAlpha(alpha);
            invalidateSelf();
        }

        @Override
        public void setColorFilter(ColorFilter colorFilter) {
        }

        @Override
        public int getOpacity() {
            return PixelFormat.TRANSLUCENT;
        }
    }

    private static final class Bar {
        final FrameLayout root;
        final View indicator;
        final List<ImageView> icons;
        final List<Tab> tabs;
        final int itemW;
        final int iconPx;
        final boolean dark;
        int selected;

        Bar(FrameLayout root, View indicator, List<ImageView> icons, List<Tab> tabs,
            int itemW, int iconPx, boolean dark, int initial) {
            this.root = root;
            this.indicator = indicator;
            this.icons = icons;
            this.tabs = tabs;
            this.itemW = itemW;
            this.iconPx = iconPx;
            this.dark = dark;
            this.selected = initial;
            this.indicator.setTranslationX(initial * itemW);
        }

        void applyIcons() {
            for (int i = 0; i < icons.size(); i++) {
                icons.get(i).setImageBitmap(tabs.get(i).bitmap(iconPx, i == selected, dark));
            }
        }

        void select(int index) {
            if (index < 0 || index >= tabs.size()) return;
            selected = index;
            indicator.animate()
                    .translationX(index * itemW)
                    .setDuration(220L)
                    .setInterpolator(new OvershootInterpolator(1.2f))
                    .start();
            applyIcons();

            Tab tab = tabs.get(index);
            boolean handled = tab.target.performClick();
            if (!handled && tab.iconView != null && tab.iconView != tab.target) {
                tab.iconView.performClick();
            }
        }
    }

    private static final class Tab {
        final View target;
        final View iconView;
        final Drawable drawable;

        private Bitmap activeDark;
        private Bitmap inactiveDark;
        private Bitmap activeLight;
        private Bitmap inactiveLight;

        Tab(View target, View iconView, Drawable drawable) {
            this.target = target;
            this.iconView = iconView;
            this.drawable = drawable;
        }

        Bitmap bitmap(int px, boolean active, boolean dark) {
            Bitmap cached = dark ? (active ? activeDark : inactiveDark)
                    : (active ? activeLight : inactiveLight);
            if (cached != null) return cached;

            int color;
            if (dark) color = active ? Color.WHITE : 0xB3FFFFFF;
            else color = active ? 0xFF0B0B0F : 0x99101014;

            cached = render(drawable, px, color);
            if (dark) {
                if (active) activeDark = cached;
                else inactiveDark = cached;
            } else {
                if (active) activeLight = cached;
                else inactiveLight = cached;
            }
            return cached;
        }
    }

    private static Bitmap render(Drawable source, int sizePx, int color) {
        Drawable d = source;
        Drawable.ConstantState state = source.getConstantState();
        if (state != null) {
            Drawable copy = state.newDrawable();
            if (copy != null) d = copy;
        }
        d = d.mutate();

        int iw = Math.max(1, d.getIntrinsicWidth());
        int ih = Math.max(1, d.getIntrinsicHeight());
        float scale = Math.min((float) sizePx / iw, (float) sizePx / ih);
        int w = Math.max(1, Math.round(iw * scale));
        int h = Math.max(1, Math.round(ih * scale));
        int left = (sizePx - w) / 2;
        int top = (sizePx - h) / 2;

        Bitmap bmp = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888);
        d.setBounds(left, top, left + w, top + h);
        d.setColorFilter(new PorterDuffColorFilter(color, PorterDuff.Mode.SRC_IN));
        d.draw(new Canvas(bmp));
        return bmp;
    }

    // ---------------------------------------------------------------- metrics

    private static int bottomInset(View decor) {
        try {
            WindowInsets insets = decor.getRootWindowInsets();
            if (insets != null) {
                Insets bars = insets.getInsets(WindowInsets.Type.systemBars());
                if (bars.bottom > 0) return bars.bottom;
            }
        } catch (Throwable ignored) {
        }
        return 0;
    }

    private static boolean isDark(Context c) {
        return (c.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK)
                == Configuration.UI_MODE_NIGHT_YES;
    }

    private static int dp(Context c, float value) {
        return Math.round(TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP, value, c.getResources().getDisplayMetrics()));
    }
}
