package id.takik.app;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;

/** Area sentuh transparan. Garis tepinya hanya terlihat saat layar pengaturan terbuka. */
final class NotchView extends View {
    interface Listener {
        boolean isUsed(Gesture g);
        void onGesture(Gesture g);
    }

    private static final int TAKEOVER_DELAY_MS = 400;

    private final Listener listener;
    private final Paint outline = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final float density, slop, swipe;
    private float downX, downY;
    private boolean consumed, moved, waitingSecond, secondTap, editing;

    private final Runnable longPress = () -> {
        consumed = true;
        fire(Gesture.LONG);
    };
    private final Runnable singleTap = () -> {
        waitingSecond = false;
        fire(Gesture.TAP);
    };

    private final Runnable takenOverSwipe = () -> fire(Gesture.DOWN);

    NotchView(Context c, Listener l) {
        super(c);
        listener = l;
        density = getResources().getDisplayMetrics().density;
        slop = ViewConfiguration.get(c).getScaledTouchSlop();
        swipe = 32 * density;
        outline.setStyle(Paint.Style.STROKE);
        outline.setStrokeWidth(2 * density);
        // Pintasan tersembunyi; pembaca layar tidak perlu berhenti di sini.
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
    }

    void setEditing(boolean on) {
        editing = on;
        outline.setColor(getContext().getColor(R.color.accent));
        invalidate();
    }

    @Override protected void onDraw(Canvas canvas) {
        if (!editing) return;
        float i = density, r = 12 * density;
        canvas.drawRoundRect(i, i, getWidth() - i, getHeight() - i, r, r, outline);
    }

    @Override public boolean onTouchEvent(MotionEvent e) {
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                downX = e.getRawX();
                downY = e.getRawY();
                consumed = moved = false;
                secondTap = waitingSecond;
                waitingSecond = false;
                removeCallbacks(singleTap);
                postDelayed(longPress, ViewConfiguration.getLongPressTimeout());
                return true;
            case MotionEvent.ACTION_MOVE:
                if (consumed) return true;
                float dx = e.getRawX() - downX, dy = e.getRawY() - downY;
                if (!moved && Math.hypot(dx, dy) > slop) {
                    moved = true;
                    removeCallbacks(longPress);
                }
                return true;
            case MotionEvent.ACTION_UP:
                removeCallbacks(longPress);
                if (consumed) return true;
                // Geseran cepat bisa berakhir tanpa satu pun ACTION_MOVE, jadi jaraknya dihitung lagi di sini.
                float totalX = e.getRawX() - downX, totalY = e.getRawY() - downY;
                if (moved || Math.hypot(totalX, totalY) > slop) {
                    swipe(totalX, totalY);
                } else if (secondTap) {
                    fire(Gesture.DOUBLE);
                } else if (listener.isUsed(Gesture.DOUBLE)) {
                    waitingSecond = true;
                    postDelayed(singleTap, ViewConfiguration.getDoubleTapTimeout());
                } else {
                    fire(Gesture.TAP);
                }
                return true;
            case MotionEvent.ACTION_CANCEL:
                // Sistem mengambil alih sentuhan yang turun dari tepi atas setelah beberapa piksel,
                // jadi gerak turun sekecil apa pun di sini berarti geser ke bawah. Ditunda karena
                // panel notifikasi langsung tertutup lagi selama jari masih menempel.
                boolean down = !consumed
                    && e.getRawY() - downY > Math.abs(e.getRawX() - downX);
                cancelPending();
                if (down) postDelayed(takenOverSwipe, TAKEOVER_DELAY_MS);
                return true;
            default:
                return true;
        }
    }

    /** Dinilai saat jari diangkat, dari jarak total gerakan. */
    private void swipe(float dx, float dy) {
        // Ruang di atas kamera sempit, jadi geser ke atas cukup setengah jarak.
        if (-dy > Math.abs(dx)) {
            if (-dy >= swipe / 2) fire(Gesture.UP);
            return;
        }
        if (Math.max(Math.abs(dx), dy) < swipe) return;
        fire(Math.abs(dx) > Math.abs(dy) ? (dx < 0 ? Gesture.LEFT : Gesture.RIGHT) : Gesture.DOWN);
    }

    private void cancelPending() {
        removeCallbacks(longPress);
        removeCallbacks(singleTap);
        removeCallbacks(takenOverSwipe);
        waitingSecond = false;
        consumed = true;
    }

    @Override protected void onDetachedFromWindow() {
        cancelPending();
        super.onDetachedFromWindow();
    }

    private void fire(Gesture g) {
        listener.onGesture(g);
    }
}
