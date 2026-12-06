package dev.jason.gboardpatches.extension.core.input;

import android.text.InputType;
import android.view.KeyEvent;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.ExtractedText;
import android.view.inputmethod.ExtractedTextRequest;
import android.view.inputmethod.InputConnection;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.ConscryptMode;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 33, manifest = Config.NONE)
@ConscryptMode(ConscryptMode.Mode.OFF)
public class GboardStuckBackspaceGuardTest {
    private AtomicLong clockMs;
    private List<Runnable> scheduled;

    @Before
    public void setUp() {
        GboardStuckBackspaceGuard.resetForTest();
        clockMs = new AtomicLong(1000L);
        scheduled = new ArrayList<>();
    }

    private void runPending() {
        List<Runnable> copy = new ArrayList<>(scheduled);
        scheduled.clear();
        for (Runnable r : copy) {
            r.run();
        }
    }

    private FakeEditor newEditor(String textBefore, int selectionStart, String selected) {
        return new FakeEditor(textBefore, selectionStart, selected);
    }

    @Test
    public void recoversWhenBackspaceLeavesNonEmptyTextUnchanged() {
        FakeEditor editor = newEditor("Удержал", 7, null);
        GboardStuckBackspaceGuard.observeBackspaceBeforeStock(
                () -> editor.ic, clockMs::get, (r, d) -> scheduled.add(r));

        assertEquals(1, scheduled.size());
        clockMs.addAndGet(GboardStuckBackspaceGuard.VERIFY_DELAY_MS);
        runPending();

        assertEquals(1, editor.finishComposingCalls);
        assertEquals(2, editor.sentKeyEvents.size());
        assertEquals(KeyEvent.ACTION_DOWN, editor.sentKeyEvents.get(0).getAction());
        assertEquals(KeyEvent.KEYCODE_DEL, editor.sentKeyEvents.get(0).getKeyCode());
        assertEquals(KeyEvent.ACTION_UP, editor.sentKeyEvents.get(1).getAction());
        assertEquals(KeyEvent.KEYCODE_DEL, editor.sentKeyEvents.get(1).getKeyCode());
        assertEquals(GboardStuckBackspaceGuard.RECOVERY_KEY_FLAGS,
                editor.sentKeyEvents.get(0).getFlags()
                        & GboardStuckBackspaceGuard.RECOVERY_KEY_FLAGS);
    }

    @Test
    public void doesNothingWhenBackspaceDeletesNormally() {
        FakeEditor editor = newEditor("Удержал", 7, null);
        GboardStuckBackspaceGuard.observeBackspaceBeforeStock(
                () -> editor.ic, clockMs::get, (r, d) -> scheduled.add(r));

        editor.textBefore = "Удержа";
        editor.selectionStart = 6;
        clockMs.addAndGet(GboardStuckBackspaceGuard.VERIFY_DELAY_MS);
        runPending();

        assertEquals(0, editor.finishComposingCalls);
        assertTrue(editor.sentKeyEvents.isEmpty());
    }

    @Test
    public void doesNothingWhenOtherKeyPressedBeforeDelay() {
        FakeEditor editor = newEditor("Удержал", 7, null);
        GboardStuckBackspaceGuard.observeBackspaceBeforeStock(
                () -> editor.ic, clockMs::get, (r, d) -> scheduled.add(r));

        GboardStuckBackspaceGuard.onOtherInputEvent();
        clockMs.addAndGet(GboardStuckBackspaceGuard.VERIFY_DELAY_MS);
        runPending();

        assertEquals(0, editor.finishComposingCalls);
        assertTrue(editor.sentKeyEvents.isEmpty());
    }

    @Test
    public void doesNothingOnEmptyOrTerminalField() {
        FakeEditor empty = newEditor("", 0, null);
        GboardStuckBackspaceGuard.observeBackspaceBeforeStock(
                () -> empty.ic, clockMs::get, (r, d) -> scheduled.add(r));
        assertTrue(scheduled.isEmpty());

        FakeEditor nullText = newEditor(null, -1, null);
        GboardStuckBackspaceGuard.observeBackspaceBeforeStock(
                () -> nullText.ic, clockMs::get, (r, d) -> scheduled.add(r));
        assertTrue(scheduled.isEmpty());
    }

    @Test
    public void doesNothingInPasswordField() {
        EditorInfo info = new EditorInfo();
        info.inputType = InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD;
        GboardStuckBackspaceGuard.onInputSessionStarted(info);

        FakeEditor editor = newEditor("secret", 6, null);
        GboardStuckBackspaceGuard.observeBackspaceBeforeStock(
                () -> editor.ic, clockMs::get, (r, d) -> scheduled.add(r));
        assertTrue(scheduled.isEmpty());
    }

    @Test
    public void doesNothingWhenSelectionExists() {
        FakeEditor editor = newEditor("hello", 5, "lo");
        GboardStuckBackspaceGuard.observeBackspaceBeforeStock(
                () -> editor.ic, clockMs::get, (r, d) -> scheduled.add(r));
        assertTrue(scheduled.isEmpty());
    }

    @Test
    public void doesNothingOnFullLookbackRepeatedCharsWithoutExtractedText() {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < GboardStuckBackspaceGuard.LOOKBACK_CHARS; i++) {
            sb.append('а');
        }
        FakeEditor editor = newEditor(sb.toString(), -1, null);
        editor.returnExtractedText = false;

        GboardStuckBackspaceGuard.observeBackspaceBeforeStock(
                () -> editor.ic, clockMs::get, (r, d) -> scheduled.add(r));
        assertTrue(scheduled.isEmpty());
    }

    @Test
    public void doesNothingOnFullLookbackRepeatedCharsWhenSelectionMoved() {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < GboardStuckBackspaceGuard.LOOKBACK_CHARS; i++) {
            sb.append('а');
        }
        FakeEditor editor = newEditor(sb.toString(), 80, null);
        GboardStuckBackspaceGuard.observeBackspaceBeforeStock(
                () -> editor.ic, clockMs::get, (r, d) -> scheduled.add(r));

        editor.selectionStart = 79;
        clockMs.addAndGet(GboardStuckBackspaceGuard.VERIFY_DELAY_MS);
        runPending();

        assertEquals(0, editor.finishComposingCalls);
        assertTrue(editor.sentKeyEvents.isEmpty());
    }

    @Test
    public void enforcesCooldownBetweenRecoveries() {
        FakeEditor editor = newEditor("Удержал", 7, null);
        GboardStuckBackspaceGuard.observeBackspaceBeforeStock(
                () -> editor.ic, clockMs::get, (r, d) -> scheduled.add(r));
        clockMs.addAndGet(GboardStuckBackspaceGuard.VERIFY_DELAY_MS);
        runPending();
        assertEquals(1, editor.finishComposingCalls);

        // Immediately try again within cooldown window
        clockMs.addAndGet(100L);
        GboardStuckBackspaceGuard.observeBackspaceBeforeStock(
                () -> editor.ic, clockMs::get, (r, d) -> scheduled.add(r));
        assertTrue(scheduled.isEmpty());

        // After cooldown expires, recovery is permitted again
        clockMs.addAndGet(GboardStuckBackspaceGuard.RECOVERY_COOLDOWN_MS);
        GboardStuckBackspaceGuard.observeBackspaceBeforeStock(
                () -> editor.ic, clockMs::get, (r, d) -> scheduled.add(r));
        assertEquals(1, scheduled.size());
    }

    @Test
    public void doesNothingWhenInputConnectionChanges() {
        FakeEditor first = newEditor("Удержал", 7, null);
        FakeEditor second = newEditor("Удержал", 7, null);
        AtomicReference<InputConnection> active = new AtomicReference<>(first.ic);

        GboardStuckBackspaceGuard.observeBackspaceBeforeStock(
                active::get, clockMs::get, (r, d) -> scheduled.add(r));
        active.set(second.ic);
        clockMs.addAndGet(GboardStuckBackspaceGuard.VERIFY_DELAY_MS);
        runPending();

        assertEquals(0, first.finishComposingCalls);
        assertEquals(0, second.finishComposingCalls);
    }

    private static final class FakeEditor {
        String textBefore;
        int selectionStart;
        String selectedText;
        boolean returnExtractedText = true;
        int finishComposingCalls;
        final List<KeyEvent> sentKeyEvents = new ArrayList<>();
        final InputConnection ic;

        FakeEditor(String textBefore, int selectionStart, String selectedText) {
            this.textBefore = textBefore;
            this.selectionStart = selectionStart;
            this.selectedText = selectedText;
            this.ic = (InputConnection) Proxy.newProxyInstance(
                    getClass().getClassLoader(),
                    new Class<?>[] {InputConnection.class},
                    (proxy, method, args) -> {
                        switch (method.getName()) {
                            case "getSelectedText":
                                return this.selectedText;
                            case "getTextBeforeCursor":
                                return this.textBefore;
                            case "getExtractedText":
                                if (!this.returnExtractedText || this.selectionStart < 0) {
                                    return null;
                                }
                                ExtractedText et = new ExtractedText();
                                et.text = this.textBefore == null ? "" : this.textBefore;
                                et.selectionStart = this.selectionStart;
                                et.selectionEnd = this.selectionStart;
                                return et;
                            case "finishComposingText":
                                this.finishComposingCalls++;
                                return true;
                            case "sendKeyEvent":
                                this.sentKeyEvents.add((KeyEvent) args[0]);
                                return true;
                            default:
                                return null;
                        }
                    });
        }
    }
}
