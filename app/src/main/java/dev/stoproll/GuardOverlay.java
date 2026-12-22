package dev.stoproll;

import android.annotation.SuppressLint;
import android.graphics.Color;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.drawable.GradientDrawable;
import android.os.Handler;
import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.GestureDescription;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.TextView;

import static android.view.WindowManager.LayoutParams.*;

/** A non-focusable central touch surface. Navigation and the right-hand controls stay native. */
final class GuardOverlay {
    private static final long HINT_DURATION_MS = 3000;
    private final VideoGuardService service;
    private final WindowManager manager;
    private final Handler main;
    private final FrameLayout layer;
    private final TextView badge;
    private final Stroke stroke;
    private final WindowManager.LayoutParams layout = new WindowManager.LayoutParams(
            TYPE_ACCESSIBILITY_OVERLAY, FLAG_NOT_FOCUSABLE | FLAG_NOT_TOUCH_MODAL
            | FLAG_LAYOUT_IN_SCREEN, PixelFormat.TRANSLUCENT);
    private final Runnable clearHint = this::resetBadge;
    private int window = -1;
    private String pkg;
    private int generation;
    private boolean manual;

    // Screen coordinates are physical (x=0 on the left) even in RTL layouts.
    @SuppressLint({"ClickableViewAccessibility", "RtlHardcoded"})
    GuardOverlay(VideoGuardService service, Handler main) {
        this.service = service;
        this.main = main;
        manager = service.getSystemService(WindowManager.class);
        stroke = new Stroke(ViewConfiguration.get(service).getScaledTouchSlop());
        layer = new FrameLayout(service);
        layer.setOnTouchListener((v, event) -> onTouch(event));
        layout.gravity = Gravity.TOP | Gravity.LEFT;
        layout.setTitle("StopRoll");
        badge = new TextView(service);
        badge.setTextColor(Color.WHITE);
        badge.setTextSize(12);
        badge.setGravity(Gravity.CENTER);
        badge.setPadding(dp(13), 0, dp(13), 0);
        GradientDrawable background = new GradientDrawable();
        background.setColor(0xDC124A40);
        background.setCornerRadius(dp(22));
        badge.setBackground(background);
        badge.setOnClickListener(v -> service.dismiss(window));
        FrameLayout.LayoutParams chip = new FrameLayout.LayoutParams(WRAP_CONTENT, dp(38),
                Gravity.TOP | Gravity.CENTER_HORIZONTAL);
        layer.addView(badge, chip);
    }

    boolean showing() {
        return window >= 0;
    }

    void show(int id, String packageName, Rect bounds, boolean pinned) {
        int leftInset = dp(20), rightInset = dp(62);
        int x = bounds.left + leftInset, y = bounds.top + dp(84);
        int w = bounds.width() - leftInset - rightInset;
        int h = bounds.height() - dp(84 + 112);
        if (w < dp(120) || h < dp(140)) {
            hide();
            return;
        }
        if (window == id && packageName.equals(pkg) && manual == pinned
                && layout.x == x && layout.y == y && layout.width == w && layout.height == h) return;
        hide();
        // Give the badge equal insets from both page edges without shrinking the touch surface.
        layer.setPadding(rightInset - leftInset, 0, 0, 0);
        layout.x = x;
        layout.y = y;
        layout.width = w;
        layout.height = h;
        layout.flags &= ~FLAG_NOT_TOUCHABLE;
        manual = pinned;
        resetBadge();
        manager.addView(layer, layout);
        window = id;
        pkg = packageName;
    }

    void hide() {
        if (!showing()) return;
        window = -1;
        pkg = null;
        generation++;
        main.removeCallbacks(clearHint);
        if (layer.getParent() != null) manager.removeViewImmediate(layer);
    }

    private void resetBadge() {
        // A hidden dismiss button must not consume taps intended for the player.
        if (manual) badge.setText("手动防滑  ·  点此解除");
        badge.setVisibility(manual ? View.VISIBLE : View.GONE);
    }

    private void trackDrag(float x, float y) {
        boolean wasVertical = stroke.wasVertical();
        stroke.move(x, y);
        if (!wasVertical && stroke.wasVertical()) {
            main.removeCallbacks(clearHint);
            badge.setText("已拦截滑动  ·  点此解除");
            badge.setVisibility(View.VISIBLE);
        }
    }

    private boolean onTouch(MotionEvent e) {
        float x = e.getRawX(), y = e.getRawY();
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN -> stroke.down(x, y);
            case MotionEvent.ACTION_POINTER_DOWN -> stroke.cancel();
            case MotionEvent.ACTION_CANCEL -> {
                stroke.cancel();
                if (stroke.wasVertical()) resetBadge();
            }
            case MotionEvent.ACTION_MOVE -> trackDrag(x, y);
            case MotionEvent.ACTION_UP -> {
                trackDrag(x, y);
                if (stroke.isTap(e.getEventTime() - e.getDownTime())) {
                    forwardTap(x, y);
                } else if (stroke.wasVertical()) {
                    main.postDelayed(clearHint, HINT_DURATION_MS);
                }
            }
        }
        return true;
    }

    private void forwardTap(float x, float y) {
        if (!showing() || (layout.flags & FLAG_NOT_TOUCHABLE) != 0) return;
        int token = ++generation;
        layout.flags |= FLAG_NOT_TOUCHABLE;
        manager.updateViewLayout(layer, layout);
        // Let WindowManager apply FLAG_NOT_TOUCHABLE before dispatch, avoiding a feedback loop.
        layer.postOnAnimation(() -> layer.postOnAnimation(() -> {
            if (token != generation) return;
            if (!service.stillFocused(window, pkg)) {
                hide();
                return;
            }
            Path path = new Path();
            path.moveTo(x, y);
            GestureDescription tap = new GestureDescription.Builder()
                    .addStroke(new GestureDescription.StrokeDescription(path, 0, 40)).build();
            if (!service.dispatchGesture(tap, new AccessibilityService.GestureResultCallback() {
                @Override public void onCompleted(GestureDescription gesture) { restore(token); }
                @Override public void onCancelled(GestureDescription gesture) { restore(token); }
            }, main)) restore(token);
        }));
        main.postDelayed(() -> restore(token), 500);
    }

    private void restore(int token) {
        if (token != generation) return;
        generation++;
        layout.flags &= ~FLAG_NOT_TOUCHABLE;
        if (showing() && layer.isAttachedToWindow()) manager.updateViewLayout(layer, layout);
    }

    private int dp(int value) {
        return Math.round(service.getResources().getDisplayMetrics().density * value);
    }
}
