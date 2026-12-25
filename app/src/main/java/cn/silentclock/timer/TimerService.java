package cn.silentclock.timer;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.ServiceInfo;
import android.graphics.drawable.Icon;
import android.net.Uri;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.PowerManager;
import android.os.SystemClock;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

/** 只为用户发起的本次计时运行。所有入口和回调均在同一进程的主线程。 */
public final class TimerService extends Service {
    private static final String CHANNEL = "silent_countdown";
    private static final int NOTICE = 41;
    private static final String CANCEL = "cn.silentclock.timer.CANCEL";
    private static final long CHECK_MS = 5_000L;
    private static final long SLICE_MS = 15 * 60_000L;
    private static TimerService current;
    private static String trackedId;
    private static long checkingUntil;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private TimerStore store;
    private PowerManager power;
    private PowerManager.WakeLock lock;
    private NotificationManager notifications;
    private String serving;
    private int lastStart;
    private boolean registered;
    private final Runnable tick = () -> update(false);

    static void begin(Context app, String id) {
        if (app.startForegroundService(new Intent(app, TimerService.class)) == null) {
            throw new IllegalStateException("Countdown service not available");
        }
        trackedId = id;
        checkingUntil = 0;
    }

    static boolean tracking(String id) {
        return id.equals(trackedId);
    }

    static void refresh(String id) {
        if (current != null && id.equals(current.serving)) current.update(true);
    }

    static void finish(String id, boolean checkPlayback) {
        if (!tracking(id)) return;
        trackedId = null;
        checkingUntil = checkPlayback ? SystemClock.elapsedRealtime() + CHECK_MS : 0;
        if (current != null && id.equals(current.serving)) current.wrapUp();
    }

    @Override public IBinder onBind(Intent intent) { return null; }

    @Override public void onCreate() {
        super.onCreate();
        store = new TimerStore(this);
        power = getSystemService(PowerManager.class);
        notifications = getSystemService(NotificationManager.class);
        current = this;
    }

    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        lastStart = startId;
        Plan p = store.validate(intent == null || trackedId == null);
        boolean cancel = intent != null && CANCEL.equals(intent.getAction());
        if (cancel && p != null && p.id.equals(serving)) {
            if (intent.getData() != null && p.id.equals(intent.getData().getLastPathSegment())) {
                store.cancel("已取消定时");
                return START_NOT_STICKY;
            }
            return START_STICKY;
        }
        // 过期的通知操作不能取消下一次计时。系统重建服务时重新核对当前计划。
        if (p == null && (cancel || intent == null) && checkingUntil == 0) {
            shutdown();
            return START_NOT_STICKY;
        }
        serving = p == null ? null : p.id;
        trackedId = serving;
        try {
            NotificationChannel channel = new NotificationChannel(CHANNEL, "静默计时",
                    NotificationManager.IMPORTANCE_LOW);
            channel.setSound(null, null);
            channel.enableVibration(false);
            channel.enableLights(false);
            channel.setShowBadge(false);
            notifications.createNotificationChannel(channel);
            Notification notice = notice(p);
            if (Build.VERSION.SDK_INT >= 34) {
                startForeground(NOTICE, notice, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
            } else {
                startForeground(NOTICE, notice);
            }
            if (p == null) {
                wrapUp();
                return START_NOT_STICKY;
            }
            if (cancel && intent.getData() != null && p.id.equals(intent.getData().getLastPathSegment())) {
                store.cancel("已取消定时");
                return START_NOT_STICKY;
            }
            if (!registered) {
                IntentFilter events = new IntentFilter(Intent.ACTION_SCREEN_OFF);
                events.addAction(Intent.ACTION_SCREEN_ON);
                events.addAction(Intent.ACTION_TIME_CHANGED);
                events.addAction(Intent.ACTION_TIMEZONE_CHANGED);
                if (Build.VERSION.SDK_INT >= 33) registerReceiver(changes, events, RECEIVER_NOT_EXPORTED);
                else registerReceiver(changes, events);
                registered = true;
            }
        } catch (RuntimeException denied) {
            if (p != null) store.cancel("无法运行前台计时服务，请检查后台运行限制");
            else shutdown();
            return START_NOT_STICKY;
        }
        update(false);
        return START_STICKY;
    }

    // 只在本次服务存活期间监听屏幕与系统时间变化，倒计时按经过的实际时间计算。
    private final BroadcastReceiver changes = new BroadcastReceiver() {
        @Override public void onReceive(Context context, Intent intent) {
            String action = intent.getAction();
            update(Intent.ACTION_TIME_CHANGED.equals(action) || Intent.ACTION_TIMEZONE_CHANGED.equals(action));
        }
    };

    private void update(boolean redraw) {
        Plan p = store.read();
        if (p == null) {
            wrapUp();
            return;
        }
        if (!p.id.equals(serving)) return;
        handler.removeCallbacks(tick);
        if (redraw) refreshNotice(p);
        long left = p.left(System.currentTimeMillis(), SystemClock.elapsedRealtime());
        if (left <= 0) {
            store.fire(p.id);
            return;
        }
        // 通知中的秒数由系统绘制。服务只在到点或需要续期时醒来。
        long delay = Math.min(left, SLICE_MS);
        holdWhileAsleep(delay + CHECK_MS);
        handler.postDelayed(tick, delay);
    }

    private void holdWhileAsleep(long timeout) {
        if (power.isInteractive()) {
            release();
            return;
        }
        try {
            if (lock == null) {
                lock = power.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "QuietTimer:countdown");
                lock.setReferenceCounted(false);
            }
            lock.acquire(timeout);
        } catch (SecurityException denied) {
            // 部分系统限制息屏保活，继续按单调时钟计时，唤醒时检查是否过期。
        }
    }

    private void release() {
        if (lock != null && lock.isHeld()) lock.release();
    }

    private void wrapUp() {
        handler.removeCallbacks(tick);
        long left = checkingUntil - SystemClock.elapsedRealtime();
        if (left <= 0) {
            shutdown();
            return;
        }
        if (serving != null) refreshNotice(null);
        serving = null;
        holdWhileAsleep(left + 1_000L);
        handler.postDelayed(tick, left);
    }

    private void shutdown() {
        handler.removeCallbacks(tick);
        release();
        checkingUntil = 0;
        stopForeground(STOP_FOREGROUND_REMOVE);
        stopSelfResult(lastStart);
    }

    @Override public void onDestroy() {
        handler.removeCallbacks(tick);
        if (registered) unregisterReceiver(changes);
        release();
        if (current == this) {
            current = null;
            if (serving != null && serving.equals(trackedId)) trackedId = null;
        }
        super.onDestroy();
    }

    private void refreshNotice(Plan p) {
        try {
            if (notifications.areNotificationsEnabled()) notifications.notify(NOTICE, notice(p));
        } catch (SecurityException denied) {
            // 用户可在计时过程中随时关闭通知。
        }
    }

    private Notification notice(Plan p) {
        Intent open = new Intent(this, MainActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        PendingIntent content = PendingIntent.getActivity(this, 0, open, PendingIntent.FLAG_IMMUTABLE);
        Notification.Builder b = new Notification.Builder(this, CHANNEL)
                .setSmallIcon(R.drawable.ic_timer).setOngoing(true).setOnlyAlertOnce(true)
                .setCategory(Notification.CATEGORY_SERVICE).setContentIntent(content)
                .setContentTitle("晚安暂停");
        if (Build.VERSION.SDK_INT >= 31) {
            b.setForegroundServiceBehavior(Notification.FOREGROUND_SERVICE_IMMEDIATE);
        }
        if (p == null) return b.setContentText(checkingUntil > 0 ? "正在确认播放状态" : "计时已结束")
                .setShowWhen(false).build();
        long target = p.displayTime(System.currentTimeMillis(), SystemClock.elapsedRealtime());
        String time = DateTimeFormatter.ofPattern("M月d日 HH:mm:ss", Locale.ROOT)
                .withZone(ZoneId.systemDefault()).format(Instant.ofEpochMilli(target));
        Intent cancel = new Intent(this, TimerService.class).setAction(CANCEL)
                .setData(Uri.parse("quiettimer://cancel/" + p.id));
        PendingIntent stop = PendingIntent.getService(this, 1, cancel, PendingIntent.FLAG_IMMUTABLE);
        Icon close = Icon.createWithResource(this, android.R.drawable.ic_menu_close_clear_cancel);
        return b.setContentText("将在 " + time + " 暂停播放")
                .setWhen(target).setShowWhen(true).setUsesChronometer(true).setChronometerCountDown(true)
                .addAction(new Notification.Action.Builder(close, "取消定时", stop).build()).build();
    }
}
