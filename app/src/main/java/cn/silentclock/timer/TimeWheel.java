package cn.silentclock.timer;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.os.Bundle;
import android.view.HapticFeedbackConstants;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.VelocityTracker;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewParent;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.animation.DecelerateInterpolator;
import android.widget.NumberPicker;

import java.util.function.IntConsumer;

/** 五行循环滚轮。外层提供共享的选中条，列内只绘制数字。 */
final class TimeWheel extends View {
    private static final int[] COLORS = {Color.WHITE, 0xff96969b, 0xff49494d, 0x0049494d};
    private static final int[] SIZES = {27, 25, 21, 17};
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final String label;
    private final IntConsumer onChange;
    private final float density;
    private final int slop, minVelocity, maxVelocity;
    private String[] numbers = {"0"};
    private int selected;
    // 当前值始终是最靠近中心线的数。偏移量以一行的高度为单位。
    private float offset;
    private ValueAnimator animation;
    private VelocityTracker tracker;
    private int pointer;
    private boolean dragging;
    private float downY, lastY;

    TimeWheel(Context c, String label, IntConsumer onValueChange) {
        super(c);
        this.label = label;
        onChange = onValueChange;
        density = getResources().getDisplayMetrics().density;
        ViewConfiguration config = ViewConfiguration.get(c);
        slop = config.getScaledTouchSlop();
        minVelocity = config.getScaledMinimumFlingVelocity();
        maxVelocity = config.getScaledMaximumFlingVelocity();
        paint.setTextAlign(Paint.Align.CENTER);
        paint.setTypeface(getResources().getFont(R.font.wheel_digits));
        paint.setLetterSpacing(-.025f);
        setFocusable(true);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_YES);
    }

    void configure(int maxInclusive, int value, boolean padded) {
        if (maxInclusive < 0) throw new IllegalArgumentException("时间上限不能为负数");
        settle();
        numbers = new String[maxInclusive + 1];
        for (int n = 0; n <= maxInclusive; n++) {
            numbers[n] = padded && n < 10 ? "0" + n : String.valueOf(n);
        }
        selected = Math.max(0, Math.min(value, maxInclusive));
        setFocusable(maxInclusive > 0);
        invalidate();
    }

    int value() { return selected; }

    void settle() {
        stopAnimation();
        endTouch();
        offset = 0;
        invalidate();
    }

    @Override public void setEnabled(boolean enabled) {
        if (!enabled) settle();
        super.setEnabled(enabled);
    }

    @Override protected void onDetachedFromWindow() {
        settle();
        super.onDetachedFromWindow();
    }

    private boolean adjustable() { return isEnabled() && numbers.length > 1; }
    private float rowHeight() { return Math.max(1f, getHeight() / 5f); }

    @Override protected void onDraw(Canvas canvas) {
        float cx = (getWidth() + getPaddingLeft() - getPaddingRight()) / 2f;
        float cy = getHeight() / 2f;
        for (int i = -3; i <= 3; i++) {
            if (numbers.length == 1 && i != 0) continue;
            float pos = i + offset;
            float distance = Math.abs(pos);
            if (distance >= 3) continue;
            int band = (int)distance;
            float t = distance - band;
            int a = COLORS[band], b = COLORS[band + 1];
            paint.setColor(Color.argb(blend(Color.alpha(a), Color.alpha(b), t),
                    blend(Color.red(a), Color.red(b), t), blend(Color.green(a), Color.green(b), t),
                    blend(Color.blue(a), Color.blue(b), t)));
            paint.setTextSize(density * (SIZES[band] + t * (SIZES[band + 1] - SIZES[band])));
            float baseline = cy + pos * rowHeight() - (paint.ascent() + paint.descent()) / 2f;
            canvas.drawText(numbers[Math.floorMod(selected + i, numbers.length)], cx, baseline, paint);
        }
    }

    private static int blend(int a, int b, float t) {
        return Math.round(a + (b - a) * t);
    }

    private void scrollRows(float delta) {
        if (!adjustable()) return;
        offset += delta;
        int steps = Math.round(-offset);
        offset += steps;
        invalidate();
        int next = Math.floorMod(selected + steps, numbers.length);
        if (next == selected) return;
        selected = next;
        performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
        sendAccessibilityEvent(AccessibilityEvent.TYPE_VIEW_SELECTED);
        onChange.accept(next);
    }

    private void stopAnimation() {
        if (animation != null) {
            animation.cancel();
            animation = null;
        }
    }

    // 惯性滑动和吸附共用一次减速动画，最后一帧恰好落在中心线上。
    private void animateSteps(int steps) {
        stopAnimation();
        float travel = -steps - offset;
        if (Math.abs(travel) < 0.001f) {
            offset = 0;
            invalidate();
            return;
        }
        animation = ValueAnimator.ofFloat(0, travel);
        animation.setDuration((long)(100 + 120 * Math.sqrt(Math.abs(travel))));
        animation.setInterpolator(new DecelerateInterpolator(1.5f));
        animation.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
            private float previous;

            @Override public void onAnimationUpdate(ValueAnimator animator) {
                float current = (float)animator.getAnimatedValue();
                float delta = current - previous;
                previous = current;
                scrollRows(delta);
            }
        });
        animation.start();
    }

    private void endTouch() {
        if (tracker == null) return;
        tracker.recycle();
        tracker = null;
        ViewParent parent = getParent();
        if (parent != null) parent.requestDisallowInterceptTouchEvent(false);
    }

    @Override public boolean onTouchEvent(MotionEvent e) {
        if (!adjustable()) return false;
        int action = e.getActionMasked();
        if (action == MotionEvent.ACTION_DOWN) {
            stopAnimation();
            endTouch();
            ViewParent parent = getParent();
            if (parent != null) parent.requestDisallowInterceptTouchEvent(true);
            pointer = e.getPointerId(0);
            downY = lastY = e.getY();
            dragging = false;
            tracker = VelocityTracker.obtain();
            tracker.addMovement(e);
            return true;
        }
        if (tracker == null) return false;
        tracker.addMovement(e);
        int index = e.findPointerIndex(pointer);
        if (action == MotionEvent.ACTION_CANCEL || index < 0) {
            settle();
            return true;
        }
        if (action == MotionEvent.ACTION_POINTER_UP && index == e.getActionIndex()) {
            int other = index == 0 ? 1 : 0;
            pointer = e.getPointerId(other);
            downY = lastY = e.getY(other);
            dragging = true;
            return true;
        }
        float y = e.getY(index);
        if (action == MotionEvent.ACTION_MOVE || action == MotionEvent.ACTION_UP) {
            if (Math.abs(y - downY) > slop) dragging = true;
            if (dragging) {
                scrollRows((y - lastY) / rowHeight());
                lastY = y;
                if (tracker == null) return true; // 回调可能重置或禁用本列。
            }
        }
        if (action == MotionEvent.ACTION_UP) {
            int steps;
            if (dragging) {
                tracker.computeCurrentVelocity(1000, maxVelocity);
                float velocity = tracker.getYVelocity(pointer);
                float extra = Math.abs(velocity) < minVelocity ? 0 : velocity * .13f / rowHeight();
                steps = Math.max(-15, Math.min(15, Math.round(-offset - extra)));
            } else {
                steps = Math.round((y - getHeight() / 2f) / rowHeight() - offset);
            }
            endTouch();
            animateSteps(steps);
            if (!dragging) performClick();
        }
        return true;
    }

    @Override public boolean performClick() {
        super.performClick();
        return true;
    }

    private boolean adjust(int steps) {
        settle();
        scrollRows(-steps);
        return true;
    }

    @Override public boolean onKeyDown(int code, KeyEvent e) {
        if (adjustable()) {
            if (code == KeyEvent.KEYCODE_DPAD_DOWN || code == KeyEvent.KEYCODE_PLUS) return adjust(1);
            if (code == KeyEvent.KEYCODE_DPAD_UP || code == KeyEvent.KEYCODE_MINUS) return adjust(-1);
        }
        return super.onKeyDown(code, e);
    }

    @Override public boolean onGenericMotionEvent(MotionEvent e) {
        if (adjustable() && e.getActionMasked() == MotionEvent.ACTION_SCROLL) {
            float amount = e.getAxisValue(MotionEvent.AXIS_VSCROLL);
            if (amount != 0) return adjust(amount < 0 ? 1 : -1);
        }
        return super.onGenericMotionEvent(e);
    }

    @Override public void onInitializeAccessibilityNodeInfo(AccessibilityNodeInfo info) {
        super.onInitializeAccessibilityNodeInfo(info);
        info.setClassName(NumberPicker.class.getName());
        info.setContentDescription(label + " " + numbers[selected]);
        info.setScrollable(adjustable());
        if (adjustable()) {
            info.setRangeInfo(AccessibilityNodeInfo.RangeInfo.obtain(
                    AccessibilityNodeInfo.RangeInfo.RANGE_TYPE_INT, 0, numbers.length - 1, selected));
            info.addAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_SCROLL_FORWARD);
            info.addAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_SCROLL_BACKWARD);
            info.addAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_SET_PROGRESS);
        }
    }

    @Override public void onInitializeAccessibilityEvent(AccessibilityEvent event) {
        super.onInitializeAccessibilityEvent(event);
        event.setClassName(NumberPicker.class.getName());
        event.setContentDescription(label + " " + numbers[selected]);
        event.setItemCount(numbers.length);
        event.setCurrentItemIndex(selected);
    }

    @Override public boolean performAccessibilityAction(int action, Bundle args) {
        if (adjustable()) {
            if (action == AccessibilityNodeInfo.ACTION_SCROLL_FORWARD) return adjust(1);
            if (action == AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD) return adjust(-1);
            if (action == AccessibilityNodeInfo.AccessibilityAction.ACTION_SET_PROGRESS.getId()
                    && args != null && args.containsKey(AccessibilityNodeInfo.ACTION_ARGUMENT_PROGRESS_VALUE)) {
                float target = args.getFloat(AccessibilityNodeInfo.ACTION_ARGUMENT_PROGRESS_VALUE);
                if (target >= 0 && target < numbers.length) {
                    return adjust(Math.min(numbers.length - 1, Math.round(target)) - selected);
                }
            }
        }
        return super.performAccessibilityAction(action, args);
    }
}
