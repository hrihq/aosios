package dev.aosios.app;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Outline;
import android.graphics.RecordingCanvas;
import android.graphics.RenderEffect;
import android.graphics.RenderNode;
import android.graphics.RuntimeShader;
import android.graphics.Shader;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.TypedValue;
import android.view.View;
import android.view.ViewOutlineProvider;
import android.view.ViewTreeObserver;

/**
 * Real liquid-glass backdrop.
 *
 * <p>Ports the AGSL shader shipped in HyperiOS: the content behind the bar is recorded into a
 * RenderNode, blurred, then refracted near the edges with a bright rim. Because the recorded
 * content is the host app's own view tree, the bar samples the real UI (list, feed, video frame)
 * instead of a flat translucent gradient.
 */
final class GlassLayer extends View {

    private static final String SHADER = """
            uniform shader content;
            uniform float thumbL;
            uniform float thumbT;
            uniform float thumbR;
            uniform float thumbB;
            uniform float refractionHeight;

            half4 main(float2 fragCoord) {
                vec2 thumbSize = vec2(thumbR - thumbL, thumbB - thumbT);
                vec2 p = fragCoord - vec2(thumbL, thumbT);
                if (p.x < 0.0 || p.y < 0.0 || p.x > thumbSize.x || p.y > thumbSize.y) {
                    return content.eval(fragCoord);
                }
                vec2 center = vec2(thumbL, thumbT) + thumbSize * 0.5;
                vec2 diff = fragCoord - center;
                vec2 distFromEdge = min(p, thumbSize - p);
                float edgeDist = min(distFromEdge.x, distFromEdge.y);
                float factor = smoothstep(0.0, refractionHeight, edgeDist);
                float dist = length(diff);
                vec2 dir = dist > 0.0 ? diff / dist : vec2(0.0);
                vec2 refractOffset = dir * (1.0 - factor) * 65.0;
                half4 color = content.eval(fragCoord - refractOffset);
                half4 basePixel = content.eval(fragCoord);
                color.rgb = mix(color.rgb, vec3(1.0), 0.12);
                color.rgb *= mix(0.70, 1.0, factor);
                float rimFactor = smoothstep(12.0, 0.0, edgeDist);
                vec3 glowColor = mix(vec3(1.0), basePixel.rgb, 0.85);
                color.rgb = mix(color.rgb, glowColor, rimFactor * 0.90);
                float rim = pow(1.0 - factor, 2.5);
                color.rgb += rim * 0.40;
                return color;
            }
            """;

    private static final long REFRESH_MS = 500L;
    private static final long MIN_GAP_MS = 100L;

    private final RenderNode node = new RenderNode("aosios-glass");
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final float radius;
    private final float blurPx;
    private final float over;

    private final Runnable tick = new Runnable() {
        @Override
        public void run() {
            record();
            handler.postDelayed(this, REFRESH_MS);
        }
    };

    private final ViewTreeObserver.OnScrollChangedListener scrollListener =
            new ViewTreeObserver.OnScrollChangedListener() {
                @Override
                public void onScrollChanged() {
                    record();
                }
            };

    private View source;
    private boolean ready;
    private long lastRecord;

    GlassLayer(Context c, int radiusPx) {
        super(c);
        this.radius = radiusPx;
        this.blurPx = Math.max(1f, Math.min(25f, dp(c, 16)));
        this.over = blurPx;
        setClipToOutline(true);
        setOutlineProvider(new ViewOutlineProvider() {
            @Override
            public void getOutline(View v, Outline o) {
                o.setRoundRect(0, 0, v.getWidth(), v.getHeight(), radius);
            }
        });
    }

    /** The view tree whose pixels are sampled behind the glass (never the overlay itself). */
    void setSource(View view) {
        this.source = view;
        record();
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        if (w <= 0 || h <= 0) return;
        node.setPosition(0, 0, w + (int) (over * 2f), h + (int) (over * 2f));
        applyEffect(w, h);
        record();
    }

    private void applyEffect(int w, int h) {
        try {
            RuntimeShader shader = new RuntimeShader(SHADER);
            shader.setFloatUniform("thumbL", over);
            shader.setFloatUniform("thumbT", over);
            shader.setFloatUniform("thumbR", over + w);
            shader.setFloatUniform("thumbB", over + h);
            shader.setFloatUniform("refractionHeight", dp(getContext(), 22));

            RenderEffect refraction = RenderEffect.createRuntimeShaderEffect(shader, "content");
            RenderEffect blur = RenderEffect.createBlurEffect(blurPx, blurPx, Shader.TileMode.CLAMP);
            node.setRenderEffect(RenderEffect.createChainEffect(refraction, blur));
            ready = true;
        } catch (Throwable ignored) {
            // Older GPU / rejected AGSL: the host keeps the frosted gradient fallback.
            ready = false;
        }
    }

    private void record() {
        if (!ready) return;
        View src = source;
        if (src == null || getWidth() <= 0 || getHeight() <= 0) return;

        long now = SystemClock.uptimeMillis();
        if (now - lastRecord < MIN_GAP_MS) return;
        lastRecord = now;

        int[] srcLoc = new int[2];
        int[] myLoc = new int[2];
        src.getLocationInWindow(srcLoc);
        getLocationInWindow(myLoc);

        RecordingCanvas canvas = null;
        try {
            canvas = node.beginRecording(node.getWidth(), node.getHeight());
            canvas.translate(srcLoc[0] - myLoc[0] - over, srcLoc[1] - myLoc[1] - over);
            canvas.clipRect(-over, -over, getWidth() + over, getHeight() + over);
            src.draw(canvas);
        } catch (Throwable ignored) {
            // Keep the previous frame rather than clearing the glass.
        } finally {
            if (canvas != null) {
                try {
                    node.endRecording();
                } catch (Throwable ignored) {
                }
            }
        }
        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        canvas.save();
        canvas.translate(-over, -over);
        canvas.drawRenderNode(node);
        canvas.restore();
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        handler.removeCallbacks(tick);
        handler.post(tick);
        try {
            getViewTreeObserver().addOnScrollChangedListener(scrollListener);
        } catch (Throwable ignored) {
        }
    }

    @Override
    protected void onDetachedFromWindow() {
        handler.removeCallbacks(tick);
        try {
            getViewTreeObserver().removeOnScrollChangedListener(scrollListener);
        } catch (Throwable ignored) {
        }
        super.onDetachedFromWindow();
    }

    private static float dp(Context c, float value) {
        return TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP, value, c.getResources().getDisplayMetrics());
    }
}
