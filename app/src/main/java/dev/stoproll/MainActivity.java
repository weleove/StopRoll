package dev.stoproll;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.os.Bundle;
import android.provider.Settings;
import android.view.Gravity;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import static dev.stoproll.Ui.*;

public final class MainActivity extends Activity {
    private final Ui ui = new Ui(this);
    private Preferences prefs;
    private TextView status, detail, scopeInfo;
    private Button primary;

    @Override protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        prefs = new Preferences(this);
        LinearLayout page = ui.page(this);
        ScrollView scroll = new ScrollView(this);
        scroll.setVerticalScrollBarEnabled(false);
        page.addView(scroll);
        LinearLayout body = ui.column();
        ui.pad(body, 22, 24);
        scroll.addView(body);

        LinearLayout brand = ui.row();
        ImageView icon = new ImageView(this);
        icon.setImageResource(R.mipmap.ic_launcher);
        brand.addView(icon, ui.dp(40), ui.dp(40));
        TextView name = ui.text(getString(R.string.app_name), 23, INK, true);
        name.setPadding(ui.dp(9), 0, 0, 0);
        brand.addView(name);
        ui.add(body, brand, 0);

        LinearLayout hero = ui.column();
        hero.setBackground(ui.shape(GREEN, 26));
        ui.pad(hero, 22, 22);
        ui.add(body, hero, 21);
        LinearLayout heading = ui.row();
        status = ui.text("", 25, WHITE, true);
        ui.stretch(heading, status);
        ImageView mark = new ImageView(this);
        mark.setImageResource(R.drawable.ic_stop);
        mark.setColorFilter(LIME);
        heading.addView(mark, ui.dp(29), ui.dp(29));
        ui.add(hero, heading, 0);
        detail = ui.text("", 15, 0xffd2e9df, false);
        ui.add(hero, detail, 7);
        primary = ui.button("", INK, LIME);
        primary.setOnClickListener(v -> {
            if (VideoGuardService.current == null) {
                openSettings();
            } else {
                prefs.setEnabled(!prefs.enabled());
                refresh();
            }
        });
        ui.add(hero, primary, 20);

        LinearLayout scope = ui.row();
        ui.pressable(scope, WHITE, 20);
        ui.pad(scope, 18, 17);
        LinearLayout titles = ui.column();
        ui.add(titles, ui.text("排除应用", 17, INK, true), 0);
        scopeInfo = ui.text("", 13, MUTED, false);
        ui.add(titles, scopeInfo, 4);
        ui.stretch(scope, titles);
        scope.addView(ui.text("›", 26, GREEN, false));
        scope.setOnClickListener(v -> startActivity(new Intent(this, ExclusionsActivity.class)));
        ui.add(body, scope, 14);

        ui.add(body, ui.text("使用方法", 18, INK, true), 26);
        tip(body, "1", "点进竖屏短视频", "识别后自动防滑，观看时不显示提示。从画面中间上下滑动时，才会出现「已拦截滑动」。");
        tip(body, "2", "保留常用操作", "轻点画面可播放或暂停。右侧按钮、底部和边缘留给原应用。想解除防滑，上下滑一下，再点提示条。");
        tip(body, "3", "没识别到？手动锁定", "在系统快捷设置里添加「本页防滑」。播放时点它，再收起通知栏。手动防滑最长 10 分钟。");
        Button privacy = ui.button("无障碍权限与隐私", GREEN, FAINT);
        privacy.setOnClickListener(v -> openSettings());
        ui.add(body, privacy, 22);
    }

    private void tip(LinearLayout parent, String number, String title, String body) {
        LinearLayout row = ui.row();
        row.setGravity(Gravity.TOP);
        TextView index = ui.text(number, 13, GREEN, true);
        index.setGravity(Gravity.CENTER);
        index.setBackground(ui.shape(FAINT, 14));
        row.addView(index, ui.dp(26), ui.dp(26));
        LinearLayout lines = ui.column();
        lines.setPadding(ui.dp(12), 0, 0, 0);
        ui.add(lines, ui.text(title, 16, INK, true), 0);
        ui.add(lines, ui.text(body, 14, MUTED, false), 4);
        ui.stretch(row, lines);
        ui.add(parent, row, 16);
    }

    @Override protected void onResume() {
        super.onResume();
        refresh();
        status.postDelayed(this::refresh, 600);
    }

    private void refresh() {
        if (isDestroyed()) return;
        boolean connected = VideoGuardService.current != null;
        boolean active = connected && prefs.enabled();
        status.setText(!connected ? "开启防滑" : active ? "防滑已开启" : "防滑已暂停");
        detail.setText(!connected ? "在系统无障碍设置中找到 StopRoll 并开启，自动识别各应用里的短视频。"
                : active ? "自动识别竖屏短视频，拦住下一次习惯性的滑动。"
                : "已暂停所有应用的自动识别和手动防滑。");
        primary.setText(!connected ? "前往无障碍设置" : active ? "暂停防滑" : "恢复防滑");
        scopeInfo.setText(prefs.excluded().equals(Scope.DEFAULT_EXCLUSIONS)
                ? "默认排除抖音、快手、TikTok 等版本"
                : getString(R.string.scope_info, prefs.excluded().size()));
    }

    private void openSettings() {
        new AlertDialog.Builder(this)
                .setTitle("允许 StopRoll 识别短视频")
                .setMessage("开启无障碍服务后，StopRoll 可以读取屏幕内容、执行手势。"
                        + "它会在本机检查前台应用的页面结构和控件标签，识别视频后覆盖播放区域，"
                        + "拦截滑动，并在原位置转发你的轻点。\n\n"
                        + "排除名单内的应用只核对身份，不扫描控件。StopRoll 不保存页面内容或观看记录，不联网。"
                        + "你可以随时暂停，或在系统设置中关闭服务。")
                .setPositiveButton("打开系统设置", (dialog, which) -> {
                    try {
                        startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS));
                    } catch (ActivityNotFoundException e) {
                        Toast.makeText(this, "请在系统设置中搜索“无障碍”", Toast.LENGTH_LONG).show();
                    }
                })
                .setNegativeButton("关闭", null).show();
    }
}
