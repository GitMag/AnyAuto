package com.mag.anyauto;

import android.app.ActionBar;
import android.app.Activity;
import android.os.Build;
import android.os.Bundle;
import android.view.MenuItem;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/** Help: set-up, what happens while in the car, the limits. */
public final class HelpActivity extends Activity {

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        setTitle(getString(R.string.help));
        ActionBar ab = getActionBar();
        if (ab != null) ab.setDisplayHomeAsUpEnabled(true);

        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(dp(16), dp(8), dp(16), dp(16));

        heading(col, getString(R.string.help_setup));
        para(col, getString(R.string.help_setup_shizuku));
        para(col, getString(R.string.help_setup_install));
        para(col, getString(R.string.help_setup_choose));
        para(col, getString(R.string.help_setup_launch));

        heading(col, getString(R.string.help_in_car));
        para(col, getString(R.string.help_power));
        para(col, getString(R.string.help_keep_phone_on));
        para(col, getString(R.string.help_screen_flicker));
        para(col, getString(R.string.help_keyboard_phone));
        para(col, getString(R.string.help_nav_actions));
        para(col, getString(R.string.help_full_screen));
        para(col, getString(R.string.help_resolution));
        if (Stretch.available()) {
            para(col, getString(R.string.help_stretch));
            if (Stretch.byApp()) {
                para(col, getString(R.string.help_stretch_restart));
            }
        } else {
            para(col, getString(R.string.help_portrait));
        }

        heading(col, getString(R.string.help_knob));
        para(col, getString(R.string.help_pointer));
        para(col, getString(R.string.help_pointer_scroll));
        para(col, getString(R.string.help_pointer_idle));
        para(col, getString(R.string.help_pointer_buttons));

        heading(col, getString(R.string.help_updates));
        para(col, getString(R.string.help_check_updates));

        heading(col, getString(R.string.help_limits));
        para(col, getString(R.string.help_protected));
        para(col, getString(R.string.keyboard_min_version));
        para(col, getString(R.string.help_lock));
        para(col, getString(R.string.help_one_display));

        Button ua = Ui.textButton(this, MainActivity.unknownAutoLabel(this));
        ua.setOnClickListener(v -> MainActivity.openUnknownAuto(this));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(16);
        col.addView(ua, lp);

        ScrollView scroll = new ScrollView(this);
        scroll.addView(col);
        scroll.setClipToPadding(false);
        scroll.setOnApplyWindowInsetsListener((v, insets) -> {
            int top = Build.VERSION.SDK_INT >= 30
                    ? insets.getInsets(WindowInsets.Type.systemBars()).top
                    : insets.getSystemWindowInsetTop();
            int bottom = Build.VERSION.SDK_INT >= 30
                    ? insets.getInsets(WindowInsets.Type.systemBars()).bottom
                    : insets.getSystemWindowInsetBottom();
            v.setPadding(0, top, 0, bottom);
            return insets;
        });
        setContentView(scroll);
    }

    @Override
    public boolean onOptionsItemSelected(MenuItem item) {
        if (item.getItemId() == android.R.id.home) {
            finish();
            return true;
        }
        return super.onOptionsItemSelected(item);
    }

    private void heading(LinearLayout col, String s) {
        TextView t = Ui.text(this, s, 16, true, Ui.text(this));
        t.setPadding(0, dp(20), 0, dp(4));
        col.addView(t);
    }

    private void para(LinearLayout col, String s) {
        TextView t = Ui.text(this, s, 14, false, Ui.text2(this));
        t.setPadding(0, dp(4), 0, dp(4));
        t.setLineSpacing(0, 1.15f);
        col.addView(t);
    }

    private int dp(float v) {
        return Ui.dp(this, v);
    }
}
