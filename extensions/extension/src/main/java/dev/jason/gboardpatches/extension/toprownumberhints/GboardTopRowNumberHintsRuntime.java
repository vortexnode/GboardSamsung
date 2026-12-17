package dev.jason.gboardpatches.extension.toprownumberhints;

import android.content.Context;
import android.graphics.Color;
import android.util.Log;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.TextView;

import dev.jason.gboardpatches.extension.longpressquickactions.GboardLongPressQuickActionsReflectionHandles;
import dev.jason.gboardpatches.extension.longpressquickactions.GboardLongPressQuickActionsRuntime;

import java.util.Collections;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Controls visibility of top-row 0..9 digit corner hints on single-letter keys:
 * when enabled, keeps native Gboard digit hints visible (or draws a subtle fallback hint
 * when the key has a 0..9 long-press action without a native hint);
 * when disabled, hides native Gboard digit hints on those letter keys without altering
 * primary letter labels or number-row keys.
 */
public final class GboardTopRowNumberHintsRuntime {
    private static final String TAG = "GboardPatches";
    private static final String LOG_PREFIX = "[gboard-top-row-number-hints] ";
    private static final String HINT_VIEW_TAG = "gboard_patches_top_row_number_hint";
    private static final float HINT_TEXT_SIZE_SP = 10f;
    private static final float HINT_ALPHA = 0.62f;

    private static final AtomicInteger ERROR_LOG_COUNT = new AtomicInteger();
    private static final Set<TextView> HIDDEN_NATIVE_HINTS =
            Collections.synchronizedSet(Collections.newSetFromMap(new WeakHashMap<>()));

    private GboardTopRowNumberHintsRuntime() {
    }

    public static void afterSoftKeyBind(View softKeyView) {
        if (!(softKeyView instanceof ViewGroup group)) {
            return;
        }
        TextView existingHint = findHintView(group);
        try {
            Context context = group.getContext();
            boolean enabled = GboardTopRowNumberHintsSettings.isEnabled(context);

            ClassLoader classLoader = group.getClass().getClassLoader();
            GboardLongPressQuickActionsReflectionHandles handles =
                    GboardLongPressQuickActionsRuntime.reflectionHandles(classLoader);
            Object metadata = handles.extractSoftKeyMetadata(group);
            if (metadata == null) {
                hideHint(existingHint);
                restoreNativeHints(group);
                return;
            }
            String pressText = handles.extractPressText(metadata);
            if (!isSingleLetterKey(pressText)) {
                hideHint(existingHint);
                restoreNativeHints(group);
                return;
            }
            String digit = extractLongPressDigit(handles, metadata);
            if (digit == null) {
                hideHint(existingHint);
                restoreNativeHints(group);
                return;
            }

            if (!enabled) {
                hideHint(existingHint);
                hideNativeDigitHints(group, digit);
                return;
            }

            restoreNativeHints(group);
            ScanResult scan = scanChildren(group, digit);
            if (scan.hasNativeDigitHint) {
                hideHint(existingHint);
                return;
            }

            TextView hintView = existingHint;
            if (hintView == null) {
                hintView = createHintView(context);
                FrameLayout.LayoutParams params = new FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                        Gravity.TOP | Gravity.END);
                int topMargin = dp(context, 2f);
                int endMargin = dp(context, 4f);
                params.topMargin = topMargin;
                params.setMarginEnd(endMargin);
                group.addView(hintView, params);
            }

            int baseColor = scan.mainLabelColor != 0
                    ? scan.mainLabelColor
                    : Color.WHITE;
            int alpha = Math.round(Color.alpha(baseColor) * HINT_ALPHA);
            int hintColor = Color.argb(
                    alpha,
                    Color.red(baseColor),
                    Color.green(baseColor),
                    Color.blue(baseColor));
            hintView.setText(digit);
            hintView.setTextColor(hintColor);
            hintView.setVisibility(View.VISIBLE);
            hintView.bringToFront();
        } catch (Throwable throwable) {
            hideHint(existingHint);
            restoreNativeHints(group);
            if (ERROR_LOG_COUNT.getAndIncrement() < 5) {
                Log.w(TAG, LOG_PREFIX + "hint bind failed", throwable);
            }
        }
    }

    private static void hideNativeDigitHints(ViewGroup group, String digit) {
        int count = group.getChildCount();
        for (int i = 0; i < count; i++) {
            View child = group.getChildAt(i);
            if (child == null || HINT_VIEW_TAG.equals(child.getTag())) {
                continue;
            }
            if (child instanceof TextView tv) {
                CharSequence text = tv.getText();
                if (text != null && text.toString().trim().equals(digit)) {
                    if (tv.getVisibility() == View.VISIBLE) {
                        HIDDEN_NATIVE_HINTS.add(tv);
                        tv.setVisibility(View.INVISIBLE);
                    }
                } else if (HIDDEN_NATIVE_HINTS.remove(tv)) {
                    tv.setVisibility(View.VISIBLE);
                }
            } else if (child instanceof ViewGroup nested) {
                hideNativeDigitHints(nested, digit);
            }
        }
    }

    private static void restoreNativeHints(ViewGroup group) {
        int count = group.getChildCount();
        for (int i = 0; i < count; i++) {
            View child = group.getChildAt(i);
            if (child == null || HINT_VIEW_TAG.equals(child.getTag())) {
                continue;
            }
            if (child instanceof TextView tv) {
                if (HIDDEN_NATIVE_HINTS.remove(tv) && tv.getVisibility() == View.INVISIBLE) {
                    tv.setVisibility(View.VISIBLE);
                }
            } else if (child instanceof ViewGroup nested) {
                restoreNativeHints(nested);
            }
        }
    }

    private static boolean isSingleLetterKey(String pressText) {
        if (pressText == null || pressText.isEmpty()) {
            return false;
        }
        int cp = pressText.codePointAt(0);
        return Character.charCount(cp) == pressText.length() && Character.isLetter(cp);
    }

    private static String extractLongPressDigit(
            GboardLongPressQuickActionsReflectionHandles handles,
            Object metadata) throws Throwable {
        Object longPressAction = handles.extractLongPressAction(metadata);
        if (longPressAction == null) {
            return null;
        }
        Object[] entries = handles.extractLongPressEntries(longPressAction);
        for (Object entry : entries) {
            if (entry == null) {
                continue;
            }
            Object payload = handles.extractEntryPayload(entry);
            if (payload instanceof CharSequence cs && cs.length() == 1) {
                char c = cs.charAt(0);
                if (c >= '0' && c <= '9') {
                    return String.valueOf(c);
                }
            }
        }
        return null;
    }

    private static ScanResult scanChildren(ViewGroup group, String digit) {
        boolean hasNativeDigitHint = false;
        int mainLabelColor = 0;
        float maxTextSize = -1f;
        int count = group.getChildCount();
        for (int i = 0; i < count; i++) {
            View child = group.getChildAt(i);
            if (child == null || HINT_VIEW_TAG.equals(child.getTag())) {
                continue;
            }
            if (child instanceof TextView tv && tv.getVisibility() == View.VISIBLE) {
                CharSequence text = tv.getText();
                if (text != null && text.toString().trim().equals(digit)) {
                    hasNativeDigitHint = true;
                }
                float size = tv.getTextSize();
                if (size > maxTextSize) {
                    maxTextSize = size;
                    mainLabelColor = tv.getCurrentTextColor();
                }
            } else if (child instanceof ViewGroup nested) {
                ScanResult sub = scanChildren(nested, digit);
                if (sub.hasNativeDigitHint) {
                    hasNativeDigitHint = true;
                }
                if (sub.maxTextSize > maxTextSize) {
                    maxTextSize = sub.maxTextSize;
                    mainLabelColor = sub.mainLabelColor;
                }
            }
        }
        return new ScanResult(hasNativeDigitHint, mainLabelColor, maxTextSize);
    }

    private static TextView findHintView(ViewGroup group) {
        int count = group.getChildCount();
        for (int i = count - 1; i >= 0; i--) {
            View child = group.getChildAt(i);
            if (child instanceof TextView tv && HINT_VIEW_TAG.equals(child.getTag())) {
                return tv;
            }
        }
        return null;
    }

    private static TextView createHintView(Context context) {
        TextView tv = new TextView(context);
        tv.setTag(HINT_VIEW_TAG);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, HINT_TEXT_SIZE_SP);
        tv.setIncludeFontPadding(false);
        tv.setSingleLine(true);
        tv.setClickable(false);
        tv.setFocusable(false);
        tv.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        return tv;
    }

    private static void hideHint(TextView hintView) {
        if (hintView != null && hintView.getVisibility() != View.GONE) {
            hintView.setVisibility(View.GONE);
        }
    }

    private static int dp(Context context, float dp) {
        return Math.round(TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP, dp, context.getResources().getDisplayMetrics()));
    }

    private static final class ScanResult {
        final boolean hasNativeDigitHint;
        final int mainLabelColor;
        final float maxTextSize;

        ScanResult(boolean hasNativeDigitHint, int mainLabelColor, float maxTextSize) {
            this.hasNativeDigitHint = hasNativeDigitHint;
            this.mainLabelColor = mainLabelColor;
            this.maxTextSize = maxTextSize;
        }
    }
}
