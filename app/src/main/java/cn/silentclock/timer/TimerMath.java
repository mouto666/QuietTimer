package cn.silentclock.timer;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.zone.ZoneRules;
import java.util.Locale;
import java.util.TimeZone;

public final class TimerMath {
    private TimerMath() {}

    /** 同一时刻已到则取下一次。夏令时缺失的时刻跳过，重复的时刻取尚未到达的第一次。 */
    public static long nextClock(long nowEpochMillis, int hour, int minute, TimeZone zone) {
        ZoneId id = zone.toZoneId();
        ZoneRules rules = id.getRules();
        LocalTime time = LocalTime.of(hour, minute);
        LocalDate date = Instant.ofEpochMilli(nowEpochMillis).atZone(id).toLocalDate();
        for (;; date = date.plusDays(1)) {
            LocalDateTime local = date.atTime(time);
            // 时钟回拨时，偏移量按对应的实际时间从早到晚排列。
            for (ZoneOffset offset : rules.getValidOffsets(local)) {
                long candidate = local.toInstant(offset).toEpochMilli();
                if (candidate > nowEpochMillis) return candidate;
            }
        }
    }

    public static long afterMinutes(long nowMillis, int minutes) {
        if (minutes < 1 || minutes > 1440) {
            throw new IllegalArgumentException("倒计时须为 1 至 1440 分钟");
        }
        return Math.addExact(nowMillis, minutes * 60_000L);
    }

    public static String remaining(long remainingMillis) {
        if (remainingMillis <= 0) return "00:00:00";
        long seconds = 1 + (remainingMillis - 1) / 1000;
        return String.format(Locale.ROOT, "%02d:%02d:%02d",
                seconds / 3600, seconds / 60 % 60, seconds % 60);
    }
}
