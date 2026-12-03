package dev.jason.gboardpatches.extension.keyeffects;

import android.app.Dialog;
import android.graphics.drawable.Drawable;
import android.inputmethodservice.InputMethodService;
import android.view.ActionMode;
import android.view.KeyEvent;
import android.view.Menu;
import android.view.MenuItem;
import android.view.MotionEvent;
import android.view.SearchEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;
import android.view.Window;
import android.view.WindowManager;
import android.view.accessibility.AccessibilityEvent;
import android.view.animation.OvershootInterpolator;
import android.widget.ImageView;
import android.widget.TextView;

import java.lang.ref.WeakReference;
import java.util.Locale;

import dev.jason.gboardpatches.extension.toolbarroundchips.GboardSmoothSuggestionsRuntime;

/**
 * Observes IME window touch-down events without consuming or interfering with Gboard's input
 * pipeline, driving Keys Cafe-style 3-layer visual effects with true Keys Cafe Z-order:
 *  - Layer 1 (Keyboard): GboardKeyEffectsBackgroundDrawable attached to SoftKeyboardView's
 *    background so all 8 Keyboard effects render UNDERNEATH the key grid.
 *  - Layer 2 (Key Color): GboardKeyCapEffectDrawable attached to the pressed SoftKeyView's
 *    background so all 6 Key Color effects render ON the keycap UNDER the crisp key label,
 *    moving in 100% lockstep with Key Motion.
 *  - Layer 3 (Key Motion): GPU view transforms (Tilt, Slide, Shrink, Grow, Bounce) on SoftKeyView.
 *  - Standalone Custom Key Sounds (key / backspace / function).
 */
public final class GboardKeyEffectsRuntime {
    private static final OvershootInterpolator SPRING_OUT = new OvershootInterpolator(2.2f);
    private static volatile WeakReference<InputMethodService> serviceRef = new WeakReference<>(null);
    private static volatile WeakReference<ViewGroup> hostRef = new WeakReference<>(null);
    private static int keyColorStep = 0;

    private GboardKeyEffectsRuntime() {
    }

    public static void onInputSessionStarted(Object inputMethodService) {
        if (!(inputMethodService instanceof InputMethodService ims)) {
            return;
        }
        serviceRef = new WeakReference<>(ims);
        installWindowCallbackIfNeeded(ims);
    }

    private static void installWindowCallbackIfNeeded(InputMethodService ims) {
        try {
            Dialog dialog = ims.getWindow();
            if (dialog == null) return;
            Window window = dialog.getWindow();
            if (window == null) return;
            Window.Callback existing = window.getCallback();
            if (existing == null || existing instanceof ObservingWindowCallback) return;
            window.setCallback(new ObservingWindowCallback(existing, ims));
        } catch (Throwable ignored) {
        }
    }

    private static void onTouchDown(InputMethodService ims, MotionEvent event) {
        if (ims == null || event == null) return;
        try {
            boolean effectsOn = GboardKeyEffectsSettings.isEffectsMasterEnabled(ims);
            boolean soundOn = GboardKeyEffectsSettings.isCustomSoundEnabled(ims);
            if (!effectsOn && !soundOn) {
                return;
            }
            int bgMode = effectsOn ? GboardKeyEffectsSettings.getEffectMode(ims)
                    : GboardKeyEffectsSettings.EFFECT_OFF;
            int keyColorMode = effectsOn ? GboardKeyEffectsSettings.getKeyColorMode(ims)
                    : GboardKeyEffectsSettings.KEY_COLOR_OFF;
            int keyMotionMode = effectsOn ? GboardKeyEffectsSettings.getKeyMotionMode(ims)
                    : GboardKeyEffectsSettings.KEY_MOTION_OFF;

            ViewGroup host = resolveKeyboardHost(ims);
            if (host == null || !host.isShown()) {
                return;
            }
            int[] hostLoc = new int[2];
            host.getLocationOnScreen(hostLoc);
            float rawX = event.getRawX();
            float rawY = event.getRawY();
            if (rawX < hostLoc[0] || rawY < hostLoc[1]
                    || rawX > hostLoc[0] + host.getWidth()
                    || rawY > hostLoc[1] + host.getHeight()) {
                return;
            }

            View hitKey = findKeyViewAt(host, rawX, rawY);

            // 1. Standalone Custom Key Sound (key / backspace / function)
            if (soundOn) {
                int role = classifySoundRole(hitKey, host);
                GboardKeySoundsEngine.play(ims, role);
            }

            if (!effectsOn) {
                return;
            }

            int palette = GboardKeyEffectsSettings.getEffectPalette(ims);
            int intensity = GboardKeyEffectsSettings.getEffectIntensity(ims);

            boolean isSuggestionKey = hitKey != null && isHeaderOrSuggestionKey(hitKey);
            if (isSuggestionKey) {
                if (keyMotionMode != GboardKeyEffectsSettings.KEY_MOTION_OFF
                        && GboardKeyEffectsSettings.isMotionOnSuggestionsEnabled(ims)) {
                    animateKeyMotion(hitKey, keyMotionMode);
                }
                return;
            }

            // 2. Layer 3: Key Motion (5 Keys Cafe GPU transforms on SoftKeyView)
            if (keyMotionMode != GboardKeyEffectsSettings.KEY_MOTION_OFF && hitKey != null) {
                animateKeyMotion(hitKey, keyMotionMode);
            }

            // 3. Layer 1: Keyboard Underlay Effect (drawn UNDERNEATH all keys on SoftKeyboardView bg)
            if (bgMode != GboardKeyEffectsSettings.EFFECT_OFF) {
                View bgTarget = resolveKeyboardGridContainer(hitKey, host);
                if (bgTarget != null && bgTarget.getWidth() > 0 && bgTarget.getHeight() > 0) {
                    GboardKeyEffectsBackgroundDrawable bgDrawable = ensureBackgroundDrawable(bgTarget);
                    int[] bgLoc = new int[2];
                    bgTarget.getLocationOnScreen(bgLoc);
                    float lx = rawX - bgLoc[0];
                    float ly = rawY - bgLoc[1];
                    if (hitKey != null) {
                        int[] kLoc = new int[2];
                        hitKey.getLocationOnScreen(kLoc);
                        lx = (kLoc[0] - bgLoc[0]) + hitKey.getWidth() * 0.5f;
                        ly = (kLoc[1] - bgLoc[1]) + hitKey.getHeight() * 0.5f;
                    }
                    bgDrawable.spawn(lx, ly, bgMode, palette, intensity);
                }
            }

            // 4. Layer 2: Key Color Effect (drawn ON the keycap, UNDER the crisp letter)
            if (keyColorMode != GboardKeyEffectsSettings.KEY_COLOR_OFF && hitKey != null) {
                KeyCapTarget target = resolveKeycapTarget(hitKey);
                if (target != null && target.view != null) {
                    GboardKeyCapEffectDrawable capDrawable =
                            ensureKeyCapDrawable(target.view, target.isInnerChild);
                    int step = keyColorStep++;
                    int keyPalette = GboardKeyEffectsSettings.getKeyColorPalette(ims);
                    int c1 = GboardKeyEffectsBackgroundDrawable.pickColor(ims, keyPalette, step, true);
                    int c2 = GboardKeyEffectsBackgroundDrawable.pickColor(ims, keyPalette, step + 1, true);
                    capDrawable.trigger(keyColorMode, c1, c2, intensity);
                }
            }
        } catch (Throwable ignored) {
        }
    }

    /**
     * Walks up from the pressed SoftKeyView to the SoftKeyboardView (the direct grid surface
     * holding all key rows), so setting our background drawable draws UNDER all SoftKeyViews
     * and ABOVE the keyboard panel's base background (theme / AMOLED / Frosted Glass).
     */
    private static View resolveKeyboardGridContainer(View hitKey, ViewGroup host) {
        if (hitKey != null) {
            ViewParent p = hitKey.getParent();
            View best = null;
            int depth = 0;
            while (p instanceof View v && depth < 10) {
                String cls = v.getClass().getSimpleName();
                if (cls != null && (cls.contains("SoftKeyboardView")
                        || cls.contains("KeyboardView")
                        || cls.contains("KeyboardHolder"))) {
                    best = v;
                    if (cls.contains("SoftKeyboardView")) {
                        return v;
                    }
                }
                if (v == host) {
                    break;
                }
                p = v.getParent();
                depth++;
            }
            if (best != null) {
                return best;
            }
            if (hitKey.getParent() instanceof View parentView) {
                return parentView;
            }
        }
        return host;
    }

    private static GboardKeyEffectsBackgroundDrawable ensureBackgroundDrawable(View target) {
        Drawable existing = target.getBackground();
        if (existing instanceof GboardKeyEffectsBackgroundDrawable bg) {
            return bg;
        }
        GboardKeyEffectsBackgroundDrawable wrapped =
                new GboardKeyEffectsBackgroundDrawable(existing, target);
        target.setBackground(wrapped);
        return wrapped;
    }

    private static KeyCapTarget resolveKeycapTarget(View softKeyView) {
        if (softKeyView == null) return null;
        // Prefer an inner dedicated background child if Gboard separates keycap bg from touch box
        if (softKeyView instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) {
                View child = group.getChildAt(i);
                if (child.getVisibility() == View.VISIBLE
                        && !(child instanceof TextView)
                        && !(child instanceof ImageView)
                        && child.getBackground() != null
                        && child.getWidth() > 0 && child.getHeight() > 0) {
                    return new KeyCapTarget(child, true);
                }
            }
        }
        return new KeyCapTarget(softKeyView, false);
    }

    private static GboardKeyCapEffectDrawable ensureKeyCapDrawable(View target, boolean isInnerChild) {
        Drawable existing = target.getBackground();
        if (existing instanceof GboardKeyCapEffectDrawable cap) {
            return cap;
        }
        GboardKeyCapEffectDrawable wrapped =
                new GboardKeyCapEffectDrawable(existing, target, isInnerChild);
        target.setBackground(wrapped);
        return wrapped;
    }

    private static void animateKeyMotion(View keyView, int mode) {
        try {
            float density = keyView.getResources().getDisplayMetrics().density;
            keyView.animate().cancel();
            keyView.setRotation(0f);
            keyView.setTranslationX(0f);
            keyView.setTranslationY(0f);
            keyView.setScaleX(1f);
            keyView.setScaleY(1f);
            keyView.setPivotX(keyView.getWidth() * 0.5f);
            keyView.setPivotY(keyView.getHeight() * 0.5f);
            switch (mode) {
                case GboardKeyEffectsSettings.KEY_MOTION_TILT: {
                    float angle = (Math.random() < 0.5) ? -14f : 14f;
                    keyView.setRotation(angle);
                    keyView.setScaleX(0.92f);
                    keyView.setScaleY(0.92f);
                    keyView.animate()
                            .rotation(0f)
                            .scaleX(1f)
                            .scaleY(1f)
                            .setDuration(320L)
                            .setInterpolator(SPRING_OUT)
                            .start();
                    break;
                }
                case GboardKeyEffectsSettings.KEY_MOTION_SLIDE: {
                    float shift = ((Math.random() < 0.5) ? -1f : 1f) * 7.0f * density;
                    keyView.setTranslationX(shift);
                    keyView.animate()
                            .translationX(0f)
                            .setDuration(300L)
                            .setInterpolator(SPRING_OUT)
                            .start();
                    break;
                }
                case GboardKeyEffectsSettings.KEY_MOTION_SHRINK:
                    keyView.setScaleX(0.76f);
                    keyView.setScaleY(0.76f);
                    keyView.animate()
                            .scaleX(1f)
                            .scaleY(1f)
                            .setDuration(300L)
                            .setInterpolator(SPRING_OUT)
                            .start();
                    break;
                case GboardKeyEffectsSettings.KEY_MOTION_GROW:
                    keyView.setScaleX(1.20f);
                    keyView.setScaleY(1.20f);
                    keyView.animate()
                            .scaleX(1f)
                            .scaleY(1f)
                            .setDuration(300L)
                            .setInterpolator(SPRING_OUT)
                            .start();
                    break;
                case GboardKeyEffectsSettings.KEY_MOTION_BOUNCE:
                    keyView.setTranslationY(-10.0f * density);
                    keyView.setScaleX(1.08f);
                    keyView.setScaleY(1.08f);
                    keyView.animate()
                            .translationY(0f)
                            .scaleX(1f)
                            .scaleY(1f)
                            .setDuration(320L)
                            .setInterpolator(SPRING_OUT)
                            .start();
                    break;
                default:
                    break;
            }
        } catch (Throwable ignored) {
        }
    }

    private static int classifySoundRole(View hitKey, ViewGroup host) {
        if (hitKey != null) {
            CharSequence desc = hitKey.getContentDescription();
            if (desc != null) {
                String lower = desc.toString().toLowerCase(Locale.ROOT);
                if (lower.contains("delete") || lower.contains("backspace")
                        || lower.contains("удалить") || lower.contains("стереть")) {
                    return GboardKeySoundsEngine.ROLE_BACK;
                }
                if (lower.contains("space") || lower.contains("пробел")
                        || lower.contains("enter") || lower.contains("ввод")
                        || lower.contains("search") || lower.contains("поиск")
                        || lower.contains("shift") || lower.contains("caps")
                        || lower.contains("symbol") || lower.contains("emoji")
                        || lower.contains("send") || lower.contains("отправить")) {
                    return GboardKeySoundsEngine.ROLE_FUNCTION;
                }
            }
            if (host != null && hitKey.getWidth() > host.getWidth() * 0.25f) {
                return GboardKeySoundsEngine.ROLE_FUNCTION;
            }
        }
        return GboardKeySoundsEngine.ROLE_KEY;
    }

    private static boolean isHeaderOrSuggestionKey(View view) {
        if (view == null) return false;
        if (GboardSmoothSuggestionsRuntime.isCandidateView(view)) {
            return true;
        }
        ViewParent p = view.getParent();
        for (int depth = 0; depth < 6 && p instanceof View v; depth++) {
            int id = v.getId();
            if (id != View.NO_ID && id != 0) {
                try {
                    String name = v.getResources().getResourceEntryName(id);
                    if (name != null && (name.contains("header") || name.contains("candidate")
                            || name.contains("suggestion"))) {
                        return true;
                    }
                } catch (Throwable ignored) {
                }
            }
            p = v.getParent();
        }
        return false;
    }

    private static View findKeyViewAt(View root, float rawX, float rawY) {
        if (root == null || root.getVisibility() != View.VISIBLE) return null;
        int[] loc = new int[2];
        root.getLocationOnScreen(loc);
        int w = root.getWidth();
        int h = root.getHeight();
        if (w <= 0 || h <= 0
                || rawX < loc[0] || rawX > loc[0] + w
                || rawY < loc[1] || rawY > loc[1] + h) {
            return null;
        }
        String clsName = root.getClass().getSimpleName();
        if (clsName != null && clsName.contains("SoftKeyView")) {
            return root;
        }
        if (root instanceof ViewGroup group) {
            for (int i = group.getChildCount() - 1; i >= 0; i--) {
                View match = findKeyViewAt(group.getChildAt(i), rawX, rawY);
                if (match != null) return match;
            }
        }
        return null;
    }

    private static ViewGroup resolveKeyboardHost(InputMethodService ims) {
        ViewGroup cached = hostRef.get();
        if (cached != null && cached.isAttachedToWindow() && cached.getWidth() > 0) {
            return cached;
        }
        Dialog dialog = ims.getWindow();
        if (dialog == null || dialog.getWindow() == null) return null;
        View decor = dialog.getWindow().getDecorView();
        if (!(decor instanceof ViewGroup root)) return null;
        ViewGroup found = findKeyboardBaseArea(root);
        if (found != null) hostRef = new WeakReference<>(found);
        return found;
    }

    private static ViewGroup findKeyboardBaseArea(View view) {
        if (view == null) return null;
        Object tag = view.getTag();
        if (view instanceof ViewGroup vg && tag instanceof String s
                && s.contains("keyboard-base-area")) {
            return vg;
        }
        int id = view.getId();
        if (view instanceof ViewGroup vg && id != View.NO_ID && id != 0) {
            try {
                String name = view.getResources().getResourceEntryName(id);
                if ("keyboard_holder".equals(name) || "input_area".equals(name)) {
                    return vg;
                }
            } catch (Throwable ignored) {
            }
        }
        if (view instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) {
                ViewGroup match = findKeyboardBaseArea(group.getChildAt(i));
                if (match != null) return match;
            }
        }
        return null;
    }

    private static final class KeyCapTarget {
        final View view;
        final boolean isInnerChild;

        KeyCapTarget(View view, boolean isInnerChild) {
            this.view = view;
            this.isInnerChild = isInnerChild;
        }
    }

    private static final class ObservingWindowCallback implements Window.Callback {
        private final Window.Callback delegate;
        private final WeakReference<InputMethodService> imsRef;

        ObservingWindowCallback(Window.Callback delegate, InputMethodService ims) {
            this.delegate = delegate;
            this.imsRef = new WeakReference<>(ims);
        }

        @Override
        public boolean dispatchTouchEvent(MotionEvent event) {
            boolean isDown = event != null && (event.getActionMasked() == MotionEvent.ACTION_DOWN
                    || event.getActionMasked() == MotionEvent.ACTION_POINTER_DOWN);
            boolean handled = delegate.dispatchTouchEvent(event);
            if (isDown) {
                onTouchDown(imsRef.get(), event);
            }
            return handled;
        }

        @Override public boolean dispatchKeyEvent(KeyEvent event) { return delegate.dispatchKeyEvent(event); }
        @Override public boolean dispatchKeyShortcutEvent(KeyEvent event) { return delegate.dispatchKeyShortcutEvent(event); }
        @Override public boolean dispatchTrackballEvent(MotionEvent event) { return delegate.dispatchTrackballEvent(event); }
        @Override public boolean dispatchGenericMotionEvent(MotionEvent event) { return delegate.dispatchGenericMotionEvent(event); }
        @Override public boolean dispatchPopulateAccessibilityEvent(AccessibilityEvent event) { return delegate.dispatchPopulateAccessibilityEvent(event); }
        @Override public View onCreatePanelView(int featureId) { return delegate.onCreatePanelView(featureId); }
        @Override public boolean onCreatePanelMenu(int featureId, Menu menu) { return delegate.onCreatePanelMenu(featureId, menu); }
        @Override public boolean onPreparePanel(int featureId, View view, Menu menu) { return delegate.onPreparePanel(featureId, view, menu); }
        @Override public boolean onMenuOpened(int featureId, Menu menu) { return delegate.onMenuOpened(featureId, menu); }
        @Override public boolean onMenuItemSelected(int featureId, MenuItem item) { return delegate.onMenuItemSelected(featureId, item); }
        @Override public void onWindowAttributesChanged(WindowManager.LayoutParams attrs) { delegate.onWindowAttributesChanged(attrs); }
        @Override public void onContentChanged() { delegate.onContentChanged(); }
        @Override public void onWindowFocusChanged(boolean hasFocus) { delegate.onWindowFocusChanged(hasFocus); }
        @Override public void onAttachedToWindow() { delegate.onAttachedToWindow(); }
        @Override public void onDetachedFromWindow() { delegate.onDetachedFromWindow(); }
        @Override public void onPanelClosed(int featureId, Menu menu) { delegate.onPanelClosed(featureId, menu); }
        @Override public boolean onSearchRequested() { return delegate.onSearchRequested(); }
        @Override public boolean onSearchRequested(SearchEvent searchEvent) { return delegate.onSearchRequested(searchEvent); }
        @Override public ActionMode onWindowStartingActionMode(ActionMode.Callback callback) { return delegate.onWindowStartingActionMode(callback); }
        @Override public ActionMode onWindowStartingActionMode(ActionMode.Callback callback, int type) { return delegate.onWindowStartingActionMode(callback, type); }
        @Override public void onActionModeStarted(ActionMode mode) { delegate.onActionModeStarted(mode); }
        @Override public void onActionModeFinished(ActionMode mode) { delegate.onActionModeFinished(mode); }
    }
}
