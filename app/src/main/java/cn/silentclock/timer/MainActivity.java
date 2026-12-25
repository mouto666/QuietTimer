package cn.silentclock.timer;

import android.Manifest;
import android.app.Activity;
import android.content.pm.PackageManager;
import android.app.Dialog;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.graphics.drawable.RippleDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.os.SystemClock;
import android.provider.Settings;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.Window;
import android.view.WindowInsets;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.TimeZone;

public final class MainActivity extends Activity {
    private static final int WHITE = 0xffffffff, ACCENT = 0xffff9f0a, MUTED = 0xffa1a1a6;
    private static final int PANEL = 0xff1c1c1e, DIVIDER = 0xff3a3a3c;
    private static final int FULL = -1, WRAP = -2;
    private static final int[] DURATIONS = {15, 30, 45, 60};
    private static final int[] TIMES = {22*60, 22*60+30, 23*60, 23*60+30};
    private SharedPreferences choices;
    private TimerStore store;
    private boolean clock;
    private int minutes, at;
    private Plan plan;
    private Dialog dialog;
    private Typeface bodyFace, mediumFace, headingFace;
    private TimeWheel hours, mins;
    private CountdownRing ring;
    private FrameLayout running;
    private LinearLayout editor, shortcuts, scopeRow, destination;
    private TextView durationTab, atTab, hourUnit, minuteUnit, primary, secondary;
    private TextView label, remaining, finish, estimate, scope, last;
    private TextView video, battery;
    private boolean requestTest, resumed;
    private final TextView[] chips = new TextView[4];
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable tick = new Runnable() {
        @Override public void run() {
            Plan live = store.read();
            if (live != null && live.left(System.currentTimeMillis(), SystemClock.elapsedRealtime()) <= 0) {
                store.fire(live.id);
                live = store.read();
            }
            if ((plan == null) != (live == null)) render();
            else {
                plan = live;
                showTime();
            }
            String result = store.result();
            if (!result.contentEquals(last.getText())) last.setText(result);
            String assisted = VideoAssist.enabled() ? "未停则回桌面" : "关闭";
            if (!assisted.contentEquals(video.getText())) video.setText(assisted);
            long delay = 1000;
            if (plan != null) {
                long left = plan.left(System.currentTimeMillis(), SystemClock.elapsedRealtime());
                if (left > 0) delay = 1 + (left - 1) % 1000;
            }
            handler.postDelayed(this, Math.max(30L, delay));
        }
    };

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        choices = getSharedPreferences("choices", MODE_PRIVATE);
        minutes = choices.getInt("minutes", 30);
        at = choices.getInt("at", 23*60);
        clock = choices.getBoolean("clock", false);
        store = new TimerStore(this);
        bodyFace = getResources().getFont(R.font.body_text);
        mediumFace = getResources().getFont(R.font.medium_text);
        headingFace = getResources().getFont(R.font.heading_text);
        buildLayout();
        configureWheels();
        requestTest = state != null && state.getBoolean("requestTest");
    }

    @Override protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        out.putBoolean("requestTest", requestTest);
    }

    @Override protected void onDestroy() {
        if (dialog != null) dialog.dismiss();
        super.onDestroy();
    }

    @Override protected void onResume() {
        super.onResume();
        resumed = true;
        store.restore(null);
        render();
        handler.removeCallbacks(tick);
        tick.run();
    }

    @Override protected void onPause() {
        resumed = false;
        handler.removeCallbacks(tick);
        settle();
        persist();
        super.onPause();
    }

    private int dp(int n) {
        return Math.round(getResources().getDisplayMetrics().density * n);
    }

    private LinearLayout row(boolean vertical) {
        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(vertical ? LinearLayout.VERTICAL : LinearLayout.HORIZONTAL);
        layout.setGravity(Gravity.CENTER);
        return layout;
    }

    private TextView text(String label, int size, int color, boolean bold) {
        TextView t = new TextView(this);
        t.setText(label);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, size);
        t.setTextColor(color);
        t.setGravity(Gravity.CENTER);
        t.setIncludeFontPadding(false);
        t.setTypeface(bold ? headingFace : bodyFace);
        if (bold) t.setLetterSpacing(-.018f);
        return t;
    }

    private void fit(TextView v, int min, int max) {
        v.setMaxLines(1);
        v.setAutoSizeTextTypeUniformWithConfiguration(min, max, 1, TypedValue.COMPLEX_UNIT_SP);
    }

    private TextView button(String label, int size, int color, View.OnClickListener action) {
        TextView t = new android.widget.Button(this);
        t.setAllCaps(false);
        t.setStateListAnimator(null);
        t.setMinWidth(0);
        t.setMinimumWidth(0);
        t.setMinHeight(0);
        t.setMinimumHeight(0);
        t.setLetterSpacing(0);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, size);
        t.setTextColor(color);
        t.setGravity(Gravity.CENTER);
        t.setText(label);
        t.setOnClickListener(action);
        t.setTypeface(mediumFace);
        t.setBackgroundTintList(null);
        t.setBackground(ripple(0, 12));
        t.setPadding(0, 0, 0, 0);
        return t;
    }

    private GradientDrawable shape(int color, int radius) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(dp(radius));
        return g;
    }

    private RippleDrawable ripple(int color, int radius) {
        return new RippleDrawable(ColorStateList.valueOf(0x32ffffff), shape(color, radius),
                shape(Color.WHITE, radius));
    }

    private void roundButton(TextView t, String name, int fg, int bg) {
        t.setText(name);
        t.setTextColor(fg);
        LayerDrawable layers = new LayerDrawable(new android.graphics.drawable.Drawable[] {
                shape(bg, 60), shape(Color.BLACK, 60), shape(bg, 60)});
        layers.setLayerInset(1, dp(2), dp(2), dp(2), dp(2));
        layers.setLayerInset(2, dp(4), dp(4), dp(4), dp(4));
        t.setBackground(new RippleDrawable(ColorStateList.valueOf(0x33ffffff), layers, shape(WHITE, 60)));
        t.setPadding(dp(7), 0, dp(7), 0);
    }

    private ImageView symbol(int drawable, int pad) {
        ImageView v = new ImageView(this);
        v.setImageResource(drawable);
        v.setPadding(dp(pad), dp(pad), dp(pad), dp(pad));
        return v;
    }

    private void add(LinearLayout parent, View child, int height, int margin) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(FULL, height < 0 ? height : dp(height));
        p.topMargin = dp(margin);
        parent.addView(child, p);
    }

    private void share(LinearLayout parent, View child, int h, int gap) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, h == WRAP ? WRAP : dp(h), 1);
        p.leftMargin = dp(gap);
        parent.addView(child, p);
    }

    private void buildLayout() {
        int width = getResources().getConfiguration().screenWidthDp;
        int height = getResources().getConfiguration().screenHeightDp;
        boolean small = height < 750;
        int pad = width < 360 ? 14 : 20;
        FrameLayout host = new FrameLayout(this);
        host.setBackgroundColor(Color.BLACK);
        if (Build.VERSION.SDK_INT >= 30) {
            getWindow().setDecorFitsSystemWindows(false);
            host.setOnApplyWindowInsetsListener((v, insets) -> {
                android.graphics.Insets system = insets.getInsets(WindowInsets.Type.systemBars()
                        | WindowInsets.Type.displayCutout());
                v.setPadding(system.left, system.top, system.right, system.bottom);
                return insets;
            });
        }
        ScrollView scroll = new ScrollView(this);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.setFillViewport(true);
        host.addView(scroll, new FrameLayout.LayoutParams(width > 520 ? dp(520) : FULL, FULL, Gravity.CENTER));
        LinearLayout page = row(true);
        page.setGravity(Gravity.TOP | Gravity.CENTER_HORIZONTAL);
        page.setPadding(dp(pad), dp(small ? 5 : 12), dp(pad), dp(18));
        scroll.addView(page, new FrameLayout.LayoutParams(FULL, WRAP));
        LinearLayout header = row(false);
        header.addView(symbol(R.drawable.ic_brand, 0), dp(31), dp(31));
        TextView title = text("晚安暂停", 25, WHITE, true);
        title.setLetterSpacing(.014f);
        title.setGravity(Gravity.CENTER_VERTICAL);
        fit(title, 18, 25);
        share(header, title, 48, 9);
        ImageView help = symbol(R.drawable.ic_info, 11);
        help.setContentDescription("使用帮助");
        help.setFocusable(true);
        help.setBackground(ripple(0, 24));
        help.setOnClickListener(v -> help());
        LinearLayout.LayoutParams helpSize = new LinearLayout.LayoutParams(dp(48), dp(48));
        helpSize.rightMargin = dp(-9);
        header.addView(help, helpSize);
        add(page, header, 48, 0);

        buildEditor(page, small);
        buildRing(page, width, height, pad);
        LinearLayout controls = row(false);
        secondary = button("", 17, WHITE, v -> resetOrCancel());
        primary = button("", 17, WHITE, v -> startOrExtend());
        fit(secondary, 12, 17);
        fit(primary, 12, 17);
        int diameter = width < 360 ? 76 : 86;
        controls.addView(secondary, dp(diameter), dp(diameter));
        destination = row(true);
        estimate = text("", 15, MUTED, false);
        fit(estimate, 10, 15);
        estimate.setPadding(dp(4), 0, dp(4), 0);
        destination.addView(estimate, FULL, dp(24));
        TextView outcome = text("停止播放", 16, WHITE, false);
        fit(outcome, 11, 16);
        destination.addView(outcome, FULL, dp(24));
        share(controls, destination, 50, 0);
        controls.addView(primary, dp(diameter), dp(diameter));
        add(page, controls, diameter, small ? 6 : 12);

        shortcuts = row(true);
        label = text("", 20, WHITE, true);
        fit(label, 10, 20);
        label.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout shortcutsTitle = row(false);
        share(shortcutsTitle, label, 44, 0);
        TextView quickTest = button("10 秒试停", 15, ACCENT, v -> requestStart(true));
        fit(quickTest, 10, 15);
        quickTest.setGravity(Gravity.CENTER_VERTICAL | Gravity.END);
        quickTest.setContentDescription("10 秒后试停，点按后切回视频");
        shortcutsTitle.addView(quickTest, dp(96), dp(44));
        add(shortcuts, shortcutsTitle, 44, 0);
        LinearLayout options = row(false);
        for (int i = 0; i < chips.length; i++) {
            final int k = i;
            TextView chip = button("", 15, WHITE, v -> choose(clock ? TIMES[k] : DURATIONS[k]));
            fit(chip, 11, 15);
            share(options, chip, 48, i == 0 ? 0 : 9);
            chips[i] = chip;
        }
        add(shortcuts, options, 48, 4);
        add(page, shortcuts, WRAP, small ? 7 : 15);
        buildSettings(page, small);
        setContentView(host);
    }

    private void buildEditor(LinearLayout page, boolean small) {
        editor = row(true);
        LinearLayout tabs = row(false);
        tabs.setPadding(dp(3), dp(3), dp(3), dp(3));
        tabs.setBackground(shape(0xff222224, 11));
        durationTab = button("倒计时", 15, WHITE, v -> select(false));
        atTab = button("指定时刻", 15, WHITE, v -> select(true));
        fit(durationTab, 10, 15);
        fit(atTab, 10, 15);
        share(tabs, durationTab, 34, 0);
        share(tabs, atTab, 34, 0);
        add(editor, tabs, 40, 0);
        FrameLayout wheels = new FrameLayout(this);
        View selection = new View(this);
        selection.setBackground(shape(0xff242426, 10));
        wheels.addView(selection, new FrameLayout.LayoutParams(FULL, dp(42), Gravity.CENTER));
        LinearLayout columns = row(false);
        hours = new TimeWheel(this, "小时", v -> wheelChanged(true));
        mins = new TimeWheel(this, "分钟", v -> wheelChanged(false));
        hourUnit = text("小时", 18, WHITE, true);
        minuteUnit = text("分钟", 18, WHITE, true);
        hourUnit.setTypeface(mediumFace);
        minuteUnit.setTypeface(mediumFace);
        share(columns, column(hours, hourUnit), 210, 0);
        share(columns, column(mins, minuteUnit), 210, 0);
        wheels.addView(columns, new FrameLayout.LayoutParams(FULL, dp(210), Gravity.CENTER));
        add(editor, wheels, 210, small ? 0 : 8);
        add(page, editor, WRAP, small ? 6 : 12);
    }

    private FrameLayout column(TimeWheel wheel, TextView unit) {
        FrameLayout group = new FrameLayout(this);
        // 单位标签不截获手势，用户可以在整列上下滑动。
        group.addView(wheel, new FrameLayout.LayoutParams(FULL, FULL));
        wheel.setPadding(0, 0, dp(38), 0);
        fit(unit, 10, 18);
        unit.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
        unit.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        FrameLayout.LayoutParams p = new FrameLayout.LayoutParams(dp(46), dp(42), Gravity.CENTER);
        group.addView(unit, p);
        unit.setTranslationX(dp(31));
        return group;
    }

    private void buildRing(LinearLayout page, int width, int height, int pad) {
        running = new FrameLayout(this);
        int side = Math.min(width - 2 * pad, Math.max(235, Math.min(height - 464, 354)));
        ring = new CountdownRing(this);
        running.addView(ring, FULL, FULL);
        LinearLayout center = row(true);
        remaining = text("", 77, WHITE, false);
        remaining.setTypeface(getResources().getFont(R.font.timer_digits));
        remaining.setLetterSpacing(-.04f);
        fit(remaining, 20, 77);
        add(center, remaining, Math.round(side * .29f), 0);
        LinearLayout target = row(false);
        target.addView(symbol(R.drawable.ic_bell, 0), dp(16), dp(16));
        finish = text("", 16, MUTED, false);
        finish.setPadding(dp(5), 0, 0, 0);
        fit(finish, 11, 16);
        target.addView(finish, WRAP, dp(26));
        add(center, target, 27, 5);
        running.addView(center, new FrameLayout.LayoutParams(dp(Math.round(side * .79f)), WRAP, Gravity.CENTER));
        add(page, running, side, height < 750 ? 14 : 24);
    }

    private void buildSettings(LinearLayout page, boolean small) {
        LinearLayout settings = row(true);
        settings.setBackground(shape(PANEL, 15));
        settings.setClipToOutline(true);
        scope = setting(settings, "暂停范围", v -> accessDialog());
        scopeRow = (LinearLayout)scope.getParent();
        video = setting(settings, "前台视频", v -> videoDialog());
        battery = setting(settings, "后台保护", v -> batteryDialog());
        TextView test = button("立即暂停", 17, ACCENT, v -> {
            String report = Playback.pause(this);
            store.log(report);
            render();
            toast(report);
        });
        fit(test, 10, 17);
        test.setGravity(Gravity.CENTER_VERTICAL | Gravity.START);
        test.setPadding(dp(16), 0, dp(14), 0);
        test.setTypeface(bodyFace);
        test.setCompoundDrawablesWithIntrinsicBounds(0, 0, R.drawable.ic_pause, 0);
        add(settings, test, 48, 0);
        add(page, settings, WRAP, small ? 14 : 22);
        last = text("", 13, MUTED, false);
        last.setPadding(dp(12), 0, dp(12), 0);
        last.setGravity(Gravity.START);
        last.setLineSpacing(dp(3), 1);
        add(page, last, WRAP, 10);
    }

    private TextView setting(LinearLayout panel, String name, View.OnClickListener action) {
        LinearLayout line = row(false);
        line.setPadding(dp(16), 0, dp(10), 0);
        line.setBackground(ripple(0, 0));
        TextView caption = text(name, 17, WHITE, false);
        caption.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
        fit(caption, 10, 17);
        share(line, caption, 48, 0);
        TextView value = text("", 16, MUTED, false);
        value.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
        value.setPadding(0, 0, dp(4), 0);
        fit(value, 10, 16);
        share(line, value, 48, 6);
        line.addView(symbol(R.drawable.ic_next, 0), dp(20), dp(20));
        line.setOnClickListener(action);
        line.setFocusable(true);
        add(panel, line, 48, 0);
        View divider = new View(this);
        divider.setBackgroundColor(DIVIDER);
        LinearLayout.LayoutParams size = new LinearLayout.LayoutParams(FULL, Math.max(1, dp(1)/2));
        size.leftMargin = dp(16);
        panel.addView(divider, size);
        return value;
    }

    private int minuteBeforeLimit;
    private void configureWheels() {
        int value = clock ? at : minutes;
        hours.configure(clock ? 23 : 24, value / 60, clock);
        mins.configure(!clock && value == 1440 ? 0 : 59, value % 60, clock);
        minuteBeforeLimit = value % 60;
        hourUnit.setText(clock ? "时" : "小时");
        minuteUnit.setText(clock ? "分" : "分钟");
    }

    private void wheelChanged(boolean hourChanged) {
        if (!clock && hourChanged) {
            if (hours.value() == 24) {
                minuteBeforeLimit = mins.value();
                mins.configure(0, 0, false);
            } else if (minutes == 1440) {
                mins.configure(59, minuteBeforeLimit, false);
            }
        }
        int value = hours.value() * 60 + mins.value();
        if (clock) at = value;
        else minutes = value;
        updatePresets();
        showTime();
    }

    private void settle() {
        hours.settle();
        mins.settle();
    }

    private void persist() {
        choices.edit().putInt("minutes", minutes).putInt("at", at).putBoolean("clock", clock).apply();
    }

    private void select(boolean specified) {
        clock = specified;
        configureWheels();
        persist();
        render();
    }

    private void choose(int value) {
        if (clock) at = value;
        else minutes = value;
        configureWheels();
        persist();
        updatePresets();
        showTime();
    }

    private void tab(TextView t, boolean selected) {
        t.setBackground(ripple(selected ? 0xff626266 : 0, 9));
        t.setTypeface(selected ? mediumFace : bodyFace);
        t.setSelected(selected);
    }

    private void updatePresets() {
        boolean changeMode = label.getTag() == null || !Boolean.valueOf(clock).equals(label.getTag());
        if (changeMode) {
            label.setText(clock ? "常用时刻" : "常用时长");
            label.setTag(clock);
        }
        for (int i = 0; i < chips.length; i++) {
            final int value = clock ? TIMES[i] : DURATIONS[i];
            boolean selected = (clock ? at : minutes) == value;
            TextView t = chips[i];
            if (!changeMode && selected == t.isSelected()) continue;
            if (changeMode) {
                t.setText(clock ? String.format(Locale.ROOT, "%02d:%02d", value / 60, value % 60)
                        : value == 60 ? "1 小时" : value + " 分钟");
            }
            t.setSelected(selected);
            t.setBackground(ripple(selected ? 0xff362309 : PANEL, 14));
            t.setTextColor(selected ? ACCENT : WHITE);
        }
        boolean valid = clock || minutes > 0;
        primary.setEnabled(plan != null || valid);
        primary.setAlpha(plan != null || valid ? 1 : .4f);
    }

    private void render() {
        plan = store.read();
        boolean active = plan != null;
        editor.setVisibility(active ? View.GONE : View.VISIBLE);
        running.setVisibility(active ? View.VISIBLE : View.GONE);
        shortcuts.setVisibility(active ? View.GONE : View.VISIBLE);
        destination.setVisibility(active ? View.INVISIBLE : View.VISIBLE);
        tab(durationTab, !clock);
        tab(atTab, clock);
        updatePresets();
        roundButton(secondary, active ? "取消" : "重置", WHITE, 0xff333335);
        if (active) roundButton(primary, "+10 分钟", ACCENT, 0xff382409);
        else roundButton(primary, "开始", 0xff32d74b, 0xff0b3318);
        primary.setContentDescription(active ? "延长 10 分钟" : "开始定时");
        secondary.setContentDescription(active ? "取消定时" : "重置时间");
        boolean multi = Playback.hasAccess(this);
        scope.setText(multi ? "多个播放器" : "当前播放器");
        video.setText(VideoAssist.enabled() ? "未停则回桌面" : "关闭");
        boolean exempt = getSystemService(PowerManager.class).isIgnoringBatteryOptimizations(getPackageName());
        battery.setText(exempt ? "已免电池优化" : "查看设置");
        scopeRow.setContentDescription("暂停范围，" + scope.getText() + "，点按设置");
        last.setText(store.result());
        showTime();
    }

    private String when(long target) {
        ZoneId zone = ZoneId.systemDefault();
        ZonedDateTime time = Instant.ofEpochMilli(target).atZone(zone);
        LocalDate today = LocalDate.now(zone);
        String day = time.toLocalDate().equals(today) ? "今天" :
                time.toLocalDate().equals(today.plusDays(1)) ? "明天" : time.format(DateTimeFormatter.ofPattern("M月d日"));
        String pattern = plan != null && !plan.clock ? "HH:mm:ss" : "HH:mm";
        return day + " " + time.format(DateTimeFormatter.ofPattern(pattern, Locale.ROOT));
    }

    private void showTime() {
        long now = System.currentTimeMillis(), up = SystemClock.elapsedRealtime();
        if (plan != null) {
            long left = plan.left(now, up);
            String count = TimerMath.remaining(left);
            if (count.startsWith("00:")) count = count.substring(3);
            remaining.setText(count);
            remaining.setContentDescription("剩余时间 " + count);
            finish.setText(when(plan.displayTime(now, up)) + " 停止播放");
            ring.setRemaining((float)left / Math.max(1L, plan.duration));
        } else if (!clock && minutes == 0) {
            estimate.setText("请设置时长");
        } else {
            long target = clock ? TimerMath.nextClock(now, at/60, at%60, TimeZone.getDefault())
                    : TimerMath.afterMinutes(now, minutes);
            estimate.setText(when(target));
        }
    }

    private void resetOrCancel() {
        if (plan == null) {
            choose(clock ? 23*60 : 30);
            return;
        }
        store.cancel("已取消定时");
        render();
    }

    private void startOrExtend() {
        if (plan != null) {
            if (!store.extend()) toast("无法延长，请检查计时状态");
            render();
            return;
        }
        requestStart(false);
    }

    private void requestStart(boolean trial) {
        if (store.read() != null) return;
        settle();
        persist();
        if (!trial && !clock && minutes < 1) return;
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED && !choices.getBoolean("noticeAsked", false)) {
            requestTest = trial;
            choices.edit().putBoolean("noticeAsked", true).apply();
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 12);
            return;
        }
        launch(trial);
    }

    @Override public void onRequestPermissionsResult(int code, String[] names, int[] results) {
        super.onRequestPermissionsResult(code, names, results);
        // 通知权限只影响能否看到进度，不作为启动计时的条件。
        if (code == 12 && results.length > 0 && !isFinishing()) launch(requestTest);
    }

    private void launch(boolean trial) {
        if (store.read() != null || (!trial && !clock && minutes < 1)) return;
        boolean ok = trial ? store.startTest() : store.start(clock, minutes, at / 60, at % 60);
        if (!ok) toast("未能启动，请检查后台运行限制");
        else if (trial) toast("10 秒试停已开始，请切回视频播放页");
        render();
        handler.removeCallbacks(tick);
        if (resumed) tick.run();
    }

    private void message(String title, String body, String positive, Runnable next) {
        Dialog sheet = new Dialog(this);
        sheet.requestWindowFeature(Window.FEATURE_NO_TITLE);
        dialog = sheet;
        LinearLayout box = row(true);
        box.setBackground(shape(0xff242426, 23));
        box.setClipToOutline(true);
        TextView heading = text(title, 19, WHITE, true);
        heading.setPadding(dp(12), 0, dp(12), 0);
        add(box, heading, WRAP, 23);
        ScrollView scroller = new ScrollView(this);
        TextView copy = text(body, 15, 0xffdedee2, false);
        copy.setGravity(Gravity.START);
        copy.setLineSpacing(dp(4), 1);
        copy.setPadding(dp(21), 0, dp(21), 0);
        scroller.addView(copy, FULL, WRAP);
        LinearLayout.LayoutParams content = new LinearLayout.LayoutParams(FULL, WRAP, 1);
        content.topMargin = dp(13);
        box.addView(scroller, content);
        View divider = new View(this);
        divider.setBackgroundColor(0xff454547);
        add(box, divider, 1, 20);
        LinearLayout actions = row(false);
        if (next != null) {
            share(actions, button("取消", 16, WHITE, v -> sheet.dismiss()), 54, 0);
            View stroke = new View(this);
            stroke.setBackgroundColor(0xff454547);
            actions.addView(stroke, 1, dp(54));
        }
        TextView go = button(positive, 16, ACCENT, v -> {
            sheet.dismiss();
            if (next != null) next.run();
        });
        fit(go, 12, 16);
        share(actions, go, 54, 0);
        add(box, actions, 54, 0);
        sheet.setContentView(box);
        Window window = sheet.getWindow();
        if (window != null) {
            window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            window.setDimAmount(.62f);
            int width = Math.min(365, getResources().getConfiguration().screenWidthDp - 34);
            window.setLayout(dp(width), WRAP);
        }
        sheet.show();
    }

    private void accessDialog() {
        message("多播放器模式",
                "默认向系统当前播放器发送暂停键。若要控制多个播放器或向后台视频补发暂停，请在「通知使用权」中开启晚安暂停。\n\n这项权限允许应用接触通知内容。晚安暂停只用它查找媒体会话，不处理通知正文，也不联网。\n\n已授权后优先控制本机媒体。若播放器只支持停止，会请求停止。无可控会话时，在没有检测到受保护会话且媒体活跃时尝试系统暂停键。",
                "管理通知使用权", () -> settings(new Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)));
    }

    private void videoDialog() {
        message("前台视频",
                "红果和 B 站在前台不停播时，可在系统无障碍设置中开启「晚安暂停 · 前台视频」。关闭该服务即可停用。\n\n到点先尝试暂停。约 1.4 秒后，若同一应用窗口仍在前台、屏幕已解锁且仍有媒体播放，会尝试返回桌面。媒体声音也可能来自其他应用。\n\n系统权限允许查看界面和执行操作。本应用仅核对窗口编号和应用包名，不读取页面文字，不点击控件。不会强行关闭应用。\n\n小窗仍有声音时，可开启多播放器模式，或在视频应用中关闭小窗和后台播放。",
                "去设置", () -> settings(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)));
    }

    private void batteryDialog() {
        message("后台保护",
                "计时期间自动启用前台服务，允许通知后可查看进度和取消定时。息屏计时可能增加耗电。结束后会释放资源。\n\n小米手机可在「应用信息」中将省电策略设为「无限制」，并在系统设置中检查后台自启动。若最近任务支持加锁，可锁定晚安暂停。\n\n下方可打开系统电池优化列表，找到晚安暂停，按需选择不优化。系统仍可终止计时，重启或强行停止后需重新设置。",
                "电池设置", () -> {
                    try {
                        startActivity(new Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS));
                    } catch (RuntimeException unavailable) {
                        settings(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                Uri.parse("package:" + getPackageName())));
                    }
                });
    }

    private void settings(Intent intent) {
        try {
            startActivity(intent);
        } catch (RuntimeException unavailable) {
            toast("无法直达，请在系统设置中搜索对应选项");
        }
    }

    private void help() {
        message("使用帮助",
                "计时结束时静默停止播放，不设置系统闹钟，不修改音量。检测到闹钟响铃或通话时会跳过。系统暂停键可能控制投放设备。\n\n倒计时可选 1 分钟至 24 小时。指定时刻只执行一次，已过的时刻通常安排到明天。\n\n先点「10 秒试停」并切回视频。若红果或 B 站仍在播放，可在「前台视频」中了解回桌面功能。部分直播、短视频和网页可能不响应暂停。\n\n请勿强行停止本应用。若锁屏后失效，请查看「后台保护」。",
                "知道了", null);
    }

    private void toast(String message) {
        Toast.makeText(this, message, Toast.LENGTH_LONG).show();
    }
}
