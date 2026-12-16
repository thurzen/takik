package id.takik.app;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Point;
import android.graphics.Rect;
import android.hardware.display.DisplayManager;
import android.view.Display;
import android.view.DisplayCutout;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

final class Prefs {
    static final String W = "area_w", H = "area_h", X = "area_x", Y = "area_y";
    static final String VIBRATE = "vibrate", LOCKSCREEN = "lockscreen";

    private Prefs() {}

    static SharedPreferences of(Context c) {
        return c.getSharedPreferences("takik", Context.MODE_PRIVATE);
    }

    static String action(Context c, Gesture g) {
        return of(c).getString("g_" + g.key, g.defaultAction);
    }

    static void setAction(Context c, Gesture g, String action) {
        of(c).edit().putString("g_" + g.key, action).apply();
    }

    static final int MENU_MAX = 12;
    private static final String MENU = "menu_items";
    private static final String MENU_DEFAULT =
        "torch\nscreenshot\nrecord_audio\ncamera\nnotifications\nquick_settings\nvibrate_mode\nlock";

    static List<String> menu(Context c) {
        String s = of(c).getString(MENU, MENU_DEFAULT);
        return s.isEmpty() ? new ArrayList<>() : new ArrayList<>(Arrays.asList(s.split("\n")));
    }

    static void setMenu(Context c, List<String> items) {
        of(c).edit().putString(MENU, String.join("\n", items)).apply();
    }

    /** Ukuran area dalam dp; nilai yang belum diatur dihitung dari posisi kamera. */
    static int area(Context c, String key) {
        SharedPreferences p = of(c);
        if (p.contains(key)) return p.getInt(key, 0);
        float d = c.getResources().getDisplayMetrics().density;
        Rect cut = cutout(c);
        switch (key) {
            case W: return cut == null ? 96 : clamp(Math.round(cut.width() / d) + 32, 48, 240);
            case H: return cut == null ? 28 : clamp(Math.round(cut.bottom / d) + 6, 20, 80);
            default: return 0;
        }
    }

    /** Persegi sentuh dalam piksel layar. */
    static Rect touchRect(Context c) {
        float d = c.getResources().getDisplayMetrics().density;
        Rect cut = cutout(c);
        Point size = screen(c);
        int w = Math.round(area(c, W) * d), h = Math.round(area(c, H) * d);
        int center = cut == null ? size.x / 2 : cut.centerX();
        int left = clamp(center - w / 2 + Math.round(area(c, X) * d), 0, Math.max(0, size.x - w));
        int top = Math.round(area(c, Y) * d);
        return new Rect(left, top, left + w, top + h);
    }

    static Point screen(Context c) {
        Point p = new Point();
        display(c).getRealSize(p);
        return p;
    }

    static Rect cutout(Context c) {
        DisplayCutout dc = display(c).getCutout();
        if (dc == null) return null;
        Rect r = dc.getBoundingRectTop();
        return r.isEmpty() ? null : r;
    }

    private static Display display(Context c) {
        return c.getSystemService(DisplayManager.class).getDisplay(Display.DEFAULT_DISPLAY);
    }

    static int clamp(int v, int lo, int hi) {
        return Math.max(lo, Math.min(hi, v));
    }
}
