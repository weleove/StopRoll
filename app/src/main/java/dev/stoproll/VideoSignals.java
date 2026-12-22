package dev.stoproll;

import java.util.Locale;
import java.util.regex.Pattern;

/** One short-lived set of evidence from visible nodes. Coordinates are fractions of the window. */
final class VideoSignals {
    private static final int LIKE = 1, COMMENT = 2, SHARE = 4, SAVE = 8, FOLLOW = 16;
    private static final Pattern COUNT = Pattern.compile("[0-9.,万千亿kKwWmM+ ]{1,10}");
    private static final Pattern COMMENT_HEADING =
            Pattern.compile("(?:共\\s*)?[0-9.,万千亿kKwW+ ]+条?评论|评论\\s*[(（]?[0-9.,万千亿kKwW+ ]+[)）]?");
    private final boolean bilibili, knownPlayer;
    private boolean biliHome, biliViewer;
    private boolean shortFeed, player, largePlayer, paging, scrolling, panel;
    private int actions, sideActions, bottomActions, sideCounts;
    private float topControl = 1, bottomControl;

    VideoSignals(String pkg, String activity) {
        String name = compact(activity);
        bilibili = pkg.equals("tv.danmaku.bili") || pkg.equals("com.bilibili.app.in");
        biliHome = bilibili && endsWithAny(name, ".mainactivity", ".mainactivityv2", ".homeactivity");
        knownPlayer = (bilibili && name.contains("video.story.story") && name.endsWith("activity"))
                || (pkg.equals("com.tencent.mm") && endsWithAny(name,
                    ".finderhomeui", ".finderhomeaffinityui", ".findervideotimelineui"))
                || endsWithAny(name, ".shortvideoactivity", ".shortvideoplayactivity",
                    ".shortvideodetailactivity", ".videofeedactivity", ".verticalvideoactivity",
                    ".reelsactivity", ".shortsactivity");
        shortFeed = feedName(name);
    }

    void add(String id, String type, String label, boolean scrollable, boolean editing,
             float left, float top, float right, float bottom) {
        float w = right - left, h = bottom - top;
        if (w <= 0 || h <= 0) return;
        String key = compact(id.substring(id.lastIndexOf('/') + 1));
        String cls = compact(type);
        String text = label.length() <= 32 ? label.trim().toLowerCase(Locale.ROOT) : "";
        boolean full = w >= .76f && h >= .68f;
        boolean small = w <= .43f && h <= .15f;
        boolean side = small && left >= .67f && top >= .17f && bottom <= .98f;
        // Visible home tabs can be fresher than the last window-state event after Back.
        if (bilibili && small && top >= .84f
                && ((left < .20f && text.startsWith("首页")) || (right > .80f && text.equals("我的")))) {
            biliHome = true;
        }
        if (editing || has(key, "commentpanel", "commentlist", "commentsheet", "commentdialog",
                "commentrecycler", "replylist", "sharesheet", "sharepanel", "bottomsheetdialog")
                || has(cls, "commentpanel", "commentsheet", "commentdialog")
                || (!side && top < .80f && COMMENT_HEADING.matcher(text).matches())) {
            panel = true;
        }

        if (full) {
            scrolling |= scrollable;
            paging |= has(cls, "viewpager", "verticalpager", "snaphelper")
                    || has(key, "viewpager", "verticalpager", "videopager");
            shortFeed |= feedName(key) || feedName(cls);
            if (bilibili) biliViewer |= immersiveName(key) || immersiveName(cls);
        }
        if (w >= .70f && h >= .32f) {
            boolean media = has(key, "videoview", "player", "videocontainer", "videosurface",
                    "videoarea", "videolayout", "videorender")
                    || has(cls, "videoview", "surfaceview", "textureview", "player");
            player |= media;
            largePlayer |= full && media;
            if (bilibili && full && media) biliViewer = true;
        }
        largePlayer |= cls.endsWith("seekbar") && w > .65f && top > .76f;
        player |= has(key, "playpause", "videoprogress", "videoseek", "playerprogress")
                || cls.endsWith("seekbar") && w > .50f && top > .55f
                || has(text, "暂停播放", "播放视频", "暂停视频", "继续播放", "pause video", "play video")
                || text.equals("暂停") || text.equals("pause");
        shortFeed |= has(text, "上滑切换视频", "上滑看更多视频", "滑动查看下一个视频",
                "swipe up for next video") || text.equals("下一个视频") || text.equals("next video");

        if (!small) return;
        int action = action(key, text);
        actions |= action;
        if (top > .76f) bottomActions |= action;
        if (side && (action != 0 || (!text.isEmpty() && COUNT.matcher(text).matches()))) {
            sideActions |= action;
            if (action == 0) sideCounts++;
            float middle = (top + bottom) / 2;
            topControl = Math.min(topControl, middle);
            bottomControl = Math.max(bottomControl, middle);
        }
    }

    boolean hasPanel() {
        return panel;
    }

    boolean matches() {
        if (panel || biliHome) return false;
        if (knownPlayer) return true;
        // A feed pager, a preview's seek bar and counts from other cards can coexist on Bilibili.
        // Without a known activity, require a page-sized player or dedicated video container.
        if (bilibili && !biliViewer) return false;
        int total = Integer.bitCount(actions);
        int side = Integer.bitCount(sideActions);
        boolean rail = bottomControl - topControl >= .115f
                && (side >= 2 || side + sideCounts >= 3);
        return (shortFeed && (player || paging || (scrolling && total >= 2) || rail))
                || (largePlayer && (paging || scrolling) && Integer.bitCount(bottomActions) >= 2)
                || (player && rail && (paging || scrolling || total >= 2));
    }

    private static int action(String id, String text) {
        if (has(id, "btnlike", "likebutton", "likeicon", "digg", "praise", "favorbutton")
                || id.equals("like") || has(text, "点赞", "取消赞", "已赞")
                || text.equals("赞") || text.startsWith("like") || text.startsWith("unlike")) return LIKE;
        if (id.contains("comment") || has(text, "评论", "comment")) return COMMENT;
        if (id.contains("share") || has(text, "分享", "转发", "share")) return SHARE;
        if (has(id, "collect", "favorite", "bookmark")
                || has(text, "收藏", "favorite", "save", "bookmark")) return SAVE;
        if (id.contains("follow") || text.equals("关注") || text.equals("follow")) return FOLLOW;
        return 0;
    }

    private static String compact(String name) {
        return name.toLowerCase(Locale.ROOT).replace("_", "").replace("-", "");
    }

    private static boolean immersiveName(String name) {
        return has(name, "shortvideo", "verticalvideo", "storyvideo", "immersivevideo");
    }

    private static boolean feedName(String name) {
        return immersiveName(name) || has(name, "videofeed", "videopager", "reelviewer",
                "reelsviewer", "shortsplayer", "shortscontainer", "reelwatch", "feedvideo",
                "videostream", "videorecommendpager");
    }

    private static boolean has(String text, String... parts) {
        for (String part : parts) if (text.contains(part)) return true;
        return false;
    }

    private static boolean endsWithAny(String text, String... parts) {
        for (String part : parts) if (text.endsWith(part)) return true;
        return false;
    }
}
