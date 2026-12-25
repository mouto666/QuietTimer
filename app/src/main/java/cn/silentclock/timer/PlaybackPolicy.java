package cn.silentclock.timer;

import android.media.AudioAttributes;
import android.media.AudioManager;
import android.media.session.MediaController.PlaybackInfo;
import android.media.session.PlaybackState;

/** 纯判断逻辑，仅使用 SDK 的编译期常量，便于在桌面 JVM 测试。 */
final class PlaybackPolicy {
    enum Command { SKIP, PAUSE, STOP }

    static boolean allowAudioMode(int mode) {
        return mode == AudioManager.MODE_NORMAL;
    }

    private static boolean media(int usage) {
        return usage == AudioAttributes.USAGE_MEDIA || usage == AudioAttributes.USAGE_UNKNOWN
                || usage == AudioAttributes.USAGE_GAME;
    }

    static boolean allowActiveUsage(int usage) {
        // 系统点击音可能与「立即暂停」重叠。闹钟、铃声、通话和其他受保护用途都跳过。
        return media(usage) || usage == AudioAttributes.USAGE_ASSISTANCE_SONIFICATION;
    }

    static boolean localMedia(int type, int usage) {
        return type == PlaybackInfo.PLAYBACK_TYPE_LOCAL && media(usage);
    }

    static boolean allowFallback(boolean musicActive, boolean protectedSession, int requests) {
        return musicActive && !protectedSession && requests == 0;
    }

    static boolean allowRetry(boolean sameTarget, int type, int usage, int state) {
        return sameTarget && localMedia(type, usage) && state == PlaybackState.STATE_PLAYING;
    }

    static Command choose(int type, int usage, int state, long actions) {
        if (!localMedia(type, usage)) return Command.SKIP;
        switch (state) {
            case PlaybackState.STATE_PLAYING:
            case PlaybackState.STATE_BUFFERING:
            case PlaybackState.STATE_CONNECTING:
            case PlaybackState.STATE_FAST_FORWARDING:
            case PlaybackState.STATE_REWINDING:
            case PlaybackState.STATE_SKIPPING_TO_NEXT:
            case PlaybackState.STATE_SKIPPING_TO_PREVIOUS:
            case PlaybackState.STATE_SKIPPING_TO_QUEUE_ITEM:
                break;
            default: return Command.SKIP;
        }
        long supportsPause = PlaybackState.ACTION_PAUSE | PlaybackState.ACTION_PLAY_PAUSE;
        // 仅在没有暂停能力且明确声明支持停止时请求停止，例如部分直播电台。
        if ((actions & supportsPause) == 0 && (actions & PlaybackState.ACTION_STOP) != 0) {
            return Command.STOP;
        }
        return Command.PAUSE;
    }
}
