package id.takik.app;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.view.MotionEvent;
import android.view.View;
import java.util.Locale;
import java.util.function.LongConsumer;
import java.util.function.LongSupplier;

/** Waktu berjalan, batang progres tebal, dan sisa waktu. Geser untuk melompat. */
final class SeekLine extends View {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final float density;
    private final long duration;
    private final LongSupplier clock;
    private final LongConsumer seek;
    private long dragged = -1;

    /** seek null bila aplikasi pemutarnya tidak mendukung lompat. */
    SeekLine(Context c, long duration, LongSupplier clock, LongConsumer seek) {
        super(c);
        this.duration = duration;
        this.clock = clock;
        this.seek = seek;
        density = c.getResources().getDisplayMetrics().density;
        paint.setTextSize(11 * density);
        paint.setFontFeatureSettings("tnum");
        setContentDescription("Posisi lagu");
    }

    private static String time(long ms) {
        long s = ms / 1000;
        return String.format(Locale.US, "%d:%02d", s / 60, s % 60);
    }

    @Override protected void onDraw(Canvas c) {
        long at = Math.max(0, Math.min(duration, dragged >= 0 ? dragged : clock.getAsLong()));
        float side = 40 * density, mid = getHeight() / 2f, half = 3 * density;
        float from = side, to = getWidth() - side;
        paint.setColor(0xB3FFFFFF);
        paint.setTextAlign(Paint.Align.LEFT);
        c.drawText(time(at), 0, mid + 4 * density, paint);
        paint.setTextAlign(Paint.Align.RIGHT);
        c.drawText("-" + time(duration - at), getWidth(), mid + 4 * density, paint);
        paint.setColor(0x38FFFFFF);
        c.drawRoundRect(from, mid - half, to, mid + half, half, half, paint);
        paint.setColor(0xFFFFFFFF);
        c.drawRoundRect(from, mid - half, from + (to - from) * at / duration, mid + half, half, half, paint);
        postInvalidateDelayed(250);
    }

    @Override public boolean onTouchEvent(MotionEvent e) {
        if (seek == null) return false;
        float side = 40 * density;
        float part = Math.max(0, Math.min(1, (e.getX() - side) / Math.max(1, getWidth() - 2 * side)));
        if (e.getActionMasked() == MotionEvent.ACTION_DOWN) getParent().requestDisallowInterceptTouchEvent(true);
        dragged = Math.round(part * (double) duration);
        if (e.getActionMasked() == MotionEvent.ACTION_UP) seek.accept(dragged);
        if (e.getActionMasked() == MotionEvent.ACTION_UP || e.getActionMasked() == MotionEvent.ACTION_CANCEL) dragged = -1;
        invalidate();
        return true;
    }
}
