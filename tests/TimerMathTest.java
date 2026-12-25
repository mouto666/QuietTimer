package cn.silentclock.timer;

import java.time.Instant;
import java.util.TimeZone;

public final class TimerMathTest {
    private static void equal(Object expected, Object actual) {
        if (!expected.equals(actual)) {
            throw new AssertionError("Expected " + expected + ", got " + actual);
        }
    }

    private static void clock(String zone, String now, int hour, int minute, String expected) {
        long actual = TimerMath.nextClock(Instant.parse(now).toEpochMilli(), hour, minute,
                TimeZone.getTimeZone(zone));
        equal(Instant.parse(expected), Instant.ofEpochMilli(actual));
    }

    private static void rejectMinutes(int minutes) {
        try {
            TimerMath.afterMinutes(0, minutes);
            throw new AssertionError("Accepted " + minutes + " minutes");
        } catch (IllegalArgumentException expected) {
            // Expected for values outside 1..1440.
        }
    }

    public static void main(String[] args) {
        String cn = "Asia/Shanghai";
        clock(cn, "2025-12-31T15:59:59.999Z", 0, 0, "2025-12-31T16:00:00Z");
        clock(cn, "2025-12-31T16:00:00Z", 0, 0, "2026-01-01T16:00:00Z");
        clock(cn, "2024-02-28T14:30:01Z", 22, 30, "2024-02-29T14:30:00Z");
        clock(cn, "2025-06-01T10:25:10Z", 18, 26, "2025-06-01T10:26:00Z");

        String ny = "America/New_York";
        // 02:30 is absent on March 9. On November 2, 01:30 occurs twice.
        clock(ny, "2025-03-09T06:00:00Z", 2, 30, "2025-03-10T06:30:00Z");
        clock(ny, "2025-11-02T05:00:00Z", 1, 30, "2025-11-02T05:30:00Z");
        clock(ny, "2025-11-02T05:30:00Z", 1, 30, "2025-11-02T06:30:00Z");
        clock(ny, "2025-11-02T06:30:00Z", 1, 30, "2025-11-03T06:30:00Z");

        equal(60_123L, TimerMath.afterMinutes(123, 1));
        equal(86_400_123L, TimerMath.afterMinutes(123, 1440));
        rejectMinutes(0);
        rejectMinutes(1441);
        equal("00:00:00", TimerMath.remaining(-1));
        equal("00:00:00", TimerMath.remaining(0));
        equal("00:00:01", TimerMath.remaining(1));
        equal("00:00:01", TimerMath.remaining(1000));
        equal("00:01:00", TimerMath.remaining(59_001));
        equal("01:00:01", TimerMath.remaining(3_600_001));
        equal("24:00:00", TimerMath.remaining(86_400_000));
        System.out.println("TimerMath tests passed");
    }
}
