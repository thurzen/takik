package id.takik.app;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.ContentValues;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.media.MediaRecorder;
import android.net.Uri;
import android.os.Build;
import android.os.IBinder;
import android.os.ParcelFileDescriptor;
import android.provider.MediaStore;
import android.widget.Toast;
import java.io.IOException;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

public final class RecordService extends Service {
    static boolean running;
    private static final String STOP = "stop";
    private static final String DIR = Build.VERSION.SDK_INT >= 31 ? "Recordings" : "Music";

    private MediaRecorder recorder;
    private ParcelFileDescriptor file;
    private Uri uri;

    @Override public int onStartCommand(Intent i, int flags, int id) {
        if (i != null && STOP.equals(i.getAction())) {
            stopSelf();
            return START_NOT_STICKY;
        }
        try {
            if (Build.VERSION.SDK_INT >= 30) {
                startForeground(1, notification(), ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE);
            } else {
                startForeground(1, notification());
            }
            if (recorder == null) begin();
        } catch (IOException | RuntimeException e) {
            discard();
            toast("Gagal merekam. Mikrofon mungkin sedang dipakai aplikasi lain.");
            stopSelf();
        }
        return START_NOT_STICKY;
    }

    private void begin() throws IOException {
        ContentValues v = new ContentValues();
        String name = "Takik " + new SimpleDateFormat("yyyy-MM-dd HH.mm.ss", Locale.ROOT).format(new Date());
        v.put(MediaStore.MediaColumns.DISPLAY_NAME, name + ".m4a");
        v.put(MediaStore.MediaColumns.MIME_TYPE, "audio/mp4");
        v.put(MediaStore.MediaColumns.RELATIVE_PATH, DIR + "/Takik");
        v.put(MediaStore.MediaColumns.IS_PENDING, 1);
        uri = getContentResolver().insert(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, v);
        if (uri == null) throw new IOException("MediaStore menolak berkas");
        file = getContentResolver().openFileDescriptor(uri, "rw");
        recorder = new MediaRecorder();
        recorder.setAudioSource(MediaRecorder.AudioSource.MIC);
        recorder.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4);
        recorder.setAudioEncoder(MediaRecorder.AudioEncoder.AAC);
        recorder.setAudioSamplingRate(44100);
        recorder.setAudioEncodingBitRate(128000);
        recorder.setOutputFile(file.getFileDescriptor());
        recorder.prepare();
        recorder.start();
        running = true;
        toast("Mulai merekam suara");
    }

    @Override public void onDestroy() {
        if (running) {
            running = false;
            try {
                recorder.stop();
                recorder.release();
                recorder = null;
                closeFile();
                ContentValues v = new ContentValues();
                v.put(MediaStore.MediaColumns.IS_PENDING, 0);
                getContentResolver().update(uri, v, null, null);
                toast("Rekaman tersimpan di " + DIR + "/Takik");
            } catch (RuntimeException e) { // stop() gagal bila belum ada suara yang terekam
                discard();
                toast("Rekaman terlalu pendek, tidak disimpan");
            }
        }
        super.onDestroy();
    }

    private void discard() {
        if (recorder != null) recorder.release();
        recorder = null;
        closeFile();
        if (uri != null) getContentResolver().delete(uri, null, null);
        uri = null;
    }

    private void closeFile() {
        try {
            if (file != null) file.close();
        } catch (IOException ignored) {
            // Data sudah ditulis oleh MediaRecorder.
        }
        file = null;
    }

    private Notification notification() {
        getSystemService(NotificationManager.class).createNotificationChannel(
            new NotificationChannel("record", "Perekaman suara", NotificationManager.IMPORTANCE_LOW));
        PendingIntent stop = PendingIntent.getService(this, 0,
            new Intent(this, RecordService.class).setAction(STOP), PendingIntent.FLAG_IMMUTABLE);
        return new Notification.Builder(this, "record")
            .setSmallIcon(R.drawable.ic_mic)
            .setContentTitle("Merekam suara")
            .setUsesChronometer(true)
            .setOngoing(true)
            .addAction(new Notification.Action.Builder(null, "Berhenti dan simpan", stop).build())
            .build();
    }

    private void toast(String s) {
        Toast.makeText(this, s, Toast.LENGTH_SHORT).show();
    }

    @Override public IBinder onBind(Intent i) {
        return null;
    }
}
