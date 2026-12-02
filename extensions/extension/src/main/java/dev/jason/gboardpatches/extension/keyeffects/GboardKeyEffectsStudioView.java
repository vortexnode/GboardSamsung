package dev.jason.gboardpatches.extension.keyeffects;

import android.app.AlertDialog;
import android.content.Context;
import android.content.res.Configuration;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.DashPathEffect;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.SweepGradient;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Handler;
import android.os.Looper;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.OvershootInterpolator;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;

import dev.jason.gboardpatches.extension.R;
import dev.jason.gboardpatches.extension.settings.GboardPatchesSettingsContract;
import dev.jason.gboardpatches.extension.settings.GboardSettingsText;

/**
 * Full Keys Cafe-style visual studio embedded inside Key Press Effects settings:
 * - Live interactive 4-key mini-keyboard preview (tappable + gentle auto-demo)
 * - 3 pill tabs (Keyboard / Key color / Key motion)
 * - 3-column grid of custom-drawn visual effect tiles with purple One UI selection badge
 * - 2-column grid of 4-overlapping-circle color palettes + visual HSV 4-color picker dialog
 */
final class GboardKeyEffectsStudioView {
    private static final int ACCENT_PURPLE = 0xFF9C7CF4;
    private static final OvershootInterpolator SPRING_OUT = new OvershootInterpolator(2.2f);
    private static int activeTab = 0; // 0 = Keyboard, 1 = Key color, 2 = Key motion

    private GboardKeyEffectsStudioView() {
    }

    static View create(GboardPatchesSettingsContract.FeatureHost host) {
        Context ctx = host.getContext();
        boolean night = isNightMode(ctx);
        float d = ctx.getResources().getDisplayMetrics().density;

        LinearLayout root = new LinearLayout(ctx);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(ctx, 12), dp(ctx, 8), dp(ctx, 12), dp(ctx, 12));

        // --- 1. Live Interactive Mini-Keyboard Preview ---
        FrameLayout previewFrame = new FrameLayout(ctx);
        GradientDrawable previewBg = new GradientDrawable();
        previewBg.setColor(night ? 0xFF14161B : 0xFFE6EAF0);
        previewBg.setCornerRadius(dp(ctx, 20));
        previewBg.setStroke(dp(ctx, 1), night ? 0x22FFFFFF : 0x18000000);
        previewFrame.setBackground(previewBg);
        previewFrame.setClipToOutline(true);

        LinearLayout keysRow = new LinearLayout(ctx);
        keysRow.setOrientation(LinearLayout.HORIZONTAL);
        keysRow.setGravity(Gravity.CENTER);
        keysRow.setPadding(dp(ctx, 14), dp(ctx, 22), dp(ctx, 14), dp(ctx, 22));

        GboardKeyEffectsOverlayView previewOverlay = new GboardKeyEffectsOverlayView(ctx);
        String[] sampleKeys = new String[] {"A", "S", "D", "F"};
        TextView[] keyViews = new TextView[sampleKeys.length];

        for (int i = 0; i < sampleKeys.length; i++) {
            final int idx = i;
            TextView kv = new TextView(ctx);
            kv.setText(sampleKeys[i]);
            kv.setGravity(Gravity.CENTER);
            kv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f);
            kv.setTypeface(Typeface.DEFAULT_BOLD);
            kv.setTextColor(night ? 0xFFF1F3F4 : 0xFF1F2229);
            GradientDrawable kBg = new GradientDrawable();
            kBg.setColor(night ? 0xFF2B2F3A : 0xFFFFFFFF);
            kBg.setCornerRadius(dp(ctx, 9));
            kv.setBackground(kBg);
            LinearLayout.LayoutParams klp = new LinearLayout.LayoutParams(0, dp(ctx, 48), 1f);
            klp.setMargins(dp(ctx, 5), 0, dp(ctx, 5), 0);
            kv.setOnClickListener(v -> triggerPreviewTap(ctx, previewFrame, previewOverlay, kv));
            keysRow.addView(kv, klp);
            keyViews[i] = kv;
        }

        previewFrame.addView(keysRow, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        previewFrame.addView(previewOverlay, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        // Gentle auto-demo loop while preview is attached to window
        Handler handler = new Handler(Looper.getMainLooper());
        final int[] demoIdx = new int[] {0};
        Runnable demoTick = new Runnable() {
            @Override
            public void run() {
                if (!previewFrame.isAttachedToWindow()) {
                    return;
                }
                if (previewFrame.getWidth() > 0 && keyViews[demoIdx[0]].getWidth() > 0) {
                    triggerPreviewTap(ctx, previewFrame, previewOverlay, keyViews[demoIdx[0]]);
                    demoIdx[0] = (demoIdx[0] + 1) % keyViews.length;
                }
                handler.postDelayed(this, 1050L);
            }
        };
        previewFrame.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener() {
            @Override
            public void onViewAttachedToWindow(View v) {
                handler.removeCallbacks(demoTick);
                handler.postDelayed(demoTick, 450L);
            }

            @Override
            public void onViewDetachedFromWindow(View v) {
                handler.removeCallbacks(demoTick);
            }
        });

        LinearLayout.LayoutParams prevLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(ctx, 96));
        prevLp.bottomMargin = dp(ctx, 14);
        root.addView(previewFrame, prevLp);

        // --- 2. Three Pill Tabs (Keyboard | Key color | Key motion) ---
        LinearLayout tabsRow = new LinearLayout(ctx);
        tabsRow.setOrientation(LinearLayout.HORIZONTAL);
        tabsRow.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams tabsLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        tabsLp.bottomMargin = dp(ctx, 12);

        String[] tabTitles = new String[] {
                text(ctx, R.string.gboard_patches_key_effects_tab_keyboard),
                text(ctx, R.string.gboard_patches_key_effects_tab_keycolor),
                text(ctx, R.string.gboard_patches_key_effects_tab_motion)
        };
        LinearLayout gridHost = new LinearLayout(ctx);
        gridHost.setOrientation(LinearLayout.VERTICAL);

        TextView[] tabButtons = new TextView[3];
        Runnable rebuildGrid = () -> {
            styleTabs(ctx, tabButtons, activeTab, night);
            populateEffectGrid(ctx, gridHost, activeTab, night, () -> {
                triggerPreviewTap(ctx, previewFrame, previewOverlay, keyViews[1]);
            });
        };

        for (int i = 0; i < 3; i++) {
            final int tabIdx = i;
            TextView tab = new TextView(ctx);
            tab.setText(tabTitles[i]);
            tab.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f);
            tab.setTypeface(Typeface.DEFAULT_BOLD);
            tab.setGravity(Gravity.CENTER);
            tab.setPadding(dp(ctx, 12), dp(ctx, 8), dp(ctx, 12), dp(ctx, 8));
            LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            tlp.setMargins(dp(ctx, 3), 0, dp(ctx, 3), 0);
            tab.setOnClickListener(v -> {
                activeTab = tabIdx;
                rebuildGrid.run();
            });
            tabsRow.addView(tab, tlp);
            tabButtons[i] = tab;
        }
        root.addView(tabsRow, tabsLp);

        // --- 3. 3-Column Visual Effect Tiles Grid ---
        LinearLayout.LayoutParams gridLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        gridLp.bottomMargin = dp(ctx, 16);
        root.addView(gridHost, gridLp);
        rebuildGrid.run();

        // --- 4. Visual 4-Circle Color Palette Section (matching Keys Cafe Select color!) ---
        TextView palHeader = new TextView(ctx);
        palHeader.setText(text(ctx, R.string.gboard_patches_key_effects_palette_title));
        palHeader.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f);
        palHeader.setTypeface(Typeface.DEFAULT_BOLD);
        palHeader.setTextColor(night ? 0xFFDADCE0 : 0xFF2C2F36);
        LinearLayout.LayoutParams phLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        phLp.bottomMargin = dp(ctx, 10);
        root.addView(palHeader, phLp);

        LinearLayout paletteGridHost = new LinearLayout(ctx);
        paletteGridHost.setOrientation(LinearLayout.VERTICAL);
        Runnable[] rebuildPalettes = new Runnable[1];
        rebuildPalettes[0] = () -> populatePaletteGrid(
                ctx, paletteGridHost, night,
                () -> {
                    rebuildPalettes[0].run();
                    rebuildGrid.run();
                    triggerPreviewTap(ctx, previewFrame, previewOverlay, keyViews[2]);
                });
        rebuildPalettes[0].run();
        root.addView(paletteGridHost);

        return root;
    }

    private static void triggerPreviewTap(
            Context ctx,
            FrameLayout previewFrame,
            GboardKeyEffectsOverlayView overlay,
            View keyView) {
        if (previewFrame.getWidth() <= 0 || keyView.getWidth() <= 0) return;
        int bgMode = GboardKeyEffectsSettings.getEffectMode(ctx);
        int keyColorMode = GboardKeyEffectsSettings.getKeyColorMode(ctx);
        int motionMode = GboardKeyEffectsSettings.getKeyMotionMode(ctx);
        int palette = GboardKeyEffectsSettings.getEffectPalette(ctx);
        int intensity = GboardKeyEffectsSettings.getEffectIntensity(ctx);

        int[] pLoc = new int[2];
        int[] kLoc = new int[2];
        previewFrame.getLocationOnScreen(pLoc);
        keyView.getLocationOnScreen(kLoc);
        RectF keyRect = new RectF(
                kLoc[0] - pLoc[0],
                kLoc[1] - pLoc[1],
                kLoc[0] - pLoc[0] + keyView.getWidth(),
                kLoc[1] - pLoc[1] + keyView.getHeight());
        overlay.setClipBoundsRect(0, 0, previewFrame.getWidth(), previewFrame.getHeight());
        overlay.spawn(keyRect.centerX(), keyRect.centerY(), keyRect,
                bgMode, keyColorMode, palette, intensity);

        if (motionMode != GboardKeyEffectsSettings.KEY_MOTION_OFF) {
            float d = ctx.getResources().getDisplayMetrics().density;
            keyView.animate().cancel();
            keyView.setPivotX(keyView.getWidth() * 0.5f);
            keyView.setPivotY(keyView.getHeight() * 0.5f);
            if (motionMode == GboardKeyEffectsSettings.KEY_MOTION_SHRINK) {
                keyView.setScaleX(0.82f);
                keyView.setScaleY(0.82f);
                keyView.animate().scaleX(1f).scaleY(1f).setDuration(220L).setInterpolator(SPRING_OUT).start();
            } else if (motionMode == GboardKeyEffectsSettings.KEY_MOTION_GROW) {
                keyView.setScaleX(1.16f);
                keyView.setScaleY(1.16f);
                keyView.animate().scaleX(1f).scaleY(1f).setDuration(220L).setInterpolator(SPRING_OUT).start();
            } else if (motionMode == GboardKeyEffectsSettings.KEY_MOTION_TILT) {
                keyView.setRotation(Math.random() < 0.5 ? -9f : 9f);
                keyView.animate().rotation(0f).setDuration(240L).setInterpolator(SPRING_OUT).start();
            } else if (motionMode == GboardKeyEffectsSettings.KEY_MOTION_BOUNCE) {
                keyView.setTranslationY(-7f * d);
                keyView.animate().translationY(0f).setDuration(240L).setInterpolator(SPRING_OUT).start();
            }
        }
    }

    private static void styleTabs(Context ctx, TextView[] tabs, int selected, boolean night) {
        for (int i = 0; i < tabs.length; i++) {
            boolean active = (i == selected);
            GradientDrawable bg = new GradientDrawable();
            bg.setCornerRadius(dp(ctx, 999));
            bg.setColor(active ? (night ? 0xFF473C68 : 0xFFE5DCFF) : Color.TRANSPARENT);
            tabs[i].setBackground(bg);
            tabs[i].setTextColor(active
                    ? (night ? Color.WHITE : 0xFF512DA8)
                    : (night ? 0xFFAAB0BC : 0xFF5F6368));
        }
    }

    private static void populateEffectGrid(
            Context ctx, LinearLayout gridHost, int tab, boolean night, Runnable onChanged) {
        gridHost.removeAllViews();
        int[] modes;
        String[] labels;
        int selectedMode;
        if (tab == 0) {
            modes = new int[] {
                    GboardKeyEffectsSettings.EFFECT_OFF,
                    GboardKeyEffectsSettings.EFFECT_WATERCOLOR,
                    GboardKeyEffectsSettings.EFFECT_COLOR_WAVE,
                    GboardKeyEffectsSettings.EFFECT_SPLASH,
                    GboardKeyEffectsSettings.EFFECT_NEON_GLOW,
                    GboardKeyEffectsSettings.EFFECT_SPARKLES
            };
            labels = new String[] {
                    text(ctx, R.string.gboard_patches_key_effects_mode_off),
                    text(ctx, R.string.gboard_patches_key_effects_mode_watercolor),
                    text(ctx, R.string.gboard_patches_key_effects_mode_wave),
                    text(ctx, R.string.gboard_patches_key_effects_mode_splash),
                    text(ctx, R.string.gboard_patches_key_effects_mode_neon),
                    text(ctx, R.string.gboard_patches_key_effects_mode_sparkles)
            };
            selectedMode = GboardKeyEffectsSettings.getEffectMode(ctx);
        } else if (tab == 1) {
            modes = new int[] {
                    GboardKeyEffectsSettings.KEY_COLOR_OFF,
                    GboardKeyEffectsSettings.KEY_COLOR_SOLID,
                    GboardKeyEffectsSettings.KEY_COLOR_GRADIENT,
                    GboardKeyEffectsSettings.KEY_COLOR_BORDER
            };
            labels = new String[] {
                    text(ctx, R.string.gboard_patches_key_effects_mode_off),
                    text(ctx, R.string.gboard_patches_key_effects_keycolor_solid),
                    text(ctx, R.string.gboard_patches_key_effects_keycolor_gradient),
                    text(ctx, R.string.gboard_patches_key_effects_keycolor_border)
            };
            selectedMode = GboardKeyEffectsSettings.getKeyColorMode(ctx);
        } else {
            modes = new int[] {
                    GboardKeyEffectsSettings.KEY_MOTION_OFF,
                    GboardKeyEffectsSettings.KEY_MOTION_SHRINK,
                    GboardKeyEffectsSettings.KEY_MOTION_GROW,
                    GboardKeyEffectsSettings.KEY_MOTION_TILT,
                    GboardKeyEffectsSettings.KEY_MOTION_BOUNCE
            };
            labels = new String[] {
                    text(ctx, R.string.gboard_patches_key_effects_mode_off),
                    text(ctx, R.string.gboard_patches_key_effects_motion_shrink),
                    text(ctx, R.string.gboard_patches_key_effects_motion_grow),
                    text(ctx, R.string.gboard_patches_key_effects_motion_tilt),
                    text(ctx, R.string.gboard_patches_key_effects_motion_bounce)
            };
            selectedMode = GboardKeyEffectsSettings.getKeyMotionMode(ctx);
        }

        int[] paletteColors = GboardKeyEffectsSettings.resolvePaletteColors(
                ctx, GboardKeyEffectsSettings.getEffectPalette(ctx));

        int cols = 3;
        LinearLayout row = null;
        for (int i = 0; i < modes.length; i++) {
            if (i % cols == 0) {
                row = new LinearLayout(ctx);
                row.setOrientation(LinearLayout.HORIZONTAL);
                LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                rlp.bottomMargin = dp(ctx, 10);
                gridHost.addView(row, rlp);
            }
            final int modeVal = modes[i];
            boolean isSelected = (modeVal == selectedMode);

            LinearLayout cell = new LinearLayout(ctx);
            cell.setOrientation(LinearLayout.VERTICAL);
            cell.setGravity(Gravity.CENTER_HORIZONTAL);
            LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            clp.setMargins(dp(ctx, 4), 0, dp(ctx, 4), 0);

            EffectTileView tile = new EffectTileView(ctx, tab, modeVal, isSelected, paletteColors, night);
            tile.setOnClickListener(v -> {
                if (tab == 0) {
                    GboardKeyEffectsSettings.writeEffectMode(ctx, modeVal);
                } else if (tab == 1) {
                    GboardKeyEffectsSettings.writeKeyColorMode(ctx, modeVal);
                } else {
                    GboardKeyEffectsSettings.writeKeyMotionMode(ctx, modeVal);
                }
                if (!GboardKeyEffectsSettings.isEffectsMasterEnabled(ctx) && modeVal != 0) {
                    GboardKeyEffectsSettings.writeEffectsMasterEnabled(ctx, true);
                }
                populateEffectGrid(ctx, gridHost, tab, night, onChanged);
                onChanged.run();
            });
            cell.addView(tile, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, dp(ctx, 84)));

            TextView caption = new TextView(ctx);
            caption.setText(labels[i]);
            caption.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
            caption.setTextColor(isSelected
                    ? (night ? 0xFFD0BCFF : 0xFF512DA8)
                    : (night ? 0xFFBDC1C6 : 0xFF5F6368));
            caption.setGravity(Gravity.CENTER);
            caption.setMaxLines(2);
            LinearLayout.LayoutParams capLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            capLp.topMargin = dp(ctx, 4);
            cell.addView(caption, capLp);

            row.addView(cell, clp);
        }
        // Pad incomplete final row so tiles keep uniform width
        if (row != null) {
            int rem = modes.length % cols;
            if (rem != 0) {
                for (int j = rem; j < cols; j++) {
                    View spacer = new View(ctx);
                    LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(0, dp(ctx, 1), 1f);
                    slp.setMargins(dp(ctx, 4), 0, dp(ctx, 4), 0);
                    row.addView(spacer, slp);
                }
            }
        }
    }

    private static void populatePaletteGrid(
            Context ctx, LinearLayout host, boolean night, Runnable onChanged) {
        host.removeAllViews();
        int selected = GboardKeyEffectsSettings.getEffectPalette(ctx);
        int total = 10; // 0=Rainbow, 1..8=Presets, 9=Custom 4 circles
        LinearLayout row = null;
        for (int i = 0; i < total; i++) {
            if (i % 2 == 0) {
                row = new LinearLayout(ctx);
                row.setOrientation(LinearLayout.HORIZONTAL);
                LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                rlp.bottomMargin = dp(ctx, 8);
                host.addView(row, rlp);
            }
            final int palIdx = i;
            boolean isCustom = (palIdx == GboardKeyEffectsSettings.PALETTE_CUSTOM);
            boolean isRainbow = (palIdx == GboardKeyEffectsSettings.PALETTE_RAINBOW);
            int[] colors = GboardKeyEffectsSettings.resolvePaletteColors(ctx, palIdx);
            PaletteRowView pv = new PaletteRowView(
                    ctx, colors, isRainbow, isCustom, palIdx == selected, night);
            pv.setOnClickListener(v -> {
                if (isCustom) {
                    showVisualFourColorPickerDialog(ctx, night, onChanged);
                } else {
                    GboardKeyEffectsSettings.writeEffectPalette(ctx, palIdx);
                    onChanged.run();
                }
            });
            LinearLayout.LayoutParams plp = new LinearLayout.LayoutParams(0, dp(ctx, 50), 1f);
            plp.setMargins(dp(ctx, 4), 0, dp(ctx, 4), 0);
            row.addView(pv, plp);
        }
    }

    /** Visual 4-color HSV picker dialog (zero HEX typing!) matching Keys Cafe's custom picker. */
    private static void showVisualFourColorPickerDialog(
            Context ctx, boolean night, Runnable onSaved) {
        int[] current = GboardKeyEffectsSettings.parseCustomColors(
                GboardKeyEffectsSettings.getCustomColorsRaw(ctx));
        int[] working = current.clone();
        final int[] activeSlot = new int[] {0};
        final float[] hsv = new float[3];
        Color.colorToHSV(working[0], hsv);

        LinearLayout layout = new LinearLayout(ctx);
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setPadding(dp(ctx, 20), dp(ctx, 16), dp(ctx, 20), dp(ctx, 8));

        // 4 clickable color circles at top
        LinearLayout circlesRow = new LinearLayout(ctx);
        circlesRow.setOrientation(LinearLayout.HORIZONTAL);
        circlesRow.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams crLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        crLp.bottomMargin = dp(ctx, 18);

        View[] slotViews = new View[4];
        SeekBar hueBar = new SeekBar(ctx);
        SeekBar satBar = new SeekBar(ctx);
        SeekBar valBar = new SeekBar(ctx);
        hueBar.setMax(360);
        satBar.setMax(100);
        valBar.setMax(100);

        Runnable refreshCircles = () -> {
            for (int i = 0; i < 4; i++) {
                GradientDrawable gd = new GradientDrawable();
                gd.setShape(GradientDrawable.OVAL);
                gd.setColor(working[i]);
                if (i == activeSlot[0]) {
                    gd.setStroke(dp(ctx, 3), night ? Color.WHITE : 0xFF1F2229);
                } else {
                    gd.setStroke(dp(ctx, 1), 0x44888888);
                }
                slotViews[i].setBackground(gd);
            }
        };

        Runnable loadSlotIntoBars = () -> {
            Color.colorToHSV(working[activeSlot[0]], hsv);
            hueBar.setProgress(Math.round(hsv[0]));
            satBar.setProgress(Math.round(hsv[1] * 100f));
            valBar.setProgress(Math.round(hsv[2] * 100f));
            refreshCircles.run();
        };

        for (int i = 0; i < 4; i++) {
            final int slot = i;
            View circle = new View(ctx);
            LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(dp(ctx, 46), dp(ctx, 46));
            slp.setMargins(dp(ctx, 8), 0, dp(ctx, 8), 0);
            circle.setOnClickListener(v -> {
                activeSlot[0] = slot;
                loadSlotIntoBars.run();
            });
            circlesRow.addView(circle, slp);
            slotViews[i] = circle;
        }
        layout.addView(circlesRow, crLp);

        // Rainbow Hue bar track
        GradientDrawable rainbowTrack = new GradientDrawable(
                GradientDrawable.Orientation.LEFT_RIGHT,
                new int[] {0xFFFF0000, 0xFFFFFF00, 0xFF00FF00, 0xFF00FFFF, 0xFF0000FF, 0xFFFF00FF, 0xFFFF0000});
        rainbowTrack.setCornerRadius(dp(ctx, 8));
        hueBar.setBackground(rainbowTrack);
        hueBar.setPadding(dp(ctx, 10), dp(ctx, 8), dp(ctx, 10), dp(ctx, 8));

        SeekBar.OnSeekBarChangeListener listener = new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                if (!fromUser) return;
                hsv[0] = hueBar.getProgress();
                hsv[1] = satBar.getProgress() / 100f;
                hsv[2] = valBar.getProgress() / 100f;
                working[activeSlot[0]] = Color.HSVToColor(hsv);
                refreshCircles.run();
            }
            @Override public void onStartTrackingTouch(SeekBar seekBar) {}
            @Override public void onStopTrackingTouch(SeekBar seekBar) {}
        };
        hueBar.setOnSeekBarChangeListener(listener);
        satBar.setOnSeekBarChangeListener(listener);
        valBar.setOnSeekBarChangeListener(listener);

        addLabeledBar(ctx, layout, text(ctx, R.string.gboard_patches_key_effects_picker_hue), hueBar, night);
        addLabeledBar(ctx, layout, text(ctx, R.string.gboard_patches_key_effects_picker_sat), satBar, night);
        addLabeledBar(ctx, layout, text(ctx, R.string.gboard_patches_key_effects_picker_val), valBar, night);
        loadSlotIntoBars.run();

        new AlertDialog.Builder(ctx)
                .setTitle(text(ctx, R.string.gboard_patches_key_effects_palette_custom))
                .setView(layout)
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(android.R.string.ok, (d, w) -> {
                    GboardKeyEffectsSettings.writeCustomColors(ctx, working);
                    GboardKeyEffectsSettings.writeEffectPalette(
                            ctx, GboardKeyEffectsSettings.PALETTE_CUSTOM);
                    onSaved.run();
                })
                .show();
    }

    private static void addLabeledBar(
            Context ctx, LinearLayout parent, String label, SeekBar bar, boolean night) {
        TextView tv = new TextView(ctx);
        tv.setText(label);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        tv.setTextColor(night ? 0xFFBDC1C6 : 0xFF5F6368);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        tlp.topMargin = dp(ctx, 8);
        tlp.bottomMargin = dp(ctx, 4);
        parent.addView(tv, tlp);
        parent.addView(bar, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
    }

    /** Custom-drawn miniature Keys Cafe effect preview tile (key 'A' + exact effect illustration). */
    private static final class EffectTileView extends View {
        private final int tab;
        private final int mode;
        private final boolean selected;
        private final int[] colors;
        private final boolean night;
        private final float d;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

        EffectTileView(Context ctx, int tab, int mode, boolean selected, int[] colors, boolean night) {
            super(ctx);
            this.tab = tab;
            this.mode = mode;
            this.selected = selected;
            this.colors = colors;
            this.night = night;
            this.d = ctx.getResources().getDisplayMetrics().density;
            textPaint.setTextAlign(Paint.Align.CENTER);
            textPaint.setTypeface(Typeface.DEFAULT_BOLD);
        }

        @Override
        protected void onDraw(Canvas canvas) {
            float w = getWidth();
            float h = getHeight();
            if (w <= 0 || h <= 0) return;

            float pad = 4f * d;
            RectF card = new RectF(pad, pad, w - pad, h - pad);
            float cardR = 14f * d;

            // Card background
            paint.setShader(null);
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(night ? 0xFF23262E : 0xFFF3F5F9);
            canvas.drawRoundRect(card, cardR, cardR, paint);

            float cx = card.centerX();
            float cy = card.centerY();
            int c1 = colors[0];
            int c2 = colors[1 % colors.length];
            int c3 = colors[2 % colors.length];

            // Clip inside card for background effects
            int save = canvas.save();
            canvas.clipRect(card);

            if (tab == 0 && mode != 0) {
                if (mode == GboardKeyEffectsSettings.EFFECT_WATERCOLOR) {
                    paint.setShader(new RadialGradient(cx - 10 * d, cy - 8 * d, 32 * d,
                            withAlpha(c1, 175), withAlpha(c1, 0), Shader.TileMode.CLAMP));
                    canvas.drawCircle(cx - 10 * d, cy - 8 * d, 32 * d, paint);
                    paint.setShader(new RadialGradient(cx + 12 * d, cy + 8 * d, 30 * d,
                            withAlpha(c2, 165), withAlpha(c2, 0), Shader.TileMode.CLAMP));
                    canvas.drawCircle(cx + 12 * d, cy + 8 * d, 30 * d, paint);
                    paint.setShader(null);
                } else if (mode == GboardKeyEffectsSettings.EFFECT_COLOR_WAVE) {
                    paint.setStyle(Paint.Style.STROKE);
                    paint.setStrokeWidth(2.5f * d);
                    paint.setColor(withAlpha(c1, 195));
                    canvas.drawCircle(cx, cy, 26 * d, paint);
                    paint.setColor(withAlpha(c2, 160));
                    canvas.drawCircle(cx, cy, 34 * d, paint);
                    paint.setStyle(Paint.Style.FILL);
                } else if (mode == GboardKeyEffectsSettings.EFFECT_SPLASH) {
                    paint.setColor(withAlpha(c1, 200));
                    canvas.drawCircle(cx - 22 * d, cy - 18 * d, 6 * d, paint);
                    canvas.drawCircle(cx + 24 * d, cy - 14 * d, 4.5f * d, paint);
                    paint.setColor(withAlpha(c2, 200));
                    canvas.drawCircle(cx + 20 * d, cy + 20 * d, 6.5f * d, paint);
                    paint.setColor(withAlpha(c3, 200));
                    canvas.drawCircle(cx - 20 * d, cy + 16 * d, 5 * d, paint);
                } else if (mode == GboardKeyEffectsSettings.EFFECT_NEON_GLOW) {
                    paint.setStyle(Paint.Style.STROKE);
                    paint.setStrokeWidth(3.5f * d);
                    paint.setColor(c1);
                    canvas.drawCircle(cx, cy, 28 * d, paint);
                    paint.setStrokeWidth(1.5f * d);
                    paint.setColor(Color.WHITE);
                    canvas.drawCircle(cx, cy, 23 * d, paint);
                    paint.setStyle(Paint.Style.FILL);
                } else if (mode == GboardKeyEffectsSettings.EFFECT_SPARKLES) {
                    float[][] pts = {{-24, -18}, {22, -20}, {26, 4}, {-25, 14}, {14, 24}, {-8, -26}};
                    for (int i = 0; i < pts.length; i++) {
                        paint.setColor(colors[i % colors.length]);
                        canvas.drawCircle(cx + pts[i][0] * d, cy + pts[i][1] * d,
                                (i % 2 == 0 ? 3.2f : 2.2f) * d, paint);
                    }
                }
            }

            // Miniature keycap 'A'
            float kw = 36f * d;
            float kh = 38f * d;
            float rot = 0f;
            float dy = 0f;
            if (tab == 2) {
                if (mode == GboardKeyEffectsSettings.KEY_MOTION_SHRINK) {
                    kw = 27f * d; kh = 29f * d;
                } else if (mode == GboardKeyEffectsSettings.KEY_MOTION_GROW) {
                    kw = 46f * d; kh = 48f * d;
                } else if (mode == GboardKeyEffectsSettings.KEY_MOTION_TILT) {
                    rot = -14f;
                } else if (mode == GboardKeyEffectsSettings.KEY_MOTION_BOUNCE) {
                    dy = -8f * d;
                }
            }

            canvas.save();
            canvas.translate(cx, cy + dy);
            canvas.rotate(rot);
            RectF keyRect = new RectF(-kw * 0.5f, -kh * 0.5f, kw * 0.5f, kh * 0.5f);
            float kr = 7f * d;

            paint.setStyle(Paint.Style.FILL);
            paint.setShader(null);
            if (tab == 1 && mode == GboardKeyEffectsSettings.KEY_COLOR_SOLID) {
                paint.setColor(withAlpha(c1, 195));
            } else if (tab == 1 && mode == GboardKeyEffectsSettings.KEY_COLOR_GRADIENT) {
                paint.setShader(new LinearGradient(
                        keyRect.left, keyRect.top, keyRect.right, keyRect.bottom,
                        withAlpha(c1, 210), withAlpha(c2, 210), Shader.TileMode.CLAMP));
            } else {
                paint.setColor(night ? 0xFF363B47 : 0xFFFFFFFF);
            }
            canvas.drawRoundRect(keyRect, kr, kr, paint);
            paint.setShader(null);

            if (tab == 1 && mode == GboardKeyEffectsSettings.KEY_COLOR_BORDER) {
                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeWidth(2.4f * d);
                paint.setColor(c1);
                canvas.drawRoundRect(keyRect, kr, kr, paint);
                paint.setStyle(Paint.Style.FILL);
            }

            textPaint.setTextSize(mode == GboardKeyEffectsSettings.KEY_MOTION_SHRINK ? 12f * d : 15f * d);
            textPaint.setColor(mode == 0
                    ? (night ? 0xFF7D8494 : 0xFF9AA0A6)
                    : (night ? Color.WHITE : 0xFF1F2229));
            Paint.FontMetrics fm = textPaint.getFontMetrics();
            float ty = -(fm.ascent + fm.descent) * 0.5f;
            canvas.drawText(mode == 0 ? "\u2715" : "A", 0f, ty, textPaint);
            canvas.restore();
            canvas.restoreToCount(save);

            // Selection border + purple checkmark badge (1-в-1 like Keys Cafe!)
            if (selected) {
                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeWidth(2.2f * d);
                paint.setColor(ACCENT_PURPLE);
                canvas.drawRoundRect(card, cardR, cardR, paint);

                float br = 9f * d;
                float bx = card.right - 2f * d;
                float by = card.top + 2f * d;
                paint.setStyle(Paint.Style.FILL);
                paint.setColor(ACCENT_PURPLE);
                canvas.drawCircle(bx, by, br, paint);
                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeWidth(2f * d);
                paint.setColor(Color.WHITE);
                paint.setStrokeCap(Paint.Cap.ROUND);
                canvas.drawLine(bx - 3.5f * d, by + 0.2f * d, bx - 0.8f * d, by + 3f * d, paint);
                canvas.drawLine(bx - 0.8f * d, by + 3f * d, bx + 4f * d, by - 2.6f * d, paint);
            }
        }
    }

    /** Custom-drawn 4-overlapping-circle palette card (1-в-1 like Keys Cafe Select color!). */
    private static final class PaletteRowView extends View {
        private final int[] colors;
        private final boolean rainbow;
        private final boolean custom;
        private final boolean selected;
        private final boolean night;
        private final float d;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

        PaletteRowView(Context ctx, int[] colors, boolean rainbow, boolean custom,
                boolean selected, boolean night) {
            super(ctx);
            this.colors = colors;
            this.rainbow = rainbow;
            this.custom = custom;
            this.selected = selected;
            this.night = night;
            this.d = ctx.getResources().getDisplayMetrics().density;
            textPaint.setTextAlign(Paint.Align.CENTER);
            textPaint.setTextSize(13f * d);
        }

        @Override
        protected void onDraw(Canvas canvas) {
            float w = getWidth();
            float h = getHeight();
            if (w <= 0 || h <= 0) return;

            RectF card = new RectF(2 * d, 2 * d, w - 2 * d, h - 2 * d);
            paint.setShader(null);
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(night ? 0xFF23262E : 0xFFF3F5F9);
            canvas.drawRoundRect(card, 14 * d, 14 * d, paint);

            float r = 13.5f * d;
            float step = 18f * d;
            float totalW = r * 2f + step * 3f;
            float startX = card.centerX() - totalW * 0.5f + r;
            float cy = card.centerY();

            for (int i = 0; i < 4; i++) {
                float cx = startX + i * step;
                if (custom) {
                    paint.setStyle(Paint.Style.FILL);
                    paint.setColor(withAlpha(colors[i % colors.length], 170));
                    canvas.drawCircle(cx, cy, r - 1f * d, paint);
                    paint.setStyle(Paint.Style.STROKE);
                    paint.setStrokeWidth(1.5f * d);
                    paint.setPathEffect(new DashPathEffect(new float[] {3.5f * d, 2.5f * d}, 0f));
                    paint.setColor(night ? 0xFFDADCE0 : 0xFF44474E);
                    canvas.drawCircle(cx, cy, r, paint);
                    paint.setPathEffect(null);
                    if (i == 3) {
                        textPaint.setColor(Color.WHITE);
                        Paint.FontMetrics fm = textPaint.getFontMetrics();
                        canvas.drawText("\u270E", cx, cy - (fm.ascent + fm.descent) * 0.5f, textPaint);
                    }
                } else if (rainbow) {
                    paint.setStyle(Paint.Style.FILL);
                    paint.setShader(new SweepGradient(cx, cy,
                            new int[] {0xFFFF4081, 0xFFFFEA00, 0xFF00E676, 0xFF00B0FF, 0xFFE040FB, 0xFFFF4081},
                            null));
                    canvas.drawCircle(cx, cy, r, paint);
                    paint.setShader(null);
                } else {
                    paint.setStyle(Paint.Style.FILL);
                    paint.setColor(colors[i % colors.length]);
                    canvas.drawCircle(cx, cy, r, paint);
                }
            }

            if (selected) {
                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeWidth(2.2f * d);
                paint.setColor(ACCENT_PURPLE);
                canvas.drawRoundRect(card, 14 * d, 14 * d, paint);
            }
        }
    }

    private static boolean isNightMode(Context ctx) {
        int ui = ctx.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK;
        return ui == Configuration.UI_MODE_NIGHT_YES;
    }

    private static int withAlpha(int color, int alpha) {
        return (color & 0x00FFFFFF) | (Math.max(0, Math.min(255, alpha)) << 24);
    }

    private static int dp(Context context, float value) {
        return Math.round(TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP, value, context.getResources().getDisplayMetrics()));
    }

    private static String text(Context ctx, int resId) {
        return GboardSettingsText.get(ctx, resId);
    }
}
