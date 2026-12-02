package dev.jason.gboardpatches.extension.longpressquickactions;

import android.inputmethodservice.InputMethodService;
import android.text.InputType;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputConnection;

/**
 * Removes an unwanted trailing space immediately before punctuation marks (comma, period,
 * exclamation, question, colon, semicolon) when typing after a word or accepted suggestion,
 * preventing Gboard's "word ," spacing bug while keeping URL/email/password/ellipsis safe.
 */
public final class GboardPunctuationSpaceRuntime {
    private static volatile boolean skipCurrentField = false;

    private GboardPunctuationSpaceRuntime() {
    }

    public static void onInputSessionStarted(EditorInfo editorInfo) {
        skipCurrentField = shouldSkipEditor(editorInfo);
    }

    static boolean shouldSkipEditor(EditorInfo editorInfo) {
        if (editorInfo == null) {
            return false;
        }
        int inputType = editorInfo.inputType;
        int clazz = inputType & InputType.TYPE_MASK_CLASS;
        if (clazz == InputType.TYPE_CLASS_NUMBER
                || clazz == InputType.TYPE_CLASS_PHONE
                || clazz == InputType.TYPE_CLASS_DATETIME) {
            return true;
        }
        int variation = inputType & InputType.TYPE_MASK_VARIATION;
        return variation == InputType.TYPE_TEXT_VARIATION_PASSWORD
                || variation == InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD
                || variation == InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD
                || variation == InputType.TYPE_TEXT_VARIATION_URI
                || variation == InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS
                || variation == InputType.TYPE_TEXT_VARIATION_WEB_EMAIL_ADDRESS;
    }

    /**
     * Checks if the upcoming PRESS event is a target punctuation mark preceded by "<word> ".
     * Always returns false so Gboard commits the punctuation normally (preserving auto-space
     * after punctuation and auto-capitalization).
     */
    public static void maybeStripSpaceBeforePunctuation(
            InputMethodService service,
            String actionTypeName,
            String pressText,
            int selectedCode) {
        if (service == null || skipCurrentField) {
            return;
        }
        if (actionTypeName != null && !"PRESS".equals(actionTypeName)) {
            return;
        }
        if (!isTargetPunctuation(pressText, selectedCode)) {
            return;
        }
        if (!GboardLongPressQuickActionsSettings.isStripSpaceBeforePunctuationEnabled(service)) {
            return;
        }
        InputConnection ic = service.getCurrentInputConnection();
        if (ic == null) {
            return;
        }
        try {
            CharSequence before = ic.getTextBeforeCursor(4, 0);
            if (!shouldStripTrailingSpace(before)) {
                return;
            }
            ic.beginBatchEdit();
            try {
                ic.finishComposingText();
                ic.deleteSurroundingText(1, 0);
            } finally {
                ic.endBatchEdit();
            }
        } catch (Throwable ignored) {
            // Never disrupt normal key input.
        }
    }

    public static boolean isTargetPunctuation(String pressText, int selectedCode) {
        if (pressText != null && pressText.length() == 1) {
            char c = pressText.charAt(0);
            if (isPunctuationChar(c)) {
                return true;
            }
        }
        return selectedCode == ','
                || selectedCode == '.'
                || selectedCode == '!'
                || selectedCode == '?'
                || selectedCode == ':'
                || selectedCode == ';';
    }

    private static boolean isPunctuationChar(char c) {
        return c == ',' || c == '.' || c == '!' || c == '?' || c == ':' || c == ';';
    }

    public static boolean shouldStripTrailingSpace(CharSequence textBeforeCursor) {
        if (textBeforeCursor == null) {
            return false;
        }
        int len = textBeforeCursor.length();
        if (len < 2) {
            return false;
        }
        char last = textBeforeCursor.charAt(len - 1);
        if (last != ' ' && last != '\u00A0') {
            return false;
        }
        char prev = textBeforeCursor.charAt(len - 2);
        if (Character.isLetterOrDigit(prev)) {
            return true;
        }
        return prev == ')' || prev == ']' || prev == '}' || prev == '\u00BB'
                || prev == '"' || prev == '\'' || prev == '\u201D';
    }
}
