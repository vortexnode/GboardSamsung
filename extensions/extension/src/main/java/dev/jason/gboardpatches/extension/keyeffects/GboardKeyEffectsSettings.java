package dev.jason.gboardpatches.extension.keyeffects;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Color;

import dev.jason.gboardpatches.extension.settings.GboardPatchesSettings;

/**
 * Persistent settings for Keys Cafe-style 3-layer Key Press Effects
 * (Keyboard effect + Key color + Key motion + 4-color palettes + custom 4 colors)
 * and Standalone Custom Key Sounds (master toggle, volume slider, imported .zip pack).
 */
public final class GboardKeyEffectsSettings {
    // Visual effects (3 independent layers, matching Keys Cafe)
    public static final String PREF_EFFECT_MODE = "pref_key_effects_mode";
    public static final String PREF_KEY_COLOR_MODE = "pref_key_effects_key_color_mode";
    public static final String PREF_KEY_MOTION_MODE = "pref_key_effects_key_motion_mode";
    public static final String PREF_EFFECT_PALETTE = "pref_key_effects_palette";
    public static final String PREF_CUSTOM_COLORS = "pref_key_effects_custom_colors";
    public static final String PREF_EFFECT_INTENSITY = "pref_key_effects_intensity";

    // Standalone Custom Key Sounds
    public static final String PREF_CUSTOM_SOUND_ENABLED = "pref_custom_key_sounds_enabled";
    public static final String PREF_CUSTOM_SOUND_PACK = "pref_custom_key_sounds_pack_name";
    public static final String PREF_CUSTOM_SOUND_VOLUME = "pref_custom_key_sounds_volume";
    public static final String PREF_SAVED_STOCK_SOUND = "pref_custom_key_sounds_saved_stock";

    // Layer 1: Keyboard background effect
    public static final int EFFECT_OFF = 0;
    public static final int EFFECT_WATERCOLOR = 1;
    public static final int EFFECT_COLOR_WAVE = 2;
    public static final int EFFECT_SPLASH = 3;
    public static final int EFFECT_NEON_GLOW = 4;
    public static final int EFFECT_SPARKLES = 5;

    // Layer 2: Pressed keycap color highlight
    public static final int KEY_COLOR_OFF = 0;
    public static final int KEY_COLOR_SOLID = 1;
    public static final int KEY_COLOR_GRADIENT = 2;
    public static final int KEY_COLOR_BORDER = 3;

    // Layer 3: Pressed keycap motion
    public static final int KEY_MOTION_OFF = 0;
    public static final int KEY_MOTION_SHRINK = 1;
    public static final int KEY_MOTION_GROW = 2;
    public static final int KEY_MOTION_TILT = 3;
    public static final int KEY_MOTION_BOUNCE = 4;

    // 4-color palettes (matching Keys Cafe's Select color dialog + Custom 4 colors)
    public static final int PALETTE_RAINBOW = 0;
    public static final int PALETTE_MINT_SKY = 1;
    public static final int PALETTE_PASTEL_POP = 2;
    public static final int PALETTE_OCEAN_TEAL = 3;
    public static final int PALETTE_PEACH_SKY = 4;
    public static final int PALETTE_SPRING = 5;
    public static final int PALETTE_SUNSET_BERRY = 6;
    public static final int PALETTE_NEON_VIOLET = 7;
    public static final int PALETTE_EMERALD_ICE = 8;
    public static final int PALETTE_CUSTOM = 9;

    public static final int DEFAULT_EFFECT_MODE = EFFECT_OFF;
    public static final int DEFAULT_KEY_COLOR_MODE = KEY_COLOR_OFF;
    public static final int DEFAULT_KEY_MOTION_MODE = KEY_MOTION_OFF;
    public static final int DEFAULT_EFFECT_PALETTE = PALETTE_RAINBOW;
    public static final int DEFAULT_EFFECT_INTENSITY = 80;
    public static final String DEFAULT_CUSTOM_COLORS = "#FF5252,#FFB74D,#40C4FF,#E040FB";

    public static final boolean DEFAULT_CUSTOM_SOUND_ENABLED = false;
    public static final int DEFAULT_CUSTOM_SOUND_VOLUME = 75;

    private static final int[][] PRESET_PALETTES = {
            // 0: Rainbow (handled dynamically via HSV, fallback 4 vivid colors)
            {0xFFFF5252, 0xFFFFD740, 0xFF69F0AE, 0xFF40C4FF},
            // 1: Mint & Sky
            {0xFF7BC8F6, 0xFF8BE0E0, 0xFFA2E6C1, 0xFFCDECA8},
            // 2: Pastel Pop
            {0xFFA4D8EC, 0xFFF3A6C8, 0xFF8FD6B4, 0xFFFFCA4B},
            // 3: Ocean & Teal
            {0xFF3E63DD, 0xFF4E80EE, 0xFF00C2D1, 0xFF3CE0B0},
            // 4: Peach & Sky
            {0xFF82C4F8, 0xFFFCD09E, 0xFFF9B596, 0xFFF48C82},
            // 5: Spring
            {0xFF9EE4B5, 0xFFC9ECAD, 0xFFF5E6A3, 0xFFF5B7B8},
            // 6: Sunset & Berry
            {0xFF1F9A95, 0xFFFFD54F, 0xFFFF6D3B, 0xFFB81D6F},
            // 7: Neon Violet
            {0xFF8E24AA, 0xFFE040FB, 0xFFFFB74D, 0xFFFFE0B2},
            // 8: Emerald & Ice
            {0xFF3CA38B, 0xFF34C4A8, 0xFF66C9DF, 0xFFC5F0FF},
    };

    private GboardKeyEffectsSettings() {
    }

    public static int getEffectMode(Context context) {
        return clamp(readInt(context, PREF_EFFECT_MODE, DEFAULT_EFFECT_MODE),
                EFFECT_OFF, EFFECT_SPARKLES);
    }

    public static boolean writeEffectMode(Context context, int mode) {
        return writeInt(context, PREF_EFFECT_MODE, clamp(mode, EFFECT_OFF, EFFECT_SPARKLES));
    }

    public static int getKeyColorMode(Context context) {
        return clamp(readInt(context, PREF_KEY_COLOR_MODE, DEFAULT_KEY_COLOR_MODE),
                KEY_COLOR_OFF, KEY_COLOR_BORDER);
    }

    public static boolean writeKeyColorMode(Context context, int mode) {
        return writeInt(context, PREF_KEY_COLOR_MODE, clamp(mode, KEY_COLOR_OFF, KEY_COLOR_BORDER));
    }

    public static int getKeyMotionMode(Context context) {
        return clamp(readInt(context, PREF_KEY_MOTION_MODE, DEFAULT_KEY_MOTION_MODE),
                KEY_MOTION_OFF, KEY_MOTION_BOUNCE);
    }

    public static boolean writeKeyMotionMode(Context context, int mode) {
        return writeInt(context, PREF_KEY_MOTION_MODE, clamp(mode, KEY_MOTION_OFF, KEY_MOTION_BOUNCE));
    }

    public static int getEffectPalette(Context context) {
        return clamp(readInt(context, PREF_EFFECT_PALETTE, DEFAULT_EFFECT_PALETTE),
                PALETTE_RAINBOW, PALETTE_CUSTOM);
    }

    public static boolean writeEffectPalette(Context context, int palette) {
        return writeInt(context, PREF_EFFECT_PALETTE,
                clamp(palette, PALETTE_RAINBOW, PALETTE_CUSTOM));
    }

    public static int getEffectIntensity(Context context) {
        return clamp(readInt(context, PREF_EFFECT_INTENSITY, DEFAULT_EFFECT_INTENSITY), 20, 100);
    }

    public static boolean writeEffectIntensity(Context context, int intensity) {
        return writeInt(context, PREF_EFFECT_INTENSITY, clamp(intensity, 20, 100));
    }

    public static String getCustomColorsRaw(Context context) {
        String raw = readString(context, PREF_CUSTOM_COLORS, DEFAULT_CUSTOM_COLORS);
        return (raw == null || raw.trim().isEmpty()) ? DEFAULT_CUSTOM_COLORS : raw.trim();
    }

    public static boolean writeCustomColorsRaw(Context context, String csv) {
        if (csv == null || csv.trim().isEmpty()) {
            return writeString(context, PREF_CUSTOM_COLORS, DEFAULT_CUSTOM_COLORS);
        }
        return writeString(context, PREF_CUSTOM_COLORS, csv.trim());
    }

    public static int[] resolvePaletteColors(Context context, int palette) {
        if (palette == PALETTE_CUSTOM) {
            return parseCustomColors(getCustomColorsRaw(context));
        }
        if (palette >= 0 && palette < PRESET_PALETTES.length) {
            return PRESET_PALETTES[palette];
        }
        return PRESET_PALETTES[0];
    }

    public static int[] parseCustomColors(String csv) {
        int[] defaults = new int[] {0xFFFF5252, 0xFFFFB74D, 0xFF40C4FF, 0xFFE040FB};
        if (csv == null || csv.trim().isEmpty()) {
            return defaults;
        }
        String[] parts = csv.split("[,;\\s]+");
        int[] out = new int[4];
        for (int i = 0; i < 4; i++) {
            out[i] = defaults[i];
            if (i < parts.length) {
                String token = parts[i].trim();
                if (!token.isEmpty()) {
                    if (!token.startsWith("#")) {
                        token = "#" + token;
                    }
                    try {
                        out[i] = Color.parseColor(token);
                    } catch (Throwable ignored) {
                    }
                }
            }
        }
        return out;
    }

    public static boolean isCustomSoundEnabled(Context context) {
        return readBoolean(context, PREF_CUSTOM_SOUND_ENABLED, DEFAULT_CUSTOM_SOUND_ENABLED);
    }

    /**
     * Enables/disables custom key sounds and automatically toggles Gboard's stock
     * "sound_on_keypress" off when custom sounds are enabled (preventing double clicks),
     * restoring the user's previous stock preference when turned back off.
     */
    public static boolean writeCustomSoundEnabled(Context context, boolean enabled) {
        boolean ok = writeBoolean(context, PREF_CUSTOM_SOUND_ENABLED, enabled);
        syncStockGboardSound(context, enabled);
        return ok;
    }

    private static void syncStockGboardSound(Context context, boolean customEnabled) {
        if (context == null) {
            return;
        }
        try {
            String pkg = context.getPackageName();
            if (pkg == null || pkg.isEmpty()) {
                return;
            }
            SharedPreferences stock = GboardPatchesSettings.openPreferences(
                    context, pkg + "_preferences");
            if (stock == null) {
                return;
            }
            if (customEnabled) {
                boolean wasStockOn = stock.getBoolean("sound_on_keypress", false);
                writeBoolean(context, PREF_SAVED_STOCK_SOUND, wasStockOn);
                stock.edit().putBoolean("sound_on_keypress", false).commit();
            } else {
                boolean restore = readBoolean(context, PREF_SAVED_STOCK_SOUND, false);
                if (restore) {
                    stock.edit().putBoolean("sound_on_keypress", true).commit();
                }
            }
        } catch (Throwable ignored) {
        }
    }

    public static String getActiveSoundPack(Context context) {
        String pack = readString(context, PREF_CUSTOM_SOUND_PACK, "");
        return pack == null ? "" : pack.trim();
    }

    public static boolean writeActiveSoundPack(Context context, String packName) {
        return writeString(context, PREF_CUSTOM_SOUND_PACK, packName == null ? "" : packName.trim());
    }

    public static int getCustomSoundVolume(Context context) {
        return clamp(readInt(context, PREF_CUSTOM_SOUND_VOLUME, DEFAULT_CUSTOM_SOUND_VOLUME),
                10, 100);
    }

    public static boolean writeCustomSoundVolume(Context context, int volume) {
        return writeInt(context, PREF_CUSTOM_SOUND_VOLUME, clamp(volume, 10, 100));
    }

    private static int readInt(Context context, String key, int def) {
        return GboardPatchesSettings.readRuntimeSetting(
                context,
                prefs -> {
                    Object raw = prefs.getAll().get(key);
                    if (raw instanceof Integer i) return i;
                    if (raw instanceof Number n) return n.intValue();
                    if (raw instanceof String s) {
                        try { return Integer.parseInt(s); } catch (NumberFormatException ignored) {}
                    }
                    return def;
                },
                def);
    }

    private static boolean readBoolean(Context context, String key, boolean def) {
        return GboardPatchesSettings.readRuntimeSetting(
                context,
                prefs -> {
                    Object raw = prefs.getAll().get(key);
                    if (raw instanceof Boolean b) return b;
                    if (raw instanceof String s) {
                        if ("true".equalsIgnoreCase(s)) return true;
                        if ("false".equalsIgnoreCase(s)) return false;
                    }
                    return def;
                },
                def);
    }

    private static String readString(Context context, String key, String def) {
        return GboardPatchesSettings.readRuntimeSetting(
                context,
                prefs -> {
                    Object raw = prefs.getAll().get(key);
                    return raw instanceof String s ? s : def;
                },
                def);
    }

    private static boolean writeInt(Context context, String key, int value) {
        SharedPreferences prefs = GboardPatchesSettings.openPreferences(
                context, GboardPatchesSettings.PREF_FILE);
        return prefs != null && prefs.edit().putInt(key, value).commit();
    }

    private static boolean writeBoolean(Context context, String key, boolean value) {
        SharedPreferences prefs = GboardPatchesSettings.openPreferences(
                context, GboardPatchesSettings.PREF_FILE);
        return prefs != null && prefs.edit().putBoolean(key, value).commit();
    }

    private static boolean writeString(Context context, String key, String value) {
        SharedPreferences prefs = GboardPatchesSettings.openPreferences(
                context, GboardPatchesSettings.PREF_FILE);
        return prefs != null && prefs.edit().putString(key, value).commit();
    }

    private static int clamp(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }
}
