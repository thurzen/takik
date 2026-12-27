package id.takik.app;

import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.drawable.Drawable;

/** Ikon pemutar yang digambar sendiri, bersudut tumpul. */
final class Glyph extends Drawable {
    static final int PLAY = 0, PAUSE = 1, PREVIOUS = 2, NEXT = 3, BOLT = 4;
    private final int kind, size;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);

    Glyph(int kind, int size) {
        this.kind = kind;
        this.size = size;
        paint.setColor(0xFFFFFFFF);
        paint.setStyle(Paint.Style.FILL_AND_STROKE);
        paint.setStrokeJoin(Paint.Join.ROUND);
        paint.setStrokeWidth(size * 0.08f);
    }

    @Override public void draw(Canvas c) {
        c.save();
        c.translate(getBounds().exactCenterX() - size / 2f, getBounds().exactCenterY() - size / 2f);
        c.scale(size, size);
        float stroke = paint.getStrokeWidth();
        paint.setStrokeWidth(0.08f);
        if (kind == BOLT) {
            Path p = new Path();
            p.moveTo(0.56f, 0.06f);
            p.lineTo(0.18f, 0.58f);
            p.lineTo(0.46f, 0.58f);
            p.lineTo(0.42f, 0.94f);
            p.lineTo(0.82f, 0.40f);
            p.lineTo(0.52f, 0.40f);
            p.close();
            c.drawPath(p, paint);
        } else if (kind == PAUSE) {
            c.drawRect(0.22f, 0.16f, 0.38f, 0.84f, paint);
            c.drawRect(0.62f, 0.16f, 0.78f, 0.84f, paint);
        } else if (kind == PLAY) {
            triangle(c, 0.22f, 0.86f);
        } else {
            if (kind == PREVIOUS) c.scale(-1, 1, 0.5f, 0.5f);
            triangle(c, 0.04f, 0.50f);
            triangle(c, 0.50f, 0.96f);
        }
        paint.setStrokeWidth(stroke);
        c.restore();
    }

    private void triangle(Canvas c, float from, float to) {
        Path p = new Path();
        p.moveTo(from, 0.18f);
        p.lineTo(to, 0.5f);
        p.lineTo(from, 0.82f);
        p.close();
        c.drawPath(p, paint);
    }

    @Override public void setAlpha(int a) { paint.setAlpha(a); }
    @Override public void setColorFilter(ColorFilter f) { paint.setColorFilter(f); }
    @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
}
