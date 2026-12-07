package com.aerial.game;

import android.content.Context;
import android.media.AudioAttributes;
import android.media.AudioFormat;
import android.media.AudioManager;
import android.media.AudioTrack;
import android.os.Build;
import android.os.Process;
import android.util.Log;

import com.aerial.game.core.Synth;

/**
 * Streams the synthesizer to a low-latency float AudioTrack from its own high-priority thread.
 * Small buffers keep the delay between a tap and its sound to a few milliseconds.
 */
final class AudioOut implements Runnable {
    static int nativeRate(Context ctx) {
        try {
            AudioManager am = (AudioManager) ctx.getSystemService(Context.AUDIO_SERVICE);
            String s = am.getProperty(AudioManager.PROPERTY_OUTPUT_SAMPLE_RATE);
            if (s != null) return Integer.parseInt(s);
        } catch (Exception ignored) { }
        return 48000;
    }
    private static int burst(Context ctx) {
        try {
            AudioManager am = (AudioManager) ctx.getSystemService(Context.AUDIO_SERVICE);
            String s = am.getProperty(AudioManager.PROPERTY_OUTPUT_FRAMES_PER_BUFFER);
            if (s != null) return Math.max(64, Math.min(1024, Integer.parseInt(s)));
        } catch (Exception ignored) { }
        return 256;
    }

    private final Synth synth;
    private final int rate, chunk;
    private volatile boolean running;
    private Thread thread;
    private AudioTrack track;

    AudioOut(Context ctx, Synth synth) {
        this.synth = synth;
        rate = synth.sr;
        chunk = burst(ctx);
    }

    synchronized void start() {
        if (running) return;
        running = true;
        thread = new Thread(this, "aerial-audio");
        thread.start();
    }

    synchronized void stop() {
        running = false;
        if (thread != null) {
            try { thread.join(500); } catch (InterruptedException ignored) { }
            thread = null;
        }
    }

    @Override public void run() {
        Process.setThreadPriority(Process.THREAD_PRIORITY_URGENT_AUDIO);
        AudioFormat fmt = new AudioFormat.Builder()
                .setEncoding(AudioFormat.ENCODING_PCM_FLOAT)
                .setSampleRate(rate)
                .setChannelMask(AudioFormat.CHANNEL_OUT_STEREO)
                .build();
        AudioAttributes attrs = new AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_GAME)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build();
        int min = AudioTrack.getMinBufferSize(rate, AudioFormat.CHANNEL_OUT_STEREO, AudioFormat.ENCODING_PCM_FLOAT);
        int bytes = Math.max(min, chunk * 8 * 2);
        try {
            AudioTrack.Builder b = new AudioTrack.Builder().setAudioAttributes(attrs).setAudioFormat(fmt)
                    .setBufferSizeInBytes(bytes).setTransferMode(AudioTrack.MODE_STREAM);
            if (Build.VERSION.SDK_INT >= 26) b.setPerformanceMode(AudioTrack.PERFORMANCE_MODE_LOW_LATENCY);
            track = b.build();
        } catch (Exception e) {
            Log.e("Aerial", "audio unavailable", e);
            running = false;
            return;
        }
        float[] buf = new float[chunk * 2];
        track.play();
        while (running) {
            synth.render(buf, chunk);
            int off = 0;
            while (off < buf.length && running) {
                int n = track.write(buf, off, buf.length - off, AudioTrack.WRITE_BLOCKING);
                if (n < 0) { running = false; break; }
                off += n;
            }
        }
        track.pause();
        track.flush();
        track.release();
        track = null;
    }
}
