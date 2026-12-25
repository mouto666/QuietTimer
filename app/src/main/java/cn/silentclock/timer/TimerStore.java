package cn.silentclock.timer;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.SystemClock;
import android.provider.Settings;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.TimeZone;
import java.util.UUID;

/** Activity 和前台服务在同一主线程串行修改唯一的计划。 */
final class TimerStore {
    static final String EXPIRED = "定时已过期，未补发暂停指令";
    private static final String ENGINE = "foreground-v1";
    // 少数设备无法读取启动次数，这时宁可在进程重建后放弃任务。
    private static final String PROCESS = UUID.randomUUID().toString();
    private final SharedPreferences prefs;
    private final Context app;

    TimerStore(Context context) {
        app = context.getApplicationContext();
        prefs = app.getSharedPreferences("schedule", Context.MODE_PRIVATE);
    }

    private int bootCount() {
        try {
            return Settings.Global.getInt(app.getContentResolver(), Settings.Global.BOOT_COUNT, -1);
        } catch (RuntimeException unavailable) {
            return -1;
        }
    }

    Plan read() {
        String id = prefs.getString("id", null);
        if (id == null) return null;
        return new Plan(id, prefs.getBoolean("clock", false), prefs.getLong("wall", 0),
                prefs.getLong("elapsed", 0), prefs.getLong("duration", 1), prefs.getInt("boot", -1));
    }

    private boolean save(Plan p) {
        return prefs.edit().putString("id", p.id).putBoolean("clock", p.clock)
                .putLong("wall", p.wall).putLong("elapsed", p.elapsed)
                .putLong("duration", p.duration).putInt("boot", p.boot)
                .putString("engine", ENGINE).putString("process", PROCESS).commit();
    }

    boolean start(boolean clock, int minutes, int hour, int minute) {
        long now = System.currentTimeMillis();
        long target = clock ? TimerMath.nextClock(now, hour, minute, TimeZone.getDefault())
                : TimerMath.afterMinutes(now, minutes);
        return begin(clock, now, target);
    }

    boolean startTest() {
        long now = System.currentTimeMillis();
        return begin(false, now, now + 10_000L);
    }

    // 仅由用户在前台操作时调用。系统拒绝启动时撤销已持久化的计划。
    private boolean begin(boolean clock, long now, long target) {
        if (read() != null) return false;
        long duration = target - now;
        Plan p = new Plan(UUID.randomUUID().toString(), clock, target,
                SystemClock.elapsedRealtime() + duration, duration, bootCount());
        try {
            if (!save(p)) throw new IllegalStateException();
            TimerService.begin(app, p.id);
        } catch (RuntimeException denied) {
            clear("无法启动后台计时，请在应用前台重试");
            return false;
        }
        Playback.invalidatePending();
        return true;
    }

    boolean extend() {
        Plan p = read();
        if (p == null || !TimerService.tracking(p.id)
                || p.left(System.currentTimeMillis(), SystemClock.elapsedRealtime()) <= 0) return false;
        long extra = 10 * 60_000L;
        Plan longer = new Plan(p.id, p.clock, p.wall + extra, p.elapsed + extra, p.duration + extra, p.boot);
        if (!save(longer)) {
            cancel("保存失败，定时已取消");
            return false;
        }
        TimerService.refresh(p.id);
        return true;
    }

    // 已经到期的任务只允许由持续运行的计时器处理。系统重建服务不补发旧请求。
    Plan validate(boolean restarting) {
        Plan p = read();
        if (p == null) return null;
        if (!ENGINE.equals(prefs.getString("engine", null))) {
            clear("旧版定时已取消，请重新开始");
        } else if (p.boot != bootCount() || (p.boot < 0 && !PROCESS.equals(prefs.getString("process", null)))) {
            clear("设备已重启或计时已中断，请重新开始");
        } else if (restarting && p.left(System.currentTimeMillis(), SystemClock.elapsedRealtime()) <= 0) {
            clear(EXPIRED);
        } else {
            return p;
        }
        return null;
    }

    void restore(String unused) {
        Plan p = validate(false);
        // 只有系统重建前台服务才能恢复。用户强行结束后重新打开应用不应自动启动。
        if (p != null && !TimerService.tracking(p.id)) clear("后台计时已中断，请重新开始");
    }

    void cancel(String message) {
        Plan p = read();
        if (p == null) return;
        clear(message);
        TimerService.finish(p.id, false);
    }

    void fire(String signal) {
        Plan p = read();
        if (p == null || !TimerService.tracking(p.id)) return;
        switch (p.check(signal, System.currentTimeMillis(), SystemClock.elapsedRealtime())) {
            case IGNORE:
            case WAIT: return;
            case EXPIRED: cancel(EXPIRED); return;
            case SEND:
                // 先消费令牌。页面刷新、服务回调和通知取消只能有一个生效。
                clear("定时已结束");
                try {
                    log(Playback.pause(app));
                } finally {
                    TimerService.finish(p.id, true);
                }
        }
    }

    private void clear(String message) {
        prefs.edit().remove("id").remove("engine").remove("process")
                .putString("result", stamp(message)).commit();
    }

    private static String stamp(String message) {
        return DateTimeFormatter.ofPattern("MM/dd HH:mm", Locale.ROOT)
                .withZone(ZoneId.systemDefault()).format(Instant.now()) + "  ·  " + message;
    }

    void log(String message) {
        prefs.edit().putString("result", stamp(message)).commit();
    }

    String result() {
        return prefs.getString("result", "");
    }
}
