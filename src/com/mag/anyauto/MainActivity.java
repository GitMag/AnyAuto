package com.mag.anyauto;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Insets;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.view.Gravity;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.widget.BaseAdapter;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.ProgressBar;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

/**
 * Home: status cards only when something needs doing (the car
 * has the display, Shizuku isn't ready, not installed for the car), then the apps in the car with
 * Try, and one pinned button at the bottom, Choose apps. Help and the install guidance are in
 * the overflow menu.
 */
public final class MainActivity extends Activity implements Shell.Listener {
    static final String UNKNOWNAUTO = "com.mag.unknownauto";
    static final String UNKNOWNAUTO_RELEASES = "https://github.com/GitMag/UnknownAuto/releases/latest";
    private static final int MENU_HELP = 1, MENU_INSTALL = 2, MENU_KEYBOARD = 3, MENU_FULL = 4, MENU_PHONE_ON = 5,
            MENU_AUTO_UPDATE = 6, MENU_CHECK_UPDATE = 7, MENU_NAV_SIDE = 8, MENU_POINTER = 9, MENU_STRETCH = 10,
            MENU_RESOLUTION = 11;

    private LinearLayout cards;
    private TextView section, sectionCount;
    private View empty;
    private final AppAdapter adapter = new AppAdapter();
    private List<Apps.App> chosen = new ArrayList<>();
    private final Runnable carChanged = this::refresh;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        Shell.init(this);
        setTitle(R.string.app_name);

        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.VERTICAL);
        cards = new LinearLayout(this);
        cards.setOrientation(LinearLayout.VERTICAL);
        header.addView(cards);

        LinearLayout sec = new LinearLayout(this);
        sec.setOrientation(LinearLayout.HORIZONTAL);
        sec.setPadding(dp(16), dp(16), dp(16), dp(4));
        section = Ui.text(this, getString(R.string.in_car), 14, true, Ui.accent(this));
        sec.addView(section, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        sectionCount = Ui.text(this, "", 14, false, Ui.text2(this));
        sec.addView(sectionCount);
        header.addView(sec);

        empty = emptyState();
        header.addView(empty);

        ListView list = new ListView(this);
        list.addHeaderView(header, null, false);
        list.setAdapter(adapter);
        list.setDivider(null);
        list.setClipToPadding(false);
        list.setOnItemClickListener((parent, view, pos, id) -> {
            Apps.App a = (Apps.App) parent.getItemAtPosition(pos);
            if (a != null) tryApp(a);
        });

        Button choose = Ui.filled(this, getString(R.string.choose_apps));
        choose.setOnClickListener(v -> startActivity(new Intent(this, PickerActivity.class)));

        FrameLayout root = new FrameLayout(this);
        root.addView(list, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        FrameLayout.LayoutParams bp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(48), Gravity.BOTTOM);
        root.addView(choose, bp);
        // the button sits 12 dp above the navigation bar; the list can scroll its last row clear of it
        // edge-to-edge (Android 15+): the top inset covers the status bar and the action bar
        root.setOnApplyWindowInsetsListener((v, insets) -> {
            int top, bottom;
            if (Build.VERSION.SDK_INT >= 30) {
                Insets i = insets.getInsets(WindowInsets.Type.systemBars());
                top = i.top;
                bottom = i.bottom;
            } else {
                top = insets.getSystemWindowInsetTop();
                bottom = insets.getSystemWindowInsetBottom();
            }
            bp.setMargins(dp(16), 0, dp(16), bottom + dp(12));
            choose.setLayoutParams(bp);
            list.setPadding(0, top, 0, bottom + dp(12 + 48 + 12));
            return insets;
        });
        setContentView(root);
    }

    @Override
    protected void onResume() {
        super.onResume();
        Shell.addListener(this);
        Mirror.addCarListener(carChanged);
        Shell.connect();
        new Thread(() -> {
            List<Apps.App> apps = Apps.chosen(this);
            runOnUiThread(() -> {
                chosen = apps;
                refresh();
            });
        }, "anyauto-apps").start();
        refresh();
        // only here, while AnyAuto is open; skipped when turned off or checked within the hour
        Updater.check(this, false, r -> refresh());
    }

    @Override
    protected void onPause() {
        Shell.removeListener(this);
        Mirror.removeCarListener(carChanged);
        super.onPause();
    }

    @Override
    public void onShellChanged() {
        refresh();
    }

    @Override
    public boolean onCreateOptionsMenu(Menu menu) {
        menu.add(0, MENU_FULL, 0, R.string.full_screen).setCheckable(true)
                .setChecked(Prefs.fullScreen(this));
        // Android 15+ only (Stretch): older Android keeps such apps upright
        if (Stretch.available()) {
            menu.add(0, MENU_STRETCH, 0, R.string.stretch_portrait).setCheckable(true)
                    .setChecked(Prefs.stretchPortrait(this));
        }
        menu.add(0, MENU_PHONE_ON, 1, R.string.keep_phone_on).setCheckable(true)
                .setChecked(Prefs.keepPhoneOn(this));
        menu.add(0, MENU_KEYBOARD, 2, R.string.keyboard);
        menu.add(0, MENU_NAV_SIDE, 3, R.string.nav_side);
        menu.add(0, MENU_RESOLUTION, 3, R.string.display_resolution);
        menu.add(0, MENU_POINTER, 3, R.string.pointer_buttons_knob).setCheckable(true)
                .setChecked(Prefs.pointerButtons(this));
        menu.add(0, MENU_AUTO_UPDATE, 4, R.string.auto_update).setCheckable(true)
                .setChecked(Prefs.autoUpdate(this));
        menu.add(0, MENU_CHECK_UPDATE, 5, R.string.check_updates);
        menu.add(0, MENU_HELP, 6, R.string.help);
        menu.add(0, MENU_INSTALL, 7, R.string.install_for_car);
        return true;
    }

    @Override
    public boolean onOptionsItemSelected(MenuItem item) {
        if (item.getItemId() == MENU_FULL) {
            boolean on = !item.isChecked();
            item.setChecked(on);
            Prefs.setFullScreen(this, on);
            Mirror.settingsChanged();
            return true;
        }
        if (item.getItemId() == MENU_STRETCH) {
            boolean on = !item.isChecked();
            item.setChecked(on);
            Prefs.setStretchPortrait(this, on);
            Mirror.settingsChanged();
            Stretch.syncLater(this);
            return true;
        }
        if (item.getItemId() == MENU_PHONE_ON) {
            boolean on = !item.isChecked();
            item.setChecked(on);
            Prefs.setKeepPhoneOn(this, on);
            Mirror.settingsChanged();
            return true;
        }
        if (item.getItemId() == MENU_POINTER) {
            boolean on = !item.isChecked();
            item.setChecked(on);
            Prefs.setPointerButtons(this, on);
            Mirror.settingsChanged();
            if (on) {
                new AlertDialog.Builder(this)
                        .setTitle(R.string.pointer_buttons)
                        .setMessage(R.string.pointer_buttons_info)
                        .setPositiveButton(R.string.ok, null)
                        .show();
            }
            return true;
        }
        if (item.getItemId() == MENU_AUTO_UPDATE) {
            boolean on = !item.isChecked();
            item.setChecked(on);
            Prefs.setAutoUpdate(this, on);
            return true;
        }
        if (item.getItemId() == MENU_CHECK_UPDATE) {
            android.widget.Toast.makeText(this, getString(R.string.update_checking), android.widget.Toast.LENGTH_SHORT).show();
            Updater.check(this, true, r -> {
                String m = r.error != null ? getString(R.string.update_failed, r.error)
                        : r.version != null ? getString(R.string.install_ready, r.version)
                        : getString(R.string.up_to_date);
                android.widget.Toast.makeText(this, m, android.widget.Toast.LENGTH_LONG).show();
                refresh();
            });
            return true;
        }
        if (item.getItemId() == MENU_KEYBOARD) {
            String[] choices = {getString(R.string.keyboard_car), getString(R.string.keyboard_phone)};
            new AlertDialog.Builder(this)
                    .setTitle(R.string.keyboard_location)
                    .setSingleChoiceItems(choices, Prefs.keyboardOnCar(this) ? 0 : 1, (d, which) -> {
                        Prefs.setKeyboardOnCar(this, which == 0);
                        Mirror.settingsChanged();
                        d.dismiss();
                    })
                    .setNegativeButton(R.string.close, null)
                    .show();
            return true;
        }
        if (item.getItemId() == MENU_NAV_SIDE) {
            String[] choices = {getString(R.string.left), getString(R.string.right)};
            new AlertDialog.Builder(this)
                    .setTitle(R.string.nav_side_dialog)
                    .setSingleChoiceItems(choices, Prefs.navRight(this) ? 1 : 0, (d, which) -> {
                        Prefs.setNavRight(this, which == 1);
                        Mirror.settingsChanged();
                        d.dismiss();
                    })
                    .setNegativeButton(R.string.close, null)
                    .show();
            return true;
        }
        if (item.getItemId() == MENU_RESOLUTION) {
            int[] heights = {0, 360, 480, 720, 1080, 1440};
            String[] choices = {
                    getString(R.string.resolution_native),
                    "360p",
                    "480p",
                    "720p",
                    "1080p",
                    "1440p (2K)"
            };
            int current = Prefs.virtualHeight(this);
            int checked = 0;
            for (int i = 0; i < heights.length; i++) {
                if (heights[i] == current) {
                    checked = i;
                    break;
                }
            }
            new AlertDialog.Builder(this)
                    .setTitle(R.string.display_resolution)
                    .setSingleChoiceItems(choices, checked, (d, which) -> {
                        Prefs.setVirtualHeight(this, heights[which]);
                        Mirror.settingsChanged();
                        d.dismiss();
                    })
                    .setNegativeButton(R.string.close, null)
                    .show();
            return true;
        }
        if (item.getItemId() == MENU_HELP) {
            startActivity(new Intent(this, HelpActivity.class));
            return true;
        }
        if (item.getItemId() == MENU_INSTALL) {
            new AlertDialog.Builder(this)
                    .setTitle(installedForCar(this) ? R.string.installed_for_car : R.string.not_installed_for_car)
                    .setMessage(installedForCar(this)
                            ? R.string.installed_info : R.string.install_info)
                    .setPositiveButton(unknownAutoLabel(this), (d, w) -> openUnknownAuto(this))
                    .setNegativeButton(R.string.close, null)
                    .show();
            return true;
        }
        return super.onOptionsItemSelected(item);
    }

    // ------------------------------------------------------------------ status cards

    private void refresh() {
        cards.removeAllViews();
        boolean onCar = Mirror.carShowing();
        if (onCar) {
            cards.addView(card(R.drawable.ic_car, getString(R.string.car_active),
                    Prefs.phoneGroup(this) == 0 || Prefs.keepPhoneOn(this)
                            ? getString(R.string.preview_busy)
                            : getString(R.string.preview_busy_dark)));
        }
        Shell.State st = Shell.state();
        // "Shizuku", or the fork the phone has instead ("Shevery")
        String shizuku = Shell.managerLabel();
        switch (st) {
            case READY:
                if (Shell.rootOnOldAndroid()) {
                    cards.addView(card(R.drawable.ic_shell, getString(R.string.manager_root, shizuku),
                            getString(R.string.manager_root_info, shizuku),
                            Ui.filled(this, getString(R.string.open_manager, shizuku)), v -> openShizuku()));
                    break;
                }
                cards.addView(slim(Ui.icon(this, R.drawable.ic_check, Ui.accent(this)), null,
                        getString(R.string.manager_running, shizuku)));
                break;
            case CONNECTING:
                ProgressBar p = new ProgressBar(this);
                p.setIndeterminate(true);
                cards.addView(slim(null, p, getString(R.string.manager_connecting, shizuku)));
                break;
            case NO_SHIZUKU:
                cards.addView(card(R.drawable.ic_shell, getString(R.string.shizuku_missing),
                        getString(R.string.shizuku_info),
                        Ui.filled(this, getString(R.string.shizuku_get)), v -> openStore()));
                break;
            case NOT_RUNNING:
                cards.addView(card(R.drawable.ic_shell, getString(R.string.manager_stopped, shizuku),
                        getString(R.string.manager_start, shizuku),
                        Ui.filled(this, getString(R.string.open_manager, shizuku)), v -> openShizuku()));
                break;
            case OLD_SHIZUKU:
                cards.addView(card(R.drawable.ic_shell, getString(R.string.shizuku_old),
                        getString(R.string.shizuku_min_version),
                        Ui.filled(this, getString(R.string.shizuku_update)), v -> openStore()));
                break;
            case NO_PERMISSION:
                cards.addView(card(R.drawable.ic_shell, getString(R.string.manager_permission, shizuku),
                        getString(R.string.manager_permission_info, shizuku),
                        Ui.filled(this, getString(R.string.allow)), v -> Shell.requestPermission()));
                break;
        }
        String update = Updater.readyVersion(this);
        if (update != null) {
            boolean ua = isUnknownAutoInstalled(this);
            View c = card(R.drawable.ic_check, getString(R.string.update_ready, update),
                    ua ? getString(R.string.update_install)
                            : getString(R.string.update_requires_installer),
                    Ui.filled(this, ua ? getString(R.string.update) : getString(R.string.get_unknownauto)),
                    v -> {
                        if (ua) Updater.install(this);
                        else openUnknownAuto(this);
                    });
            Button news = Ui.textButton(this, getString(R.string.whats_new));
            news.setOnClickListener(v -> Updater.openReleasePage(this));
            ((LinearLayout) c.findViewWithTag("buttons")).addView(news, 0);
            cards.addView(c);
        }
        long version = versionCode();
        if (!installedForCar(this) && !Prefs.installCardHidden(this, version)) {
            View c = card(R.drawable.ic_car, getString(R.string.not_installed_for_car), getString(R.string.install_info),
                    Ui.filled(this, unknownAutoLabel(this)), v -> openUnknownAuto(this));
            Button hide = Ui.textButton(this, getString(R.string.hide));
            hide.setOnClickListener(v -> {
                Prefs.hideInstallCard(this, version);
                refresh();
            });
            LinearLayout buttons = c.findViewWithTag("buttons");
            buttons.addView(hide, 0);
            cards.addView(c);
        }

        // before the first drives: a black phone is on purpose, not a crash
        int group = Prefs.phoneGroup(this);
        if (!onCar && group != 0 && !Prefs.keepPhoneOn(this) && !Prefs.darkNoteHidden(this)) {
            View c = card(R.drawable.ic_phone_sleep,
                    group == 1 ? getString(R.string.dark_title) : getString(R.string.dark_possible),
                    getString(group == 1 ? R.string.dark_info : R.string.dark_possible_info),
                    Ui.textButton(this, getString(R.string.got_it)), v -> {
                        Prefs.hideDarkNote(this);
                        refresh();
                    });
            cards.addView(c);
        }

        boolean none = chosen.isEmpty();
        section.setVisibility(none ? View.GONE : View.VISIBLE);
        sectionCount.setVisibility(none ? View.GONE : View.VISIBLE);
        sectionCount.setText(getResources().getQuantityString(R.plurals.car_app_count, chosen.size(), chosen.size()));
        empty.setVisibility(none ? View.VISIBLE : View.GONE);
        adapter.notifyDataSetChanged();
    }

    private View card(int icon, String title, String body) {
        return card(icon, title, body, null, null);
    }

    /** A card: icon + title, body, buttons right-aligned (the fixing one filled). */
    private View card(int icon, String title, String body, Button button, View.OnClickListener action) {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setPadding(dp(16), dp(16), dp(16), dp(button != null ? 8 : 16));
        c.setBackground(Ui.round(Ui.card(this), dp(16)));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMargins(dp(16), dp(12), dp(16), 0);
        c.setLayoutParams(lp);

        LinearLayout top = new LinearLayout(this);
        top.setGravity(Gravity.CENTER_VERTICAL);
        ImageView iv = new ImageView(this);
        iv.setImageDrawable(Ui.icon(this, icon, Ui.text(this)));
        top.addView(iv, new LinearLayout.LayoutParams(dp(24), dp(24)));
        TextView t = Ui.text(this, title, 16, true, Ui.text(this));
        t.setPadding(dp(12), 0, 0, 0);
        top.addView(t);
        c.addView(top);
        TextView bt = Ui.text(this, body, 14, false, Ui.text2(this));
        bt.setPadding(0, dp(8), 0, 0);
        c.addView(bt);
        LinearLayout buttons = new LinearLayout(this);
        buttons.setTag("buttons");
        buttons.setGravity(Gravity.END);
        if (button != null) {
            button.setOnClickListener(action);
            buttons.addView(button);
            buttons.setPadding(0, dp(8), 0, 0);
            c.addView(buttons);
        }
        return c;
    }

    /** A slim status row without a card: ready, connecting. */
    private View slim(android.graphics.drawable.Drawable icon, View leading, String text) {
        LinearLayout r = new LinearLayout(this);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setPadding(dp(16), dp(8), dp(16), 0);
        r.setMinimumHeight(dp(40));
        if (leading != null) {
            r.addView(leading, new LinearLayout.LayoutParams(dp(20), dp(20)));
        } else {
            ImageView iv = new ImageView(this);
            iv.setImageDrawable(icon);
            r.addView(iv, new LinearLayout.LayoutParams(dp(20), dp(20)));
        }
        TextView t = Ui.text(this, text, 14, false, Ui.text2(this));
        t.setPadding(dp(12), 0, 0, 0);
        r.addView(t);
        return r;
    }

    private View emptyState() {
        LinearLayout e = new LinearLayout(this);
        e.setOrientation(LinearLayout.VERTICAL);
        e.setGravity(Gravity.CENTER_HORIZONTAL);
        e.setPadding(dp(32), dp(72), dp(32), dp(24));
        ImageView iv = new ImageView(this);
        iv.setImageDrawable(Ui.icon(this, R.drawable.ic_car, Ui.text2(this)));
        e.addView(iv, new LinearLayout.LayoutParams(dp(64), dp(64)));
        TextView t = Ui.text(this, getString(R.string.no_car_apps), 18, true, Ui.text(this));
        t.setPadding(0, dp(16), 0, dp(8));
        t.setGravity(Gravity.CENTER);
        e.addView(t);
        TextView b = Ui.text(this, getString(R.string.choose_apps_info), 14, false, Ui.text2(this));
        b.setGravity(Gravity.CENTER);
        e.addView(b);
        return e;
    }

    // ------------------------------------------------------------------ actions

    private void tryApp(Apps.App a) {
        if (Mirror.carShowing()) return;
        startActivity(new Intent(this, PreviewActivity.class).putExtra(PreviewActivity.EXTRA_APP, a.component));
    }

    private void openStore() {
        try {
            startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=" + Shell.SHIZUKU_PACKAGE)));
        } catch (ActivityNotFoundException e) {
            startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse("https://shizuku.rikka.app/download/")));
        }
    }

    private void openShizuku() {
        String pkg = Shell.manager();
        Intent i = pkg == null ? null : getPackageManager().getLaunchIntentForPackage(pkg);
        if (i != null) startActivity(i);
        else openStore();
    }

    static boolean isUnknownAutoInstalled(Context c) {
        return c.getPackageManager().getLaunchIntentForPackage(UNKNOWNAUTO) != null;
    }

    static String unknownAutoLabel(Context c) {
        return c.getPackageManager().getLaunchIntentForPackage(UNKNOWNAUTO) != null
                ? c.getString(R.string.open_unknownauto) : c.getString(R.string.get_unknownauto);
    }

    static void openUnknownAuto(Context c) {
        Intent i = c.getPackageManager().getLaunchIntentForPackage(UNKNOWNAUTO);
        if (i == null) i = new Intent(Intent.ACTION_VIEW, Uri.parse(UNKNOWNAUTO_RELEASES));
        c.startActivity(i);
    }

    /** Installed as if from Google Play (UnknownAuto): the only install Android Auto runs in a car. */
    static boolean installedForCar(Context c) {
        try {
            PackageManager pm = c.getPackageManager();
            String installer = Build.VERSION.SDK_INT >= 30
                    ? pm.getInstallSourceInfo(c.getPackageName()).getInstallingPackageName()
                    : pm.getInstallerPackageName(c.getPackageName());
            return "com.android.vending".equals(installer);
        } catch (Exception e) {
            return false;
        }
    }

    private long versionCode() {
        try {
            return getPackageManager().getPackageInfo(getPackageName(), 0).getLongVersionCode();
        } catch (PackageManager.NameNotFoundException e) {
            return 0;
        }
    }

    // ------------------------------------------------------------------ chosen apps

    private final class AppAdapter extends BaseAdapter {
        @Override
        public int getCount() {
            return chosen.size();
        }

        @Override
        public Apps.App getItem(int i) {
            return chosen.get(i);
        }

        @Override
        public long getItemId(int i) {
            return i;
        }

        @Override
        public boolean isEnabled(int i) {
            return !Mirror.carShowing();
        }

        @Override
        public View getView(int i, View v, ViewGroup parent) {
            Row r;
            if (v == null) {
                r = new Row();
                LinearLayout row = new LinearLayout(MainActivity.this);
                row.setGravity(Gravity.CENTER_VERTICAL);
                row.setPadding(dp(16), dp(8), dp(8), dp(8));
                r.icon = new ImageView(MainActivity.this);
                row.addView(r.icon, new LinearLayout.LayoutParams(dp(40), dp(40)));
                r.label = Ui.text(MainActivity.this, "", 16, false, Ui.text(MainActivity.this));
                r.label.setPadding(dp(16), 0, dp(8), 0);
                row.addView(r.label, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
                // the whole row is the target; the button only names it
                r.tryIt = Ui.textButton(MainActivity.this, getString(R.string.preview));
                r.tryIt.setClickable(false);
                r.tryIt.setFocusable(false);
                row.addView(r.tryIt);
                row.setTag(r);
                v = row;
            } else {
                r = (Row) v.getTag();
            }
            Apps.App a = chosen.get(i);
            r.icon.setImageDrawable(a.icon(getPackageManager()));
            r.label.setText(a.label);
            r.tryIt.setAlpha(Mirror.carShowing() ? 0.38f : 1f);
            return v;
        }
    }

    private static final class Row {
        ImageView icon;
        TextView label;
        Button tryIt;
    }

    private int dp(float v) {
        return Ui.dp(this, v);
    }
}
