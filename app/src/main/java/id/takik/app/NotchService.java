package id.takik.app;

import android.accessibilityservice.AccessibilityService;
import android.app.KeyguardManager;
import android.content.Intent;
import android.content.res.Configuration;
import android.graphics.PixelFormat;
import android.graphics.Point;
import android.graphics.Rect;
import android.os.Build;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.view.Gravity;
import android.view.WindowManager;
import android.view.accessibility.AccessibilityEvent;

public final class NotchService extends AccessibilityService implements NotchView.Listener {
    /** Satu proses dengan MainActivity, semua akses dari thread utama. */
    static NotchService instance;
    static Monitor monitor;

    interface Monitor {
        void onServiceChanged();
        void onGesture(Gesture g);
    }

    private WindowManager wm;
    private NotchView view;
    private Actions actions;
    private MenuPanel menu;
    private Island island;

    Island island() {
        return island;
    }

    void run(String action) {
        actions.run(action);
    }

    @Override protected void onServiceConnected() {
        release();
        instance = this;
        wm = getSystemService(WindowManager.class);
        actions = new Actions(this);
        menu = new MenuPanel(this, wm, a -> {
            if (Actions.GLANCE.equals(a)) island.showGlance();
            else actions.run(a);
        });
        refresh();
        island = new Island(this, wm);
        if (monitor != null) monitor.onServiceChanged();
    }

    /** Pasang, pindahkan, atau lepas area sentuh sesuai pengaturan dan orientasi layar. */
    void refresh() {
        Point size = Prefs.screen(this);
        if (size.x > size.y) {
            removeView();
            return;
        }
        Rect r = Prefs.touchRect(this);
        WindowManager.LayoutParams lp = new WindowManager.LayoutParams(
            r.width(), r.height(), r.left, r.top,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                | WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL
                | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
                | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT);
        lp.gravity = Gravity.TOP | Gravity.LEFT;
        lp.setTitle("Takik");
        lp.layoutInDisplayCutoutMode = Build.VERSION.SDK_INT >= 30
            ? WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
            : WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
        if (Build.VERSION.SDK_INT >= 30) lp.setFitInsetsTypes(0);
        if (view == null) {
            view = new NotchView(this, this);
            wm.addView(view, lp);
        } else {
            wm.updateViewLayout(view, lp);
        }
        view.setEditing(monitor != null);
    }

    @Override public boolean isUsed(Gesture g) {
        if (g == Gesture.TAP && island != null && island.hasSmall()) return true;
        return !"none".equals(Prefs.action(this, g));
    }

    @Override public void onGesture(Gesture g) {
        if (monitor != null) monitor.onGesture(g);
        if (!isUsed(g)) return;
        boolean locked = getSystemService(KeyguardManager.class).isKeyguardLocked();
        if (locked && !Prefs.of(this).getBoolean(Prefs.LOCKSCREEN, false)) return;
        if (Prefs.of(this).getBoolean(Prefs.VIBRATE, true)) {
            getSystemService(Vibrator.class)
                .vibrate(VibrationEffect.createPredefined(VibrationEffect.EFFECT_CLICK));
        }
        String action = Prefs.action(this, g);
        if (g == Gesture.TAP && island.hasSmall()) island.expand();
        else if (Actions.MENU.equals(action)) menu.toggle();
        else if (Actions.GLANCE.equals(action)) island.showGlance();
        else actions.run(action);
    }

    void showMenu() {
        menu.toggle();
    }

    @Override public void onConfigurationChanged(Configuration c) {
        super.onConfigurationChanged(c);
        if (instance != this) return;
        menu.dismiss();
        refresh();
        if (island != null) {
            island.close();
            island.refresh();
        }
    }

    private void removeView() {
        if (view != null) wm.removeView(view);
        view = null;
    }

    private void release() {
        if (menu != null) menu.dismiss();
        menu = null;
        if (island != null) island.release();
        island = null;
        removeView();
        if (actions != null) actions.release();
        actions = null;
        if (instance == this) instance = null;
    }

    @Override public boolean onUnbind(Intent i) {
        release();
        if (monitor != null) monitor.onServiceChanged();
        return super.onUnbind(i);
    }

    @Override public void onDestroy() {
        release();
        super.onDestroy();
    }

    @Override public void onAccessibilityEvent(AccessibilityEvent e) {}
    @Override public void onInterrupt() {}
}
