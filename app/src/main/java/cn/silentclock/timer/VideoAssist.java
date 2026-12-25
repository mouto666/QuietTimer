package cn.silentclock.timer;

import android.accessibilityservice.AccessibilityService;
import android.app.KeyguardManager;
import android.content.Context;
import android.content.Intent;
import android.media.AudioManager;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;

/**
 * 可选的前台视频处理。不监听页面文字，不模拟触摸。
 * MediaSession 暂停未生效时才核对同一前台窗口，最多请求一次 HOME。
 */
public final class VideoAssist extends AccessibilityService {
    private static VideoAssist connected;
    private int originalWindow = -1;
    private long originalSerial;

    @Override protected void onServiceConnected() { connected = this; }
    @Override public void onAccessibilityEvent(AccessibilityEvent event) { }
    @Override public void onInterrupt() { originalWindow = -1; }

    @Override public boolean onUnbind(Intent intent) {
        if (connected == this) connected = null;
        return super.onUnbind(intent);
    }

    @Override public void onDestroy() {
        if (connected == this) connected = null;
        super.onDestroy();
    }

    static boolean enabled() { return connected != null; }

    private static boolean unlocked(Context c) {
        return c.getSystemService(PowerManager.class).isInteractive()
                && !c.getSystemService(KeyguardManager.class).isKeyguardLocked();
    }

    private AccessibilityNodeInfo windowRoot() {
        return Build.VERSION.SDK_INT >= 33 ? getRootInActiveWindow(0) : getRootInActiveWindow();
    }

    private static String packageOf(AccessibilityNodeInfo node) {
        CharSequence name = node.getPackageName();
        return name == null ? null : name.toString();
    }

    static String capture(Context c) {
        VideoAssist s = connected;
        if (s == null || !unlocked(c) || !c.getSystemService(AudioManager.class).isMusicActive()) return null;
        AccessibilityNodeInfo root = s.windowRoot();
        if (root == null) return null;
        try {
            String pkg = packageOf(root);
            if (!VideoPolicy.supported(pkg) || root.getWindowId() < 0) return null;
            s.originalWindow = root.getWindowId();
            s.originalSerial = Playback.pendingSerial();
            return pkg;
        } finally {
            root.recycle();
        }
    }

    static String tryPause(Context c, String target) {
        VideoAssist s = connected;
        long serial = Playback.pendingSerial();
        if (s == null || serial != s.originalSerial || s.originalWindow < 0) return null;
        int first = s.originalWindow;
        s.originalWindow = -1;
        AudioManager audio = c.getSystemService(AudioManager.class);
        if (!audio.isMusicActive()) return "媒体已停止发声";
        AccessibilityNodeInfo root = s.windowRoot();
        if (root == null) return "未识别前台窗口，未退出";
        boolean proceed;
        try {
            proceed = VideoPolicy.allowHome(target, packageOf(root), first == root.getWindowId(),
                    unlocked(c), audio.isMusicActive(), Playback.safe(c));
        } finally {
            root.recycle();
        }
        if (!proceed) return "前台或播放状态已变，未退出";
        if (!s.performGlobalAction(GLOBAL_ACTION_HOME)) return "系统未接受返回桌面的请求";
        new Handler(Looper.getMainLooper()).postDelayed(() -> {
            try {
                if (connected != s || !Playback.pendingValid(c, serial) || !Playback.safe(c)) return;
                TimerStore log = new TimerStore(c);
                if (!audio.isMusicActive()) log.log("已请求返回桌面，未再检测到媒体播放");
                else if (Playback.retryPackage(c, target)) log.log("已请求返回桌面，并向原播放器补发暂停");
                else log.log("返回桌面后仍有媒体播放，请检查小窗及后台播放设置");
            } catch (RuntimeException unavailable) {
                // 系统撤销授权等情况不再尝试，保留之前的操作记录。
            }
        }, 850);
        return "已请求返回桌面";
    }
}
