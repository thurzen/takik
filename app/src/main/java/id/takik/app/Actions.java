package id.takik.app;

import android.accessibilityservice.AccessibilityService;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.drawable.Drawable;
import android.hardware.camera2.CameraAccessException;
import android.hardware.camera2.CameraCharacteristics;
import android.hardware.camera2.CameraManager;
import android.media.AudioManager;
import android.provider.MediaStore;
import android.view.KeyEvent;
import android.widget.Toast;
import java.util.HashSet;
import java.util.Set;

final class Actions {
    static final String APP = "app:", MENU = "menu", GLANCE = "glance";
    /** Id, label, dan nama pendek untuk menu, urut sesuai tampilan di daftar pilihan. */
    static final String[][] ALL = {
        {"none", "Tidak ada", ""},
        {MENU, "Menu pintasan", ""},
        {GLANCE, "Panel Glance", "Glance"},
        {"screenshot", "Screenshot", "Screenshot"},
        {"torch", "Senter", "Senter"},
        {"lock", "Kunci layar", "Kunci layar"},
        {"power", "Menu daya", "Menu daya"},
        {"record_audio", "Rekam suara (mulai/berhenti)", "Rekam suara"},
        {"record_video", "Buka kamera video", "Video"},
        {"camera", "Buka kamera foto", "Kamera"},
        {"notifications", "Panel notifikasi", "Notifikasi"},
        {"quick_settings", "Pengaturan cepat", "Pengaturan cepat"},
        {"recents", "Aplikasi terbaru", "Aplikasi terbaru"},
        {"play_pause", "Putar/jeda media", "Putar/jeda"},
        {"vibrate_mode", "Mode getar (nyala/mati)", "Mode getar"},
        {APP, "Buka aplikasi…", ""},
    };

    private final AccessibilityService service;
    private final CameraManager cameras;
    /** Kamera yang senternya menyala, termasuk bila dinyalakan dari panel sistem. */
    private final Set<String> lit = new HashSet<>();
    private final CameraManager.TorchCallback torchCallback = new CameraManager.TorchCallback() {
        @Override public void onTorchModeChanged(String id, boolean on) {
            if (on) lit.add(id);
            else lit.remove(id);
        }
    };

    Actions(AccessibilityService service) {
        this.service = service;
        cameras = service.getSystemService(CameraManager.class);
        cameras.registerTorchCallback(torchCallback, null);
    }

    void release() {
        cameras.unregisterTorchCallback(torchCallback);
    }

    static String label(Context c, String action) {
        if (action.startsWith(APP)) {
            ComponentName cn = ComponentName.unflattenFromString(action.substring(APP.length()));
            if (cn == null) return "Tidak ada";
            PackageManager pm = c.getPackageManager();
            try {
                return "Buka " + pm.getActivityInfo(cn, 0).loadLabel(pm);
            } catch (PackageManager.NameNotFoundException e) {
                return "Aplikasi sudah dihapus";
            }
        }
        for (String[] a : ALL) if (a[0].equals(action)) return a[1];
        return "Tidak ada";
    }

    /** Nama yang muat di bawah ikon menu. */
    static String shortLabel(Context c, String action) {
        if ("record_audio".equals(action) && RecordService.running) return "Berhenti merekam";
        if (action.startsWith(APP)) {
            String full = label(c, action);
            return full.startsWith("Buka ") ? full.substring(5) : full;
        }
        for (String[] a : ALL) if (a[0].equals(action)) return a[2];
        return "";
    }

    static Drawable icon(Context c, String action) {
        if (action.startsWith(APP)) {
            ComponentName cn = ComponentName.unflattenFromString(action.substring(APP.length()));
            try {
                if (cn != null) return c.getPackageManager().getActivityIcon(cn);
            } catch (PackageManager.NameNotFoundException e) {
                // Aplikasinya sudah dihapus; pakai ikon pengganti.
            }
            return c.getDrawable(R.drawable.a_missing);
        }
        switch (action) {
            case GLANCE: return c.getDrawable(R.drawable.a_notifications);
            case "screenshot": return c.getDrawable(R.drawable.a_screenshot);
            case "torch": return c.getDrawable(R.drawable.a_torch);
            case "lock": return c.getDrawable(R.drawable.a_lock);
            case "power": return c.getDrawable(R.drawable.a_power);
            case "record_audio": return c.getDrawable(R.drawable.a_record_audio);
            case "record_video": return c.getDrawable(R.drawable.a_record_video);
            case "camera": return c.getDrawable(R.drawable.a_camera);
            case "notifications": return c.getDrawable(R.drawable.a_notifications);
            case "quick_settings": return c.getDrawable(R.drawable.a_quick_settings);
            case "recents": return c.getDrawable(R.drawable.a_recents);
            case "play_pause": return c.getDrawable(R.drawable.a_play_pause);
            case "vibrate_mode": return c.getDrawable(R.drawable.a_vibrate_mode);
            default: return c.getDrawable(R.drawable.a_missing);
        }
    }

    void run(String action) {
        boolean ok = true;
        try {
            switch (action) {
                case "none": return;
                case "screenshot": ok = global(AccessibilityService.GLOBAL_ACTION_TAKE_SCREENSHOT); break;
                case "lock": ok = global(AccessibilityService.GLOBAL_ACTION_LOCK_SCREEN); break;
                case "power": ok = global(AccessibilityService.GLOBAL_ACTION_POWER_DIALOG); break;
                case "notifications": ok = global(AccessibilityService.GLOBAL_ACTION_NOTIFICATIONS); break;
                case "quick_settings": ok = global(AccessibilityService.GLOBAL_ACTION_QUICK_SETTINGS); break;
                case "recents": ok = global(AccessibilityService.GLOBAL_ACTION_RECENTS); break;
                case "torch": ok = toggleTorch(); break;
                case "record_audio":
                    if (RecordService.running) service.stopService(new Intent(service, RecordService.class));
                    else open(new Intent(service, RecordActivity.class));
                    break;
                case "record_video": open(new Intent(MediaStore.INTENT_ACTION_VIDEO_CAMERA)); break;
                case "camera": open(new Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA)); break;
                case "play_pause": playPause(); break;
                case "vibrate_mode": toggleVibrate(); break;
                default:
                    if (action.startsWith(APP)) {
                        open(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
                            .setComponent(ComponentName.unflattenFromString(action.substring(APP.length()))));
                    }
            }
        } catch (RuntimeException | CameraAccessException e) {
            ok = false;
        }
        if (!ok) toast("Gagal: " + label(service, action));
    }

    private boolean global(int id) {
        return service.performGlobalAction(id);
    }

    private void open(Intent i) {
        service.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
    }

    private boolean toggleTorch() throws CameraAccessException {
        for (String id : cameras.getCameraIdList()) {
            if (Boolean.TRUE.equals(cameras.getCameraCharacteristics(id)
                    .get(CameraCharacteristics.FLASH_INFO_AVAILABLE))) {
                cameras.setTorchMode(id, !lit.contains(id));
                return true;
            }
        }
        return false;
    }

    private void playPause() {
        AudioManager am = service.getSystemService(AudioManager.class);
        am.dispatchMediaKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE));
        am.dispatchMediaKeyEvent(new KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE));
    }

    private void toggleVibrate() {
        AudioManager am = service.getSystemService(AudioManager.class);
        boolean normal = am.getRingerMode() == AudioManager.RINGER_MODE_NORMAL;
        am.setRingerMode(normal ? AudioManager.RINGER_MODE_VIBRATE : AudioManager.RINGER_MODE_NORMAL);
        toast(normal ? "Mode getar nyala" : "Nada dering nyala");
    }

    private void toast(String s) {
        Toast.makeText(service, s, Toast.LENGTH_SHORT).show();
    }
}
