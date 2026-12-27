package id.takik.app;

import android.app.Notification;
import android.content.ComponentName;
import android.content.Context;
import android.media.session.MediaController;
import android.media.session.MediaSessionManager;
import android.media.session.PlaybackState;
import android.provider.Settings;
import android.service.notification.NotificationListenerService;
import android.service.notification.StatusBarNotification;
import java.util.ArrayList;
import java.util.List;

/** Membaca notifikasi untuk pill. Semuanya hanya di memori; isinya tidak pernah dikirim lewat jaringan. */
public final class PillListener extends NotificationListenerService {
    static final int OFF = 0, TITLE = 1, FULL = 2;
    private static final int HISTORY_MAX = 30;
    static final List<StatusBarNotification> history = new ArrayList<>();
    static PillListener instance;

    static int mode(Context c, String pkg) {
        return Prefs.of(c).getInt("app_" + pkg, FULL);
    }

    static boolean granted(Context c) {
        String s = Settings.Secure.getString(c.getContentResolver(), "enabled_notification_listeners");
        return s != null && s.contains(c.getPackageName() + "/");
    }

    /** Pemutar yang sedang berbunyi, atau yang terakhir aktif. */
    static MediaController media(Context c) {
        if (!granted(c)) return null;
        try {
            List<MediaController> all = c.getSystemService(MediaSessionManager.class)
                .getActiveSessions(new ComponentName(c, PillListener.class));
            for (MediaController m : all) {
                PlaybackState s = m.getPlaybackState();
                if (s != null && s.getState() == PlaybackState.STATE_PLAYING) return m;
            }
            return all.isEmpty() ? null : all.get(0);
        } catch (SecurityException e) {
            return null;
        }
    }

    @Override public void onListenerConnected() {
        instance = this;
        if (NotchService.instance != null) NotchService.instance.island().watchMedia();
    }

    @Override public void onListenerDisconnected() {
        instance = null;
        history.clear();
    }

    @Override public void onNotificationPosted(StatusBarNotification n, RankingMap ranking) {
        if (n.getPackageName().equals(getPackageName())) return;
        Notification note = n.getNotification();
        if ((note.flags & Notification.FLAG_GROUP_SUMMARY) != 0 || mode(this, n.getPackageName()) == OFF) return;
        boolean call = Notification.CATEGORY_CALL.equals(note.category);
        if (!call && (n.isOngoing() || note.extras.containsKey(Notification.EXTRA_MEDIA_SESSION))) return;
        Ranking r = new Ranking();
        // Hormati mode Jangan Ganggu dan notifikasi senyap.
        if (ranking.getRanking(n.getKey(), r) && (!r.matchesInterruptionFilter() || r.getImportance() < 3)) return;
        boolean known = remove(n.getKey());
        if (!call) {
            history.add(0, n);
            if (history.size() > HISTORY_MAX) history.remove(history.size() - 1);
        }
        if (known && (note.flags & Notification.FLAG_ONLY_ALERT_ONCE) != 0) return;
        if (NotchService.instance != null) NotchService.instance.island().notice(n);
    }

    @Override public void onNotificationRemoved(StatusBarNotification n) {
        if (NotchService.instance != null) NotchService.instance.island().gone(n.getKey());
    }

    private static boolean remove(String key) {
        return history.removeIf(x -> x.getKey().equals(key));
    }
}
