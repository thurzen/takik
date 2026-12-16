package id.takik.app;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.Switch;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

public final class MainActivity extends Activity implements NotchService.Monitor {
    private static final int MATCH = ViewGroup.LayoutParams.MATCH_PARENT;
    private static final int WRAP = ViewGroup.LayoutParams.WRAP_CONTENT;

    private final Map<Gesture, TextView> values = new EnumMap<>(Gesture.class);
    private LinearLayout root, setup, areaBox;
    private TextView status;
    private Button off;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        ScrollView scroll = new ScrollView(this);
        root = column();
        root.setPadding(dp(20), dp(28), dp(20), dp(40));
        scroll.addView(root);
        setContentView(scroll);

        root.addView(text("Takik", 30, R.color.text, true));
        status = text("", 16, R.color.muted, false);
        status.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        // Dua baris dipesan supaya daftar di bawahnya tidak bergeser saat gestur dicoba.
        status.setMinLines(2);
        root.addView(status, margins(0, 4, 0, 12));

        buildSetup();
        buildGestures();
        buildArea();
        buildOptions();
    }

    private void buildSetup() {
        setup = column();
        setup.setBackground(card());
        setup.setPadding(dp(18), dp(18), dp(18), dp(10));
        setup.addView(text("Takik memakai izin Aksesibilitas untuk menangkap sentuhan di sekitar kamera dan menjalankan aksi sistem. "
            + "Isi layar tidak dibaca, dan aplikasi ini tidak punya izin internet.", 15, R.color.text, false));
        Button open = button("Buka pengaturan Aksesibilitas", true);
        open.setOnClickListener(v -> startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)));
        setup.addView(open, margins(0, 14, 0, 0));
        if (Build.VERSION.SDK_INT >= 33) {
            setup.addView(text("Tertulis “Setelan terbatas”? Buka info aplikasi, ketuk menu titik tiga di kanan atas, "
                + "lalu pilih “Izinkan setelan terbatas”.", 14, R.color.muted, false), margins(0, 14, 0, 0));
            Button info = button("Buka info aplikasi", false);
            info.setOnClickListener(v -> startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.fromParts("package", getPackageName(), null))));
            setup.addView(info);
        }
        root.addView(setup, margins(0, 0, 0, 8));
    }

    private void buildGestures() {
        root.addView(heading("Gestur"));
        LinearLayout box = column();
        box.setBackground(card());
        box.setClipToOutline(true);
        for (Gesture g : Gesture.values()) {
            LinearLayout row = column();
            row.setPadding(dp(18), dp(12), dp(18), dp(12));
            row.setMinimumHeight(dp(64));
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setBackground(ripple(null));
            row.addView(text(g.label, 16, R.color.text, false));
            TextView value = text("", 15, R.color.accent, false);
            values.put(g, value);
            row.addView(value);
            row.setOnClickListener(v -> pickAction(g));
            if (g.ordinal() > 0) box.addView(divider());
            box.addView(row);
        }
        root.addView(box);
        root.addView(text("Ketuk sekali merespons sedikit lebih lambat selama ketuk dua kali dipakai, karena Takik menunggu ketukan kedua.",
            14, R.color.muted, false), margins(0, 10, 0, 0));
    }

    private void buildArea() {
        root.addView(heading("Area sentuh"));
        root.addView(text("Garis di sekitar kamera menandai area yang aktif. Garis ini hilang saat kamu keluar dari Takik.",
            15, R.color.muted, false), margins(0, 0, 0, 10));
        areaBox = column();
        areaBox.setBackground(card());
        areaBox.setPadding(dp(18), dp(14), dp(18), dp(6));
        root.addView(areaBox);
        fillArea();
    }

    private void fillArea() {
        areaBox.removeAllViews();
        slider("Lebar", Prefs.W, 48, 240);
        slider("Tinggi", Prefs.H, 20, 80);
        slider("Geser kiri/kanan", Prefs.X, -160, 160);
        slider("Geser ke bawah", Prefs.Y, 0, 60);
        Button reset = button("Sesuaikan otomatis dengan kamera", false);
        reset.setOnClickListener(v -> {
            Prefs.of(this).edit().remove(Prefs.W).remove(Prefs.H).remove(Prefs.X).remove(Prefs.Y).apply();
            fillArea();
            refreshService();
        });
        areaBox.addView(reset);
    }

    private void slider(String name, String key, int min, int max) {
        TextView label = text("", 15, R.color.text, false);
        SeekBar bar = new SeekBar(this);
        bar.setMin(min);
        bar.setMax(max);
        bar.setProgress(Prefs.area(this, key));
        bar.setContentDescription(name);
        label.setText(name + ": " + bar.getProgress() + " dp");
        bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar s, int v, boolean user) {
                label.setText(name + ": " + v + " dp");
                if (!user) return;
                Prefs.of(MainActivity.this).edit().putInt(key, v).apply();
                refreshService();
            }
            @Override public void onStartTrackingTouch(SeekBar s) {}
            @Override public void onStopTrackingTouch(SeekBar s) {}
        });
        areaBox.addView(label);
        areaBox.addView(bar, new LinearLayout.LayoutParams(MATCH, dp(48)));
    }

    private void buildOptions() {
        root.addView(heading("Lainnya"));
        LinearLayout box = column();
        box.setBackground(card());
        box.setClipToOutline(true);
        box.addView(toggle("Getar saat gestur dikenali", Prefs.VIBRATE, true));
        box.addView(divider());
        box.addView(toggle("Aktif di layar kunci", Prefs.LOCKSCREEN, false));
        root.addView(box);
        root.addView(text("Takik berhenti sendiri setelah beberapa waktu? Atur baterai Takik ke “Tanpa batasan” di info aplikasi. "
            + "Di Xiaomi/Poco nyalakan juga Mulai otomatis. Area sentuh tidak aktif saat layar mendatar.",
            14, R.color.muted, false), margins(0, 10, 0, 8));
        off = button("Matikan Takik", false);
        off.setOnClickListener(v -> {
            if (NotchService.instance != null) NotchService.instance.disableSelf();
        });
        root.addView(off);
    }

    private View toggle(String label, String key, boolean def) {
        Switch s = new Switch(this);
        s.setText(label);
        s.setTextSize(16);
        s.setTextColor(getColor(R.color.text));
        s.setPadding(dp(18), 0, dp(18), 0);
        s.setMinHeight(dp(60));
        s.setBackground(ripple(null));
        s.setChecked(Prefs.of(this).getBoolean(key, def));
        s.setOnCheckedChangeListener((v, on) -> Prefs.of(this).edit().putBoolean(key, on).apply());
        return s;
    }

    private void pickAction(Gesture g) {
        String now = Prefs.action(this, g);
        String[] labels = new String[Actions.ALL.length];
        int checked = 0;
        for (int i = 0; i < labels.length; i++) {
            String id = Actions.ALL[i][0];
            labels[i] = Actions.ALL[i][1];
            if (id.equals(now) || id.equals(Actions.APP) && now.startsWith(Actions.APP)) checked = i;
        }
        new AlertDialog.Builder(this).setTitle(g.label)
            .setSingleChoiceItems(labels, checked, (d, i) -> {
                d.dismiss();
                if (Actions.ALL[i][0].equals(Actions.APP)) pickApp(g);
                else save(g, Actions.ALL[i][0]);
            })
            .setNegativeButton("Batal", null).show();
    }

    private void pickApp(Gesture g) {
        new Thread(() -> {
            PackageManager pm = getPackageManager();
            List<String[]> apps = new ArrayList<>();
            for (ResolveInfo r : pm.queryIntentActivities(
                    new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)) {
                apps.add(new String[] {r.loadLabel(pm).toString(),
                    Actions.APP + r.activityInfo.packageName + "/" + r.activityInfo.name});
            }
            apps.sort((a, b) -> a[0].compareToIgnoreCase(b[0]));
            String[] labels = new String[apps.size()];
            for (int i = 0; i < labels.length; i++) labels[i] = apps.get(i)[0];
            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()) return;
                new AlertDialog.Builder(this).setTitle("Pilih aplikasi")
                    .setItems(labels, (d, i) -> save(g, apps.get(i)[1]))
                    .setNegativeButton("Batal", null).show();
            });
        }).start();
    }

    private void save(Gesture g, String action) {
        Prefs.setAction(this, g, action);
        updateValues();
    }

    private void updateValues() {
        for (Gesture g : Gesture.values()) {
            String a = Prefs.action(this, g);
            TextView v = values.get(g);
            v.setText(Actions.label(this, a));
            v.setTextColor(getColor("none".equals(a) ? R.color.muted : R.color.accent));
        }
    }

    @Override protected void onResume() {
        super.onResume();
        NotchService.monitor = this;
        updateValues();
        onServiceChanged();
    }

    @Override protected void onPause() {
        NotchService.monitor = null;
        refreshService();
        super.onPause();
    }

    private void refreshService() {
        if (NotchService.instance != null) NotchService.instance.refresh();
    }

    @Override public void onServiceChanged() {
        boolean on = NotchService.instance != null;
        status.setText(on ? "Aktif. Coba gestur di sekitar kamera." : "Belum aktif. Nyalakan layanan Takik dulu.");
        setup.setVisibility(on ? View.GONE : View.VISIBLE);
        off.setVisibility(on ? View.VISIBLE : View.GONE);
        refreshService();
    }

    @Override public void onGesture(Gesture g) {
        status.setText("Terdeteksi: " + g.label + "\nAksi: " + Actions.label(this, Prefs.action(this, g)));
    }

    private LinearLayout column() {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        return l;
    }

    private TextView text(String s, int sp, int color, boolean bold) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(sp);
        t.setTextColor(getColor(color));
        t.setLineSpacing(0, 1.15f);
        if (bold) t.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        return t;
    }

    private TextView heading(String s) {
        TextView t = text(s, 20, R.color.text, true);
        t.setAccessibilityHeading(true);
        t.setLayoutParams(margins(0, 28, 0, 10));
        return t;
    }

    private Button button(String s, boolean primary) {
        Button b = new Button(this, null, 0);
        b.setText(s);
        b.setAllCaps(false);
        b.setTextSize(16);
        b.setGravity(primary ? Gravity.CENTER : Gravity.CENTER_VERTICAL);
        b.setMinHeight(dp(48));
        b.setClickable(true);
        b.setFocusable(true);
        b.setTextColor(getColor(primary ? R.color.on_accent : R.color.accent));
        b.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        if (primary) {
            GradientDrawable d = new GradientDrawable();
            d.setColor(getColor(R.color.accent));
            d.setCornerRadius(dp(12));
            b.setBackground(ripple(d));
        } else {
            b.setBackground(ripple(null));
        }
        return b;
    }

    private RippleDrawable ripple(GradientDrawable content) {
        ColorStateList c = ColorStateList.valueOf(getColor(R.color.muted) & 0x00FFFFFF | 0x33000000);
        GradientDrawable mask = new GradientDrawable();
        mask.setColor(0xFFFFFFFF);
        if (content != null) mask.setCornerRadius(dp(12));
        return new RippleDrawable(c, content, mask);
    }

    private GradientDrawable card() {
        GradientDrawable d = new GradientDrawable();
        d.setColor(getColor(R.color.surface));
        d.setCornerRadius(dp(16));
        return d;
    }

    private View divider() {
        View v = new View(this);
        v.setBackgroundColor(getColor(R.color.line));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(MATCH, dp(1));
        lp.setMarginStart(dp(18));
        v.setLayoutParams(lp);
        return v;
    }

    private LinearLayout.LayoutParams margins(int l, int t, int r, int b) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(MATCH, WRAP);
        lp.setMargins(dp(l), dp(t), dp(r), dp(b));
        return lp;
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }
}
