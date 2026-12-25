package cn.silentclock.timer;

import android.app.NotificationManager;
import android.content.ComponentName;
import android.content.Context;
import android.media.AudioManager;
import android.media.AudioPlaybackConfiguration;
import android.media.session.MediaController;
import android.media.session.MediaSession;
import android.media.session.MediaSessionManager;
import android.media.session.PlaybackState;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.KeyEvent;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

final class Playback {
    // 发起请求、开始新定时和延迟复查均在应用主线程执行。
    private static long generation;
    private static long startedAt = -1;
    private static String ownerId;

    static void invalidatePending() {
        generation++;
        startedAt = -1;
    }

    static long pendingSerial() {
        return generation;
    }

    static boolean pendingValid(Context c, long serial) {
        // 休眠可能把 Handler 的回调推迟很久，过期后不能打断后续播放。
        if (serial != generation || startedAt < 0 || SystemClock.elapsedRealtime() - startedAt > 3500) {
            return false;
        }
        Plan now = new TimerStore(c).read();
        boolean samePlan = ownerId == null ? now == null : now != null && ownerId.equals(now.id);
        if (samePlan && safe(c)) return true;
        invalidatePending();
        return false;
    }

    private static ComponentName component(Context c) {
        return new ComponentName(c, PlayerAccess.class);
    }

    static boolean hasAccess(Context c) {
        try {
            if (Build.VERSION.SDK_INT >= 27) {
                return c.getSystemService(NotificationManager.class)
                        .isNotificationListenerAccessGranted(component(c));
            }
            // Android 8.0 还没有公开的授权状态查询方法。
            c.getSystemService(MediaSessionManager.class).getActiveSessions(component(c));
            return true;
        } catch (RuntimeException denied) {
            return false;
        }
    }

    static boolean safe(Context c) {
        try {
            AudioManager audio = c.getSystemService(AudioManager.class);
            if (!PlaybackPolicy.allowAudioMode(audio.getMode())) return false;
            for (AudioPlaybackConfiguration config : audio.getActivePlaybackConfigurations()) {
                if (!PlaybackPolicy.allowActiveUsage(config.getAudioAttributes().getUsage())) return false;
            }
            return true;
        } catch (RuntimeException unavailable) {
            return false;
        }
    }

    private static final String PROTECTED = "闹钟、通话等音频受保护，或状态未知，已跳过";

    static String pause(Context c) {
        invalidatePending();
        if (!safe(c)) return PROTECTED;
        long request = pendingSerial();
        Context app = c.getApplicationContext();
        TimerStore store = new TimerStore(app);
        Plan plan = store.read();
        ownerId = plan == null ? null : plan.id;
        startedAt = SystemClock.elapsedRealtime();
        String target = capture(c);
        Set<MediaSession.Token> sent = new HashSet<>();
        String report = send(app, sent);
        if (PROTECTED.equals(report)) {
            invalidatePending();
            return report;
        }
        Handler handler = new Handler(Looper.getMainLooper());
        if (!sent.isEmpty()) {
            handler.postDelayed(() -> {
                if (pendingValid(app, request)) retry(app, sent, null);
            }, 650);
        }
        if (target != null) {
            handler.postDelayed(() -> {
                if (!pendingValid(app, request)) return;
                String detail;
                try {
                    detail = VideoAssist.tryPause(app, target);
                } catch (RuntimeException unavailable) {
                    detail = "前台视频辅助不可用";
                }
                if (detail != null && !detail.isEmpty() && pendingValid(app, request)) {
                    store.log(report + "，" + detail);
                }
            }, 1400);
        }
        return report;
    }

    private static String capture(Context c) {
        try {
            return VideoAssist.capture(c);
        } catch (RuntimeException unavailable) {
            return null;
        }
    }

    private static List<MediaController> sessions(Context c) {
        return c.getSystemService(MediaSessionManager.class).getActiveSessions(component(c));
    }

    private static String send(Context c, Set<MediaSession.Token> sent) {
        try {
            AudioManager audio = c.getSystemService(AudioManager.class);
            if (!hasAccess(c)) return key(c, audio);
            int paused = 0, stopped = 0, failed = 0;
            boolean protectedSession = false;
            for (MediaController player : sessions(c)) {
                try {
                    MediaController.PlaybackInfo info = player.getPlaybackInfo();
                    if (info == null || info.getAudioAttributes() == null ||
                            !PlaybackPolicy.localMedia(info.getPlaybackType(), info.getAudioAttributes().getUsage())) {
                        protectedSession = true;
                        continue;
                    }
                    PlaybackState state = player.getPlaybackState();
                    if (state == null) continue;
                    PlaybackPolicy.Command cmd = PlaybackPolicy.choose(info.getPlaybackType(),
                            info.getAudioAttributes().getUsage(), state.getState(), state.getActions());
                    if (cmd == PlaybackPolicy.Command.SKIP) continue;
                    if (!safe(c)) return PROTECTED;
                    if (cmd == PlaybackPolicy.Command.PAUSE) {
                        player.getTransportControls().pause();
                        paused++;
                    } else {
                        player.getTransportControls().stop();
                        stopped++;
                    }
                    sent.add(player.getSessionToken());
                } catch (RuntimeException lostSession) {
                    protectedSession = true;
                    failed++;
                }
            }
            int requests = paused + stopped;
            // 过期的暂停会话或缺失的播放状态，不应屏蔽正在发声的本机媒体。
            if (PlaybackPolicy.allowFallback(requests == 0 && audio.isMusicActive(), protectedSession, requests)) {
                return key(c, audio);
            }
            if (requests == 0) {
                return failed > 0 ? "播放器连接失败，请重新测试" : "没有检测到可控制的本机媒体";
            }
            String result = paused == 0 ? "" : paused + " 个暂停";
            if (stopped > 0) result += (paused == 0 ? "" : "、") + stopped + " 个停止";
            return "已发送 " + result + "请求" + (failed > 0 ? "，部分连接失败" : "");
        } catch (RuntimeException unavailable) {
            return "系统未能发送暂停指令，请检查权限";
        }
    }

    // 退到桌面后部分播放器会新建小窗会话，只允许向原包定向请求暂停。
    static boolean retryPackage(Context c, String pkg) {
        if (pkg == null || pkg.isEmpty() || !safe(c) || !hasAccess(c)) return false;
        return retry(c, null, pkg);
    }

    private static boolean retry(Context c, Set<MediaSession.Token> sent, String pkg) {
        List<MediaController> active;
        try {
            active = sessions(c);
        } catch (RuntimeException revoked) {
            return false;
        }
        if (active == null) return false;
        boolean issued = false;
        for (MediaController player : active) {
            try {
                boolean same = pkg != null ? pkg.equals(player.getPackageName())
                        : sent.remove(player.getSessionToken());
                if (!same) continue;
                MediaController.PlaybackInfo info = player.getPlaybackInfo();
                PlaybackState state = player.getPlaybackState();
                if (info == null || state == null || info.getAudioAttributes() == null) continue;
                if (!PlaybackPolicy.allowRetry(same, info.getPlaybackType(),
                        info.getAudioAttributes().getUsage(), state.getState())) continue;
                if (!safe(c)) return issued;
                if (pkg != null) {
                    player.getTransportControls().pause();
                } else {
                    KeyEvent down = pauseKey();
                    player.dispatchMediaButtonEvent(down);
                    player.dispatchMediaButtonEvent(KeyEvent.changeAction(down, KeyEvent.ACTION_UP));
                }
                issued = true;
            } catch (RuntimeException lostSession) {
                // 会话失效就跳过，不能对其他播放器补发全局按键。
            }
        }
        return issued;
    }

    private static KeyEvent pauseKey() {
        long now = SystemClock.uptimeMillis();
        return new KeyEvent(now, now, KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_MEDIA_PAUSE, 0);
    }

    private static String key(Context c, AudioManager audio) {
        if (!safe(c)) return PROTECTED;
        KeyEvent down = pauseKey();
        audio.dispatchMediaKeyEvent(down);
        audio.dispatchMediaKeyEvent(KeyEvent.changeAction(down, KeyEvent.ACTION_UP));
        return "已发送系统暂停键";
    }
}
