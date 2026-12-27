package id.takik.app;

import android.animation.ValueAnimator;
import android.view.Choreographer;

/** Pegas kecil tanpa pustaka. Nilainya bisa dibelokkan di tengah jalan tanpa loncat. */
final class Spring implements Choreographer.FrameCallback {
    interface Frame { void on(float v); }

    private final Frame frame;
    private Runnable end;
    private float value, velocity, target, damping = 1f;
    private long last;
    private boolean running;

    Spring(float start, Frame frame) {
        value = target = start;
        this.frame = frame;
    }

    /** ratio 1 tanpa pantulan, di bawah 1 memantul sedikit. */
    void to(float t, float ratio, Runnable whenDone) {
        target = t;
        damping = ratio;
        end = whenDone;
        // Animasi dimatikan di setelan HP: langsung ke tujuan.
        if (!ValueAnimator.areAnimatorsEnabled()) {
            snap(t);
            if (whenDone != null) whenDone.run();
            return;
        }
        if (running) return;
        running = true;
        last = 0;
        Choreographer.getInstance().postFrameCallback(this);
    }

    /** Ikut jari 1:1, tanpa pegas. */
    void snap(float v) {
        cancel();
        value = target = v;
        velocity = 0;
        frame.on(v);
    }

    /** Kecepatan jari saat dilepas, dalam satuan nilai per detik. */
    void velocity(float v) {
        velocity = v;
    }

    void cancel() {
        running = false;
        end = null;
        Choreographer.getInstance().removeFrameCallback(this);
    }

    @Override public void doFrame(long now) {
        if (!running) return;
        float dt = last == 0 ? 1 / 60f : Math.min((now - last) / 1e9f, 1 / 30f);
        last = now;
        float k = 420f, c = 2f * damping * (float) Math.sqrt(k);
        for (int i = 0; i < 4; i++) {
            velocity += (-k * (value - target) - c * velocity) * dt / 4;
            value += velocity * dt / 4;
        }
        boolean done = Math.abs(value - target) < 0.002f && Math.abs(velocity) < 0.02f;
        if (done) {
            value = target;
            velocity = 0;
            running = false;
        }
        frame.on(value);
        if (!done) {
            Choreographer.getInstance().postFrameCallback(this);
        } else if (end != null) {
            Runnable r = end;
            end = null;
            r.run();
        }
    }
}
