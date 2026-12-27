package id.takik.app;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.text.TextPaint;
import android.text.TextUtils;
import android.view.MotionEvent;
import android.view.View;
import java.util.List;
import java.util.function.LongConsumer;
import java.util.function.LongSupplier;

/** Lirik berjalan: baris aktif membesar dan daftar bergulir dengan pegas. Ketuk baris untuk melompat. */
final class LyricsView extends View {
    private final TextPaint paint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final float density;
    private final Spring scroll;
    private List<Lyrics.Line> lines;
    private String message = "Mencari lirik…";
    private float position, downY;
    private int current = -1;
    private LongSupplier clock;

    LyricsView(Context c, LongSupplier clock, LongConsumer seek) {
        super(c);
        this.clock = clock;
        density = c.getResources().getDisplayMetrics().density;
        paint.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        paint.setColor(0xFFFFFFFF);
        scroll = new Spring(0, v -> {
            position = v;
            invalidate();
        });
        setOnTouchListener((v, e) -> {
            if (e.getActionMasked() == MotionEvent.ACTION_DOWN) downY = e.getY();
            return false;
        });
        setOnClickListener(v -> {
            if (lines == null) return;
            int i = Math.round(position + (downY - getHeight() / 2f) / (40 * density));
            if (i >= 0 && i < lines.size()) seek.accept(lines.get(i).at);
        });
    }

    void show(List<Lyrics.Line> found, String otherwise) {
        lines = found.isEmpty() ? null : found;
        message = otherwise;
        current = -1;
        invalidate();
    }

    @Override protected void onDraw(Canvas c) {
        float mid = getHeight() / 2f, step = 40 * density;
        if (lines == null) {
            paint.setTextSize(15 * density);
            paint.setAlpha(170);
            c.drawText(message, 0, mid, paint);
            return;
        }
        long now = clock.getAsLong();
        int i = -1;
        while (i + 1 < lines.size() && lines.get(i + 1).at <= now + 150) i++;
        if (i != current) {
            current = i;
            scroll.to(Math.max(0, i), 0.72f, null);
        }
        for (int n = 0; n < lines.size(); n++) {
            float y = mid + (n - position) * step;
            if (y < -step || y > getHeight() + step) continue;
            float near = Math.max(0, 1 - Math.abs(n - position));
            paint.setTextSize((16 + 3 * near) * density);
            float edge = Math.max(0, 1 - Math.abs(y - mid) / (mid + 8 * density));
            paint.setAlpha(Math.round(255 * Math.min(1, (0.45f + 0.55f * near) * (0.35f + edge))));
            CharSequence s = TextUtils.ellipsize(lines.get(n).text, paint, getWidth(), TextUtils.TruncateAt.END);
            c.drawText(s, 0, s.length(), 0, y + 6 * density, paint);
        }
        postInvalidateDelayed(120);
    }

    @Override protected void onDetachedFromWindow() {
        scroll.cancel();
        super.onDetachedFromWindow();
    }
}
