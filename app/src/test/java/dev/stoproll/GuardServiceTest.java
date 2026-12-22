package dev.stoproll;

import android.accessibilityservice.AccessibilityService;
import android.graphics.Rect;
import android.os.Looper;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.accessibility.AccessibilityWindowInfo;
import android.widget.TextView;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.Implementation;
import org.robolectric.annotation.Implements;
import org.robolectric.shadow.api.Shadow;
import org.robolectric.shadows.ShadowAccessibilityService;
import org.robolectric.shadows.ShadowWindowManagerImpl;

import java.time.Duration;
import java.util.Collections;

import static org.junit.Assert.*;
import static org.robolectric.Shadows.shadowOf;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34, qualifiers = "w400dp-h840dp-port-mdpi", shadows = GuardServiceTest.Foreground.class)
public class GuardServiceTest {
    @Implements(AccessibilityService.class)
    public static class Foreground extends ShadowAccessibilityService {
        AccessibilityNodeInfo root;

        @Implementation protected AccessibilityNodeInfo getRootInActiveWindow() {
            return root;
        }
    }

    private VideoGuardService service;
    private Foreground foreground;
    private ShadowWindowManagerImpl manager;

    @Before public void setup() {
        service = Robolectric.setupService(VideoGuardService.class);
        foreground = Shadow.extract(service);
        manager = Shadow.extract(service.getSystemService(WindowManager.class));
        foreground.setCanDispatchGestures(true);
        service.onServiceConnected();
    }

    @After public void stop() {
        service.onDestroy();
        assertNull(VideoGuardService.current);
    }

    private static void idle(int ms) {
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(ms));
    }

    private void navigate(String pkg, boolean feed) {
        AccessibilityWindowInfo window = AccessibilityWindowInfo.obtain();
        shadowOf(window).setFocused(true);
        shadowOf(window).setActive(true);
        shadowOf(window).setId(11);
        shadowOf(window).setType(AccessibilityWindowInfo.TYPE_APPLICATION);
        AccessibilityNodeInfo root = AccessibilityNodeInfo.obtain();
        root.setPackageName(pkg);
        root.setClassName(feed ? "androidx.viewpager.widget.ViewPager" : "android.widget.ListView");
        root.setViewIdResourceName(pkg + (feed ? ":id/short_video_root" : ":id/home"));
        root.setVisibleToUser(true);
        root.setBoundsInScreen(new Rect(0, 0, 400, 840));
        shadowOf(root).setAccessibilityWindowInfo(window);
        foreground.root = root;
        foreground.setWindows(Collections.singletonList(window));
        AccessibilityEvent change = AccessibilityEvent.obtain(AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED);
        change.setPackageName(pkg);
        change.setClassName(pkg + ".Home");
        service.onAccessibilityEvent(change);
        idle(100);
    }

    private ViewGroup overlay() {
        for (View v : manager.getViews()) {
            if (v.getLayoutParams() instanceof WindowManager.LayoutParams p
                    && p.type == WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY) return (ViewGroup) v;
        }
        return null;
    }

    private TextView badge() {
        return (TextView) overlay().getChildAt(0);
    }

    private void assertBadgeCentered() {
        idle(50);
        TextView hint = badge();
        assertEquals(View.VISIBLE, hint.getVisibility());
        assertTrue(hint.getWidth() > 0);
        Rect page = new Rect();
        foreground.root.getBoundsInScreen(page);
        int[] position = new int[2];
        hint.getLocationOnScreen(position);
        assertEquals(page.exactCenterX(), position[0] + hint.getWidth() / 2f, 0.5f);
    }

    @Test public void swipeHintIsCenteredOnThePage() {
        navigate("sample.video", true);
        touch(MotionEvent.ACTION_DOWN, 440, 0);
        touch(MotionEvent.ACTION_UP, 140, 80);
        assertBadgeCentered();
    }

    @Test public void manualHintFollowsThePageCenterWhenTheWindowMoves() {
        navigate("sample.video", false);
        foreground.root.setBoundsInScreen(new Rect(0, 0, 375, 840));
        service.requestManual();
        idle(300);
        assertBadgeCentered();
        foreground.root.setBoundsInScreen(new Rect(25, 0, 400, 840));
        idle(900);
        assertBadgeCentered();
    }

    @Test public void feedOnlyAndNoLeakingIntoNextApp() {
        navigate("sample.news", false);
        assertNull(overlay());
        navigate("sample.news", true);
        assertNotNull(overlay());
        navigate("com.smile.gifmaker", true);
        assertNull(overlay());
        navigate("sample.news", true);
        assertNotNull(overlay());
        navigate("sample.news", false);
        assertNull(overlay());
    }

    private void startBiliPreview() {
        foreground.root.setViewIdResourceName("tv.danmaku.bili:id/feed_video");
        AccessibilityNodeInfo preview = AccessibilityNodeInfo.obtain();
        preview.setClassName("android.view.TextureView");
        preview.setContentDescription("暂停播放");
        preview.setVisibleToUser(true);
        preview.setBoundsInScreen(new Rect(0, 120, 400, 420));
        shadowOf(foreground.root).addChild(preview);
        AccessibilityEvent change = AccessibilityEvent.obtain(AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED);
        change.setPackageName("tv.danmaku.bili");
        service.onAccessibilityEvent(change);
        idle(300);
    }

    @Test public void biliPreviewDoesNotInterceptScrollingBeforeOrAfterOpeningVideo() {
        navigate("tv.danmaku.bili", false);
        startBiliPreview();
        assertNull(overlay());

        navigate("tv.danmaku.bili", true);
        assertNotNull(overlay());
        touch(MotionEvent.ACTION_DOWN, 440, 0);
        touch(MotionEvent.ACTION_UP, 140, 80);
        assertEquals(View.VISIBLE, badge().getVisibility());

        navigate("tv.danmaku.bili", false);
        startBiliPreview();
        assertNull(overlay());
        service.requestManual();
        idle(300);
        assertNotNull(overlay());
    }

    @Test public void pauseExclusionAndUserDismissal() {
        Preferences prefs = new Preferences(service);
        navigate("sample.video", true);
        assertNotNull(overlay());
        prefs.setEnabled(false);
        idle(50);
        assertNull(overlay());
        prefs.setEnabled(true);
        idle(50);
        assertNotNull(overlay());
        prefs.exclude("sample.video", true);
        idle(50);
        assertNull(overlay());
        prefs.exclude("sample.video", false);
        idle(50);
        touch(MotionEvent.ACTION_DOWN, 280, 0);
        touch(MotionEvent.ACTION_UP, 100, 60);
        assertEquals(View.VISIBLE, badge().getVisibility());
        badge().performClick();
        idle(1000);
        assertNull(overlay());
    }

    @Test public void manualModeCanCoverUnknownPagesButNeverExcludedApps() {
        navigate("sample.any", false);
        assertNull(overlay());
        service.requestManual();
        idle(300);
        assertNotNull(overlay());
        assertEquals(View.VISIBLE, badge().getVisibility());
        assertTrue(badge().getText().toString().contains("手动防滑"));
        touch(MotionEvent.ACTION_DOWN, 350, 0);
        touch(MotionEvent.ACTION_UP, 150, 80);
        idle(3100);
        assertEquals(View.VISIBLE, badge().getVisibility());
        assertTrue(badge().getText().toString().contains("手动防滑"));
        navigate("com.ss.android.ugc.aweme", false);
        assertNull(overlay());
        service.requestManual();
        idle(300);
        assertNull(overlay());
    }

    private void touch(int action, int y, int ms) {
        touch(action, 120, y, ms);
    }

    private void touch(int action, int x, int y, int ms) {
        MotionEvent event = MotionEvent.obtain(100, 100 + ms, action, x, y, 0);
        assertTrue(overlay().dispatchTouchEvent(event));
        event.recycle();
    }

    @Test public void openingAndTappingTheHiddenBadgeAreaDoNotShowOrDismissIt() {
        navigate("sample.any", true);
        assertEquals(View.GONE, badge().getVisibility());
        idle(3500);
        assertEquals(View.GONE, badge().getVisibility());
        touch(MotionEvent.ACTION_DOWN, 180, 20, 0);
        touch(MotionEvent.ACTION_MOVE, 180, 22, 30);
        touch(MotionEvent.ACTION_UP, 180, 22, 60);
        idle(200);
        assertEquals(1, foreground.getGesturesDispatched().size());
        assertEquals(View.GONE, badge().getVisibility());
    }

    @Test public void showDuringDragThenHideOnlyTheReminderAndAllowAnotherSwipe() {
        navigate("sample.app", true);
        View surface = overlay();
        touch(MotionEvent.ACTION_DOWN, 440, 0);
        touch(MotionEvent.ACTION_MOVE, 439, 10);
        assertEquals(View.GONE, badge().getVisibility());
        touch(MotionEvent.ACTION_MOVE, 250, 50);
        assertEquals(View.VISIBLE, badge().getVisibility());
        assertTrue(badge().getText().toString().contains("已拦截滑动"));
        idle(3200);
        assertEquals(View.VISIBLE, badge().getVisibility());
        touch(MotionEvent.ACTION_UP, 140, 3300);
        idle(3100);
        assertSame(surface, overlay());
        assertEquals(View.GONE, badge().getVisibility());
        touch(MotionEvent.ACTION_DOWN, 140, 0);
        touch(MotionEvent.ACTION_UP, 440, 80);
        assertEquals(View.VISIBLE, badge().getVisibility());
        assertTrue(foreground.getGesturesDispatched().isEmpty());
    }

    @Test public void repeatSwipeRestartsTimeoutAndReentryIsQuiet() {
        navigate("sample.app", true);
        touch(MotionEvent.ACTION_DOWN, 140, 0);
        touch(MotionEvent.ACTION_UP, 440, 80);
        idle(2200);
        touch(MotionEvent.ACTION_DOWN, 440, 0);
        touch(MotionEvent.ACTION_UP, 140, 80);
        idle(1000);
        assertEquals(View.VISIBLE, badge().getVisibility());
        navigate("sample.app", false);
        navigate("sample.app", true);
        assertEquals(View.GONE, badge().getVisibility());
        idle(3100);
        assertEquals(View.GONE, badge().getVisibility());
    }

    @Test public void horizontalMotionAndCancelledDragLeaveNoReminder() {
        navigate("sample.app", true);
        touch(MotionEvent.ACTION_DOWN, 120, 250, 0);
        touch(MotionEvent.ACTION_UP, 240, 251, 80);
        assertEquals(View.GONE, badge().getVisibility());
        touch(MotionEvent.ACTION_DOWN, 280, 0);
        touch(MotionEvent.ACTION_MOVE, 150, 40);
        touch(MotionEvent.ACTION_CANCEL, 150, 60);
        assertEquals(View.GONE, badge().getVisibility());
        assertTrue(foreground.getGesturesDispatched().isEmpty());
    }

    @Test public void verticalSwipeNeverReplayedButStationaryTapIs() {
        navigate("sample.any", true);
        touch(MotionEvent.ACTION_DOWN, 440, 0);
        touch(MotionEvent.ACTION_MOVE, 300, 50);
        touch(MotionEvent.ACTION_UP, 150, 80);
        idle(200);
        assertTrue(foreground.getGesturesDispatched().isEmpty());
        touch(MotionEvent.ACTION_DOWN, 240, 0);
        touch(MotionEvent.ACTION_UP, 242, 70);
        idle(200);
        assertEquals(1, foreground.getGesturesDispatched().size());
    }

    @Test public void changingWindowCancelsPendingTap() {
        navigate("sample.app", true);
        touch(MotionEvent.ACTION_DOWN, 200, 0);
        touch(MotionEvent.ACTION_UP, 200, 50);
        navigate("com.android.settings", false);
        assertTrue(foreground.getGesturesDispatched().isEmpty());
        assertNull(overlay());
    }

    @Test public void overlayEventsDoNotCauseGuardToReattach() {
        navigate("sample.app", true);
        View surface = overlay();
        assertNotNull(surface);
        AccessibilityEvent event = AccessibilityEvent.obtain(AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED);
        event.setPackageName(service.getPackageName());
        service.onAccessibilityEvent(event);
        idle(100);
        assertSame(surface, overlay());
    }

    @Test public void passwordAndCommentPanelSuspendGuard() {
        navigate("sample.app", true);
        assertNotNull(overlay());
        foreground.root.setPassword(true);
        idle(900);
        assertNull(overlay());
        navigate("sample.app", true);
        AccessibilityNodeInfo panel = AccessibilityNodeInfo.obtain();
        panel.setViewIdResourceName("sample.app:id/comment_sheet");
        panel.setVisibleToUser(true);
        panel.setBoundsInScreen(new Rect(0, 270, 400, 840));
        shadowOf(foreground.root).addChild(panel);
        idle(900);
        assertNull(overlay());
    }
}
