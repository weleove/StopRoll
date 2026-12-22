package dev.stoproll;

import org.junit.Test;

import static org.junit.Assert.*;

public class DetectionTest {
    private static VideoSignals generic() {
        return new VideoSignals("org.example.anyapp", "org.example.HomeActivity");
    }

    private static void rail(VideoSignals signals) {
        signals.add("", "", "点赞", false, false, .82f, .40f, .96f, .48f);
        signals.add("", "", "评论 120", false, false, .82f, .55f, .96f, .62f);
        signals.add("", "", "分享", false, false, .82f, .70f, .96f, .78f);
    }

    @Test public void unknownAppWithPlayerAndSideRail() {
        VideoSignals signals = generic();
        signals.add("", "android.view.SurfaceView", "", false, false, 0, 0, 1, 1);
        rail(signals);
        assertTrue(signals.matches());
    }

    @Test public void videoFeedIdWithPager() {
        VideoSignals signals = generic();
        signals.add("pkg:id/short_video_root", "ViewPager2", "", true, false, 0, 0, 1, .95f);
        assertTrue(signals.matches());
    }

    @Test public void obfuscatedActionIdsWithCountsAndPlayer() {
        VideoSignals signals = generic();
        signals.add("", "ViewPager", "", true, false, 0, 0, 1, 1);
        signals.add("", "SeekBar", "", false, false, .1f, .92f, .95f, .94f);
        for (int i = 0; i < 3; i++) {
            signals.add("", "", "1.3万", false, false, .84f, .4f + .1f * i, .92f, .46f + .1f * i);
        }
        assertTrue(signals.matches());
    }

    @Test public void storyActivityAndVideoChannels() {
        assertTrue(new VideoSignals("tv.danmaku.bili",
                "com.bilibili.video.story.StoryVideoActivity").matches());
        assertTrue(new VideoSignals("com.tencent.mm",
                "com.tencent.mm.plugin.finder.ui.FinderHomeAffinityUI").matches());
        assertFalse(new VideoSignals("tv.danmaku.bili",
                "com.bilibili.video.videodetail.VideoDetailsActivity").matches());
    }

    @Test public void biliHomeDoesNotBecomeAViewerWhenPreviewStarts() {
        VideoSignals home = new VideoSignals("tv.danmaku.bili", "tv.danmaku.bili.MainActivityV2");
        home.add("video_pager", "ViewPager", "", true, false, 0, .08f, 1, .92f);
        home.add("player", "TextureView", "暂停", false, false, 0, .1f, 1, .8f);
        rail(home);
        assertFalse(home.matches());
    }

    @Test public void biliHomeNavigationOverridesStaleStoryActivity() {
        VideoSignals page = new VideoSignals("com.bilibili.app.in",
                "com.bilibili.video.story.StoryVideoActivity");
        assertTrue(page.matches());
        page.add("", "TextView", "首页", false, false, .02f, .91f, .17f, .97f);
        page.add("", "TextView", "我的", false, false, .83f, .91f, .99f, .97f);
        assertFalse(page.matches());
    }

    @Test public void biliPreviewControlsWithoutActivityDoNotProveFullscreenPlayback() {
        VideoSignals page = new VideoSignals("tv.danmaku.bili", "");
        page.add("feed_video", "ViewPager", "", true, false, 0, 0, 1, 1);
        page.add("", "SurfaceView", "", false, false, 0, .45f, 1, .83f);
        page.add("video_progress", "SeekBar", "暂停播放", false, false, .1f, .81f, .9f, .83f);
        rail(page);
        assertFalse(page.matches());
    }

    @Test public void biliImmersiveVideoStillWorksWithoutActivity() {
        VideoSignals page = new VideoSignals("tv.danmaku.bili", "");
        page.add("", "SurfaceView", "", false, false, 0, .04f, 1, .95f);
        rail(page);
        assertTrue(page.matches());
    }

    @Test public void galleryOrListDoesNotSuffice() {
        VideoSignals signals = generic();
        signals.add("", "androidx.viewpager.widget.ViewPager", "", true, false, 0, 0, 1, 1);
        rail(signals);
        assertFalse(signals.matches());
        signals.add("video_feed_card", "VideoView", "短视频", true, false, 0, .3f, .45f, .6f);
        assertFalse(signals.matches());
    }

    @Test public void ordinaryVideoWithHorizontalActionRow() {
        VideoSignals signals = generic();
        signals.add("", "RecyclerView", "", true, false, 0, 0, 1, 1);
        signals.add("player", "", "暂停", false, false, 0, 0, 1, .35f);
        signals.add("", "", "点赞", false, false, .68f, .4f, .75f, .48f);
        signals.add("", "", "分享", false, false, .8f, .4f, .88f, .48f);
        assertFalse(signals.matches());
    }

    @Test public void fullHeightVideoAndBottomActionsRequirePagingOrScrolling() {
        VideoSignals signals = new VideoSignals("com.xingin.xhs", "example.Detail");
        signals.add("", "SurfaceView", "", false, false, 0, .05f, 1, .90f);
        signals.add("", "", "点赞", false, false, .52f, .91f, .64f, .98f);
        signals.add("", "", "收藏", false, false, .67f, .91f, .78f, .98f);
        signals.add("", "", "评论", false, false, .81f, .91f, .97f, .98f);
        assertFalse(signals.matches());
        signals.add("", "RecyclerView", "", true, false, 0, 0, 1, 1);
        assertTrue(signals.matches());
    }

    @Test public void commentSheetAndEditingTakePriority() {
        VideoSignals sheet = new VideoSignals("com.xingin.xhs", "com.xingin.VideoFeedActivity");
        assertTrue(sheet.matches());
        sheet.add("comment_list", "RecyclerView", "", true, false, 0, .4f, 1, 1);
        assertTrue(sheet.hasPanel());
        assertFalse(sheet.matches());
        VideoSignals typing = new VideoSignals("any", "app.ShortsActivity");
        typing.add("", "EditText", "", false, true, 0, .5f, 1, .6f);
        assertFalse(typing.matches());
    }

    @Test public void commentHeadingIsNotSideButton() {
        VideoSignals signals = new VideoSignals("any", "app.ShortsActivity");
        signals.add("", "", "评论 26", false, false, .83f, .3f, .92f, .37f);
        assertTrue(signals.matches());
        signals.add("", "", "共 26 条评论", false, false, .3f, .3f, .7f, .37f);
        assertFalse(signals.matches());
    }

    @Test public void excludeByPackageWithoutRestrictingOtherApps() {
        for (String pkg : new String[]{"com.ss.android.ugc.aweme", "com.ss.android.ugc.aweme.lite",
                "com.smile.gifmaker", "com.kuaishou.nebula", "dev.stoproll", "com.android.systemui"}) {
            assertFalse(Scope.allowed(pkg, "dev.stoproll", Scope.DEFAULT_EXCLUSIONS));
        }
        for (String pkg : new String[]{"com.xingin.xhs", "tv.danmaku.bili", "com.tencent.mm",
                "org.example.unknown"}) {
            assertTrue(Scope.allowed(pkg, "dev.stoproll", Scope.DEFAULT_EXCLUSIONS));
        }
    }

    @Test public void bothDirectionsAndReversedDragsStayBlocked() {
        for (int direction : new int[]{1, -1}) {
            Stroke stroke = new Stroke(10);
            stroke.down(120, 500);
            stroke.move(125, 500 + direction * 280);
            stroke.move(120, 500);
            assertTrue(stroke.wasVertical());
            assertFalse(stroke.isTap(95));
        }
    }

    @Test public void onlyForwardSingleShortTap() {
        Stroke stroke = new Stroke(10);
        stroke.down(100, 220);
        stroke.move(105, 217);
        assertTrue(stroke.isTap(150));
        assertFalse(stroke.isTap(500));
        stroke.cancel();
        assertFalse(stroke.isTap(120));
    }
}
