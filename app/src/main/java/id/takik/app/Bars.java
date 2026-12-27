package id.takik.app;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.view.View;

/** Empat batang yang bergerak selama musik diputar. Diam bila animasi sistem dimatikan. */
final class Bars extends View {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);

    private boolean still;

    void still(boolean v) {
        still = v;
        invalidate();
    }

    Bars(Context c) {
        super(c);
        paint.setColor(c.getColor(R.color.pill_accent));
        paint.setStrokeCap(Paint.Cap.ROUND);
    }

    @Override protected void onDraw(Canvas c) {
        float step = getWidth() / 4f, mid = getHeight() / 2f;
        boolean moving = !still && ValueAnimator.areAnimatorsEnabled();
        double t = moving ? System.nanoTime() / 1e9 : 0;
        paint.setStrokeWidth(step * 0.5f);
        for (int i = 0; i < 4; i++) {
            float h = mid * (0.25f + 0.55f * (float) Math.abs(Math.sin(t * (3.1 + i * 0.7) + i * 1.7)));
            c.drawLine(step * (i + 0.5f), mid - h, step * (i + 0.5f), mid + h, paint);
        }
        if (moving) postInvalidateDelayed(33);
    }
}
