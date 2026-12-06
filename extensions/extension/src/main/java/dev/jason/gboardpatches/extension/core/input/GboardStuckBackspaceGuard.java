package dev.jason.gboardpatches.extension.core.input;

import android.inputmethodservice.InputMethodService;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.text.InputType;
import android.view.InputDevice;
import android.view.KeyCharacterMap;
import android.view.KeyEvent;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.ExtractedText;
import android.view.inputmethod.ExtractedTextRequest;
import android.view.inputmethod.InputConnection;

import java.lang.ref.WeakReference;
import java.util.function.Supplier;

/**
 * Passive post-dispatch guard against stock Gboard's composing-desync bug (e.g. in Gemini chat),
 * where a single Backspace tap shrinks Gboard's internal suggestion buffer via setComposingText()
 * while the editor ignores the update and deletes zero characters.
 *
 * <p>Never intercepts Backspace before stock Gboard and never writes to InputConnection during
 * normal typing, normal deletion, autocorrect undo, swipe-delete, or password/terminal input.
 */
public final class GboardStuckBackspaceGuard {
    static final long VERIFY_DELAY_MS = 120L;
    static final long RECOVERY_COOLDOWN_MS = 400L;
    static final int LOOKBACK_CHARS = 64;
    static final int RECOVERY_KEY_FLAGS =
            KeyEvent.FLAG_SOFT_KEYBOARD | KeyEvent.FLAG_KEEP_TOUCH_MODE;

    private static volatile Handler mainHandler;
    private static volatile boolean passwordFieldActive;
    private static volatile long sequence;
    private static volatile long lastRecoveryTimeMs;
    private static Runnable pendingVerification;

    private GboardStuckBackspaceGuard() {
    }

    public static void onInputSessionStarted(EditorInfo editorInfo) {
        passwordFieldActive = isPasswordEditor(editorInfo);
        cancelPending();
    }

    public static void onInputSessionEnded() {
        cancelPending();
    }

    public static void onOtherInputEvent() {
        cancelPending();
    }

    public static void observeBackspaceBeforeStock(InputMethodService service) {
        if (service == null) {
            cancelPending();
            return;
        }
        observeBackspaceBeforeStock(
                service::getCurrentInputConnection,
                SystemClock::uptimeMillis,
                defaultScheduler());
    }

    static void observeBackspaceBeforeStock(
            Supplier<InputConnection> connectionSupplier,
            Clock clock,
            Scheduler scheduler) {
        cancelPending();
        if (connectionSupplier == null || clock == null || scheduler == null || passwordFieldActive) {
            return;
        }
        try {
            long now = clock.uptimeMillis();
            if (lastRecoveryTimeMs > 0L && now - lastRecoveryTimeMs < RECOVERY_COOLDOWN_MS) {
                return;
            }
            InputConnection ic = connectionSupplier.get();
            if (ic == null || hasActiveSelection(ic)) {
                return;
            }
            EditorSnapshot before = captureSnapshot(ic);
            if (before == null) {
                return;
            }
            final long expectedSequence = sequence;
            final WeakReference<InputConnection> icRef = new WeakReference<>(ic);
            Runnable verification = () -> verifyAndRecoverIfStuck(
                    expectedSequence, icRef, before, connectionSupplier, clock);
            synchronized (GboardStuckBackspaceGuard.class) {
                if (sequence != expectedSequence) {
                    return;
                }
                pendingVerification = verification;
            }
            scheduler.postDelayed(verification, VERIFY_DELAY_MS);
        } catch (Throwable ignored) {
            // Never disrupt stock Backspace handling.
        }
    }

    static void verifyAndRecoverIfStuck(
            long expectedSequence,
            WeakReference<InputConnection> expectedIcRef,
            EditorSnapshot before,
            Supplier<InputConnection> connectionSupplier,
            Clock clock) {
        synchronized (GboardStuckBackspaceGuard.class) {
            if (sequence != expectedSequence) {
                return;
            }
            pendingVerification = null;
        }
        if (passwordFieldActive || expectedIcRef == null || before == null
                || connectionSupplier == null || clock == null) {
            return;
        }
        try {
            InputConnection expectedIc = expectedIcRef.get();
            InputConnection currentIc = connectionSupplier.get();
            if (expectedIc == null || currentIc != expectedIc) {
                return;
            }
            if (hasActiveSelection(currentIc)) {
                return;
            }
            EditorSnapshot after = captureSnapshot(currentIc);
            if (after == null || !before.isUnchanged(after)) {
                return;
            }
            long now = clock.uptimeMillis();
            if (lastRecoveryTimeMs > 0L && now - lastRecoveryTimeMs < RECOVERY_COOLDOWN_MS) {
                return;
            }
            lastRecoveryTimeMs = now;
            currentIc.finishComposingText();
            currentIc.sendKeyEvent(createDeleteKeyEvent(now, KeyEvent.ACTION_DOWN));
            currentIc.sendKeyEvent(createDeleteKeyEvent(now, KeyEvent.ACTION_UP));
        } catch (Throwable ignored) {
            // Never crash IME on editor quirks.
        }
    }

    static KeyEvent createDeleteKeyEvent(long time, int action) {
        return new KeyEvent(
                time,
                time,
                action,
                KeyEvent.KEYCODE_DEL,
                0,
                0,
                KeyCharacterMap.VIRTUAL_KEYBOARD,
                0,
                RECOVERY_KEY_FLAGS,
                InputDevice.SOURCE_KEYBOARD);
    }

    static boolean isPasswordEditor(EditorInfo editorInfo) {
        if (editorInfo == null) {
            return false;
        }
        int inputType = editorInfo.inputType;
        int inputClass = inputType & InputType.TYPE_MASK_CLASS;
        int variation = inputType & InputType.TYPE_MASK_VARIATION;
        if (inputClass == InputType.TYPE_CLASS_TEXT) {
            return variation == InputType.TYPE_TEXT_VARIATION_PASSWORD
                    || variation == InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD
                    || variation == InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD;
        }
        if (inputClass == InputType.TYPE_CLASS_NUMBER) {
            return variation == InputType.TYPE_NUMBER_VARIATION_PASSWORD;
        }
        return false;
    }

    private static boolean hasActiveSelection(InputConnection ic) {
        CharSequence selected = ic.getSelectedText(0);
        return selected != null && selected.length() > 0;
    }

    static EditorSnapshot captureSnapshot(InputConnection ic) {
        CharSequence beforeCursor = ic.getTextBeforeCursor(LOOKBACK_CHARS, 0);
        if (beforeCursor == null || beforeCursor.length() == 0) {
            return null;
        }
        ExtractedText extracted = null;
        try {
            ExtractedTextRequest request = new ExtractedTextRequest();
            request.hintMaxChars = 256;
            request.hintMaxLines = 8;
            extracted = ic.getExtractedText(request, 0);
        } catch (Throwable ignored) {
            // Fall back to bounded prefix check below.
        }
        if (extracted != null && extracted.selectionStart >= 0) {
            if (extracted.selectionStart != extracted.selectionEnd
                    || extracted.selectionStart == 0) {
                return null;
            }
            return new EditorSnapshot(beforeCursor.toString(), true, extracted.selectionStart);
        }
        // Without ExtractedText cursor position, only track prefixes strictly shorter than
        // LOOKBACK_CHARS so deleting 1 character from repeated-char text always changes length.
        if (beforeCursor.length() >= LOOKBACK_CHARS) {
            return null;
        }
        return new EditorSnapshot(beforeCursor.toString(), false, -1);
    }

    private static void cancelPending() {
        Runnable toCancel;
        synchronized (GboardStuckBackspaceGuard.class) {
            sequence++;
            toCancel = pendingVerification;
            pendingVerification = null;
        }
        Handler handler = mainHandler;
        if (toCancel != null && handler != null) {
            handler.removeCallbacks(toCancel);
        }
    }

    private static Scheduler defaultScheduler() {
        Handler handler = mainHandler;
        if (handler == null) {
            handler = new Handler(Looper.getMainLooper());
            mainHandler = handler;
        }
        final Handler resolved = handler;
        return resolved::postDelayed;
    }

    static void resetForTest() {
        synchronized (GboardStuckBackspaceGuard.class) {
            sequence = 0L;
            lastRecoveryTimeMs = 0L;
            passwordFieldActive = false;
            pendingVerification = null;
        }
    }

    interface Clock {
        long uptimeMillis();
    }

    interface Scheduler {
        void postDelayed(Runnable action, long delayMs);
    }

    static final class EditorSnapshot {
        final String beforeText;
        final boolean hasSelectionPos;
        final int selectionPos;

        EditorSnapshot(String beforeText, boolean hasSelectionPos, int selectionPos) {
            this.beforeText = beforeText;
            this.hasSelectionPos = hasSelectionPos;
            this.selectionPos = selectionPos;
        }

        boolean isUnchanged(EditorSnapshot other) {
            if (other == null || !beforeText.equals(other.beforeText)) {
                return false;
            }
            if (hasSelectionPos) {
                return other.hasSelectionPos && selectionPos == other.selectionPos;
            }
            return true;
        }
    }
}
