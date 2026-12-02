package dev.jason.gboardpatches.extension.keyeffects;

import android.content.Context;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import dev.jason.gboardpatches.extension.R;
import dev.jason.gboardpatches.extension.settings.GboardNewSettingsHighlight;
import dev.jason.gboardpatches.extension.settings.GboardPatchesIcons;
import dev.jason.gboardpatches.extension.settings.GboardPatchesSettingsContract;
import dev.jason.gboardpatches.extension.settings.GboardSettingsText;

/**
 * Keyboard Layout screen for Keys Cafe-style 3-layer Key Press Effects:
 * - Keyboard background effect (Watercolor, Color Wave, Splash, Neon, Sparkles)
 * - Pressed key color highlight (Solid fill, Gradient, Glowing border)
 * - Pressed key motion (Shrink, Grow, Tilt, Bounce)
 * - 4-color preset palettes + Custom 4-color profile + Intensity slider
 */
public final class GboardKeyEffectsSettingsFeature
        implements GboardPatchesSettingsContract.Feature {

    private final Context context;

    public GboardKeyEffectsSettingsFeature(Context context) {
        this.context = context;
    }

    @Override
    public String getEntryTitle() {
        return text(context, R.string.gboard_patches_key_effects_title);
    }

    @Override
    public String getEntrySummary() {
        return text(context, R.string.gboard_patches_key_effects_summary);
    }

    @Override
    public int getEntryIcon() {
        return GboardPatchesIcons.SPARKLE;
    }

    @Override
    public String getEntryTone() {
        return "purple";
    }

    @Override
    public GboardPatchesSettingsContract.Screen buildScreen(
            GboardPatchesSettingsContract.FeatureHost host) {
        Context ctx = host.getContext();
        GboardNewSettingsHighlight.markItemViewed(ctx, GboardNewSettingsHighlight.ITEM_KEY_EFFECTS);

        int bgMode = GboardKeyEffectsSettings.getEffectMode(ctx);
        int keyColorMode = GboardKeyEffectsSettings.getKeyColorMode(ctx);
        int keyMotionMode = GboardKeyEffectsSettings.getKeyMotionMode(ctx);
        int palette = GboardKeyEffectsSettings.getEffectPalette(ctx);
        int intensity = GboardKeyEffectsSettings.getEffectIntensity(ctx);

        String[] bgLabels = new String[] {
                text(ctx, R.string.gboard_patches_key_effects_mode_off),
                text(ctx, R.string.gboard_patches_key_effects_mode_watercolor),
                text(ctx, R.string.gboard_patches_key_effects_mode_wave),
                text(ctx, R.string.gboard_patches_key_effects_mode_splash),
                text(ctx, R.string.gboard_patches_key_effects_mode_neon),
                text(ctx, R.string.gboard_patches_key_effects_mode_sparkles)
        };
        String[] bgValues = new String[] {"0", "1", "2", "3", "4", "5"};

        String[] keyColorLabels = new String[] {
                text(ctx, R.string.gboard_patches_key_effects_mode_off),
                text(ctx, R.string.gboard_patches_key_effects_keycolor_solid),
                text(ctx, R.string.gboard_patches_key_effects_keycolor_gradient),
                text(ctx, R.string.gboard_patches_key_effects_keycolor_border)
        };
        String[] keyColorValues = new String[] {"0", "1", "2", "3"};

        String[] motionLabels = new String[] {
                text(ctx, R.string.gboard_patches_key_effects_mode_off),
                text(ctx, R.string.gboard_patches_key_effects_motion_shrink),
                text(ctx, R.string.gboard_patches_key_effects_motion_grow),
                text(ctx, R.string.gboard_patches_key_effects_motion_tilt),
                text(ctx, R.string.gboard_patches_key_effects_motion_bounce)
        };
        String[] motionValues = new String[] {"0", "1", "2", "3", "4"};

        String[] paletteLabels = new String[] {
                text(ctx, R.string.gboard_patches_key_effects_palette_rainbow),
                text(ctx, R.string.gboard_patches_key_effects_palette_mint_sky),
                text(ctx, R.string.gboard_patches_key_effects_palette_pastel),
                text(ctx, R.string.gboard_patches_key_effects_palette_ocean),
                text(ctx, R.string.gboard_patches_key_effects_palette_peach),
                text(ctx, R.string.gboard_patches_key_effects_palette_spring),
                text(ctx, R.string.gboard_patches_key_effects_palette_sunset),
                text(ctx, R.string.gboard_patches_key_effects_palette_neon),
                text(ctx, R.string.gboard_patches_key_effects_palette_emerald),
                text(ctx, R.string.gboard_patches_key_effects_palette_custom)
        };
        String[] paletteValues = new String[] {"0", "1", "2", "3", "4", "5", "6", "7", "8", "9"};

        GboardPatchesSettingsContract.ActionRow bgRow = new GboardPatchesSettingsContract.ActionRow(
                text(ctx, R.string.gboard_patches_key_effects_mode_title),
                bgLabels[bgMode],
                true,
                () -> host.submit(h -> h.showChoiceDialog(
                        text(ctx, R.string.gboard_patches_key_effects_mode_title),
                        bgLabels,
                        bgValues,
                        String.valueOf(bgMode),
                        null,
                        null,
                        selected -> {
                            try {
                                GboardKeyEffectsSettings.writeEffectMode(
                                        ctx, Integer.parseInt(selected));
                            } catch (NumberFormatException ignored) {
                            }
                            h.refresh();
                        })));

        GboardPatchesSettingsContract.ActionRow keyColorRow = new GboardPatchesSettingsContract.ActionRow(
                text(ctx, R.string.gboard_patches_key_effects_keycolor_title),
                keyColorLabels[keyColorMode],
                true,
                () -> host.submit(h -> h.showChoiceDialog(
                        text(ctx, R.string.gboard_patches_key_effects_keycolor_title),
                        keyColorLabels,
                        keyColorValues,
                        String.valueOf(keyColorMode),
                        null,
                        null,
                        selected -> {
                            try {
                                GboardKeyEffectsSettings.writeKeyColorMode(
                                        ctx, Integer.parseInt(selected));
                            } catch (NumberFormatException ignored) {
                            }
                            h.refresh();
                        })));

        GboardPatchesSettingsContract.ActionRow motionRow = new GboardPatchesSettingsContract.ActionRow(
                text(ctx, R.string.gboard_patches_key_effects_motion_title),
                motionLabels[keyMotionMode],
                true,
                () -> host.submit(h -> h.showChoiceDialog(
                        text(ctx, R.string.gboard_patches_key_effects_motion_title),
                        motionLabels,
                        motionValues,
                        String.valueOf(keyMotionMode),
                        null,
                        null,
                        selected -> {
                            try {
                                GboardKeyEffectsSettings.writeKeyMotionMode(
                                        ctx, Integer.parseInt(selected));
                            } catch (NumberFormatException ignored) {
                            }
                            h.refresh();
                        })));

        GboardPatchesSettingsContract.ActionRow paletteRow = new GboardPatchesSettingsContract.ActionRow(
                text(ctx, R.string.gboard_patches_key_effects_palette_title),
                paletteLabels[palette],
                true,
                () -> host.submit(h -> h.showChoiceDialog(
                        text(ctx, R.string.gboard_patches_key_effects_palette_title),
                        paletteLabels,
                        paletteValues,
                        String.valueOf(palette),
                        null,
                        null,
                        selected -> {
                            try {
                                GboardKeyEffectsSettings.writeEffectPalette(
                                        ctx, Integer.parseInt(selected));
                            } catch (NumberFormatException ignored) {
                            }
                            h.refresh();
                        })));

        GboardPatchesSettingsContract.ActionRow customColorsRow = new GboardPatchesSettingsContract.ActionRow(
                text(ctx, R.string.gboard_patches_key_effects_custom_colors_title),
                GboardKeyEffectsSettings.getCustomColorsRaw(ctx),
                true,
                () -> host.submit(h -> h.showTextInputDialog(
                        text(ctx, R.string.gboard_patches_key_effects_custom_colors_title),
                        "#FF5252,#FFB74D,#40C4FF,#E040FB",
                        GboardKeyEffectsSettings.getCustomColorsRaw(ctx),
                        value -> {
                            GboardKeyEffectsSettings.writeCustomColorsRaw(ctx, value);
                            GboardKeyEffectsSettings.writeEffectPalette(
                                    ctx, GboardKeyEffectsSettings.PALETTE_CUSTOM);
                            h.refresh();
                        })));

        GboardPatchesSettingsContract.ActionRow intensityRow = new GboardPatchesSettingsContract.ActionRow(
                text(ctx, R.string.gboard_patches_key_effects_intensity_title),
                intensity + "%",
                true,
                () -> host.submit(h -> h.showSliderDialog(
                        text(ctx, R.string.gboard_patches_key_effects_intensity_title),
                        20,
                        100,
                        GboardKeyEffectsSettings.DEFAULT_EFFECT_INTENSITY,
                        intensity,
                        null,
                        value -> {
                            GboardKeyEffectsSettings.writeEffectIntensity(ctx, value);
                            h.refresh();
                        })));

        List<GboardPatchesSettingsContract.Row> colorRows = new ArrayList<>();
        colorRows.add(paletteRow);
        colorRows.add(customColorsRow);
        colorRows.add(intensityRow);

        return new GboardPatchesSettingsContract.Screen(
                text(ctx, R.string.gboard_patches_key_effects_title),
                text(ctx, R.string.gboard_patches_header_badge),
                text(ctx, R.string.gboard_patches_key_effects_title),
                text(ctx, R.string.gboard_patches_key_effects_summary),
                Collections.emptyList(),
                Arrays.asList(
                        new GboardPatchesSettingsContract.Section(
                                text(ctx, R.string.gboard_patches_key_effects_section_visual),
                                Arrays.asList(bgRow, keyColorRow, motionRow)),
                        new GboardPatchesSettingsContract.Section(
                                text(ctx, R.string.gboard_patches_key_effects_palette_title),
                                colorRows)));
    }

    private static String text(Context context, int resId) {
        return GboardSettingsText.get(context, resId);
    }
}
