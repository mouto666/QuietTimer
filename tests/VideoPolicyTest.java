package cn.silentclock.timer;

public final class VideoPolicyTest {
    private static void check(boolean ok) {
        if (!ok) throw new AssertionError("Foreground guard");
    }
    public static void main(String[] args) {
        String red = "com.phoenix.read";
        String bili = "tv.danmaku.bili";
        for (String pkg : new String[]{red, bili, "tv.danmaku.bilibilihd", "com.bilibili.app.blue"}) {
            check(VideoPolicy.allowHome(pkg, pkg, true, true, true, true));
        }
        for (String pkg : new String[]{null, "com.android.deskclock", "com.android.systemui", bili+".unrelated"}) {
            check(!VideoPolicy.allowHome(pkg, pkg, true, true, true, true));
        }
        check(!VideoPolicy.allowHome(red, bili, true, true, true, true));
        check(!VideoPolicy.allowHome(red, red, false, true, true, true));
        check(!VideoPolicy.allowHome(bili, bili, true, false, true, true));
        check(!VideoPolicy.allowHome(bili, bili, true, true, false, true));
        check(!VideoPolicy.allowHome(red, red, true, true, true, false));
        System.out.println("VideoPolicy tests passed");
    }
}
