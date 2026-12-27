package id.takik.app;

import android.accessibilityservice.AccessibilityService;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.res.ColorStateList;
import android.graphics.PixelFormat;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.util.List;
import java.util.function.Consumer;

/** Panel pintasan di bawah kamera. Tertutup saat pintasan dipilih, area luar disentuh, atau tombol kembali ditekan. */
final class MenuPanel {
    private static final int COLUMNS = 4, MATCH = LinearLayout.LayoutParams.MATCH_PARENT,
        WRAP = LinearLayout.LayoutParams.WRAP_CONTENT;
    /** Jeda supaya panel sudah hilang dari layar sebelum screenshot diambil. */
    private static final int SCREENSHOT_DELAY_MS = 250;

    private final AccessibilityService service;
    private final WindowManager wm;
    private final Consumer<String> runner;
    private FrameLayout window;
    private LinearLayout panel;
    private boolean closing;
    private Spring spring;

    private final BroadcastReceiver closer = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent i) {
            dismiss();
        }
    };

    MenuPanel(AccessibilityService service, WindowManager wm, Consumer<String> runner) {
        this.service = service;
        this.wm = wm;
        this.runner = runner;
    }

    /** Buka menu, atau tutup bila sedang terbuka. */
    void toggle() {
        if (window != null) {
            close(null);
            return;
        }
        window = new FrameLayout(service) {
            @Override public boolean dispatchKeyEvent(KeyEvent e) {
                if (e.getKeyCode() != KeyEvent.KEYCODE_BACK) return super.dispatchKeyEvent(e);
                if (e.getAction() == KeyEvent.ACTION_UP) close(null);
                return true;
            }
        };
        window.setOnClickListener(v -> close(null));
        window.setContentDescription("Tutup menu");
        panel = buildPanel();
        int screen = Prefs.screen(service).x;
        FrameLayout.LayoutParams at = new FrameLayout.LayoutParams(
            Math.min(screen - dp(24), dp(380)), WRAP, Gravity.TOP | Gravity.CENTER_HORIZONTAL);
        at.topMargin = Prefs.touchRect(service).bottom + dp(8);
        window.addView(panel, at);

        WindowManager.LayoutParams lp = new WindowManager.LayoutParams(MATCH, MATCH,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT);
        lp.setTitle("Takik menu");
        lp.layoutInDisplayCutoutMode = Build.VERSION.SDK_INT >= 30
            ? WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
            : WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
        if (Build.VERSION.SDK_INT >= 30) lp.setFitInsetsTypes(0);
        wm.addView(window, lp);

        IntentFilter f = new IntentFilter(Intent.ACTION_SCREEN_OFF);
        f.addAction(Intent.ACTION_CLOSE_SYSTEM_DIALOGS);
        if (Build.VERSION.SDK_INT >= 33) service.registerReceiver(closer, f, Context.RECEIVER_NOT_EXPORTED);
        else service.registerReceiver(closer, f);

        View target = panel;
        spring = new Spring(0, v -> {
            target.setPivotX(target.getWidth() / 2f);
            target.setPivotY(0);
            target.setScaleX(0.85f + 0.15f * v);
            target.setScaleY(0.85f + 0.15f * v);
            target.setAlpha(Math.max(0, Math.min(1, v)));
        });
        panel.setAlpha(0);
        spring.to(1, 0.78f, null);
    }

    /** Tutup dengan animasi, lalu jalankan aksi bila ada. */
    private void close(String action) {
        if (window == null || closing) return;
        closing = true;
        spring.to(0, 1f, () -> {
            dismiss();
            if (action == null) return;
            if ("screenshot".equals(action)) {
                new Handler(Looper.getMainLooper()).postDelayed(() -> runner.accept(action), SCREENSHOT_DELAY_MS);
            } else {
                runner.accept(action);
            }
        });
    }

    /** Tutup seketika tanpa menjalankan aksi. */
    void dismiss() {
        if (window == null) return;
        FrameLayout old = window;
        window = null;
        closing = false;
        spring.cancel();
        service.unregisterReceiver(closer);
        wm.removeViewImmediate(old);
    }

    private LinearLayout buildPanel() {
        LinearLayout p = new LinearLayout(service);
        p.setOrientation(LinearLayout.VERTICAL);
        p.setPadding(dp(8), dp(8), dp(8), dp(8));
        p.setClickable(true); // sentuhan di sela ikon tidak menutup menu
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(service.getColor(R.color.surface));
        bg.setCornerRadius(dp(20));
        bg.setStroke(dp(1), service.getColor(R.color.line));
        p.setBackground(bg);

        List<String> items = Prefs.menu(service);
        if (items.isEmpty()) {
            TextView t = label("Menu masih kosong. Tambahkan pintasan di aplikasi Takik.", 15);
            t.setPadding(dp(12), dp(16), dp(12), dp(16));
            p.addView(t);
            return p;
        }
        LinearLayout row = null;
        int cells = (items.size() + COLUMNS - 1) / COLUMNS * COLUMNS;
        for (int i = 0; i < cells; i++) {
            if (i % COLUMNS == 0) {
                row = new LinearLayout(service);
                p.addView(row);
            }
            boolean filled = i < items.size();
            // Pengisi kolom kosong bertinggi 0; dengan WRAP_CONTENT, View polos memenuhi layar.
            row.addView(filled ? cell(items.get(i)) : new View(service),
                new LinearLayout.LayoutParams(0, filled ? WRAP : 0, 1));
        }
        return p;
    }

    private View cell(String action) {
        LinearLayout c = new LinearLayout(service);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setGravity(Gravity.CENTER_HORIZONTAL);
        c.setPadding(dp(4), dp(12), dp(4), dp(10));
        c.setMinimumHeight(dp(84));
        GradientDrawable mask = new GradientDrawable();
        mask.setColor(0xFFFFFFFF);
        mask.setCornerRadius(dp(14));
        c.setBackground(new RippleDrawable(
            ColorStateList.valueOf(service.getColor(R.color.muted) & 0x00FFFFFF | 0x33000000), null, mask));
        ImageView icon = new ImageView(service);
        icon.setImageDrawable(Actions.icon(service, action));
        c.addView(icon, new LinearLayout.LayoutParams(dp(32), dp(32)));
        TextView t = label(Actions.shortLabel(service, action), 12);
        t.setGravity(Gravity.CENTER_HORIZONTAL);
        t.setMaxLines(2);
        t.setEllipsize(TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(MATCH, WRAP);
        tp.topMargin = dp(6);
        c.addView(t, tp);
        Press.on(c);
        c.setOnClickListener(v -> close(action));
        return c;
    }

    private TextView label(String s, int sp) {
        TextView t = new TextView(service);
        t.setText(s);
        t.setTextSize(sp);
        t.setTextColor(service.getColor(R.color.text));
        return t;
    }

    private int dp(int v) {
        return Math.round(v * service.getResources().getDisplayMetrics().density);
    }
}
