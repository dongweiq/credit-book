package com.shuzhangben.app.voice;

import android.Manifest;
import android.annotation.SuppressLint;
import android.content.Context;
import android.content.pm.PackageManager;
import android.media.AudioFormat;
import android.media.AudioRecord;
import android.media.MediaRecorder;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.Log;

import com.k2fsa.sherpa.onnx.OnlineRecognizer;
import com.k2fsa.sherpa.onnx.OnlineStream;

import java.util.Arrays;

/**
 * 应用内离线听写：麦克风 → 16k 单声道 → sherpa-onnx 流式识别 → 文字。
 * 不走系统语音识别，不弹任何系统窗口，每台手机表现一致。
 */
public final class Asr {

    public interface Listener {
        /** 主线程：边说边出的半截话。 */
        void onPartial(String text);

        /** 主线程：最终结果（可能是空串：没听到或没听清）。 */
        void onFinal(String text);

        /** 主线程：出了问题（麦克风用不了等）。 */
        void onError(String message);
    }

    private static final String TAG = "Asr";
    private static final int RATE = 16000;
    private static final int CHUNK = 1600;      // 0.1 秒一帧
    private static final int MAX_MS = 15000;    // 最长听 15 秒
    private static final int TAIL_ZEROS = 8000; // 结束时补 0.5 秒静音，把最后一个字解完

    private final Context app;
    private final OnlineRecognizer rec;
    private final Listener listener;
    private final Handler main = new Handler(Looper.getMainLooper());
    private volatile boolean running;
    private volatile boolean stopRequested;
    private volatile boolean cancelled;
    private Thread thread;

    public Asr(Context ctx, Listener l) {
        this.app = ctx.getApplicationContext();
        this.rec = Sherpa.get(ctx).asr();
        this.listener = l;
    }

    public boolean isRunning() {
        return running;
    }

    public void start() {
        if (rec == null) {
            main.post(() -> listener.onError("语音识别没准备好，用下面打字吧"));
            return;
        }
        if (app.checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            main.post(() -> listener.onError("没给麦克风权限，用下面打字吧"));
            return;
        }
        if (running) return;
        running = true;
        stopRequested = false;
        cancelled = false;
        thread = new Thread(this::loop, "asr");
        thread.setDaemon(true);
        thread.start();
    }

    /** 用户点了「说完了」：不再听，把已经说的解完。 */
    public void stop() {
        stopRequested = true;
    }

    /** 不要了：一个字都不回。 */
    public void cancel() {
        cancelled = true;
        stopRequested = true;
    }

    // 权限在 start() 里已经检查过；这里再用 try/catch 兜住个别系统在录到一半时收回权限的情况。
    @SuppressLint("MissingPermission")
    private void loop() {
        AudioRecord ar = null;
        OnlineStream stream = null;
        try {
            int min = AudioRecord.getMinBufferSize(RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT);
            if (min <= 0) {
                fail("麦克风用不了，用下面打字吧");
                return;
            }
            int buf = Math.max(min * 2, CHUNK * 2 * 4);
            try {
                ar = new AudioRecord(MediaRecorder.AudioSource.VOICE_RECOGNITION, RATE,
                        AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, buf);
            } catch (Throwable e) {
                Log.e(TAG, "AudioRecord create failed", e);
                fail("麦克风被别的应用占着或被系统拦了，用下面打字吧");
                return;
            }
            if (ar.getState() != AudioRecord.STATE_INITIALIZED) {
                fail("麦克风打不开，用下面打字吧");
                return;
            }
            stream = rec.createStream("");
            short[] pcm = new short[CHUNK];
            float[] f = new float[CHUNK];
            try {
                ar.startRecording();
            } catch (Throwable e) {
                Log.e(TAG, "startRecording failed", e);
                fail("麦克风开不了，用下面打字吧");
                return;
            }
            if (ar.getRecordingState() != AudioRecord.RECORDSTATE_RECORDING) {
                fail("麦克风开不了，用下面打字吧");
                return;
            }

            long startedAt = SystemClock.uptimeMillis();
            String last = "";
            boolean ended = false;
            while (!cancelled) {
                int n = ar.read(pcm, 0, CHUNK);
                if (n <= 0) {
                    if (n == AudioRecord.ERROR_INVALID_OPERATION || n == AudioRecord.ERROR_BAD_VALUE) {
                        fail("录音出错了，用下面打字吧");
                        return;
                    }
                    continue;
                }
                for (int i = 0; i < n; i++) f[i] = pcm[i] / 32768.0f;
                // n 不足一帧时按实际长度送（原生层按数组全长算样本数，不能带上次的旧值）
                stream.acceptWaveform(n == CHUNK ? f : Arrays.copyOf(f, n), RATE);
                while (rec.isReady(stream)) rec.decode(stream);
                final String text = clean(rec.getResult(stream).getText());
                if (!text.equals(last)) {
                    last = text;
                    main.post(() -> {
                        if (!cancelled) listener.onPartial(text);
                    });
                }
                if (rec.isEndpoint(stream)) {
                    ended = true;
                    break;
                }
                if (stopRequested) break;
                if (SystemClock.uptimeMillis() - startedAt > MAX_MS) break;
            }
            if (cancelled) return;

            if (!ended) {
                // 补一点静音再解，避免最后一个字没解出来
                for (int off = 0; off < TAIL_ZEROS; off += CHUNK) {
                    Arrays.fill(f, 0f);
                    stream.acceptWaveform(f, RATE);
                    while (rec.isReady(stream)) rec.decode(stream);
                }
            }
            final String result = clean(rec.getResult(stream).getText());
            if (!cancelled) {
                main.post(() -> {
                    if (!cancelled) listener.onFinal(result);
                });
            }
        } catch (Throwable t) {
            Log.e(TAG, "asr loop", t);
            fail("语音出了点问题，用下面打字吧");
        } finally {
            running = false;
            if (ar != null) {
                try {
                    if (ar.getRecordingState() == AudioRecord.RECORDSTATE_RECORDING) ar.stop();
                } catch (Throwable ignored) {
                }
                try {
                    ar.release();
                } catch (Throwable ignored) {
                }
            }
            if (stream != null) {
                try {
                    stream.release();
                } catch (Throwable ignored) {
                }
            }
        }
    }

    private void fail(final String msg) {
        if (cancelled) return;
        main.post(() -> {
            if (!cancelled) listener.onError(msg);
        });
    }

    private static String clean(String s) {
        if (s == null) return "";
        return s.replace(" ", "").replace("\u3000", "").trim();
    }
}
