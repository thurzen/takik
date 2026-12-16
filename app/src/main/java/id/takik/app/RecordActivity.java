package id.takik.app;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Bundle;
import android.widget.Toast;

/** Layar tak terlihat: Android hanya mengizinkan mikrofon dinyalakan dari aplikasi yang sedang tampil. */
public final class RecordActivity extends Activity {
    private boolean asked;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        asked = b != null;
    }

    @Override protected void onResume() {
        super.onResume();
        if (granted()) {
            startForegroundService(new Intent(this, RecordService.class));
            finish();
        } else if (!asked) {
            asked = true;
            requestPermissions(Build.VERSION.SDK_INT >= 33
                ? new String[] {Manifest.permission.RECORD_AUDIO, Manifest.permission.POST_NOTIFICATIONS}
                : new String[] {Manifest.permission.RECORD_AUDIO}, 1);
        }
    }

    @Override public void onRequestPermissionsResult(int code, String[] p, int[] r) {
        if (granted()) return; // onResume melanjutkan
        Toast.makeText(this, "Izinkan mikrofon di info aplikasi Takik untuk merekam", Toast.LENGTH_LONG).show();
        finish();
    }

    private boolean granted() {
        return checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED;
    }
}
