package id.takik.app;

import android.Manifest;
import android.app.ActivityOptions;
import android.app.KeyguardManager;
import android.app.Notification;
import android.app.PendingIntent;
import android.app.RemoteInput;
import android.content.BroadcastReceiver;
import android.content.ComponentName;
import android.content.ContentUris;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.drawable.GradientDrawable;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.media.MediaMetadata;
import android.media.session.MediaController;
import android.media.session.MediaSession;
import android.media.session.MediaSessionManager;
import android.media.session.PlaybackState;
import android.os.BatteryManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.CalendarContract;
import android.service.notification.StatusBarNotification;
import android.text.TextUtils;
import android.text.format.DateFormat;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * Pill hitam di sekitar kamera. Bentuk kecilnya tidak bisa disentuh, jadi gestur Takik tetap jalan;
 * ketukan sekali membukanya. Bentuk besarnya punya jendela sendiri yang bisa disentuh.
 */
final class Island {
    static final String ON = "pill";
    private static final int MATCH = -1, WRAP = -2, BG = 0xFF000000, FG = 0xFFFFFFFF, DIM = 0xFFB0B5AF;
    private static final int BANNER_MS = 5000, CHARGE_MS = 3000;

    private final NotchService service;
    private final WindowManager wm;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable collapse = this::close;

    private View small;
    private FrameLayout big;
    private LinearLayout card;
    private Spring spring;
    private String shownKey;
    private boolean mediaCard, glanceCard;
    private String charging;
    private MediaController player;

    private final MediaController.Callback playerCallback = new MediaController.Callback() {
        @Override public void onPlaybackStateChanged(PlaybackState s) { mediaChanged(); }
        @Override public void onMetadataChanged(MediaMetadata m) { mediaChanged(); }
        @Override public void onSessionDestroyed() { watchMedia(); }
    };
    private final MediaSessionManager.OnActiveSessionsChangedListener sessions = l -> watchMedia();
    private boolean listening;

    private final BroadcastReceiver system = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent i) {
            if (Intent.ACTION_SCREEN_OFF.equals(i.getAction())) {
                close();
                return;
            }
            Intent b = c.registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
            if (b == null) return;
            charging = "Mengisi " + percent(b) + "%";
            refresh();
            handler.postDelayed(() -> { charging = null; refresh(); }, CHARGE_MS);
        }
    };

    Island(NotchService service, WindowManager wm) {
        this.service = service;
        this.wm = wm;
        IntentFilter f = new IntentFilter(Intent.ACTION_SCREEN_OFF);
        f.addAction(Intent.ACTION_POWER_CONNECTED);
        if (Build.VERSION.SDK_INT >= 33) service.registerReceiver(system, f, Context.RECEIVER_NOT_EXPORTED);
        else service.registerReceiver(system, f);
        watchMedia();
    }

    void release() {
        handler.removeCallbacksAndMessages(null);
        service.unregisterReceiver(system);
        if (player != null) player.unregisterCallback(playerCallback);
        if (listening) service.getSystemService(MediaSessionManager.class).removeOnActiveSessionsChangedListener(sessions);
        closeNow();
        removeSmall();
    }

    private boolean enabled() {
        return Prefs.of(service).getBoolean(ON, false);
    }

    private boolean locked() {
        return service.getSystemService(KeyguardManager.class).isKeyguardLocked();
    }

    void watchMedia() {
        if (player != null) player.unregisterCallback(playerCallback);
        player = enabled() ? PillListener.media(service) : null;
        if (player != null) player.registerCallback(playerCallback, handler);
        if (!listening && enabled() && PillListener.granted(service)) {
            service.getSystemService(MediaSessionManager.class)
                .addOnActiveSessionsChangedListener(sessions, new ComponentName(service, PillListener.class), handler);
            listening = true;
        }
        refresh();
    }

    private boolean playing() {
        PlaybackState s = player == null ? null : player.getPlaybackState();
        return s != null && s.getState() == PlaybackState.STATE_PLAYING;
    }

    private void mediaChanged() {
        if (mediaCard) showMedia();
        refresh();
    }

    /** Apakah ketukan sekali harus membuka pill. */
    boolean hasSmall() {
        return small != null;
    }

    void expand() {
        if (playing()) showMedia();
        else showGlance();
    }

    /** Tampilkan, ubah, atau sembunyikan bentuk kecil. */
    void refresh() {
        removeSmall();
        if (!enabled() || big != null || Prefs.screen(service).x > Prefs.screen(service).y) return;
        if (charging == null && !playing()) return;
        Rect cut = Prefs.cutout(service);
        LinearLayout row = new LinearLayout(service);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setBackground(round(BG, 100));
        row.setPadding(dp(8), 0, dp(10), 0);
        Bitmap art = charging == null ? art() : null;
        ImageView left = new ImageView(service);
        if (art != null) left.setImageBitmap(art);
        row.addView(left, new LinearLayout.LayoutParams(dp(20), dp(20)));
        row.addView(new View(service), new LinearLayout.LayoutParams(0, 1, 1));
        row.addView(text(charging != null ? charging : "♪", 12, FG));
        int w = Math.min(Prefs.screen(service).x, (cut == null ? dp(40) : cut.width()) + dp(150));
        int h = dp(30);
        int top = cut == null ? dp(6) : Math.max(0, cut.centerY() - h / 2);
        WindowManager.LayoutParams lp = window(w, h, WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
            | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE);
        lp.gravity = Gravity.TOP | Gravity.CENTER_HORIZONTAL;
        lp.y = top;
        small = row;
        wm.addView(row, lp);
    }

    private void removeSmall() {
        if (small != null) wm.removeViewImmediate(small);
        small = null;
    }

    // ---- Kartu besar ----

    /** Buka kartu kosong, atau kosongkan kartu yang sudah terbuka tanpa mengulang animasi. */
    private LinearLayout open() {
        handler.removeCallbacks(collapse);
        mediaCard = glanceCard = false;
        shownKey = null;
        if (big != null) {
            spring.to(1, 0.8f, null);
            card.removeAllViews();
            return card;
        }
        removeSmall();
        card = column();
        card.setPadding(dp(16), dp(14), dp(16), dp(14));
        card.setBackground(round(BG, 28));
        card.setClickable(true);
        big = new FrameLayout(service) {
            @Override public boolean dispatchTouchEvent(MotionEvent e) {
                if (e.getActionMasked() == MotionEvent.ACTION_OUTSIDE) {
                    close();
                    return true;
                }
                return super.dispatchTouchEvent(e);
            }

            @Override public boolean dispatchKeyEvent(KeyEvent e) {
                if (e.getKeyCode() != KeyEvent.KEYCODE_BACK) return super.dispatchKeyEvent(e);
                if (e.getAction() == KeyEvent.ACTION_UP) close();
                return true;
            }
        };
        big.addView(card, new FrameLayout.LayoutParams(MATCH, WRAP));
        WindowManager.LayoutParams lp = window(Math.min(Prefs.screen(service).x - dp(16), dp(400)), WRAP,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                | WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL
                | WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH);
        lp.gravity = Gravity.TOP | Gravity.CENTER_HORIZONTAL;
        Rect cut = Prefs.cutout(service);
        lp.y = cut == null ? dp(6) : Math.max(0, cut.top);
        wm.addView(big, lp);
        View target = card;
        spring = new Spring(0, v -> {
            target.setPivotX(target.getWidth() / 2f);
            target.setPivotY(0);
            target.setScaleX(0.6f + 0.4f * v);
            target.setScaleY(0.4f + 0.6f * v);
            target.setAlpha(Math.max(0, Math.min(1, v * 1.6f)));
        });
        card.setAlpha(0);
        spring.to(1, 0.8f, null);
        return card;
    }

    void close() {
        handler.removeCallbacks(collapse);
        if (big == null) return;
        mediaCard = glanceCard = false;
        shownKey = null;
        spring.to(0, 1f, () -> {
            closeNow();
            refresh();
        });
    }

    private void closeNow() {
        if (big == null) return;
        spring.cancel();
        wm.removeViewImmediate(big);
        big = null;
        card = null;
        mediaCard = glanceCard = false;
        shownKey = null;
    }

    // ---- Musik ----

    private Bitmap art() {
        MediaMetadata m = player == null ? null : player.getMetadata();
        if (m == null) return null;
        Bitmap b = m.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART);
        return b != null ? b : m.getBitmap(MediaMetadata.METADATA_KEY_ART);
    }

    private void showMedia() {
        if (player == null) return;
        LinearLayout c = open();
        mediaCard = true;
        MediaMetadata m = player.getMetadata();
        LinearLayout top = new LinearLayout(service);
        top.setGravity(Gravity.CENTER_VERTICAL);
        Bitmap art = art();
        if (art != null) {
            ImageView i = new ImageView(service);
            i.setImageBitmap(art);
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(dp(56), dp(56));
            p.setMarginEnd(dp(12));
            top.addView(i, p);
        }
        LinearLayout names = column();
        names.addView(line(m == null ? null : m.getText(MediaMetadata.METADATA_KEY_TITLE), 16, FG));
        names.addView(line(m == null ? null : m.getText(MediaMetadata.METADATA_KEY_ARTIST), 14, DIM));
        top.addView(names, new LinearLayout.LayoutParams(0, WRAP, 1));
        c.addView(top);
        MediaController.TransportControls t = player.getTransportControls();
        c.addView(buttons(
            pill("Sebelumnya", t::skipToPrevious),
            pill(playing() ? "Jeda" : "Putar", () -> { if (playing()) t.pause(); else t.play(); }),
            pill("Berikutnya", t::skipToNext)));
    }

    // ---- Notifikasi dan telepon ----

    void notice(StatusBarNotification n) {
        if (!enabled()) return;
        boolean call = Notification.CATEGORY_CALL.equals(n.getNotification().category);
        // Jangan menimpa balasan yang sedang diketik, dan jangan bocorkan isi di layar kunci.
        if (locked() || typing() || Prefs.screen(service).x > Prefs.screen(service).y) return;
        show(n, call);
    }

    void gone(String key) {
        if (key.equals(shownKey) && !typing()) close();
    }

    private boolean typing() {
        return card != null && card.findFocus() instanceof EditText;
    }

    private void show(StatusBarNotification n, boolean call) {
        Notification note = n.getNotification();
        boolean full = PillListener.mode(service, n.getPackageName()) == PillListener.FULL;
        LinearLayout c = open();
        shownKey = n.getKey();
        LinearLayout head = new LinearLayout(service);
        head.setGravity(Gravity.CENTER_VERTICAL);
        ImageView icon = new ImageView(service);
        try {
            icon.setImageDrawable(service.getPackageManager().getApplicationIcon(n.getPackageName()));
        } catch (PackageManager.NameNotFoundException ignored) {
            // Tanpa ikon.
        }
        LinearLayout.LayoutParams ip = new LinearLayout.LayoutParams(dp(36), dp(36));
        ip.setMarginEnd(dp(12));
        head.addView(icon, ip);
        LinearLayout words = column();
        words.addView(line(note.extras.getCharSequence(Notification.EXTRA_TITLE), 15, FG));
        if (full) {
            TextView body = text(note.extras.getCharSequence(Notification.EXTRA_TEXT), 14, DIM);
            body.setMaxLines(3);
            body.setEllipsize(TextUtils.TruncateAt.END);
            words.addView(body);
        }
        head.addView(words, new LinearLayout.LayoutParams(0, WRAP, 1));
        head.setOnClickListener(v -> {
            send(note.contentIntent);
            close();
        });
        c.addView(head);
        List<View> actions = new ArrayList<>();
        if (note.actions != null) {
            for (Notification.Action a : note.actions) {
                if (actions.size() == 3) break;
                RemoteInput[] inputs = a.getRemoteInputs();
                if (inputs != null) {
                    if (full) actions.add(pill("Balas", () -> reply(a, inputs)));
                } else {
                    // Untuk telepon, ini tombol Angkat/Tolak/Tutup milik aplikasi teleponnya.
                    actions.add(pill(a.title, () -> {
                        send(a.actionIntent);
                        close();
                    }));
                }
            }
        }
        if (!actions.isEmpty()) c.addView(buttons(actions.toArray(new View[0])));
        if (!call) handler.postDelayed(collapse, BANNER_MS);
    }

    private void reply(Notification.Action action, RemoteInput[] inputs) {
        handler.removeCallbacks(collapse);
        EditText field = new EditText(service);
        field.setHint("Tulis balasan");
        field.setTextColor(FG);
        field.setHintTextColor(DIM);
        field.setImeOptions(EditorInfo.IME_ACTION_SEND);
        field.setSingleLine(true);
        Runnable send = () -> {
            String s = field.getText().toString().trim();
            if (s.isEmpty()) return;
            Intent fill = new Intent();
            Bundle values = new Bundle();
            for (RemoteInput in : inputs) values.putCharSequence(in.getResultKey(), s);
            RemoteInput.addResultsToIntent(inputs, fill, values);
            try {
                action.actionIntent.send(service, 0, fill);
                close();
            } catch (PendingIntent.CanceledException e) {
                field.setError("Gagal terkirim");
            }
        };
        field.setOnEditorActionListener((v, id, e) -> {
            send.run();
            return true;
        });
        card.addView(field);
        card.addView(buttons(pill("Kirim", send), pill("Batal", this::close)));
        WindowManager.LayoutParams lp = (WindowManager.LayoutParams) big.getLayoutParams();
        lp.flags &= ~WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE;
        wm.updateViewLayout(big, lp);
        field.requestFocus();
        field.postDelayed(() -> service.getSystemService(InputMethodManager.class)
            .showSoftInput(field, InputMethodManager.SHOW_IMPLICIT), 200);
    }

    private void send(PendingIntent p) {
        if (p == null) return;
        try {
            if (Build.VERSION.SDK_INT >= 34) {
                p.send(service, 0, null, null, null, null, ActivityOptions.makeBasic()
                    .setPendingIntentBackgroundActivityStartMode(ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED)
                    .toBundle());
            } else {
                p.send();
            }
        } catch (PendingIntent.CanceledException ignored) {
            // Notifikasinya sudah kedaluwarsa.
        }
    }

    // ---- Glance ----

    void showGlance() {
        if (big != null && glanceCard) {
            close();
            return;
        }
        LinearLayout c = open();
        glanceCard = true;
        Date now = new Date();
        c.addView(text(DateFormat.getTimeFormat(service).format(now), 34, FG));
        String day = new java.text.SimpleDateFormat("EEEE, d MMMM", new Locale("id")).format(now);
        Intent b = service.registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
        c.addView(text(day + (b == null ? "" : " · Baterai " + percent(b) + "%"), 14, DIM));
        if (locked()) return;
        calendar(c);
        steps(c);
        c.addView(buttons(
            pill("Senter", () -> service.run("torch")),
            pill("Getar", () -> service.run("vibrate_mode")),
            pill("Kunci", () -> { closeNow(); service.run("lock"); })));
        List<View> more = new ArrayList<>();
        if (player != null) more.add(pill("Musik", this::showMedia));
        if (!PillListener.history.isEmpty()) more.add(pill("Notifikasi (" + PillListener.history.size() + ")", this::showHistory));
        if (!more.isEmpty()) c.addView(buttons(more.toArray(new View[0])));
    }

    private void calendar(LinearLayout c) {
        if (service.checkSelfPermission(Manifest.permission.READ_CALENDAR) != PackageManager.PERMISSION_GRANTED) return;
        long from = System.currentTimeMillis(), to = from + 24 * 3600_000L;
        android.net.Uri.Builder u = CalendarContract.Instances.CONTENT_URI.buildUpon();
        ContentUris.appendId(u, from);
        ContentUris.appendId(u, to);
        try (Cursor q = service.getContentResolver().query(u.build(),
                new String[] {CalendarContract.Instances.TITLE, CalendarContract.Instances.BEGIN},
                CalendarContract.Instances.ALL_DAY + "=0", null, CalendarContract.Instances.BEGIN + " ASC")) {
            int shown = 0;
            while (q != null && q.moveToNext() && shown < 2) {
                c.addView(line(DateFormat.getTimeFormat(service).format(new Date(q.getLong(1))) + "  " + q.getString(0), 15, FG));
                shown++;
            }
            if (shown == 0) c.addView(text("Tidak ada acara 24 jam ke depan", 14, DIM));
        }
    }

    /** Sensor hanya memberi total sejak HP menyala, jadi dihitung dari angka pertama yang dibaca hari ini. */
    private void steps(LinearLayout c) {
        SensorManager sm = service.getSystemService(SensorManager.class);
        Sensor sensor = sm.getDefaultSensor(Sensor.TYPE_STEP_COUNTER);
        if (sensor == null || service.checkSelfPermission(Manifest.permission.ACTIVITY_RECOGNITION) != PackageManager.PERMISSION_GRANTED) return;
        TextView t = text("Menghitung langkah…", 14, DIM);
        c.addView(t);
        SensorEventListener once = new SensorEventListener() {
            @Override public void onSensorChanged(SensorEvent e) {
                sm.unregisterListener(this);
                int total = (int) e.values[0];
                String today = DateFormat.format("yyyyMMdd", new Date()).toString();
                int base = Prefs.of(service).getInt("step_base", total);
                if (!today.equals(Prefs.of(service).getString("step_day", "")) || total < base) {
                    base = total;
                    Prefs.of(service).edit().putString("step_day", today).putInt("step_base", base).apply();
                }
                t.setText((total - base) + " langkah sejak pertama dicek hari ini");
            }
            @Override public void onAccuracyChanged(Sensor s, int a) {}
        };
        sm.registerListener(once, sensor, SensorManager.SENSOR_DELAY_NORMAL);
        handler.postDelayed(() -> sm.unregisterListener(once), 5000);
    }

    private void showHistory() {
        LinearLayout c = open();
        LinearLayout list = column();
        for (StatusBarNotification n : PillListener.history) {
            CharSequence title = n.getNotification().extras.getCharSequence(Notification.EXTRA_TITLE);
            TextView row = line(title, 15, FG);
            row.setMinHeight(dp(48));
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setOnClickListener(v -> show(n, false));
            list.addView(row);
        }
        ScrollView scroll = new ScrollView(service);
        scroll.addView(list);
        c.addView(scroll, new LinearLayout.LayoutParams(MATCH, Math.min(dp(320), dp(48) * PillListener.history.size())));
        c.addView(buttons(pill("Bersihkan", () -> {
            PillListener.history.clear();
            close();
        })));
    }

    // ---- Bantuan ----

    private static int percent(Intent battery) {
        return battery.getIntExtra(BatteryManager.EXTRA_LEVEL, 0) * 100
            / Math.max(1, battery.getIntExtra(BatteryManager.EXTRA_SCALE, 100));
    }

    private WindowManager.LayoutParams window(int w, int h, int flags) {
        WindowManager.LayoutParams lp = new WindowManager.LayoutParams(w, h,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            flags | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT);
        lp.setTitle("Takik pill");
        lp.layoutInDisplayCutoutMode = Build.VERSION.SDK_INT >= 30
            ? WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
            : WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
        if (Build.VERSION.SDK_INT >= 30) lp.setFitInsetsTypes(0);
        return lp;
    }

    private LinearLayout column() {
        LinearLayout l = new LinearLayout(service);
        l.setOrientation(LinearLayout.VERTICAL);
        return l;
    }

    private TextView text(CharSequence s, int sp, int color) {
        TextView t = new TextView(service);
        t.setText(s);
        t.setTextSize(sp);
        t.setTextColor(color);
        return t;
    }

    private TextView line(CharSequence s, int sp, int color) {
        TextView t = text(s, sp, color);
        t.setSingleLine(true);
        t.setEllipsize(TextUtils.TruncateAt.END);
        return t;
    }

    private GradientDrawable round(int color, int radius) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(dp(radius));
        return d;
    }

    private LinearLayout buttons(View... views) {
        LinearLayout row = new LinearLayout(service);
        row.setPadding(0, dp(10), 0, 0);
        for (View v : views) {
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, dp(48), 1);
            p.setMargins(dp(3), 0, dp(3), 0);
            row.addView(v, p);
        }
        return row;
    }

    /** Tombol yang mengecil saat ditekan dan kembali dengan pegas. */
    private TextView pill(CharSequence label, Runnable action) {
        TextView t = line(label, 14, FG);
        t.setGravity(Gravity.CENTER);
        t.setBackground(round(0xFF262A26, 24));
        Spring press = new Spring(1, v -> {
            t.setScaleX(v);
            t.setScaleY(v);
        });
        t.setOnTouchListener((v, e) -> {
            int a = e.getActionMasked();
            if (a == MotionEvent.ACTION_DOWN) press.to(0.95f, 1f, null);
            else if (a == MotionEvent.ACTION_UP || a == MotionEvent.ACTION_CANCEL) press.to(1f, 1f, null);
            return false;
        });
        t.setOnClickListener(v -> action.run());
        return t;
    }

    private int dp(int v) {
        return Math.round(v * service.getResources().getDisplayMetrics().density);
    }
}
