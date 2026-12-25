package cn.silentclock.timer;

/** 指定时刻固定到启动时选定的时间点。倒计时使用本次开机的单调时钟。 */
final class Plan {
    static final long GRACE_MS = 5 * 60_000L;
    final String id;
    final boolean clock;
    final long wall, elapsed, duration;
    final int boot;

    Plan(String id, boolean clock, long wall, long elapsed, long duration, int boot) {
        this.id = id;
        this.clock = clock;
        this.wall = wall;
        this.elapsed = elapsed;
        this.duration = duration;
        this.boot = boot;
    }

    long left(long now, long uptime) {
        return clock ? wall - now : elapsed - uptime;
    }

    long displayTime(long now, long uptime) {
        return clock ? wall : now + elapsed - uptime;
    }

    enum Due { IGNORE, WAIT, SEND, EXPIRED }
    Due check(String signal, long now, long uptime) {
        if (!id.equals(signal)) return Due.IGNORE;
        long remaining = left(now, uptime);
        if (remaining > 0) return Due.WAIT;
        return remaining < -GRACE_MS ? Due.EXPIRED : Due.SEND;
    }
}
