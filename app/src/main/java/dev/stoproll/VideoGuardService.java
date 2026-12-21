package dev.stoproll;

import android.accessibilityservice.AccessibilityService;
import android.app.KeyguardManager;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.graphics.Rect;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.os.SystemClock;
import android.util.DisplayMetrics;
import android.view.WindowManager;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.Toast;

import static dev.stoproll.WindowReader.string;

/** All callbacks and the tile run on the application main thread. */
public final class VideoGuardService extends AccessibilityService
        implements SharedPreferences.OnSharedPreferenceChangeListener {
    static VideoGuardService current;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final Runnable scan = this::inspect;
    private Preferences prefs;
    private GuardOverlay guard;
    private int activityWindow = -1;
    private String activityName = "";
    private String activityPackage = "";
    private int lastWindow = -1;
    private String lastPackage = "";
    private boolean dismissed;
    private long manualUntil;
    private long requestUntil;
    private long nextScan;

    @Override protected void onServiceConnected() {
        super.onServiceConnected();
        prefs = new Preferences(this);
        prefs.store.registerOnSharedPreferenceChangeListener(this);
        guard = new GuardOverlay(this, main);
        current = this;
        schedule(0);
    }

    @Override public void onAccessibilityEvent(AccessibilityEvent event) {
        if (guard == null || !prefs.enabled()) return;
        int type = event.getEventType();
        String pkg = string(event.getPackageName());
        // Our non-focusable overlay can emit window events too. Recheck focus without
        // tearing it down and triggering another add/remove cycle.
        if (pkg.equals(getPackageName())) {
            if (guard.showing() && type == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) schedule(0);
            return;
        }
        if (type == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
            if (guard.showing() && !pkg.equals(lastPackage)) guard.hide();
            String name = string(event.getClassName());
            if (allowed(pkg) && name.contains(".") && !name.startsWith("android.")
                    && !name.startsWith("androidx.") && !name.startsWith("com.android.internal.")) {
                activityName = name;
                activityWindow = event.getWindowId();
                activityPackage = pkg;
            }
            schedule(15);
        } else if (type == AccessibilityEvent.TYPE_WINDOWS_CHANGED) {
            schedule(40);
        } else if (guard.showing() || allowed(pkg)) {
            // Coalesce continuous progress updates without starving the first scan.
            schedule(guard.showing() ? 130 : 215);
        }
    }

    private void schedule(long delay) {
        long at = SystemClock.uptimeMillis() + delay;
        if (nextScan != 0 && nextScan <= at) return;
        main.removeCallbacks(scan);
        nextScan = at;
        main.postAtTime(scan, at);
    }

    private boolean allowed(String pkg) {
        return Scope.allowed(pkg, getPackageName(), prefs.excluded());
    }

    private boolean ready() {
        return prefs.enabled() && getResources().getConfiguration().orientation
                == Configuration.ORIENTATION_PORTRAIT
                && getSystemService(PowerManager.class).isInteractive()
                && !getSystemService(KeyguardManager.class).isKeyguardLocked();
    }

    private void inspect() {
        nextScan = 0;
        long now = SystemClock.elapsedRealtime();
        if (!ready()) {
            clearPage();
            requestUntil = 0;
            return;
        }
        AccessibilityNodeInfo root = null;
        try {
            root = getRootInActiveWindow();
            if (root == null) {
                clearPage();
                return;
            }
            int id = root.getWindowId();
            String pkg = string(root.getPackageName());
            if (!allowed(pkg) || id < 0 || id != WindowReader.focusedApp(getWindows())) {
                clearPage();
                if (requestUntil > now && prefs.excluded().contains(pkg)) {
                    requestUntil = 0;
                    Toast.makeText(this, "此应用已排除", Toast.LENGTH_SHORT).show();
                }
                return;
            }
            if (id != lastWindow || !pkg.equals(lastPackage)) {
                clearPage();
                lastWindow = id;
                lastPackage = pkg;
            }
            Rect bounds = new Rect();
            root.getBoundsInScreen(bounds);
            DisplayMetrics display = getResources().getDisplayMetrics();
            if (bounds.width() < .88f * display.widthPixels
                    || bounds.height() < .78f * display.heightPixels) {
                clearPage();
                return;
            }
            String activity = activityWindow == id && activityPackage.equals(pkg) ? activityName : "";
            VideoSignals signals = WindowReader.read(root, pkg, activity, bounds);
            if (signals == null || signals.hasPanel()) {
                guard.hide();
                return;
            }
            if (requestUntil > now) {
                requestUntil = 0;
                manualUntil = now + 10 * 60_000;
                dismissed = false;
            }
            boolean manual = manualUntil > now;
            if (!manual && !signals.matches()) {
                dismissed = false;
                guard.hide();
            } else if (!dismissed) {
                guard.show(id, pkg, bounds, manual);
            }
        } catch (WindowManager.BadTokenException | WindowManager.InvalidDisplayException
                 | IllegalStateException | SecurityException e) {
            // A window can vanish between the event, node traversal, and attaching our surface.
            clearPage();
        } finally {
            if (root != null) WindowReader.release(root);
            if (requestUntil > now) schedule(240);
            else if (guard.showing() || manualUntil > now) schedule(850);
        }
    }

    // Only replay the user's own tap, and only in the window that received its DOWN event.
    boolean stillFocused(int id, String pkg) {
        if (!ready() || !allowed(pkg) || id != WindowReader.focusedApp(getWindows())) return false;
        AccessibilityNodeInfo root = getRootInActiveWindow();
        if (root == null) return false;
        try {
            return id == root.getWindowId() && pkg.contentEquals(string(root.getPackageName()));
        } finally {
            WindowReader.release(root);
        }
    }

    void requestManual() {
        requestUntil = SystemClock.elapsedRealtime() + 10_000;
        schedule(250);
    }

    void dismiss(int id) {
        if (lastWindow == id) {
            manualUntil = 0;
            dismissed = true;
            guard.hide();
        }
    }

    private void clearPage() {
        guard.hide();
        lastWindow = -1;
        lastPackage = "";
        manualUntil = 0;
        dismissed = false;
    }

    @Override public void onSharedPreferenceChanged(SharedPreferences prefs, String key) {
        clearPage();
        requestUntil = 0;
        schedule(0);
    }

    @Override public void onConfigurationChanged(Configuration config) {
        super.onConfigurationChanged(config);
        if (guard != null) {
            clearPage();
            schedule(150);
        }
    }

    @Override public void onInterrupt() {
        main.removeCallbacksAndMessages(null);
        nextScan = 0;
        requestUntil = 0;
        if (guard != null) clearPage();
    }

    @Override public void onDestroy() {
        onInterrupt();
        if (prefs != null) prefs.store.unregisterOnSharedPreferenceChangeListener(this);
        if (current == this) current = null;
        super.onDestroy();
    }
}
