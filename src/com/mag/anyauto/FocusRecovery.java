package com.mag.anyauto;

import android.content.ComponentName;
import android.content.Context;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.Process;
import android.os.RemoteException;
import android.os.SystemClock;
import android.os.UserHandle;
import android.provider.Settings;
import android.util.Log;
import android.widget.Toast;

/** Recovery follows smart focus. Only retry a service still enabled in Android settings. */
final class FocusRecovery {
    private static final Handler main = new Handler(Looper.getMainLooper());
    private static final long BIND_DELAY_MS = 3_000;
    private static final long RETRY_INTERVAL_MS = 60_000;
    // These two fields are accessed only on the main thread.
    private static boolean pending;
    private static long nextAttempt;

    private static boolean wanted(Context c) {
        if (Build.VERSION.SDK_INT < 30 || SmartFocusService.current() != null
                || !Process.myUserHandle().equals(UserHandle.getUserHandleForUid(0)))
            return false;
        ComponentName displayed = Mirror.displayedApp();
        return displayed == null ? Prefs.needsFocus(c)
                : Prefs.focus(c, displayed.getPackageName()) != FocusMode.FREE;
    }

    static void check(Context context) {
        Context c = context.getApplicationContext();
        main.post(() -> {
            if (pending || SystemClock.elapsedRealtime() < nextAttempt || !wanted(c)) return;
            pending = true;
            main.postDelayed(() -> {
                if (!wanted(c)) {
                    pending = false;
                    return;
                }
                new Thread(() -> retry(c), "anyauto-focus-reconnect").start();
            }, BIND_DELAY_MS);
        });
    }

    private static void retry(Context c) {
        boolean attempted = false;
        try {
            ComponentName own = new ComponentName(c, SmartFocusService.class);
            String enabled = Settings.Secure.getString(c.getContentResolver(),
                    Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);
            if (FocusSwitch.withoutOwn(enabled, own.flattenToString(), own.flattenToShortString()) == null) return;
            IDisplayService service = Shell.service();
            if (service == null || !wanted(c)) return;
            attempted = true;
            if (!service.reconnectFocus()) Log.w("AnyAuto", "Smart focus settings cycle incomplete");
        } catch (RemoteException | RuntimeException e) {
            Log.w("AnyAuto", "Focus recovery unavailable: " + e.getClass().getSimpleName());
            if (!attempted) return;
        } finally {
            boolean tried = attempted;
            main.post(() -> {
                pending = false;
                if (tried) nextAttempt = SystemClock.elapsedRealtime() + RETRY_INTERVAL_MS;
            });
        }
        main.postDelayed(() -> {
            if (wanted(c)) Toast.makeText(c, c.getString(R.string.focus_reconnect),
                    Toast.LENGTH_LONG).show();
        }, BIND_DELAY_MS);
    }
}
