package dev.stoproll;

import android.app.Activity;
import android.content.Context;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.content.res.ColorStateList;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

import static android.view.ViewGroup.LayoutParams.MATCH_PARENT;
import static android.view.ViewGroup.LayoutParams.WRAP_CONTENT;

final class Ui {
    static final int INK = 0xff173832, MUTED = 0xff566e66, GREEN = 0xff104d42,
            LIME = 0xffc6f7a2, WHITE = 0xffffffff, FAINT = 0xffe3ebe3;
    private final Context context;

    Ui(Context context) {
        this.context = context;
    }

    int dp(int n) {
        return Math.round(n * context.getResources().getDisplayMetrics().density);
    }

    LinearLayout page(Activity activity) {
        LinearLayout page = column();
        page.setFitsSystemWindows(true);
        activity.setContentView(page);
        return page;
    }

    LinearLayout column() {
        LinearLayout view = new LinearLayout(context);
        view.setOrientation(LinearLayout.VERTICAL);
        return view;
    }

    LinearLayout row() {
        LinearLayout row = new LinearLayout(context);
        row.setGravity(Gravity.CENTER_VERTICAL);
        return row;
    }

    GradientDrawable shape(int color, int radius) {
        GradientDrawable shape = new GradientDrawable();
        shape.setColor(color);
        shape.setCornerRadius(dp(radius));
        return shape;
    }

    void pressable(View view, int color, int radius) {
        view.setBackground(new RippleDrawable(ColorStateList.valueOf(0x23084738),
                shape(color, radius), null));
    }

    TextView text(String title, int sp, int color, boolean bold) {
        TextView text = new TextView(context);
        text.setText(title);
        text.setTextSize(sp);
        text.setTextColor(color);
        text.setLineSpacing(dp(2), 1);
        if (bold) text.setTypeface(Typeface.DEFAULT_BOLD);
        return text;
    }

    Button button(String title, int color, int background) {
        Button button = new Button(context);
        button.setAllCaps(false);
        button.setText(title);
        button.setTextColor(color);
        button.setTextSize(15);
        button.setTypeface(Typeface.DEFAULT_BOLD);
        button.setMinimumHeight(dp(48));
        button.setStateListAnimator(null);
        button.setPadding(dp(12), dp(10), dp(12), dp(10));
        pressable(button, background, 15);
        return button;
    }

    void add(LinearLayout parent, View child, int top) {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT);
        params.topMargin = dp(top);
        parent.addView(child, params);
    }

    void stretch(LinearLayout row, View child) {
        row.addView(child, new LinearLayout.LayoutParams(0, WRAP_CONTENT, 1));
    }

    void pad(View view, int horizontal, int vertical) {
        view.setPadding(dp(horizontal), dp(vertical), dp(horizontal), dp(vertical));
    }
}
