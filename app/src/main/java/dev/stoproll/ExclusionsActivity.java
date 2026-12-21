package dev.stoproll;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;

import java.text.Collator;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

import static android.view.ViewGroup.LayoutParams.MATCH_PARENT;
import static dev.stoproll.Ui.*;

public final class ExclusionsActivity extends Activity {
    private static final Pattern PACKAGE = Pattern.compile("[A-Za-z][A-Za-z0-9_]*(\\.[A-Za-z][A-Za-z0-9_]*)+");
    private final Ui ui = new Ui(this);
    private final Map<String, String> apps = new HashMap<>();
    private final List<String> rows = new ArrayList<>();
    private final AppList adapter = new AppList();
    private Preferences prefs;
    private EditText search;
    private Button add;
    private TextView help;

    @Override protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        prefs = new Preferences(this);
        LinearLayout page = ui.page(this);
        LinearLayout content = ui.column();
        ui.pad(content, 18, 12);
        page.addView(content, MATCH_PARENT, MATCH_PARENT);
        LinearLayout top = ui.row();
        Button back = ui.button("‹  返回", GREEN, FAINT);
        back.setOnClickListener(v -> finish());
        top.addView(back);
        TextView title = ui.text("排除应用", 21, INK, true);
        title.setGravity(android.view.Gravity.CENTER);
        ui.stretch(top, title);
        Button reset = ui.button("恢复默认", GREEN, FAINT);
        reset.setOnClickListener(v -> new AlertDialog.Builder(this)
                .setTitle("恢复默认排除名单？")
                .setMessage("自定义选择会被替换，抖音、快手和 TikTok 等版本将重新排除。")
                .setPositiveButton("恢复", (dialog, which) -> {
                    prefs.reset();
                    search.setText("");
                    filter();
                })
                .setNegativeButton("取消", null).show());
        top.addView(reset);
        ui.add(content, top, 0);

        help = ui.text("正在读取可启动的应用…", 14, MUTED, false);
        ui.add(content, help, 16);
        search = new EditText(this);
        search.setId(android.R.id.input);
        search.setSingleLine();
        search.setHint("搜索应用名称，或输入完整包名");
        search.setTextSize(15);
        search.setTextColor(INK);
        search.setHintTextColor(MUTED);
        search.setBackground(ui.shape(WHITE, 14));
        ui.pad(search, 14, 14);
        ui.add(content, search, 14);
        add = ui.button("将此包名加入排除名单", GREEN, FAINT);
        add.setVisibility(View.GONE);
        add.setOnClickListener(v -> {
            prefs.exclude(query(), true);
            filter();
        });
        ui.add(content, add, 8);
        search.addTextChangedListener(new TextWatcher() {
            @Override public void afterTextChanged(Editable s) { filter(); }
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
        });

        ListView list = new ListView(this);
        list.setDivider(null);
        list.setAdapter(adapter);
        list.setOnItemClickListener((parent, view, position, id) -> {
            String pkg = rows.get(position);
            boolean checked = !prefs.excluded().contains(pkg);
            prefs.exclude(pkg, checked);
            adapter.notifyDataSetChanged();
        });
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(MATCH_PARENT, 0, 1);
        params.topMargin = ui.dp(8);
        content.addView(list, params);
        new Thread(this::loadApps, "launcher-list").start();
    }

    private void loadApps() {
        PackageManager pm = getPackageManager();
        Map<String, String> installed = new HashMap<>();
        Intent launcher = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
        for (ResolveInfo r : pm.queryIntentActivities(launcher, 0)) {
            String pkg = r.activityInfo.packageName;
            if (!Scope.systemUi(pkg) && !pkg.equals(getPackageName())) {
                installed.put(pkg, r.loadLabel(pm).toString());
            }
        }
        runOnUiThread(() -> {
            if (isDestroyed()) return;
            apps.putAll(installed);
            help.setText("勾选后，该应用的所有页面都可以自由滑动。未安装的预设也会列出，方便提前调整。");
            filter();
        });
    }

    private String query() {
        return search.getText().toString().trim();
    }

    private void filter() {
        String q = query().toLowerCase(Locale.ROOT);
        Set<String> excluded = prefs.excluded();
        Map<String, String> all = new HashMap<>(apps);
        for (String pkg : Scope.DEFAULT_EXCLUSIONS) all.putIfAbsent(pkg, defaultName(pkg));
        for (String pkg : excluded) all.putIfAbsent(pkg, defaultName(pkg));
        rows.clear();
        for (Map.Entry<String, String> entry : all.entrySet()) {
            if (entry.getKey().toLowerCase(Locale.ROOT).contains(q)
                    || entry.getValue().toLowerCase(Locale.ROOT).contains(q)) rows.add(entry.getKey());
        }
        Collator zh = Collator.getInstance(Locale.CHINA);
        rows.sort(Comparator.<String>comparingInt(pkg -> excluded.contains(pkg) ? 0 : 1)
                .thenComparing(all::get, zh).thenComparing(Comparator.naturalOrder()));
        add.setVisibility(PACKAGE.matcher(query()).matches() && !all.containsKey(query())
                && !query().equals(getPackageName()) && !Scope.systemUi(query()) ? View.VISIBLE : View.GONE);
        adapter.notifyDataSetChanged();
    }

    private String defaultName(String pkg) {
        return switch (pkg) {
            case "com.ss.android.ugc.aweme" -> "抖音";
            case "com.ss.android.ugc.aweme.lite" -> "抖音极速版";
            case "com.ss.android.ugc.live" -> "抖音火山版";
            case "com.smile.gifmaker" -> "快手";
            case "com.kuaishou.nebula" -> "快手极速版";
            case "com.kuaishou.concept" -> "快手概念版";
            case "com.zhiliaoapp.musically", "com.ss.android.ugc.trill" -> "TikTok";
            default -> "自定义包名";
        };
    }

    private final class AppList extends BaseAdapter {
        @Override public int getCount() { return rows.size(); }
        @Override public String getItem(int position) { return rows.get(position); }
        @Override public long getItemId(int position) { return position; }

        @Override public View getView(int position, View view, ViewGroup parent) {
            LinearLayout row;
            if (view == null) {
                row = ui.row();
                ui.pad(row, 4, 11);
                LinearLayout labels = ui.column();
                ui.add(labels, ui.text("", 16, INK, true), 0);
                ui.add(labels, ui.text("", 12, MUTED, false), 2);
                ui.stretch(row, labels);
                CheckBox check = new CheckBox(ExclusionsActivity.this);
                check.setFocusable(false);
                check.setClickable(false);
                check.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
                row.addView(check);
            } else {
                row = (LinearLayout) view;
            }
            String pkg = getItem(position);
            boolean excluded = prefs.excluded().contains(pkg);
            String label = apps.getOrDefault(pkg, defaultName(pkg));
            LinearLayout labels = (LinearLayout) row.getChildAt(0);
            ((TextView) labels.getChildAt(0)).setText(apps.containsKey(pkg) ? label : label + "  ·  包名");
            ((TextView) labels.getChildAt(1)).setText(pkg);
            ((CheckBox) row.getChildAt(1)).setChecked(excluded);
            row.setContentDescription(label + "，" + pkg + (excluded ? "，已排除" : "，未排除"));
            return row;
        }
    }
}
