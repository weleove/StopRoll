package dev.stoproll;

/** Only a stationary, single-pointer tap may ever be forwarded to the underlying video. */
final class Stroke {
    private final float slop;
    private float startX, startY;
    private boolean tapping, vertical;

    Stroke(int touchSlop) {
        slop = touchSlop;
    }

    void down(float x, float y) {
        startX = x;
        startY = y;
        tapping = true;
        vertical = false;
    }

    void move(float x, float y) {
        float dx = Math.abs(x - startX), dy = Math.abs(y - startY);
        if (dx * dx + dy * dy > slop * slop) tapping = false;
        if (dy > slop && dy > dx) vertical = true;
    }

    void cancel() {
        tapping = false;
    }

    boolean isTap(long duration) {
        return tapping && duration >= 0 && duration < 450;
    }

    boolean wasVertical() {
        return vertical;
    }
}
