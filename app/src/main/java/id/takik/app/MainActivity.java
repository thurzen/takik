package id.takik.app;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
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
import java.util.Collections;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

public final class MainActivity extends Activity implements NotchService.Monitor {
    private static final int MATCH = ViewGroup.LayoutParams.MATCH_PARENT;
    private static final int WRAP = ViewGroup.LayoutParams.WRAP_CONTENT;

    private final Map<Gesture, TextView> values = new EnumMap<>(Gesture.class);
    private LinearLayout root, setup, areaBox, menuBox;
    private TextView status;
    private Button off, tryMenu;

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
        buildMenu();
        buildArea();
        buildPill();
        buildOptions();
    }

    private void buildPill() {
        root.addView(heading("Pill"));
        root.addView(text("Notifikasi, musik, telepon, dan status charging di sekitar kamera. Saat pill kecil terlihat, "
            + "ketuk sekali membukanya. Akses notifikasi membuat Takik bisa membaca isi notifikasi, termasuk kode OTP. "
            + "Isinya tidak disimpan ke penyimpanan dan tidak dikirim ke mana pun. Internet hanya dipakai untuk lirik: saat kamu membuka lirik, judul, artis, dan durasi lagu dicari di lrclib.net.", 15, R.color.muted, false), margins(0, 0, 0, 10));
        LinearLayout box = column();
        box.setBackground(card());
        box.setClipToOutline(true);
        Switch on = new Switch(this);
        on.setText("Aktifkan pill");
        on.setTextSize(16);
        on.setTextColor(getColor(R.color.text));
        on.setPadding(dp(18), 0, dp(18), 0);
        on.setMinHeight(dp(60));
        on.setChecked(Prefs.of(this).getBoolean(Island.ON, false));
        on.setOnCheckedChangeListener((v, checked) -> {
            Prefs.of(this).edit().putBoolean(Island.ON, checked).apply();
            if (NotchService.instance != null) NotchService.instance.island().watchMedia();
        });
        box.addView(on);
        root.addView(box);
        Button access = button("Beri akses notifikasi", false);
        access.setOnClickListener(v -> startActivity(new Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)));
        root.addView(access);
        Button perApp = button("Atur tampilan per aplikasi", false);
        perApp.setOnClickListener(v -> pickApp(a -> {
            String pkg = a.substring(Actions.APP.length(), a.indexOf('/'));
            String[] modes = {"Tidak ditampilkan", "Judul saja", "Judul dan isi"};
            new AlertDialog.Builder(this).setTitle(Actions.shortLabel(this, a))
                .setSingleChoiceItems(modes, PillListener.mode(this, pkg), (d, i) -> {
                    Prefs.of(this).edit().putInt("app_" + pkg, i).apply();
                    d.dismiss();
                }).setNegativeButton("Batal", null).show();
        }));
        root.addView(perApp);
        Button glance = button("Izinkan kalender dan langkah untuk Glance", false);
        glance.setOnClickListener(v -> requestPermissions(new String[] {
            Manifest.permission.READ_CALENDAR, Manifest.permission.ACTIVITY_RECOGNITION}, 1));
        root.addView(glance);
    }

    private void buildSetup() {
        setup = column();
        setup.setBackground(card());
        setup.setPadding(dp(18), dp(18), dp(18), dp(10));
        setup.addView(text("Takik memakai izin Aksesibilitas untuk menangkap sentuhan di sekitar kamera dan menjalankan aksi sistem. "
            + "Isi layar tidak dibaca, dan internet hanya dipakai untuk mencari lirik lagu.", 15, R.color.text, false));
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
            row.setOnClickListener(v -> pickAction(g.label, Prefs.action(this, g), false, a -> save(g, a)));
            if (g.ordinal() > 0) box.addView(divider());
            box.addView(row);
        }
        root.addView(box);
        root.addView(text("Ketuk sekali merespons sedikit lebih lambat selama ketuk dua kali dipakai, karena Takik menunggu ketukan kedua.",
            14, R.color.muted, false), margins(0, 10, 0, 0));
    }

    private void buildMenu() {
        root.addView(heading("Menu pintasan"));
        root.addView(text("Terbuka lewat gestur yang aksinya “Menu pintasan”. Ketuk isinya untuk mengganti, memindah, atau menghapus.",
            15, R.color.muted, false), margins(0, 0, 0, 10));
        menuBox = column();
        menuBox.setBackground(card());
        menuBox.setClipToOutline(true);
        root.addView(menuBox);
        tryMenu = button("Coba menu", false);
        tryMenu.setOnClickListener(v -> {
            if (NotchService.instance != null) NotchService.instance.showMenu();
        });
        root.addView(tryMenu);
    }

    private void fillMenu() {
        menuBox.removeAllViews();
        List<String> items = Prefs.menu(this);
        for (int i = 0; i < items.size(); i++) {
            int at = i;
            TextView row = menuRow(Actions.shortLabel(this, items.get(i)), Actions.icon(this, items.get(i)), R.color.text);
            row.setOnClickListener(v -> editMenuItem(at));
            menuBox.addView(row);
            menuBox.addView(divider());
        }
        if (items.size() < Prefs.MENU_MAX) {
            TextView add = menuRow("Tambah pintasan", null, R.color.accent);
            add.setOnClickListener(v -> pickAction("Tambah pintasan", null, true, a -> {
                List<String> l = Prefs.menu(this);
                l.add(a);
                saveMenu(l);
            }));
            menuBox.addView(add);
        } else {
            menuBox.addView(menuRow("Menu penuh, maksimal " + Prefs.MENU_MAX + " pintasan", null, R.color.muted));
        }
    }

    private TextView menuRow(String label, Drawable icon, int color) {
        TextView t = text(label, 16, color, false);
        t.setGravity(Gravity.CENTER_VERTICAL);
        t.setMinHeight(dp(56));
        t.setPadding(dp(18), dp(8), dp(18), dp(8));
        t.setBackground(ripple(null));
        if (icon != null) {
            icon.setBounds(0, 0, dp(24), dp(24));
            t.setCompoundDrawablesRelative(icon, null, null, null);
            t.setCompoundDrawablePadding(dp(16));
        }
        return t;
    }

    private void editMenuItem(int at) {
        List<String> items = Prefs.menu(this);
        List<String> labels = new ArrayList<>();
        List<Runnable> jobs = new ArrayList<>();
        labels.add("Ganti");
        jobs.add(() -> pickAction("Ganti pintasan", items.get(at), true, a -> {
            items.set(at, a);
            saveMenu(items);
        }));
        if (at > 0) {
            labels.add("Pindah ke atas");
            jobs.add(() -> {
                Collections.swap(items, at, at - 1);
                saveMenu(items);
            });
        }
        if (at < items.size() - 1) {
            labels.add("Pindah ke bawah");
            jobs.add(() -> {
                Collections.swap(items, at, at + 1);
                saveMenu(items);
            });
        }
        labels.add("Hapus dari menu");
        jobs.add(() -> {
            items.remove(at);
            saveMenu(items);
        });
        new AlertDialog.Builder(this).setTitle(Actions.shortLabel(this, items.get(at)))
            .setItems(labels.toArray(new String[0]), (d, i) -> jobs.get(i).run())
            .setNegativeButton("Batal", null).show();
    }

    private void saveMenu(List<String> items) {
        Prefs.setMenu(this, items);
        fillMenu();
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

    /** Untuk isi menu, pilihan "Tidak ada" dan menu itu sendiri disembunyikan. */
    private void pickAction(String title, String now, boolean forMenu, Consumer<String> done) {
        List<String> ids = new ArrayList<>(), labels = new ArrayList<>();
        int checked = -1;
        for (String[] a : Actions.ALL) {
            if (forMenu && ("none".equals(a[0]) || Actions.MENU.equals(a[0]))) continue;
            if (a[0].equals(now) || now != null && a[0].equals(Actions.APP) && now.startsWith(Actions.APP)) checked = ids.size();
            ids.add(a[0]);
            labels.add(a[1]);
        }
        new AlertDialog.Builder(this).setTitle(title)
            .setSingleChoiceItems(labels.toArray(new String[0]), checked, (d, i) -> {
                d.dismiss();
                if (ids.get(i).equals(Actions.APP)) pickApp(done);
                else done.accept(ids.get(i));
            })
            .setNegativeButton("Batal", null).show();
    }

    private void pickApp(Consumer<String> done) {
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
                    .setItems(labels, (d, i) -> done.accept(apps.get(i)[1]))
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
        fillMenu();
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
        tryMenu.setVisibility(on ? View.VISIBLE : View.GONE);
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
        Press.on(b);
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
