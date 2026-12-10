package dev.jason.gboardpatches.extension.settings;

import android.app.AlertDialog;
import android.app.Application;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Typeface;
import android.os.Build;
import android.os.SystemClock;
import android.util.Log;
import android.util.TypedValue;
import android.widget.HorizontalScrollView;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.BufferedReader;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStreamReader;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * Lightweight built-in diagnostic logger for GboardSamsung.
 * Writes runtime events to {@code filesDir/gboard_patches_diag.log} when enabled
 * and provides an in-app viewer with Copy / Share / Clear actions.
 */
public final class GboardDiagnosticsLog {
    public static final String PREF_KEY_ENABLED = "pref_diagnostic_logging_enabled";
    private static final String LOG_FILE_NAME = "gboard_patches_diag.log";
    private static final long MAX_FILE_BYTES = 256L * 1024L;
    private static final long CACHE_TTL_MS = 1000L;
    private static final Object FILE_LOCK = new Object();

    private static final java.util.Map<String, Integer> THROTTLE_COUNTS = new java.util.HashMap<>();
    private static volatile Context cachedAppContext;
    private static volatile boolean cachedEnabled = false;
    private static volatile long cachedAtMs = -1L;

    private GboardDiagnosticsLog() {
    }

    public static boolean isEnabled(Context context) {
        long now = SystemClock.elapsedRealtime();
        long last = cachedAtMs;
        if (last >= 0L && now - last <= CACHE_TTL_MS) {
            return cachedEnabled;
        }
        Context ctx = resolveContext(context);
        if (ctx == null) {
            return cachedEnabled;
        }
        boolean enabled = GboardPatchesSettings.readRuntimeSetting(
                ctx,
                prefs -> prefs.getBoolean(PREF_KEY_ENABLED, false),
                false);
        cachedEnabled = enabled;
        cachedAtMs = now;
        return enabled;
    }

    public static void setEnabled(Context context, boolean enabled) {
        Context ctx = resolveContext(context);
        if (ctx == null) {
            return;
        }
        SharedPreferences prefs = GboardPatchesSettings.preferencesOrNull(ctx);
        if (prefs != null) {
            prefs.edit().putBoolean(PREF_KEY_ENABLED, enabled).apply();
        }
        cachedEnabled = enabled;
        cachedAtMs = SystemClock.elapsedRealtime();
        if (enabled) {
            synchronized (THROTTLE_COUNTS) {
                THROTTLE_COUNTS.clear();
            }
            appendLine(ctx, "DiagLog", "Diagnostic logging enabled ("
                    + Build.MODEL + ", Android " + Build.VERSION.RELEASE + ")");
        }
    }

    public static void log(String tag, String message) {
        log(null, tag, message);
    }

    public static void log(Context context, String tag, String message) {
        try {
            Log.i("GboardPatches", "[" + tag + "] " + message);
        } catch (Throwable ignored) {
        }
        try {
            Context ctx = resolveContext(context);
            if (ctx == null || !isEnabled(ctx)) {
                return;
            }
            appendLine(ctx, tag, message);
        } catch (Throwable ignored) {
        }
    }

    public static void logThrottled(
            Context context, String tag, String key, int maxCount, String message) {
        try {
            Context ctx = resolveContext(context);
            if (ctx == null || !isEnabled(ctx)) {
                return;
            }
            synchronized (THROTTLE_COUNTS) {
                int current = THROTTLE_COUNTS.getOrDefault(key, 0);
                if (current >= maxCount) {
                    return;
                }
                THROTTLE_COUNTS.put(key, current + 1);
            }
            log(ctx, tag, message);
        } catch (Throwable ignored) {
        }
    }

    public static void clear(Context context) {
        Context ctx = resolveContext(context);
        if (ctx == null) {
            return;
        }
        synchronized (FILE_LOCK) {
            try {
                File file = new File(ctx.getFilesDir(), LOG_FILE_NAME);
                if (file.exists()) {
                    file.delete();
                }
            } catch (Throwable ignored) {
            }
        }
    }

    public static String readFullReport(Context context) {
        Context ctx = resolveContext(context);
        StringBuilder sb = new StringBuilder();
        sb.append("=== GboardSamsung Diagnostic Log ===\n");
        sb.append("Device: ").append(Build.MANUFACTURER).append(' ').append(Build.MODEL)
                .append(" (Android ").append(Build.VERSION.RELEASE).append(")\n");
        if (ctx != null) {
            sb.append("Package: ").append(ctx.getPackageName()).append('\n');
            sb.append("Logging enabled: ").append(isEnabled(ctx)).append('\n');
        }
        sb.append("\n--- Runtime Events ---\n");
        String fileContent = readLogFile(ctx);
        sb.append(fileContent.isEmpty() ? "(empty)\n" : fileContent);
        sb.append("\n--- Recent Process Logcat ---\n");
        sb.append(captureRecentLogcat());
        return sb.toString();
    }

    public static void showLogDialog(
            GboardPatchesSettingsContract.FeatureHost host, Context context) {
        Context uiContext = host != null && host.getContext() != null
                ? host.getContext()
                : resolveContext(context);
        if (uiContext == null) {
            return;
        }
        String report = readFullReport(uiContext);
        boolean ru = isRussian(uiContext);

        TextView textView = new TextView(uiContext);
        textView.setText(report);
        textView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f);
        textView.setTypeface(Typeface.MONOSPACE);
        textView.setTextIsSelectable(true);
        int pad = Math.round(14 * uiContext.getResources().getDisplayMetrics().density);
        textView.setPadding(pad, pad, pad, pad);

        HorizontalScrollView hScroll = new HorizontalScrollView(uiContext);
        hScroll.addView(textView);
        ScrollView vScroll = new ScrollView(uiContext);
        vScroll.addView(hScroll);

        AlertDialog dialog = new AlertDialog.Builder(uiContext)
                .setTitle(ru ? "Диагностический лог" : "Diagnostic Log")
                .setView(vScroll)
                .setPositiveButton(ru ? "Копировать" : "Copy", (d, w) -> {
                    copyToClipboard(uiContext, report);
                    Toast.makeText(uiContext,
                            ru ? "Лог скопирован" : "Log copied",
                            Toast.LENGTH_SHORT).show();
                })
                .setNeutralButton(ru ? "Поделиться" : "Share", (d, w) -> {
                    shareText(uiContext, report);
                })
                .setNegativeButton(ru ? "Очистить" : "Clear", (d, w) -> {
                    clear(uiContext);
                    Toast.makeText(uiContext,
                            ru ? "Лог очищен" : "Log cleared",
                            Toast.LENGTH_SHORT).show();
                })
                .create();
        dialog.show();
    }

    private static void appendLine(Context context, String tag, String message) {
        synchronized (FILE_LOCK) {
            try {
                File file = new File(context.getFilesDir(), LOG_FILE_NAME);
                if (file.exists() && file.length() > MAX_FILE_BYTES) {
                    trimFile(file);
                }
                String ts = new SimpleDateFormat("HH:mm:ss.SSS", Locale.US).format(new Date());
                String line = ts + " [" + tag + "] " + message + "\n";
                try (FileOutputStream fos = new FileOutputStream(file, true)) {
                    fos.write(line.getBytes(StandardCharsets.UTF_8));
                }
            } catch (Throwable ignored) {
            }
        }
    }

    private static byte[] readStreamBytes(FileInputStream fis) throws java.io.IOException {
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        byte[] buf = new byte[4096];
        int n;
        while ((n = fis.read(buf)) != -1) {
            baos.write(buf, 0, n);
        }
        return baos.toByteArray();
    }

    private static void trimFile(File file) {
        try {
            byte[] data;
            try (FileInputStream fis = new FileInputStream(file)) {
                data = readStreamBytes(fis);
            }
            int half = data.length / 2;
            int newline = half;
            while (newline < data.length && data[newline] != '\n') {
                newline++;
            }
            int start = (newline < data.length) ? newline + 1 : half;
            try (FileOutputStream fos = new FileOutputStream(file, false)) {
                fos.write(data, start, data.length - start);
            }
        } catch (Throwable ignored) {
        }
    }

    private static String readLogFile(Context context) {
        if (context == null) {
            return "";
        }
        synchronized (FILE_LOCK) {
            try {
                File file = new File(context.getFilesDir(), LOG_FILE_NAME);
                if (!file.exists()) {
                    return "";
                }
                try (FileInputStream fis = new FileInputStream(file)) {
                    return new String(readStreamBytes(fis), StandardCharsets.UTF_8);
                }
            } catch (Throwable ignored) {
                return "";
            }
        }
    }

    private static String captureRecentLogcat() {
        Process process = null;
        try {
            process = new ProcessBuilder(
                    "logcat", "-d", "-v", "time", "-t", "300",
                    "GboardPatches:V", "GboardClipboard:V", "GboardAddSymbols:V",
                    "AndroidRuntime:E", "*:S")
                    .redirectErrorStream(true)
                    .start();
            StringBuilder out = new StringBuilder();
            try (BufferedReader reader = new BufferedReader(
                    new InputStreamReader(process.getInputStream(), StandardCharsets.UTF_8))) {
                String line;
                while ((line = reader.readLine()) != null) {
                    out.append(line).append('\n');
                }
            }
            return out.length() == 0 ? "(no matching logcat lines)\n" : out.toString();
        } catch (Throwable t) {
            return "(logcat unavailable: " + t.getMessage() + ")\n";
        } finally {
            if (process != null) {
                try {
                    process.destroy();
                } catch (Throwable ignored) {
                }
            }
        }
    }

    private static void copyToClipboard(Context context, String text) {
        try {
            ClipboardManager cm = (ClipboardManager) context.getSystemService(Context.CLIPBOARD_SERVICE);
            if (cm != null) {
                cm.setPrimaryClip(ClipData.newPlainText("GboardSamsung Diagnostic Log", text));
            }
        } catch (Throwable ignored) {
        }
    }

    private static void shareText(Context context, String text) {
        try {
            Intent intent = new Intent(Intent.ACTION_SEND);
            intent.setType("text/plain");
            intent.putExtra(Intent.EXTRA_SUBJECT, "GboardSamsung Diagnostic Log");
            intent.putExtra(Intent.EXTRA_TEXT, text);
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            context.startActivity(Intent.createChooser(intent, "GboardSamsung Log"));
        } catch (Throwable ignored) {
        }
    }

    private static Context resolveContext(Context provided) {
        if (provided != null) {
            Context app = provided.getApplicationContext();
            Context resolved = app != null ? app : provided;
            cachedAppContext = resolved;
            return resolved;
        }
        if (cachedAppContext != null) {
            return cachedAppContext;
        }
        try {
            Class<?> at = Class.forName("android.app.ActivityThread");
            Method m = at.getMethod("currentApplication");
            Object app = m.invoke(null);
            if (app instanceof Application) {
                cachedAppContext = (Context) app;
                return cachedAppContext;
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    private static boolean isRussian(Context context) {
        Locale locale = context.getResources().getConfiguration().getLocales().isEmpty()
                ? Locale.getDefault()
                : context.getResources().getConfiguration().getLocales().get(0);
        return locale != null && "ru".equalsIgnoreCase(locale.getLanguage());
    }
}
