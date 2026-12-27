package id.takik.app;

import android.Manifest;
import android.app.ActivityOptions;
import android.app.Dialog;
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
import android.graphics.Outline;
import android.graphics.Typeface;
import android.graphics.PixelFormat;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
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
import android.os.SystemClock;
import android.provider.CalendarContract;
import android.service.notification.StatusBarNotification;
import android.text.TextUtils;
import android.text.format.DateFormat;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.ViewOutlineProvider;
import android.view.WindowManager;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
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
    private static final int MATCH = -1, WRAP = -2, BG = 0xF5000000, FG = 0xFFFFFFFF, DIM = 0xFFC4C4CA, FILL = 0x24FFFFFF;
    private static final int BANNER_MS = 5000, CHARGE_MS = 3000;

    private final NotchService service;
    private final WindowManager wm;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable collapse = this::close;

    private View small;
    private Dialog big;
    private GlassSurface surface;
    private Spring frost;
    private MorphCard card;
    private Spring spring, smallSpring;
    private float morph;
    private String shownKey;
    private boolean mediaCard, glanceCard;
    private String charging;
    private MediaController player;
    private String mediaKey;
    private ImageView playButton;
    private Bars mediaBars;
    private boolean lyricsOn;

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
            charging = percent(b) + "%";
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
        if (mediaCard) {
            // Lagu yang sama: cukup ganti ikon, supaya kartu dan lirik tidak dibangun ulang.
            if (key().equals(mediaKey)) showPlaying();
            else showMedia();
        }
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

    private int smallWidth() {
        Rect cut = Prefs.cutout(service);
        // Saat tidak ada apa-apa, pill dibuat pendek supaya tidak menutupi status bar.
        int extra = charging == null && !playing() ? dp(56) : dp(150);
        return Math.min(Prefs.screen(service).x, (cut == null ? dp(40) : cut.width()) + extra);
    }

    private int smallTop() {
        Rect cut = Prefs.cutout(service);
        return cut == null ? dp(6) : Math.max(0, cut.centerY() - dp(16));
    }

    /** Tampilkan, ubah, atau sembunyikan bentuk kecil. */
    void refresh() {
        boolean was = small != null;
        removeSmall();
        if (!enabled() || big != null || Prefs.screen(service).x > Prefs.screen(service).y) return;
        LinearLayout row = new LinearLayout(service);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setBackground(round(0xFF000000, 100));
        row.setPadding(dp(6), 0, dp(12), 0);
        ImageView left = new ImageView(service);
        Bitmap art = charging == null ? art() : null;
        if (art != null) left.setImageBitmap(art);
        rounded(left, 7);
        if (charging != null) {
            Glyph bolt = new Glyph(Glyph.BOLT, dp(16));
            bolt.setColorFilter(new PorterDuffColorFilter(service.getColor(R.color.pill_accent), PorterDuff.Mode.SRC_IN));
            left.setImageDrawable(bolt);
        }
        row.addView(left, new LinearLayout.LayoutParams(dp(22), dp(22)));
        row.addView(new View(service), new LinearLayout.LayoutParams(0, 1, 1));
        boolean idle = charging == null && !playing();
        if (idle) left.setVisibility(View.INVISIBLE);
        if (charging != null) {
            TextView t = text(charging, 12, service.getColor(R.color.pill_accent));
            t.setFontFeatureSettings("tnum");
            row.addView(t);
        } else if (!idle) {
            row.addView(new Bars(service), new LinearLayout.LayoutParams(dp(20), dp(18)));
        }
        WindowManager.LayoutParams lp = window(smallWidth(), dp(32), WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
            | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE);
        lp.gravity = Gravity.TOP | Gravity.CENTER_HORIZONTAL;
        lp.y = smallTop();
        small = row;
        wm.addView(row, lp);
        if (!was) {
            smallSpring = new Spring(0, v -> {
                row.setScaleX(0.6f + 0.4f * v);
                row.setAlpha(Math.max(0, Math.min(1, v)));
            });
            row.setAlpha(0);
            smallSpring.to(1, 0.75f, null);
        }
    }

    private void removeSmall() {
        if (smallSpring != null) smallSpring.cancel();
        smallSpring = null;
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
            spring.to(1, 0.8f, () -> frost(true));
            card.removeAllViews();
            surface.setArt(null);
            card.swipeable = true;
            card.onNext = card.onPrevious = null;
            MorphCard c = card;
            // Isi baru masuk halus di kartu yang sama.
            c.post(() -> {
                for (int n = 0; n < c.getChildCount(); n++) {
                    View child = c.getChildAt(n);
                    child.setAlpha(0);
                    child.animate().alpha(1).setDuration(150);
                }
            });
            return c;
        }
        removeSmall();
        card = new MorphCard(service);
        card.setPadding(dp(18), dp(40), dp(18), dp(16));
        surface = new GlassSurface(dp(30), service.getResources().getDisplayMetrics().density);
        card.setBackground(surface);
        card.setClickable(true);
        card.from(smallWidth(), dp(32));
        card.onDismiss = this::close;
        // Blur mengikuti kotak jendela, jadi dimatikan selama kartu digeser.
        card.onMoving = moving -> frost(!moving);
        // Dialog, bukan View biasa, karena blur latar hanya tersedia untuk Window.
        big = new Dialog(service, R.style.Glass) {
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
        int width = Math.min(Prefs.screen(service).x - dp(16), dp(400));
        big.setContentView(card, new ViewGroup.LayoutParams(width, WRAP));
        Window w = big.getWindow();
        WindowManager.LayoutParams lp = window(width, WRAP,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                | WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL
                | WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH
                | WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED);
        lp.gravity = Gravity.TOP | Gravity.CENTER_HORIZONTAL;
        lp.y = smallTop();
        w.setAttributes(lp);
        // Bentuk blur mengambil sudut dari latar jendela.
        w.setBackgroundDrawable(round(0x00000000, 30));
        w.getDecorView().setPadding(0, 0, 0, 0);
        big.show();
        frost = new Spring(0, v -> {
            surface.setFrost(v);
            if (Build.VERSION.SDK_INT >= 31) w.setBackgroundBlurRadius(Math.round(Math.max(0, v) * dp(32)));
        });
        MorphCard target = card;
        morph = 0;
        spring = new Spring(0, v -> {
            morph = v;
            target.setProgress(v);
        });
        // Mulai setelah ukuran kartu diketahui.
        card.post(() -> {
            if (card == target) spring.to(1, 0.78f, () -> frost(true));
        });
        return card;
    }

    void close() {
        handler.removeCallbacks(collapse);
        if (big == null) return;
        mediaCard = glanceCard = false;
        shownKey = null;
        frost.snap(0);
        spring.to(0, 1f, () -> {
            closeNow();
            refresh();
        });
    }

    private void closeNow() {
        if (big == null) return;
        spring.cancel();
        frost.cancel();
        big.dismiss();
        big = null;
        lyricsOn = false;
        card = null;
        mediaCard = glanceCard = false;
        shownKey = null;
    }

    // ---- Musik ----

    /** Nyalakan kaca buram bila HP mendukung; bisa mati saat hemat baterai. */
    private void frost(boolean on) {
        if (frost == null || big == null) return;
        boolean can = Build.VERSION.SDK_INT >= 31 && wm.isCrossWindowBlurEnabled();
        frost.to(on && can ? 1 : 0, 1f, null);
    }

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
        mediaKey = key();
        MediaMetadata m = player.getMetadata();
        CharSequence title = m == null ? null : m.getText(MediaMetadata.METADATA_KEY_TITLE);
        CharSequence artist = m == null ? null : m.getText(MediaMetadata.METADATA_KEY_ARTIST);
        long duration = m == null ? 0 : m.getLong(MediaMetadata.METADATA_KEY_DURATION);
        LinearLayout top = new LinearLayout(service);
        top.setGravity(Gravity.CENTER_VERTICAL);
        Bitmap art = art();
        surface.setArt(art);
        if (art != null) {
            ImageView i = new ImageView(service);
            i.setImageBitmap(art);
            i.setScaleType(ImageView.ScaleType.CENTER_CROP);
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(dp(62), dp(62));
            p.setMarginEnd(dp(12));
            rounded(i, 18);
            top.addView(i, p);
        }
        LinearLayout names = column();
        names.addView(line(title, 17, FG));
        names.addView(line(artist, 13, DIM));
        top.addView(names, new LinearLayout.LayoutParams(0, WRAP, 1));
        mediaBars = new Bars(service);
        top.addView(mediaBars, new LinearLayout.LayoutParams(dp(20), dp(22)));
        TextView toggle = pill("Lirik", () -> {});
        LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(dp(60), dp(40));
        tp.setMarginStart(dp(10));
        if (title != null) top.addView(toggle, tp);
        c.addView(top);
        LinearLayout panel = column();
        c.addView(panel);
        MediaController p = player;
        Runnable lyrics = () -> {
            panel.removeAllViews();
            toggle.setBackground(round(lyricsOn ? FG : FILL, 24));
            toggle.setTextColor(lyricsOn ? 0xFF000000 : FG);
            if (lyricsOn && title != null) addLyrics(panel, p, title.toString(), artist == null ? "" : artist.toString(), duration);
        };
        toggle.setOnClickListener(v -> {
            lyricsOn = !lyricsOn;
            lyrics.run();
        });
        lyrics.run();
        MediaController.TransportControls t = player.getTransportControls();
        if (duration > 0) {
            PlaybackState s = player.getPlaybackState();
            boolean canSeek = s != null && (s.getActions() & PlaybackState.ACTION_SEEK_TO) != 0;
            c.addView(new SeekLine(service, duration, () -> position(p), canSeek ? t::seekTo : null),
                new LinearLayout.LayoutParams(MATCH, dp(40)));
        }
        playButton = glyph(Glyph.PLAY, "Putar", () -> { if (playing()) t.pause(); else t.play(); });
        c.addView(buttons(
            glyph(Glyph.PREVIOUS, "Sebelumnya", t::skipToPrevious),
            playButton,
            glyph(Glyph.NEXT, "Berikutnya", t::skipToNext)));
        TextView glance = pill("Glance", this::showGlance);
        LinearLayout.LayoutParams gp = new LinearLayout.LayoutParams(dp(110), dp(40));
        gp.gravity = Gravity.CENTER_HORIZONTAL;
        gp.topMargin = dp(10);
        c.addView(glance, gp);
        showPlaying();
        card.onNext = t::skipToNext;
        card.onPrevious = t::skipToPrevious;
    }

    private void showPlaying() {
        boolean on = playing();
        if (playButton != null) {
            playButton.setImageDrawable(new Glyph(on ? Glyph.PAUSE : Glyph.PLAY, dp(34)));
            playButton.setContentDescription(on ? "Jeda" : "Putar");
        }
        if (mediaBars != null) mediaBars.still(!on);
    }

    private String key() {
        MediaMetadata m = player == null ? null : player.getMetadata();
        if (m == null) return "";
        return m.getText(MediaMetadata.METADATA_KEY_TITLE) + "|" + m.getText(MediaMetadata.METADATA_KEY_ARTIST)
            + "|" + m.getLong(MediaMetadata.METADATA_KEY_DURATION) + "|" + (art() != null);
    }

    private static long position(MediaController p) {
        PlaybackState s = p.getPlaybackState();
        if (s == null) return 0;
        long at = s.getPosition();
        if (s.getState() == PlaybackState.STATE_PLAYING) {
            at += (long) ((SystemClock.elapsedRealtime() - s.getLastPositionUpdateTime()) * s.getPlaybackSpeed());
        }
        return Math.max(0, at);
    }

    private void addLyrics(LinearLayout panel, MediaController p, String title, String artist, long duration) {
        LyricsView view = new LyricsView(service, () -> position(p), at -> p.getTransportControls().seekTo(at));
        panel.addView(view, new LinearLayout.LayoutParams(MATCH, dp(172)));
        Lyrics.find(title, artist, duration, r -> {
            if (r.failed) {
                view.show(r.synced, "Gagal mengambil lirik. Cek internet.");
            } else if (r.synced.isEmpty() && !r.plain.isEmpty()) {
                // Tanpa waktu per baris: tampilkan sebagai teks yang bisa digulir.
                ScrollView scroll = new ScrollView(service) {
                    @Override public boolean onInterceptTouchEvent(MotionEvent e) {
                        getParent().requestDisallowInterceptTouchEvent(true);
                        return super.onInterceptTouchEvent(e);
                    }
                };
                TextView words = text(r.plain, 16, FG);
                words.setLineSpacing(dp(6), 1);
                scroll.addView(words);
                panel.removeAllViews();
                panel.addView(scroll, new LinearLayout.LayoutParams(MATCH, dp(172)));
            } else {
                view.show(r.synced, "Lirik tidak ditemukan");
            }
        });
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
        card.swipeable = false;
        field.setBackground(round(FILL, 20));
        field.setPadding(dp(16), dp(10), dp(16), dp(10));
        card.addView(field);
        card.addView(buttons(pill("Kirim", send), pill("Batal", this::close)));
        big.getWindow().clearFlags(WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE);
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
        TextView clock = text(DateFormat.getTimeFormat(service).format(now), 44, FG);
        clock.setFontFeatureSettings("tnum");
        clock.setLetterSpacing(-0.02f);
        c.addView(clock);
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
        card.swipeable = false;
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
        t.setBackground(round(FILL, 24));
        t.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        Press.on(t);
        t.setOnClickListener(v -> action.run());
        return t;
    }

    private ImageView glyph(int kind, String label, Runnable action) {
        ImageView v = new ImageView(service);
        v.setImageDrawable(new Glyph(kind, dp(kind <= Glyph.PAUSE ? 34 : 30)));
        v.setScaleType(ImageView.ScaleType.FIT_XY);
        v.setContentDescription(label);
        Press.on(v);
        v.setOnClickListener(x -> action.run());
        return v;
    }

    private static void rounded(View v, int radiusDp) {
        float r = radiusDp * v.getResources().getDisplayMetrics().density;
        v.setClipToOutline(true);
        v.setOutlineProvider(new ViewOutlineProvider() {
            @Override public void getOutline(View view, Outline o) {
                o.setRoundRect(0, 0, view.getWidth(), view.getHeight(), r);
            }
        });
    }

    private int dp(int v) {
        return Math.round(v * service.getResources().getDisplayMetrics().density);
    }
}
