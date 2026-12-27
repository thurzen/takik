package id.takik.app;

import android.content.Context;
import android.graphics.Outline;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.VelocityTracker;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewOutlineProvider;
import android.widget.LinearLayout;
import java.util.function.Consumer;

/**
 * Kartu yang tumbuh dari bentuk pill dan bisa digeser: ke atas menutup, ke samping ganti lagu.
 * Selama jari menempel kartu mengikuti 1:1, pegas baru bekerja saat dilepas.
 */
final class MorphCard extends LinearLayout {
    private final float density, slop;
    private float progress, pillWidth, pillHeight, shownHeight;
    private float downX, downY, velocityX, velocityY;
    private boolean sideways;
    private VelocityTracker tracker;
    private final Spring height, x, y;

    Runnable onDismiss, onPrevious, onNext;
    Consumer<Boolean> onMoving;
    /** Dimatikan saat isi bisa digulir atau sedang diketik. */
    boolean swipeable = true;

    MorphCard(Context c) {
        super(c);
        setOrientation(VERTICAL);
        density = getResources().getDisplayMetrics().density;
        slop = ViewConfiguration.get(c).getScaledTouchSlop();
        height = new Spring(0, v -> {
            shownHeight = v * density;
            invalidateOutline();
        });
        x = new Spring(0, v -> setTranslationX(v * density));
        y = new Spring(0, v -> setTranslationY(v * density));
        setClipToOutline(true);
        setOutlineProvider(new ViewOutlineProvider() {
            @Override public void getOutline(View view, Outline o) {
                float p = Math.max(0, Math.min(1, progress));
                float full = getWidth();
                float w = pillWidth + (full - pillWidth) * p;
                float h = pillHeight + (shownHeight - pillHeight) * p;
                float r = pillHeight / 2 + (30 * density - pillHeight / 2) * p;
                int left = Math.round((full - w) / 2);
                o.setRoundRect(left, 0, Math.round(full - left), Math.round(h), r);
            }
        });
    }

    void from(float width, float pill) {
        pillWidth = width;
        pillHeight = pill;
    }

    /** 0 berbentuk pill, 1 kartu penuh. Lewat dari 1 menjadi pantulan kecil. */
    void setProgress(float p) {
        progress = p;
        float over = 1 + Math.max(0, p - 1) * 0.2f;
        setPivotX(getWidth() / 2f);
        setPivotY(0);
        setScaleX(over);
        setScaleY(over);
        float content = Math.max(0, Math.min(1, (p - 0.45f) / 0.55f));
        for (int i = 0; i < getChildCount(); i++) getChildAt(i).setAlpha(content);
        invalidateOutline();
    }

    @Override protected void onLayout(boolean changed, int l, int t, int r, int b) {
        super.onLayout(changed, l, t, r, b);
        float target = (b - t) / density;
        if (shownHeight == 0) height.snap(target);
        else height.to(target, 0.85f, null);
    }

    @Override public boolean onInterceptTouchEvent(MotionEvent e) {
        if (!swipeable) return false;
        if (e.getActionMasked() == MotionEvent.ACTION_DOWN) start(e);
        else if (e.getActionMasked() == MotionEvent.ACTION_MOVE) {
            float dx = e.getRawX() - downX, dy = e.getRawY() - downY;
            if (Math.hypot(dx, dy) > slop) {
                sideways = Math.abs(dx) > Math.abs(dy);
                return !sideways || onNext != null;
            }
        }
        return false;
    }

    private void start(MotionEvent e) {
        downX = e.getRawX();
        downY = e.getRawY();
        x.cancel();
        y.cancel();
    }

    @Override public boolean onTouchEvent(MotionEvent e) {
        if (!swipeable) return true;
        if (tracker == null) tracker = VelocityTracker.obtain();
        MotionEvent raw = MotionEvent.obtain(e);
        raw.setLocation(e.getRawX(), e.getRawY());
        tracker.addMovement(raw);
        raw.recycle();
        float dx = e.getRawX() - downX, dy = e.getRawY() - downY;
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                start(e);
                sideways = false;
                break;
            case MotionEvent.ACTION_MOVE:
                if (Math.hypot(dx, dy) <= slop) break;
                if (onMoving != null) onMoving.accept(true);
                if (Math.abs(getTranslationX()) < 1 && Math.abs(getTranslationY()) < 1) sideways = Math.abs(dx) > Math.abs(dy);
                if (sideways) x.snap(rubber(dx, getWidth()) / density);
                else y.snap((dy < 0 ? dy : rubber(dy, getHeight())) / density);
                break;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                tracker.computeCurrentVelocity(1000);
                velocityX = tracker.getXVelocity();
                velocityY = tracker.getYVelocity();
                tracker.recycle();
                tracker = null;
                release(e.getActionMasked() == MotionEvent.ACTION_UP, dx, dy);
                break;
        }
        return true;
    }

    private void release(boolean up, float dx, float dy) {
        float flick = 700 * density;
        x.velocity(velocityX / density);
        y.velocity(velocityY / density);
        x.to(0, 0.8f, null);
        y.to(0, 0.8f, () -> moved());
        if (sideways) x.to(0, 0.8f, () -> moved());
        if (!up) return;
        if (sideways) {
            if (onNext == null || Math.abs(dx) < getWidth() * 0.3f && Math.abs(velocityX) < flick) return;
            performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK);
            (dx < 0 ? onNext : onPrevious).run();
        } else if (dy < -getHeight() * 0.4f || velocityY < -flick) {
            performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK);
            if (onDismiss != null) onDismiss.run();
        }
    }

    private void moved() {
        if (onMoving != null) onMoving.accept(false);
    }

    private static float rubber(float d, float size) {
        return d * size * 0.55f / (size + 0.55f * Math.abs(d));
    }

    @Override protected void onDetachedFromWindow() {
        height.cancel();
        x.cancel();
        y.cancel();
        super.onDetachedFromWindow();
    }
}
