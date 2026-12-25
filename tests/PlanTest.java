package cn.silentclock.timer;

public final class PlanTest {
    static void check(boolean ok) {
        if (!ok) throw new AssertionError("Timer invariant failed");
    }

    public static void main(String[] args) {
        Plan p = new Plan("b", false, 1_060_000, 80_000, 60_000, 1);
        check(p.left(1_000_000, 20_000) == 60_000);
        check(p.left(9_000_000, 40_000) == 40_000);
        check(p.displayTime(9_000_000, 40_000) == 9_040_000);
        check(p.check("a", 1_060_000, 80_000) == Plan.Due.IGNORE);
        check(p.check("b", 1_060_000, 79_999) == Plan.Due.WAIT);
        check(p.check("b", 1_060_000, 80_000) == Plan.Due.SEND);
        check(p.check("b", 1_360_001, 380_001) == Plan.Due.EXPIRED);
        Plan clock = new Plan("c", true, 1_060_000, 80_000, 60_000, 1);
        check(clock.left(1_030_000, 10) == 30_000);
        check(clock.check("c", 1_060_000, 1) == Plan.Due.SEND);
        Plan trial = new Plan("trial", false, 999_000L, 11_000L, 10_000L, 1);
        check(trial.check("trial", 999_000L, 10_999L) == Plan.Due.WAIT);
        check(trial.check("trial", 999_000L, 11_000L) == Plan.Due.SEND);
        System.out.println("Plan tests passed");
    }
}
