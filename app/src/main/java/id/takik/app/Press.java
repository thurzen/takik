package id.takik.app;

import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;

/** Mengecil saat disentuh, kembali dengan pegas. */
final class Press {
    private Press() {}

    static void on(View view) {
        Spring s = new Spring(1, v -> {
            view.setScaleX(v);
            view.setScaleY(v);
        });
        view.setOnTouchListener((v, e) -> {
            int a = e.getActionMasked();
            if (a == MotionEvent.ACTION_DOWN) {
                v.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
                s.to(0.94f, 1f, null);
            } else if (a == MotionEvent.ACTION_UP || a == MotionEvent.ACTION_CANCEL) {
                s.to(1f, 0.7f, null);
            }
            return false;
        });
    }
}
