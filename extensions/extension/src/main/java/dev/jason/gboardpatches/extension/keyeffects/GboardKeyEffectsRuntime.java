package dev.jason.gboardpatches.extension.keyeffects;

import android.app.Dialog;
import android.content.Context;
import android.graphics.RectF;
import android.inputmethodservice.InputMethodService;
import android.view.ActionMode;
import android.view.KeyEvent;
import android.view.Menu;
import android.view.MenuItem;
import android.view.MotionEvent;
import android.view.SearchEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.view.accessibility.AccessibilityEvent;
import android.view.animation.OvershootInterpolator;
import android.widget.FrameLayout;

import java.lang.ref.WeakReference;
import java.util.Locale;

/**
 * Observes IME window touch-down events without consuming or interfering with Gboard's input
 * pipeline, driving Keys Cafe-style 3-layer visual effects (gated by Master Toggle) with
 * pixel-accurate inner keycap bounds, and imported custom key sounds (key / back / function).
 */
public final class GboardKeyEffectsRuntime {
    private static final OvershootInterpolator SPRING_OUT = new OvershootInterpolator(2.2f);
    private static volatile WeakReference<InputMethodService> serviceRef = new WeakReference<>(null);
    private static volatile WeakReference<GboardKeyEffectsOverlayView> overlayRef =
            new WeakReference<>(null);
    private static volatile WeakReference<ViewGroup> hostRef = new WeakReference<>(null);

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

            // 1. Custom Key Sound (distinguishing key / backspace / function)
            if (soundOn) {
                int role = classifySoundRole(hitKey, host);
                GboardKeySoundsEngine.play(ims, role);
            }

            // 2. Layer 3: Key Motion (animate actual SoftKeyView via GPU transform)
            if (keyMotionMode != GboardKeyEffectsSettings.KEY_MOTION_OFF && hitKey != null) {
                animateKeyMotion(hitKey, keyMotionMode);
            }

            // 3. Layers 1 & 2: Keyboard background effect + pixel-accurate keycap highlight
            if (bgMode != GboardKeyEffectsSettings.EFFECT_OFF
                    || keyColorMode != GboardKeyEffectsSettings.KEY_COLOR_OFF) {
                Dialog dialog = ims.getWindow();
                View decor = (dialog != null && dialog.getWindow() != null)
                        ? dialog.getWindow().getDecorView() : null;
                if (decor instanceof FrameLayout decorFrame) {
                    GboardKeyEffectsOverlayView overlay = ensureOverlay(decorFrame, ims);
                    if (overlay != null) {
                        int[] decorLoc = new int[2];
                        decorFrame.getLocationOnScreen(decorLoc);
                        int clipLeft = hostLoc[0] - decorLoc[0];
                        int clipTop = hostLoc[1] - decorLoc[1];
                        overlay.setClipBoundsRect(
                                clipLeft, clipTop,
                                clipLeft + host.getWidth(), clipTop + host.getHeight());

                        float ox = rawX - decorLoc[0];
                        float oy = rawY - decorLoc[1];
                        RectF keyBounds = null;
                        if (hitKey != null) {
                            keyBounds = resolveInnerKeycapRect(
                                    hitKey, decorLoc, ims.getResources().getDisplayMetrics().density);
                            if (keyBounds != null) {
                                ox = keyBounds.centerX();
                                oy = keyBounds.centerY();
                            }
                        }
                        int palette = GboardKeyEffectsSettings.getEffectPalette(ims);
                        int intensity = GboardKeyEffectsSettings.getEffectIntensity(ims);
                        overlay.spawn(ox, oy, keyBounds, bgMode, keyColorMode, palette, intensity);
                    }
                }
            }
        } catch (Throwable ignored) {
        }
    }

    /**
     * Computes pixel-accurate visual keycap bounds inside a Gboard SoftKeyView, stripping out
     * SoftKeyView's outer touch-padding / row margins so highlights NEVER bleed across rows.
     */
    private static RectF resolveInnerKeycapRect(View softKeyView, int[] decorLoc, float density) {
        int[] kLoc = new int[2];
        softKeyView.getLocationOnScreen(kLoc);
        float left = kLoc[0] - decorLoc[0] + softKeyView.getPaddingLeft();
        float top = kLoc[1] - decorLoc[1] + softKeyView.getPaddingTop();
        float right = kLoc[0] - decorLoc[0] + softKeyView.getWidth() - softKeyView.getPaddingRight();
        float bottom = kLoc[1] - decorLoc[1] + softKeyView.getHeight() - softKeyView.getPaddingBottom();

        // Check if there is an inner child background container smaller than SoftKeyView
        if (softKeyView instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) {
                View child = group.getChildAt(i);
                if (child.getVisibility() == View.VISIBLE && child.getBackground() != null
                        && child.getWidth() > 0 && child.getHeight() > 0
                        && child.getHeight() < softKeyView.getHeight()) {
                    int[] cLoc = new int[2];
                    child.getLocationOnScreen(cLoc);
                    return new RectF(
                            cLoc[0] - decorLoc[0],
                            cLoc[1] - decorLoc[1],
                            cLoc[0] - decorLoc[0] + child.getWidth(),
                            cLoc[1] - decorLoc[1] + child.getHeight());
                }
            }
        }

        // Standard Gboard SoftKeyView visual keycap inset (prevents tall overlap into adjacent rows)
        float w = right - left;
        float h = bottom - top;
        float insetX = Math.min(w * 0.10f, 3.0f * density);
        float insetY = Math.min(h * 0.14f, 6.0f * density);
        if (w > h * 2.2f) {
            // Spacebar has extra bottom touch area
            insetY = Math.min(h * 0.18f, 7.5f * density);
        }
        if (right - left <= insetX * 2f || bottom - top <= insetY * 2f) {
            return new RectF(left, top, right, bottom);
        }
        return new RectF(left + insetX, top + insetY, right - insetX, bottom - insetY);
    }

    private static void animateKeyMotion(View keyView, int mode) {
        try {
            float density = keyView.getResources().getDisplayMetrics().density;
            keyView.animate().cancel();
            keyView.setPivotX(keyView.getWidth() * 0.5f);
            keyView.setPivotY(keyView.getHeight() * 0.5f);
            switch (mode) {
                case GboardKeyEffectsSettings.KEY_MOTION_SHRINK:
                    keyView.setScaleX(0.84f);
                    keyView.setScaleY(0.84f);
                    keyView.animate()
                            .scaleX(1f)
                            .scaleY(1f)
                            .setDuration(220L)
                            .setInterpolator(SPRING_OUT)
                            .start();
                    break;
                case GboardKeyEffectsSettings.KEY_MOTION_GROW:
                    keyView.setScaleX(1.15f);
                    keyView.setScaleY(1.15f);
                    keyView.animate()
                            .scaleX(1f)
                            .scaleY(1f)
                            .setDuration(220L)
                            .setInterpolator(SPRING_OUT)
                            .start();
                    break;
                case GboardKeyEffectsSettings.KEY_MOTION_TILT:
                    float angle = (Math.random() < 0.5) ? -9f : 9f;
                    keyView.setRotation(angle);
                    keyView.setScaleX(0.94f);
                    keyView.setScaleY(0.94f);
                    keyView.animate()
                            .rotation(0f)
                            .scaleX(1f)
                            .scaleY(1f)
                            .setDuration(240L)
                            .setInterpolator(SPRING_OUT)
                            .start();
                    break;
                case GboardKeyEffectsSettings.KEY_MOTION_BOUNCE:
                    keyView.setTranslationY(-7f * density);
                    keyView.setScaleX(1.06f);
                    keyView.setScaleY(1.06f);
                    keyView.animate()
                            .translationY(0f)
                            .scaleX(1f)
                            .scaleY(1f)
                            .setDuration(240L)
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

    private static View findKeyViewAt(View root, float rawX, float rawY) {
        if (root == null || root.getVisibility() != View.VISIBLE) return null;
        if (GboardKeyEffectsOverlayView.OVERLAY_TAG.equals(root.getTag())) return null;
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

    private static GboardKeyEffectsOverlayView ensureOverlay(FrameLayout host, Context context) {
        GboardKeyEffectsOverlayView existing = overlayRef.get();
        if (existing != null && existing.getParent() == host) {
            existing.bringToFront();
            return existing;
        }
        for (int i = 0; i < host.getChildCount(); i++) {
            View child = host.getChildAt(i);
            if (child instanceof GboardKeyEffectsOverlayView ov) {
                overlayRef = new WeakReference<>(ov);
                ov.bringToFront();
                return ov;
            }
        }
        GboardKeyEffectsOverlayView overlay = new GboardKeyEffectsOverlayView(context);
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT);
        host.addView(overlay, lp);
        overlay.bringToFront();
        overlayRef = new WeakReference<>(overlay);
        return overlay;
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
            if (event != null && (event.getActionMasked() == MotionEvent.ACTION_DOWN
                    || event.getActionMasked() == MotionEvent.ACTION_POINTER_DOWN)) {
                onTouchDown(imsRef.get(), event);
            }
            return delegate.dispatchTouchEvent(event);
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
