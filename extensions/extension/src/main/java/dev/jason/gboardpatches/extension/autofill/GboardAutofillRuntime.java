package dev.jason.gboardpatches.extension.autofill;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.inputmethodservice.InputMethodService;
import android.net.Uri;
import android.os.Build;
import android.provider.Settings;
import android.view.inputmethod.InputConnection;
import android.widget.Toast;

import java.lang.ref.WeakReference;

import dev.jason.gboardpatches.extension.R;
import dev.jason.gboardpatches.extension.settings.GboardSettingsText;

/**
 * Triggers Android's native Autofill framework (Bitwarden, Google Password Manager, Samsung Pass,
 * 1Password, KeePassDX, Proton Pass, etc.) directly from Gboard's toolbar/grid without ever
 * reading, caching, or touching user credentials.
 */
public final class GboardAutofillRuntime {
    private static final String SETTING_AUTOFILL_SERVICE = "autofill_service";
    private static final String GMS_PACKAGE = "com.google.android.gms";
    private static final String GMS_PASSWORD_MANAGER_ACTION =
            "com.google.android.gms.credential.manager.ACTION_OPEN_PASSWORD_MANAGER";

    private static volatile WeakReference<InputMethodService> activeServiceRef =
            new WeakReference<>(null);

    private GboardAutofillRuntime() {
    }

    public static void onInputSessionStarted(Object inputMethodService) {
        if (inputMethodService instanceof InputMethodService ims) {
            activeServiceRef = new WeakReference<>(ims);
        }
    }

    public static void triggerAutofill(Context fallbackContext) {
        try {
            InputMethodService service = activeServiceRef.get();
            Context ctx = service != null ? service : fallbackContext;
            if (ctx == null || !GboardAutofillSettings.isEnabled(ctx)) {
                return;
            }
            InputConnection ic = service != null ? service.getCurrentInputConnection() : null;
            if (triggerNativeAutofill(ic)) {
                return;
            }
            if (GboardAutofillSettings.isOpenProviderFallbackEnabled(ctx)) {
                if (launchActiveAutofillProvider(ctx)) {
                    return;
                }
                openSystemAutofillSettings(ctx);
                return;
            }
            Toast.makeText(
                    ctx,
                    GboardSettingsText.get(ctx, R.string.gboard_patches_autofill_not_supported_toast),
                    Toast.LENGTH_SHORT).show();
        } catch (Throwable ignored) {
            // Never disrupt Gboard IME stability.
        }
    }

    static boolean triggerNativeAutofill(InputConnection ic) {
        if (ic == null || Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
            return false;
        }
        try {
            return ic.performContextMenuAction(android.R.id.autofill);
        } catch (Throwable ignored) {
            return false;
        }
    }

    public static void openSystemAutofillSettings(Context context) {
        if (context == null) {
            return;
        }
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                Intent intent = new Intent(
                        Settings.ACTION_REQUEST_SET_AUTOFILL_SERVICE,
                        Uri.parse("package:" + context.getPackageName()));
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                if (tryStartActivity(context, intent)) {
                    return;
                }
            }
            Intent fallback = new Intent(Settings.ACTION_SETTINGS);
            fallback.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            tryStartActivity(context, fallback);
        } catch (Throwable ignored) {
        }
    }

    static boolean launchActiveAutofillProvider(Context context) {
        String providerPackage = resolveActiveAutofillPackage(context);
        if (providerPackage == null || providerPackage.isEmpty()) {
            return false;
        }
        if (GMS_PACKAGE.equals(providerPackage)) {
            Intent gmsIntent = new Intent(GMS_PASSWORD_MANAGER_ACTION);
            gmsIntent.setPackage(GMS_PACKAGE);
            gmsIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            if (tryStartActivity(context, gmsIntent)) {
                return true;
            }
        }
        try {
            PackageManager pm = context.getPackageManager();
            if (pm == null) {
                return false;
            }
            Intent launch = pm.getLaunchIntentForPackage(providerPackage);
            if (launch == null) {
                return false;
            }
            launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            return tryStartActivity(context, launch);
        } catch (Throwable ignored) {
            return false;
        }
    }

    static String resolveActiveAutofillPackage(Context context) {
        if (context == null) {
            return null;
        }
        try {
            String raw = Settings.Secure.getString(
                    context.getContentResolver(), SETTING_AUTOFILL_SERVICE);
            return parsePackageFromServiceString(raw);
        } catch (Throwable ignored) {
            return null;
        }
    }

    static String parsePackageFromServiceString(String raw) {
        if (raw == null) {
            return null;
        }
        String trimmed = raw.trim();
        if (trimmed.isEmpty()) {
            return null;
        }
        ComponentName component = ComponentName.unflattenFromString(trimmed);
        if (component != null) {
            String pkg = component.getPackageName();
            return (pkg != null && !pkg.isEmpty()) ? pkg : null;
        }
        int slash = trimmed.indexOf('/');
        if (slash > 0) {
            return trimmed.substring(0, slash);
        }
        return trimmed;
    }

    private static boolean tryStartActivity(Context context, Intent intent) {
        if (context == null || intent == null) {
            return false;
        }
        try {
            context.startActivity(intent);
            return true;
        } catch (Throwable ignored) {
            return false;
        }
    }

    static void resetForTest() {
        activeServiceRef = new WeakReference<>(null);
    }
}
