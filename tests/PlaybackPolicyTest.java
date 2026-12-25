package cn.silentclock.timer;

import static android.media.AudioAttributes.*;
import static android.media.AudioManager.*;
import static android.media.session.MediaController.PlaybackInfo.*;
import static android.media.session.PlaybackState.*;
import static cn.silentclock.timer.PlaybackPolicy.Command.*;

public final class PlaybackPolicyTest {
    static void check(boolean ok) {
        if (!ok) throw new AssertionError("Playback decision failed");
    }

    public static void main(String[] args) {
        check(PlaybackPolicy.allowAudioMode(MODE_NORMAL));
        check(!PlaybackPolicy.allowAudioMode(MODE_IN_CALL));
        check(!PlaybackPolicy.allowAudioMode(MODE_IN_COMMUNICATION));
        check(!PlaybackPolicy.allowAudioMode(MODE_RINGTONE));
        check(!PlaybackPolicy.allowAudioMode(-1));
        check(PlaybackPolicy.allowActiveUsage(USAGE_MEDIA));
        check(PlaybackPolicy.allowActiveUsage(USAGE_GAME));
        check(PlaybackPolicy.allowActiveUsage(USAGE_ASSISTANCE_SONIFICATION));
        check(!PlaybackPolicy.allowActiveUsage(USAGE_ALARM));
        check(!PlaybackPolicy.allowActiveUsage(USAGE_NOTIFICATION_RINGTONE));
        check(!PlaybackPolicy.allowActiveUsage(USAGE_VOICE_COMMUNICATION));
        check(!PlaybackPolicy.allowActiveUsage(USAGE_VOICE_COMMUNICATION_SIGNALLING));
        check(!PlaybackPolicy.allowActiveUsage(USAGE_NOTIFICATION));
        check(!PlaybackPolicy.allowActiveUsage(-1));
        int local = PLAYBACK_TYPE_LOCAL;
        check(PlaybackPolicy.choose(local, USAGE_MEDIA, STATE_PLAYING, ACTION_PAUSE | ACTION_STOP) == PAUSE);
        check(PlaybackPolicy.choose(local, USAGE_MEDIA, STATE_BUFFERING, ACTION_PLAY_PAUSE) == PAUSE);
        check(PlaybackPolicy.choose(local, USAGE_UNKNOWN, STATE_PLAYING, 0) == PAUSE);
        check(PlaybackPolicy.choose(local, USAGE_MEDIA, STATE_PLAYING, ACTION_STOP) == STOP);
        check(PlaybackPolicy.choose(local, USAGE_MEDIA, STATE_PAUSED, ACTION_PLAY_PAUSE) == SKIP);
        check(PlaybackPolicy.choose(local, USAGE_MEDIA, STATE_NONE, ACTION_PAUSE) == SKIP);
        check(PlaybackPolicy.choose(local, USAGE_MEDIA, STATE_STOPPED, ACTION_STOP) == SKIP);
        check(PlaybackPolicy.choose(local, USAGE_ALARM, STATE_PLAYING, ACTION_PAUSE) == SKIP);
        check(PlaybackPolicy.choose(local, USAGE_VOICE_COMMUNICATION, STATE_PLAYING, ACTION_STOP) == SKIP);
        check(PlaybackPolicy.choose(PLAYBACK_TYPE_REMOTE, USAGE_MEDIA, STATE_PLAYING, ACTION_STOP) == SKIP);
        check(PlaybackPolicy.allowFallback(true, false, 0));
        check(!PlaybackPolicy.allowFallback(false, false, 0));
        check(!PlaybackPolicy.allowFallback(true, true, 0));
        check(!PlaybackPolicy.allowFallback(true, false, 1));
        check(PlaybackPolicy.allowRetry(true, local, USAGE_MEDIA, STATE_PLAYING));
        check(!PlaybackPolicy.allowRetry(false, local, USAGE_MEDIA, STATE_PLAYING));
        check(!PlaybackPolicy.allowRetry(true, local, USAGE_MEDIA, STATE_PAUSED));
        check(!PlaybackPolicy.allowRetry(true, local, USAGE_ALARM, STATE_PLAYING));
        check(!PlaybackPolicy.allowRetry(true, local, USAGE_NOTIFICATION_RINGTONE, STATE_PLAYING));
        check(!PlaybackPolicy.allowRetry(true, PLAYBACK_TYPE_REMOTE, USAGE_MEDIA, STATE_PLAYING));
        System.out.println("PlaybackPolicy tests passed");
    }
}
