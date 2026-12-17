package com.shuzhangben.app;

import android.content.Context;
import android.media.AudioAttributes;
import android.media.AudioFormat;
import android.media.AudioTrack;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.Log;
import android.widget.Toast;

import com.k2fsa.sherpa.onnx.OfflineTts;
import com.shuzhangben.app.voice.Sherpa;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;

import kotlin.jvm.functions.Function1;

/**
 * 离线朗读：用打进包里的中文语音模型（piper「超文」）念，不用手机自带的朗读。
 * 边生成边播（第一段出来就开始出声）；新的一句会打断上一句；念完自动停。
 */
public class Speaker {

    private static final String TAG = "Speaker";
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final ExecutorService WORK = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "speak");
        t.setDaemon(true);
        return t;
    });
    private static final Object LOCK = new Object();
    private static final AtomicLong GEN = new AtomicLong();
    private static volatile AtomicBoolean current;
    private static AudioTrack track;

    private final Context app;

    public Speaker(Context ctx) {
        this.app = ctx.getApplicationContext();
    }

    /** 念一句。引擎还没好会在后台等它好；返回 false 只表示句子是空的。 */
    public boolean speak(final String text) {
        if (text == null) return false;
        final String t = text.trim();
        if (t.isEmpty()) return false;
        // 立刻打断上一句（只掐掉正在播的声音，不阻塞界面）
        final long token = GEN.incrementAndGet();
        muteCurrent();
        Sherpa.get(app).ensureTts(ok -> {
            if (!ok) {
                MAIN.post(() -> Toast.makeText(app, "离线朗读引擎没起来，看屏幕上的字吧", Toast.LENGTH_SHORT).show());
                return;
            }
            WORK.execute(() -> play(app, t, token));
        });
        return true;
    }

    /** 页面关掉时调用：停掉当前朗读。 */
    public void shutdown() {
        stopAll();
    }

    public static void stopAll() {
        GEN.incrementAndGet();
        muteCurrent();
    }

    private static void muteCurrent() {
        AtomicBoolean c = current;
        if (c != null) c.set(true);
        synchronized (LOCK) {
            if (track != null) {
                try {
                    track.pause();
                    track.flush();
                } catch (Throwable ignored) {
                }
            }
        }
    }

    private static void play(final Context ctx, final String text, final long token) {
        final OfflineTts tts = Sherpa.get(ctx).tts();
        if (tts == null || token != GEN.get()) return;
        final AtomicBoolean cancel = new AtomicBoolean(false);
        current = cancel;
        final AudioTrack[] tk = new AudioTrack[1];
        final long[] frames = new long[1]; // 已写入的音频帧数（用于等它播完再释放）

        // 每合成出一块就转成 16 位 PCM 写进 AudioTrack；返回 0 表示不要了，立即停止合成。
        Function1<float[], Integer> sink = new Function1<float[], Integer>() {
            @Override
            public Integer invoke(float[] chunk) {
                if (chunk == null || chunk.length == 0) return 1;
                if (cancel.get() || token != GEN.get()) return 0;
                try {
                    if (tk[0] == null) {
                        int rate = tts.sampleRate();
                        int min = AudioTrack.getMinBufferSize(rate, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT);
                        if (min <= 0) min = 4096;
                        AudioTrack t = new AudioTrack.Builder()
                                .setAudioAttributes(new AudioAttributes.Builder()
                                        .setUsage(AudioAttributes.USAGE_MEDIA)
                                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                                        .build())
                                .setAudioFormat(new AudioFormat.Builder()
                                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                                        .setSampleRate(rate)
                                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                                        .build())
                                .setBufferSizeInBytes(Math.max(min * 2, 8192))
                                .setTransferMode(AudioTrack.MODE_STREAM)
                                .build();
                        if (t.getState() != AudioTrack.STATE_INITIALIZED) {
                            t.release();
                            return 0;
                        }
                        t.play();
                        tk[0] = t;
                        synchronized (LOCK) {
                            track = t;
                        }
                        if (cancel.get() || token != GEN.get()) return 0;
                    }
                    short[] pcm = new short[chunk.length];
                    for (int i = 0; i < chunk.length; i++) {
                        float v = chunk[i];
                        if (v > 1f) v = 1f;
                        else if (v < -1f) v = -1f;
                        pcm[i] = (short) (v * 32767f);
                    }
                    int off = 0;
                    while (off < pcm.length) {
                        if (cancel.get() || token != GEN.get()) return 0;
                        int w = tk[0].write(pcm, off, pcm.length - off, AudioTrack.WRITE_BLOCKING);
                        if (w <= 0) return 0;
                        off += w;
                    }
                    frames[0] += pcm.length;
                    return 1;
                } catch (Throwable t) {
                    Log.e(TAG, "play chunk", t);
                    return 0;
                }
            }
        };

        try {
            tts.generateWithCallback(text, 0, 1.0f, sink);
        } catch (Throwable t) {
            Log.e(TAG, "tts generate", t);
        } finally {
            AudioTrack t = tk[0];
            if (t != null) {
                // 合成完后，缓冲里还有没播完的声音：等它播完再释放，不然最后几个字会被掐掉。
                if (!cancel.get() && token == GEN.get()) {
                    try {
                        long deadline = SystemClock.uptimeMillis() + 30000L;
                        while (!cancel.get() && token == GEN.get()
                                && t.getPlaybackHeadPosition() < frames[0]
                                && SystemClock.uptimeMillis() < deadline) {
                            Thread.sleep(20);
                        }
                        if (!cancel.get() && token == GEN.get()) Thread.sleep(60);
                    } catch (Throwable ignored) {
                    }
                }
                try {
                    t.stop();
                } catch (Throwable ignored) {
                }
                try {
                    t.release();
                } catch (Throwable ignored) {
                }
                synchronized (LOCK) {
                    if (track == t) track = null;
                }
            }
        }
    }
}
