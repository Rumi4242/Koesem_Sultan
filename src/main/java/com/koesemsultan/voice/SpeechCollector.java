package com.koesemsultan.voice;

import com.koesemsultan.ai.KoesemBrain;
import de.maxhenkel.voicechat.api.VoicechatServerApi;
import de.maxhenkel.voicechat.api.opus.OpusDecoder;

import java.util.Arrays;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

/**
 * Sammelt die Sprache jedes Spielers (48 kHz Mono PCM).
 * Nach ~0,7 s Stille gilt ein Satz als fertig und geht an die KI.
 */
public final class SpeechCollector {
    private static final int SAMPLE_RATE = 48000;
    private static final long SILENCE_MS = 700;
    private static final int MIN_SAMPLES = (int) (SAMPLE_RATE * 0.5);
    private static final int MAX_SAMPLES = SAMPLE_RATE * 15;

    private static final Map<UUID, Buffer> BUFFERS = new ConcurrentHashMap<>();
    private static final ScheduledExecutorService TIMER = Executors.newSingleThreadScheduledExecutor(r -> {
        Thread t = new Thread(r, "Koesem-Speech");
        t.setDaemon(true);
        return t;
    });

    static {
        TIMER.scheduleAtFixedRate(SpeechCollector::flushSilent, 100, 100, TimeUnit.MILLISECONDS);
    }

    private SpeechCollector() {}

    private static final class Buffer {
        final OpusDecoder decoder;
        short[] data = new short[SAMPLE_RATE * 2];
        int size;
        long lastPacket;

        Buffer(OpusDecoder decoder) {
            this.decoder = decoder;
        }

        void append(short[] s) {
            if (size + s.length > data.length) data = Arrays.copyOf(data, Math.max(data.length * 2, size + s.length));
            System.arraycopy(s, 0, data, size, s.length);
            size += s.length;
        }

        short[] take() {
            short[] out = Arrays.copyOf(data, size);
            size = 0;
            decoder.resetState();
            return out;
        }
    }

    public static void onPacket(VoicechatServerApi api, UUID player, byte[] opus) {
        Buffer b = BUFFERS.computeIfAbsent(player, id -> new Buffer(api.createDecoder()));
        synchronized (b) {
            if (opus == null || opus.length == 0) { // Ende der Übertragung (z. B. Push-to-Talk losgelassen)
                finish(player, b);
                return;
            }
            b.append(b.decoder.decode(opus));
            b.lastPacket = System.currentTimeMillis();
            if (b.size >= MAX_SAMPLES) finish(player, b);
        }
    }

    private static void flushSilent() {
        long now = System.currentTimeMillis();
        BUFFERS.forEach((id, b) -> {
            synchronized (b) {
                if (b.size > 0 && now - b.lastPacket > SILENCE_MS) finish(id, b);
            }
        });
    }

    private static void finish(UUID player, Buffer b) {
        if (b.size == 0) return;
        short[] pcm = b.take();
        if (pcm.length < MIN_SAMPLES || rms(pcm) < 250) return; // zu kurz oder nur Rauschen
        KoesemBrain.onSpeech(player, pcm);
    }

    private static double rms(short[] pcm) {
        double sum = 0;
        for (short s : pcm) sum += (double) s * s;
        return Math.sqrt(sum / pcm.length);
    }

    public static void clear() {
        BUFFERS.values().forEach(b -> {
            try { b.decoder.close(); } catch (Exception ignored) {}
        });
        BUFFERS.clear();
    }
}
