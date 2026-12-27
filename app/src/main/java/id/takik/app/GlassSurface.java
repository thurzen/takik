package id.takik.app;

import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;

/**
 * Permukaan kaca: lapisan gelap, kilau dari atas, dan garis tepi yang terang di atas-bawah.
 * Blur di belakangnya dikerjakan Android; tanpa blur permukaannya hampir pekat supaya teks terbaca.
 */
final class GlassSurface extends Drawable {
    private static final int SOLID = 0xF5, FROSTED = 0xBF;
    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint sheen = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint rim = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final float radius, density;
    private float frost;

    GlassSurface(float radius, float density) {
        this.radius = radius;
        this.density = density;
        rim.setStyle(Paint.Style.STROKE);
        rim.setStrokeWidth(density);
    }

    /** 0 pekat, 1 tembus sebagian. */
    void setFrost(float v) {
        frost = Math.max(0, Math.min(1, v));
        invalidateSelf();
    }

    @Override protected void onBoundsChange(Rect b) {
        sheen.setShader(new LinearGradient(0, b.top, 0, b.top + 90 * density,
            0x1CFFFFFF, 0x00FFFFFF, Shader.TileMode.CLAMP));
        rim.setShader(new LinearGradient(0, b.top, 0, b.bottom,
            new int[] {0x70FFFFFF, 0x14FFFFFF, 0x3CFFFFFF}, null, Shader.TileMode.CLAMP));
    }

    @Override public void draw(Canvas c) {
        Rect b = getBounds();
        fill.setColor(Math.round(SOLID + (FROSTED - SOLID) * frost) << 24);
        c.drawRoundRect(b.left, b.top, b.right, b.bottom, radius, radius, fill);
        c.drawRoundRect(b.left, b.top, b.right, b.bottom, radius, radius, sheen);
        float i = density / 2;
        c.drawRoundRect(b.left + i, b.top + i, b.right - i, b.bottom - i, radius - i, radius - i, rim);
    }

    @Override public void setAlpha(int a) {}
    @Override public void setColorFilter(ColorFilter f) {}
    @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
}
