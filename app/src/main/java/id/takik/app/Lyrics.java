package id.takik.app;

import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.json.JSONArray;
import org.json.JSONObject;

/**
 * Lirik dari lrclib.net. Satu-satunya pemakaian internet di Takik: hanya judul, artis, dan durasi
 * yang dikirim, dan hanya selama panel lirik dibuka. Hasilnya disimpan di memori saja.
 */
final class Lyrics {
    static final class Line {
        final long at;
        final String text;
        Line(long at, String text) { this.at = at; this.text = text; }
    }

    /** synced berisi baris berwaktu; bila kosong, plain mungkin berisi teks biasa. */
    static final class Result {
        final List<Line> synced = new ArrayList<>();
        String plain = "";
        boolean failed;
    }

    private static final Map<String, Result> CACHE = new LinkedHashMap<String, Result>(16, 0.75f, true) {
        @Override protected boolean removeEldestEntry(Map.Entry<String, Result> e) { return size() > 20; }
    };
    private static final ExecutorService IO = Executors.newSingleThreadExecutor();
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final Pattern STAMP = Pattern.compile("\\[(\\d+):(\\d+(?:\\.\\d+)?)\\]");

    static void find(String title, String artist, long durationMs, Consumer<Result> done) {
        // Buang tambahan seperti (Official Video) yang membuat pencarian gagal.
        String clean = title.replaceAll("\\s*[\\(\\[][^\\)\\]]*(?i:official|video|audio|lyric|lirik|remaster)[^\\)\\]]*[\\)\\]]", "").trim();
        String key = clean + '\n' + artist;
        Result known = CACHE.get(key);
        if (known != null) {
            done.accept(known);
            return;
        }
        IO.execute(() -> {
            Result r = fetch(clean, artist, durationMs / 1000);
            MAIN.post(() -> {
                if (!r.failed) CACHE.put(key, r);
                done.accept(r);
            });
        });
    }

    private static Result fetch(String title, String artist, long seconds) {
        Result r = new Result();
        try {
            Uri url = Uri.parse("https://lrclib.net/api/search").buildUpon()
                .appendQueryParameter("track_name", title)
                .appendQueryParameter("artist_name", artist).build();
            JSONArray all = new JSONArray(get(url.toString()));
            JSONObject best = null;
            long bestScore = Long.MAX_VALUE;
            for (int i = 0; i < all.length(); i++) {
                JSONObject o = all.getJSONObject(i);
                long off = seconds > 0 ? Math.abs(Math.round(o.optDouble("duration", 0)) - seconds) : 0;
                // Versi dengan durasi jauh berbeda pasti tidak pas waktunya.
                long score = (text(o, "syncedLyrics").isEmpty() || off > 5 ? 1000 : 0) + off;
                if (score < bestScore) {
                    best = o;
                    bestScore = score;
                }
            }
            if (best == null) return r;
            r.plain = text(best, "plainLyrics");
            if (bestScore < 1000) parse(text(best, "syncedLyrics"), r.synced);
        } catch (Exception e) {
            r.failed = true;
        }
        return r;
    }

    private static String text(JSONObject o, String name) {
        return o.isNull(name) ? "" : o.optString(name);
    }

    static void parse(String lrc, List<Line> out) {
        for (String row : lrc.split("\n")) {
            Matcher m = STAMP.matcher(row);
            List<Long> times = new ArrayList<>();
            int end = 0;
            while (m.find() && m.start() == end) {
                times.add(Long.parseLong(m.group(1)) * 60000 + Math.round(Double.parseDouble(m.group(2)) * 1000));
                end = m.end();
            }
            String words = row.substring(end).trim();
            for (long t : times) out.add(new Line(t, words.isEmpty() ? "♪" : words));
        }
        Collections.sort(out, (a, b) -> Long.compare(a.at, b.at));
    }

    private static String get(String address) throws IOException {
        HttpURLConnection c = (HttpURLConnection) new URL(address).openConnection();
        c.setConnectTimeout(8000);
        c.setReadTimeout(8000);
        c.setRequestProperty("User-Agent", "Takik (https://github.com/thurzen/takik)");
        try (InputStream in = c.getInputStream()) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buffer = new byte[8192];
            for (int n; (n = in.read(buffer)) > 0;) {
                out.write(buffer, 0, n);
                if (out.size() > 2_000_000) throw new IOException("Jawaban terlalu besar");
            }
            return out.toString("UTF-8");
        } finally {
            c.disconnect();
        }
    }
}
