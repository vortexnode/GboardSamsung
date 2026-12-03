package dev.jason.gboardpatches.extension.toolbarroundchips;

import android.content.res.Resources;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;
import android.view.animation.Interpolator;
import android.view.animation.PathInterpolator;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * Adds a visible, silky iOS-inspired spring wave animation when suggestion words update in
 * Gboard's top strip, and optionally hides the vertical divider lines between suggestion words
 * (Samsung Keyboard clean strip look) without touching layout bounds or tap targets.
 */
public final class GboardSmoothSuggestionsRuntime {
    static final long ANIMATION_DURATION_MS = 290L;
    static final long STAGGER_STEP_MS = 30L;
    static final float START_ALPHA = 0.0f;
    static final float START_SCALE = 0.86f;
    static final float SLIDE_DP = 2.0f;

    private static final int TAG_LAST_CANDIDATE_TEXT = 0x7A4B1901;
    private static final int TAG_SAVED_SHOW_DIVIDERS = 0x7A4B1902;
    private static volatile Interpolator iosSpring;

    private GboardSmoothSuggestionsRuntime() {
    }

    private static Interpolator iosSpring() {
        Interpolator cached = iosSpring;
        if (cached == null) {
            cached = new PathInterpolator(0.16f, 1.0f, 0.28f, 1.0f);
            iosSpring = cached;
        }
        return cached;
    }

    public static void afterSoftKeyBind(View softKeyView) {
        if (softKeyView == null) {
            return;
        }
        try {
            if (!isCandidateView(softKeyView)) {
                return;
            }
            // Optional Samsung-style clean strip: hide vertical dividers between suggestion words
            boolean hideDividers = GboardToolbarRoundChipsSettings.isHideSuggestionDividersEnabled(
                    softKeyView.getContext());
            applySuggestionDividerVisibility(softKeyView, hideDividers);
            softKeyView.post(() -> {
                try {
                    applySuggestionDividerVisibility(softKeyView, hideDividers);
                } catch (Throwable ignored) {}
            });

            if (!GboardToolbarRoundChipsSettings.isSmoothSuggestionsEnabled(softKeyView.getContext())) {
                resetState(softKeyView);
                return;
            }
            String text = extractCandidateText(softKeyView);
            Object previous = softKeyView.getTag(TAG_LAST_CANDIDATE_TEXT);
            if (text == null || text.isEmpty()) {
                softKeyView.setTag(TAG_LAST_CANDIDATE_TEXT, null);
                resetState(softKeyView);
                return;
            }
            if (text.equals(previous)) {
                return;
            }
            softKeyView.setTag(TAG_LAST_CANDIDATE_TEXT, text);
            if (!softKeyView.isAttachedToWindow() || softKeyView.getWidth() <= 0) {
                return;
            }
            long delayMs = resolveSlotStaggerMs(softKeyView);
            float slidePx = SLIDE_DP * softKeyView.getResources().getDisplayMetrics().density;
            softKeyView.animate().cancel();
            softKeyView.setPivotX(softKeyView.getWidth() * 0.5f);
            softKeyView.setPivotY(softKeyView.getHeight() * 0.65f);
            softKeyView.setAlpha(START_ALPHA);
            softKeyView.setScaleX(START_SCALE);
            softKeyView.setScaleY(START_SCALE);
            softKeyView.setTranslationY(slidePx);
            softKeyView.animate()
                    .alpha(1f)
                    .scaleX(1f)
                    .scaleY(1f)
                    .translationY(0f)
                    .setStartDelay(delayMs)
                    .setDuration(ANIMATION_DURATION_MS)
                    .setInterpolator(iosSpring())
                    .start();
        } catch (Throwable ignored) {
            // Never disrupt candidate binding or typing latency.
        }
    }

    private static void applySuggestionDividerVisibility(View candidateView, boolean hide) {
        float targetAlpha = hide ? 0f : 1f;
        float density = candidateView.getResources().getDisplayMetrics().density;
        float maxBarWidthPx = Math.max(5f, 4.5f * density);
        float minBarHeightPx = 8f * density;

        // 1. Hide divider children inside the candidate view itself
        hideDividerViewsInGroup(candidateView, targetAlpha, maxBarWidthPx, minBarHeightPx, 0);

        // 2. Check parent candidates strip container (LinearLayout dividers + thin sibling bars)
        ViewParent p = candidateView.getParent();
        for (int depth = 0; depth < 2 && p instanceof ViewGroup group; depth++) {
            if (group instanceof LinearLayout ll) {
                if (hide) {
                    if (ll.getTag(TAG_SAVED_SHOW_DIVIDERS) == null) {
                        ll.setTag(TAG_SAVED_SHOW_DIVIDERS, ll.getShowDividers());
                    }
                    if (ll.getShowDividers() != LinearLayout.SHOW_DIVIDER_NONE) {
                        ll.setShowDividers(LinearLayout.SHOW_DIVIDER_NONE);
                    }
                } else {
                    Object saved = ll.getTag(TAG_SAVED_SHOW_DIVIDERS);
                    if (saved instanceof Integer orig && ll.getShowDividers() != orig) {
                        ll.setShowDividers(orig);
                    }
                }
            }
            for (int i = 0; i < group.getChildCount(); i++) {
                View sibling = group.getChildAt(i);
                if (sibling != candidateView && isVerticalDividerView(sibling, maxBarWidthPx, minBarHeightPx)) {
                    if (sibling.getAlpha() != targetAlpha) {
                        sibling.setAlpha(targetAlpha);
                    }
                }
            }
            p = group.getParent();
        }
    }

    private static void hideDividerViewsInGroup(
            View view, float targetAlpha, float maxBarWidthPx, float minBarHeightPx, int depth) {
        if (!(view instanceof ViewGroup group) || depth > 2) {
            return;
        }
        for (int i = 0; i < group.getChildCount(); i++) {
            View child = group.getChildAt(i);
            if (isVerticalDividerView(child, maxBarWidthPx, minBarHeightPx)) {
                if (child.getAlpha() != targetAlpha) {
                    child.setAlpha(targetAlpha);
                }
            } else if (child instanceof ViewGroup) {
                hideDividerViewsInGroup(child, targetAlpha, maxBarWidthPx, minBarHeightPx, depth + 1);
            }
        }
    }

    private static boolean isVerticalDividerView(View v, float maxBarWidthPx, float minBarHeightPx) {
        if (v == null || v instanceof TextView) {
            return false;
        }
        int id = v.getId();
        if (id != View.NO_ID && id != 0) {
            try {
                String name = v.getResources().getResourceEntryName(id);
                if (name != null) {
                    String low = name.toLowerCase(java.util.Locale.ROOT);
                    if (low.contains("divider") || low.contains("separator") || low.contains("split_line")) {
                        return true;
                    }
                }
            } catch (Resources.NotFoundException ignored) {
            }
        }
        int w = v.getWidth();
        int h = v.getHeight();
        if (w > 0 && w <= maxBarWidthPx && h >= minBarHeightPx) {
            return true;
        }
        return false;
    }

    private static long resolveSlotStaggerMs(View view) {
        if (view.getParent() instanceof ViewGroup parent) {
            int idx = parent.indexOfChild(view);
            if (idx > 0) {
                return Math.min(idx, 3) * STAGGER_STEP_MS;
            }
        }
        return 0L;
    }

    public static boolean isCandidateView(View view) {
        if (hasCandidateTag(view.getTag())) {
            return true;
        }
        ViewParent parent = view.getParent();
        for (int depth = 0; depth < 3 && parent instanceof View parentView; depth++) {
            if (hasCandidateTag(parentView.getTag())) {
                return true;
            }
            String cls = parentView.getClass().getSimpleName();
            if (cls != null && cls.contains("Candidate")) {
                return true;
            }
            parent = parentView.getParent();
        }
        return false;
    }

    static boolean hasCandidateTag(Object tag) {
        if (!(tag instanceof String s)) {
            return false;
        }
        return s.contains(".for-candidate-key") || s.contains(".candidates-area");
    }

    private static String extractCandidateText(View view) {
        if (view instanceof TextView tv && tv.getVisibility() == View.VISIBLE) {
            CharSequence cs = tv.getText();
            if (cs != null && cs.length() > 0) {
                return cs.toString();
            }
        }
        if (view instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) {
                String found = extractCandidateText(group.getChildAt(i));
                if (found != null) {
                    return found;
                }
            }
        }
        return null;
    }

    private static void resetState(View view) {
        if (view.getAlpha() < 0.99f || view.getScaleX() < 0.99f || view.getTranslationY() != 0f) {
            view.animate().cancel();
            view.setAlpha(1f);
            view.setScaleX(1f);
            view.setScaleY(1f);
            view.setTranslationY(0f);
        }
    }
}
