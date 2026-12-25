package cn.silentclock.timer;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.view.View;

/** 运行时仅重绘进度，剩余时间和结束时间用原生文字控件显示。 */
final class CountdownRing extends View {
    private final Paint brush = new Paint(Paint.ANTI_ALIAS_FLAG);
    private float fraction = 1f;

    CountdownRing(Context context) {
        super(context);
        brush.setStyle(Paint.Style.STROKE);
        brush.setStrokeCap(Paint.Cap.ROUND);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
    }

    void setRemaining(float value) {
        fraction = Math.max(0f, Math.min(1f, value));
        invalidate();
    }

    @Override protected void onDraw(Canvas c) {
        float cx = getWidth() * .5f, cy = getHeight() * .5f;
        float side = Math.min(getWidth(), getHeight());
        float r = side * .473f;
        brush.setStrokeWidth(side * .025f);
        brush.setColor(0xff29292b);
        c.drawCircle(cx, cy, r, brush);
        brush.setColor(0xffff9f0a);
        c.drawArc(cx-r, cy-r, cx+r, cy+r, -90, fraction * 360f, false, brush);
    }
}
