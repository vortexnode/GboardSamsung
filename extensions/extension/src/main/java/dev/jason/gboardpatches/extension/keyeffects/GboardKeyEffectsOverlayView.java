package dev.jason.gboardpatches.extension.keyeffects;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;
import android.graphics.RadialGradient;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.os.SystemClock;
import android.view.View;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/**
 * 120Hz Keys Cafe-grade visual overlay rendering BOTH:
 * - Layer 1 (Keyboard effect): lush, bright, multi-lobe Watercolor cloud bloom (matching Samsung
 *   Keys Cafe's glowing multi-color halo), Color Wave rings, Splash droplets, Neon glow, Sparkles.
 * - Layer 2 (Key color): pixel-perfect rounded-rect keycap highlight (Solid, Gradient, Border)
 *   fitted cleanly inside the real keycap bounds (zero bleed into adjacent rows!).
 */
final class GboardKeyEffectsOverlayView extends View {
    static final String OVERLAY_TAG = "gboard_patches_key_effects_overlay";
    private static final int MAX_ACTIVE_BURSTS = 20;

    private final List<EffectBurst> bursts = new ArrayList<>();
    private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint strokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint particlePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final float density;
    private final Rect clipRect = new Rect();
    private boolean hasClipRect = false;
    private int paletteStep = 0;
    private float rainbowHue = 18f;

    GboardKeyEffectsOverlayView(Context context) {
        super(context);
        setTag(OVERLAY_TAG);
        setClickable(false);
        setFocusable(false);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        density = context.getResources().getDisplayMetrics().density;
        strokePaint.setStyle(Paint.Style.STROKE);
        particlePaint.setStyle(Paint.Style.FILL);
    }

    void setClipBoundsRect(int left, int top, int right, int bottom) {
        clipRect.set(left, top, right, bottom);
        hasClipRect = (right > left && bottom > top);
    }

    void spawn(
            float x,
            float y,
            RectF keyBounds,
            int bgMode,
            int keyColorMode,
            int palette,
            int intensity) {
        if (bgMode <= GboardKeyEffectsSettings.EFFECT_OFF
                && keyColorMode <= GboardKeyEffectsSettings.KEY_COLOR_OFF) {
            return;
        }
        long now = SystemClock.uptimeMillis();
        int primaryColor = nextPaletteColor(palette);
        int secondaryColor = nextSecondaryColor(palette, primaryColor);
        float alphaScale = Math.max(0.25f, Math.min(1.0f, intensity / 100f));

        EffectBurst burst = new EffectBurst(
                x, y, keyBounds == null ? null : new RectF(keyBounds),
                now, bgMode, keyColorMode, primaryColor, secondaryColor, alphaScale, density);
        bursts.add(burst);
        while (bursts.size() > MAX_ACTIVE_BURSTS) {
            bursts.remove(0);
        }
        postInvalidateOnAnimation();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        if (bursts.isEmpty()) {
            return;
        }
        int save = canvas.save();
        if (hasClipRect) {
            canvas.clipRect(clipRect);
        }
        long now = SystemClock.uptimeMillis();
        Iterator<EffectBurst> it = bursts.iterator();
        while (it.hasNext()) {
            EffectBurst b = it.next();
            float t = (now - b.startMs) / (float) b.durationMs;
            if (t >= 1f) {
                it.remove();
                continue;
            }
            if (b.bgMode != GboardKeyEffectsSettings.EFFECT_OFF) {
                drawBackgroundEffect(canvas, b, t);
            }
            if (b.keyColorMode != GboardKeyEffectsSettings.KEY_COLOR_OFF && b.keyBounds != null) {
                drawKeyColorEffect(canvas, b, t);
            }
        }
        canvas.restoreToCount(save);
        if (!bursts.isEmpty()) {
            postInvalidateOnAnimation();
        }
    }

    private void drawBackgroundEffect(Canvas canvas, EffectBurst b, float t) {
        float ease = 1f - (1f - t) * (1f - t) * (1f - t);
        float fade = (1f - t) * (1f - t * 0.65f);

        switch (b.bgMode) {
            case GboardKeyEffectsSettings.EFFECT_WATERCOLOR: {
                // Lush Keys Cafe multi-color glowing watercolor halo spreading across 2-3 keys!
                float mainR = (38f + 108f * ease) * density;
                int aCore = Math.round(168 * fade * b.alphaScale);
                int aMid = Math.round(115 * fade * b.alphaScale);
                fillPaint.setShader(new RadialGradient(
                        b.x, b.y, Math.max(1f, mainR),
                        new int[] {
                                withAlpha(b.primaryColor, aCore),
                                withAlpha(b.secondaryColor, aMid),
                                withAlpha(b.secondaryColor, 0)
                        },
                        new float[] {0f, 0.50f, 1f},
                        Shader.TileMode.CLAMP));
                canvas.drawCircle(b.x, b.y, mainR, fillPaint);

                // Three soft organic color lobes creating the signature Keys Cafe cloud spread
                for (int i = 0; i < b.lobeOffsetsX.length; i++) {
                    float lx = b.x + b.lobeOffsetsX[i] * ease;
                    float ly = b.y + b.lobeOffsetsY[i] * ease;
                    float lr = (28f + 68f * ease) * density;
                    int lc = (i % 2 == 0) ? b.secondaryColor : b.primaryColor;
                    fillPaint.setShader(new RadialGradient(
                            lx, ly, Math.max(1f, lr),
                            withAlpha(lc, Math.round(125 * fade * b.alphaScale)),
                            withAlpha(lc, 0),
                            Shader.TileMode.CLAMP));
                    canvas.drawCircle(lx, ly, lr, fillPaint);
                }
                fillPaint.setShader(null);
                break;
            }
            case GboardKeyEffectsSettings.EFFECT_COLOR_WAVE: {
                float radius = (26f + 132f * ease) * density;
                fillPaint.setShader(new RadialGradient(
                        b.x, b.y, Math.max(1f, radius),
                        new int[] {
                                withAlpha(b.primaryColor, Math.round(145 * fade * b.alphaScale)),
                                withAlpha(b.secondaryColor, Math.round(95 * fade * b.alphaScale)),
                                withAlpha(b.secondaryColor, 0)
                        },
                        new float[] {0f, 0.58f, 1f},
                        Shader.TileMode.CLAMP));
                canvas.drawCircle(b.x, b.y, radius, fillPaint);
                fillPaint.setShader(null);

                strokePaint.setStrokeWidth(3.2f * density * (1f - 0.55f * t));
                strokePaint.setColor(withAlpha(b.primaryColor,
                        Math.round(205 * fade * b.alphaScale)));
                canvas.drawCircle(b.x, b.y, radius * 0.86f, strokePaint);

                strokePaint.setStrokeWidth(2.0f * density * (1f - 0.5f * t));
                strokePaint.setColor(withAlpha(b.secondaryColor,
                        Math.round(165 * fade * b.alphaScale)));
                canvas.drawCircle(b.x, b.y, radius * 0.62f, strokePaint);
                break;
            }
            case GboardKeyEffectsSettings.EFFECT_SPLASH: {
                float coreR = (24f + 56f * ease) * density;
                fillPaint.setShader(new RadialGradient(
                        b.x, b.y, Math.max(1f, coreR),
                        withAlpha(b.primaryColor, Math.round(150 * fade * b.alphaScale)),
                        withAlpha(b.primaryColor, 0),
                        Shader.TileMode.CLAMP));
                canvas.drawCircle(b.x, b.y, coreR, fillPaint);
                fillPaint.setShader(null);

                for (int i = 0; i < b.particleAngles.length; i++) {
                    float dist = b.particleSpeeds[i] * ease;
                    float px = b.x + (float) Math.cos(b.particleAngles[i]) * dist;
                    float py = b.y + (float) Math.sin(b.particleAngles[i]) * dist;
                    float pr = b.particleSizes[i] * (1.35f - 0.55f * t);
                    int pColor = (i % 2 == 0) ? b.primaryColor : b.secondaryColor;
                    particlePaint.setColor(withAlpha(pColor,
                            Math.round(215 * fade * b.alphaScale)));
                    canvas.drawCircle(px, py, Math.max(2f, pr), particlePaint);
                }
                break;
            }
            case GboardKeyEffectsSettings.EFFECT_NEON_GLOW: {
                float outerR = (20f + 82f * ease) * density;
                float innerR = (14f + 54f * ease) * density;
                strokePaint.setStrokeWidth((4.4f - 2.6f * ease) * density);
                strokePaint.setColor(withAlpha(b.primaryColor,
                        Math.round(230 * fade * b.alphaScale)));
                canvas.drawCircle(b.x, b.y, outerR, strokePaint);

                strokePaint.setStrokeWidth((2.2f - 1.2f * ease) * density);
                strokePaint.setColor(withAlpha(Color.WHITE,
                        Math.round(180 * fade * b.alphaScale)));
                canvas.drawCircle(b.x, b.y, innerR, strokePaint);

                fillPaint.setShader(new RadialGradient(
                        b.x, b.y, Math.max(1f, outerR),
                        withAlpha(b.primaryColor, Math.round(95 * fade * b.alphaScale)),
                        withAlpha(b.primaryColor, 0),
                        Shader.TileMode.CLAMP));
                canvas.drawCircle(b.x, b.y, outerR, fillPaint);
                fillPaint.setShader(null);
                break;
            }
            case GboardKeyEffectsSettings.EFFECT_SPARKLES: {
                for (int i = 0; i < b.particleAngles.length; i++) {
                    float dist = b.particleSpeeds[i] * ease * 1.25f;
                    float px = b.x + (float) Math.cos(b.particleAngles[i]) * dist;
                    float py = b.y + (float) Math.sin(b.particleAngles[i]) * dist
                            + 18f * density * t * t;
                    float pr = b.particleSizes[i] * (1.1f - 0.65f * t);
                    int pColor = (i % 2 == 0) ? b.primaryColor : b.secondaryColor;
                    particlePaint.setColor(withAlpha(pColor,
                            Math.round(240 * fade * b.alphaScale)));
                    canvas.drawCircle(px, py, Math.max(1.2f, pr), particlePaint);
                }
                break;
            }
            default:
                break;
        }
    }

    private void drawKeyColorEffect(Canvas canvas, EffectBurst b, float t) {
        float fade = (1f - t) * (1f - t);
        float radius = 7.5f * density;
        RectF r = b.keyBounds;
        switch (b.keyColorMode) {
            case GboardKeyEffectsSettings.KEY_COLOR_SOLID: {
                fillPaint.setShader(null);
                fillPaint.setColor(withAlpha(b.primaryColor,
                        Math.round(155 * fade * b.alphaScale)));
                canvas.drawRoundRect(r, radius, radius, fillPaint);
                break;
            }
            case GboardKeyEffectsSettings.KEY_COLOR_GRADIENT: {
                fillPaint.setShader(new LinearGradient(
                        r.left, r.top, r.right, r.bottom,
                        withAlpha(b.primaryColor, Math.round(170 * fade * b.alphaScale)),
                        withAlpha(b.secondaryColor, Math.round(145 * fade * b.alphaScale)),
                        Shader.TileMode.CLAMP));
                canvas.drawRoundRect(r, radius, radius, fillPaint);
                fillPaint.setShader(null);
                break;
            }
            case GboardKeyEffectsSettings.KEY_COLOR_BORDER: {
                strokePaint.setStrokeWidth(2.6f * density);
                strokePaint.setColor(withAlpha(b.primaryColor,
                        Math.round(240 * fade * b.alphaScale)));
                canvas.drawRoundRect(r, radius, radius, strokePaint);
                fillPaint.setShader(null);
                fillPaint.setColor(withAlpha(b.primaryColor,
                        Math.round(60 * fade * b.alphaScale)));
                canvas.drawRoundRect(r, radius, radius, fillPaint);
                break;
            }
            default:
                break;
        }
    }

    private int nextPaletteColor(int palette) {
        if (palette == GboardKeyEffectsSettings.PALETTE_RAINBOW) {
            rainbowHue = (rainbowHue + 53f) % 360f;
            return Color.HSVToColor(new float[] {rainbowHue, 0.84f, 1.0f});
        }
        int[] colors = GboardKeyEffectsSettings.resolvePaletteColors(getContext(), palette);
        int chosen = colors[paletteStep % colors.length];
        paletteStep = (paletteStep + 1) % colors.length;
        return chosen;
    }

    private int nextSecondaryColor(int palette, int primary) {
        if (palette == GboardKeyEffectsSettings.PALETTE_RAINBOW) {
            return Color.HSVToColor(new float[] {(rainbowHue + 72f) % 360f, 0.86f, 1.0f});
        }
        int[] colors = GboardKeyEffectsSettings.resolvePaletteColors(getContext(), palette);
        return colors[(paletteStep + 1) % colors.length];
    }

    private static int withAlpha(int color, int alpha) {
        int clamped = Math.max(0, Math.min(255, alpha));
        return (color & 0x00FFFFFF) | (clamped << 24);
    }

    private static final class EffectBurst {
        final float x;
        final float y;
        final RectF keyBounds;
        final long startMs;
        final long durationMs;
        final int bgMode;
        final int keyColorMode;
        final int primaryColor;
        final int secondaryColor;
        final float alphaScale;
        final float[] lobeOffsetsX;
        final float[] lobeOffsetsY;
        final float[] particleAngles;
        final float[] particleSpeeds;
        final float[] particleSizes;

        EffectBurst(float x, float y, RectF keyBounds, long startMs, int bgMode, int keyColorMode,
                int primaryColor, int secondaryColor, float alphaScale, float density) {
            this.x = x;
            this.y = y;
            this.keyBounds = keyBounds;
            this.startMs = startMs;
            this.bgMode = bgMode;
            this.keyColorMode = keyColorMode;
            this.primaryColor = primaryColor;
            this.secondaryColor = secondaryColor;
            this.alphaScale = alphaScale;
            this.durationMs = (bgMode == GboardKeyEffectsSettings.EFFECT_WATERCOLOR) ? 540L : 440L;

            this.lobeOffsetsX = new float[] {
                    (float) ((Math.random() - 0.5) * 64.0 * density),
                    (float) ((Math.random() - 0.5) * 64.0 * density),
                    (float) ((Math.random() - 0.5) * 52.0 * density)
            };
            this.lobeOffsetsY = new float[] {
                    (float) ((Math.random() - 0.5) * 44.0 * density),
                    (float) ((Math.random() - 0.5) * 44.0 * density),
                    (float) ((Math.random() - 0.5) * 38.0 * density)
            };

            if (bgMode == GboardKeyEffectsSettings.EFFECT_SPARKLES
                    || bgMode == GboardKeyEffectsSettings.EFFECT_SPLASH) {
                int count = (bgMode == GboardKeyEffectsSettings.EFFECT_SPLASH) ? 10 : 12;
                this.particleAngles = new float[count];
                this.particleSpeeds = new float[count];
                this.particleSizes = new float[count];
                for (int i = 0; i < count; i++) {
                    double jitter = (Math.random() - 0.5) * 0.5;
                    this.particleAngles[i] = (float) ((2.0 * Math.PI * i / count) + jitter);
                    this.particleSpeeds[i] = (float) ((34.0 + Math.random() * 58.0) * density);
                    this.particleSizes[i] = (float) ((3.6 + Math.random() * 4.4) * density);
                }
            } else {
                this.particleAngles = new float[0];
                this.particleSpeeds = new float[0];
                this.particleSizes = new float[0];
            }
        }
    }
}
