package id.takik.app;

import android.graphics.Bitmap;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.Matrix;
import android.graphics.ColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;

/**
 * Permukaan kaca: lapisan gelap, warna sampul lagu, dan kilau dari atas.
 * Blur di belakangnya dikerjakan Android; tanpa blur permukaannya hampir pekat supaya teks terbaca.
 */
final class GlassSurface extends Drawable {
    private static final int SOLID = 0xF5, FROSTED = 0xBF;
    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint sheen = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final float radius, density;
    private float frost;
    private final Paint tint = new Paint(Paint.FILTER_BITMAP_FLAG | Paint.ANTI_ALIAS_FLAG);
    private Bitmap art;
    private final Matrix fit = new Matrix();

    /** Warna sampul lagu di latar. Diperkecil jadi beberapa piksel lalu diregangkan, hasilnya buram. */
    void setArt(Bitmap b) {
        art = b == null ? null : Bitmap.createScaledBitmap(b, 6, 6, true);
        if (art != null) {
            tint.setShader(new BitmapShader(art, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP));
            tint.setAlpha(0x70);
        }
        invalidateSelf();
    }

    GlassSurface(float radius, float density) {
        this.radius = radius;
        this.density = density;
    }

    /** 0 pekat, 1 tembus sebagian. */
    void setFrost(float v) {
        frost = Math.max(0, Math.min(1, v));
        invalidateSelf();
    }

    @Override protected void onBoundsChange(Rect b) {
        sheen.setShader(new LinearGradient(0, b.top, 0, b.top + 90 * density,
            0x1CFFFFFF, 0x00FFFFFF, Shader.TileMode.CLAMP));
    }

    @Override public void draw(Canvas c) {
        Rect b = getBounds();
        fill.setColor(Math.round(SOLID + (FROSTED - SOLID) * frost) << 24);
        c.drawRoundRect(b.left, b.top, b.right, b.bottom, radius, radius, fill);
        if (art != null) {
            fit.setScale(b.width() / 6f, b.height() / 6f);
            fit.postTranslate(b.left, b.top);
            tint.getShader().setLocalMatrix(fit);
            c.drawRoundRect(b.left, b.top, b.right, b.bottom, radius, radius, tint);
        }
        c.drawRoundRect(b.left, b.top, b.right, b.bottom, radius, radius, sheen);
    }

    @Override public void setAlpha(int a) {}
    @Override public void setColorFilter(ColorFilter f) {}
    @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
}
