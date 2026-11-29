package com.koesemsultan.ai;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;

public final class AudioUtil {
    private AudioUtil() {}

    /** Mono 16-bit PCM -> WAV-Datei. */
    public static byte[] toWav(short[] pcm, int sampleRate) {
        int dataLen = pcm.length * 2;
        ByteBuffer b = ByteBuffer.allocate(44 + dataLen).order(ByteOrder.LITTLE_ENDIAN);
        b.put("RIFF".getBytes()).putInt(36 + dataLen).put("WAVE".getBytes());
        b.put("fmt ".getBytes()).putInt(16).putShort((short) 1).putShort((short) 1)
                .putInt(sampleRate).putInt(sampleRate * 2).putShort((short) 2).putShort((short) 16);
        b.put("data".getBytes()).putInt(dataLen);
        for (short s : pcm) b.putShort(s);
        return b.array();
    }

    public static short[] bytesToShorts(byte[] bytes) {
        short[] out = new short[bytes.length / 2];
        ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer().get(out);
        return out;
    }

    /** Beliebige Abtastrate -> 48 kHz (lineare Interpolation). */
    public static short[] resampleTo48k(short[] in, int rate) {
        if (rate == 48000 || in.length == 0) return in;
        if (rate == 24000) return upsample24to48(in);
        int outLen = (int) ((long) in.length * 48000 / rate);
        short[] out = new short[outLen];
        double step = (double) rate / 48000.0;
        for (int i = 0; i < outLen; i++) {
            double pos = i * step;
            int a = (int) pos;
            int b = Math.min(a + 1, in.length - 1);
            double f = pos - a;
            out[i] = (short) Math.round(in[a] * (1 - f) + in[b] * f);
        }
        return out;
    }

    /** 24 kHz -> 48 kHz (lineare Interpolation). */
    public static short[] upsample24to48(short[] in) {
        short[] out = new short[in.length * 2];
        for (int i = 0; i < in.length; i++) {
            short a = in[i];
            short b = i + 1 < in.length ? in[i + 1] : a;
            out[2 * i] = a;
            out[2 * i + 1] = (short) ((a + b) / 2);
        }
        return out;
    }
}
