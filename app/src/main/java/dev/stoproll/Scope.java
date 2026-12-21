package dev.stoproll;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.Set;

final class Scope {
    private Scope() {}

    static final Set<String> DEFAULT_EXCLUSIONS = Collections.unmodifiableSet(new HashSet<>(
            Arrays.asList(
                    "com.ss.android.ugc.aweme",        // 抖音
                    "com.ss.android.ugc.aweme.lite",   // 抖音极速版
                    "com.ss.android.ugc.live",         // 抖音火山版
                    "com.smile.gifmaker",              // 快手
                    "com.kuaishou.nebula",             // 快手极速版
                    "com.kuaishou.concept",            // 快手概念版
                    "com.zhiliaoapp.musically",        // TikTok
                    "com.ss.android.ugc.trill"
            )));

    static boolean systemUi(String pkg) {
        return pkg.isEmpty() || pkg.equals("android") || pkg.equals("com.android.systemui")
                || pkg.equals("com.android.settings") || pkg.equals("com.android.permissioncontroller")
                || pkg.equals("com.google.android.permissioncontroller")
                || pkg.equals("com.android.packageinstaller")
                || pkg.equals("com.google.android.packageinstaller")
                || pkg.equals("com.android.launcher3") || pkg.equals("com.miui.home")
                || pkg.equals("com.google.android.apps.nexuslauncher");
    }

    static boolean allowed(String pkg, String self, Set<String> exclusions) {
        return !pkg.equals(self) && !systemUi(pkg) && !exclusions.contains(pkg);
    }
}
