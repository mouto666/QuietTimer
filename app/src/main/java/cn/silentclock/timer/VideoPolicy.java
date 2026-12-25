package cn.silentclock.timer;

/** 仅支持经过确认的包名，比较实际包名，不匹配前缀或用户自定义名称。 */
final class VideoPolicy {
    static boolean supported(String pkg) {
        return "com.phoenix.read".equals(pkg) || "tv.danmaku.bili".equals(pkg)
                || "com.bilibili.app.blue".equals(pkg) || "tv.danmaku.bilibilihd".equals(pkg);
    }

    static boolean allowHome(String before, String after, boolean sameWindow,
                             boolean interactive, boolean activeMedia, boolean safeAudio) {
        return supported(before) && before.equals(after) && sameWindow && interactive
                && activeMedia && safeAudio;
    }
}
