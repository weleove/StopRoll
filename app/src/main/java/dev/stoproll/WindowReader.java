package dev.stoproll;

import android.graphics.Rect;
import android.os.Build;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.accessibility.AccessibilityWindowInfo;

import java.util.ArrayDeque;
import java.util.List;

/** Limit binder work for busy feeds. Never retain a node or page text between scans. */
final class WindowReader {
    private static final int LIMIT = 180;

    private WindowReader() {}

    static int focusedApp(List<AccessibilityWindowInfo> windows) {
        int id = -1;
        boolean keyboard = false;
        for (AccessibilityWindowInfo w : windows) {
            if (w.getType() == AccessibilityWindowInfo.TYPE_INPUT_METHOD) keyboard = true;
            if (w.getType() == AccessibilityWindowInfo.TYPE_APPLICATION && w.isFocused()
                    && !w.isInPictureInPictureMode()) id = w.getId();
            if (Build.VERSION.SDK_INT < 33) w.recycle();
        }
        return keyboard ? -1 : id;
    }

    static VideoSignals read(AccessibilityNodeInfo root, String pkg, String activity, Rect bounds) {
        VideoSignals signals = new VideoSignals(pkg, activity);
        ArrayDeque<AccessibilityNodeInfo> queue = new ArrayDeque<>();
        queue.add(root);
        int seen = 0;
        Rect r = new Rect();
        float width = bounds.width(), height = bounds.height();
        try {
            while (!queue.isEmpty()) {
                AccessibilityNodeInfo node = queue.removeFirst();
                try {
                    seen++;
                    if (node != root && !node.isVisibleToUser()) continue;
                    if (node.isPassword() || node.isEditable() && node.isFocused()) return null;
                    node.getBoundsInScreen(r);
                    if (r.intersect(bounds)) {
                        r.offset(-bounds.left, -bounds.top);
                        // Ignore user input and long posts. Only short UI labels are useful.
                        CharSequence label = node.isEditable() ? null : node.getContentDescription();
                        if (label == null && !node.isEditable()) label = node.getText();
                        signals.add(string(node.getViewIdResourceName()), string(node.getClassName()),
                                label != null && label.length() <= 32 ? label.toString() : "",
                                node.isScrollable(), false, r.left / width, r.top / height,
                                r.right / width, r.bottom / height);
                        if (signals.hasPanel()) break;
                    }
                    int count = Math.min(node.getChildCount(), LIMIT - seen - queue.size());
                    for (int i = 0; i < count; i++) {
                        AccessibilityNodeInfo child = node.getChild(i);
                        if (child != null) queue.addLast(child);
                    }
                } finally {
                    if (node != root) release(node);
                }
            }
        } finally {
            for (AccessibilityNodeInfo node : queue) release(node);
        }
        return signals;
    }

    static String string(CharSequence value) {
        return value == null ? "" : value.toString();
    }

    static void release(AccessibilityNodeInfo node) {
        if (Build.VERSION.SDK_INT < 33) node.recycle();
    }
}
