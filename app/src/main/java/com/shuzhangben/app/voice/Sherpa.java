package com.shuzhangben.app.voice;

import android.content.Context;
import android.content.res.AssetManager;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import com.k2fsa.sherpa.onnx.EndpointConfig;
import com.k2fsa.sherpa.onnx.EndpointRule;
import com.k2fsa.sherpa.onnx.FeatureConfig;
import com.k2fsa.sherpa.onnx.OfflineTts;
import com.k2fsa.sherpa.onnx.OfflineTtsConfig;
import com.k2fsa.sherpa.onnx.OfflineTtsModelConfig;
import com.k2fsa.sherpa.onnx.OfflineTtsVitsModelConfig;
import com.k2fsa.sherpa.onnx.OnlineModelConfig;
import com.k2fsa.sherpa.onnx.OnlineRecognizer;
import com.k2fsa.sherpa.onnx.OnlineRecognizerConfig;
import com.k2fsa.sherpa.onnx.OnlineZipformer2CtcModelConfig;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * 离线语音底座：识别（sherpa-onnx 流式中文 Zipformer）和朗读（piper 中文 VITS）都在本机跑。
 * 模型和运行库都打进 APK，放在 assets / jniLibs 里；不联网、不调云端、不用手机自带的语音设置。
 */
public final class Sherpa {

    private static final String TAG = "Sherpa";

    public interface Cb {
        /** 在主线程回调：true 表示引擎可用。 */
        void done(boolean ok);
    }

    private static volatile Sherpa inst;

    private final AssetManager assets;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final ExecutorService worker = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "sherpa-load");
        t.setDaemon(true);
        return t;
    });

    private volatile OnlineRecognizer asr;
    private volatile OfflineTts tts;
    private boolean asrLoading;
    private boolean ttsLoading;
    private boolean asrFailed;
    private boolean ttsFailed;
    private final List<Cb> asrWaiters = new ArrayList<>();
    private final List<Cb> ttsWaiters = new ArrayList<>();

    private Sherpa(Context c) {
        assets = c.getApplicationContext().getAssets();
    }

    public static Sherpa get(Context c) {
        Sherpa s = inst;
        if (s == null) {
            synchronized (Sherpa.class) {
                s = inst;
                if (s == null) {
                    s = new Sherpa(c);
                    inst = s;
                }
            }
        }
        return s;
    }

    /** 只在 ensureAsr 返回可用之后才拿得到。 */
    public OnlineRecognizer asr() {
        return asr;
    }

    /** 只在 ensureTts 返回可用之后才拿得到。 */
    public OfflineTts tts() {
        return tts;
    }

    /** 应用启动时在后台把朗读引擎热起来，第一次点「念一遍」就不用等加载。 */
    public void warmTts() {
        ensureTts(null);
    }

    public void ensureAsr(Cb cb) {
        boolean nowOk;
        synchronized (this) {
            if (asr != null) {
                nowOk = true;
            } else if (asrFailed) {
                nowOk = false;
            } else {
                if (cb != null) asrWaiters.add(cb);
                if (!asrLoading) {
                    asrLoading = true;
                    worker.execute(this::loadAsr);
                }
                return;
            }
        }
        if (cb != null) {
            final boolean ok = nowOk;
            main.post(() -> cb.done(ok));
        }
    }

    public void ensureTts(Cb cb) {
        boolean nowOk;
        synchronized (this) {
            if (tts != null) {
                nowOk = true;
            } else if (ttsFailed) {
                nowOk = false;
            } else {
                if (cb != null) ttsWaiters.add(cb);
                if (!ttsLoading) {
                    ttsLoading = true;
                    worker.execute(this::loadTts);
                }
                return;
            }
        }
        if (cb != null) {
            final boolean ok = nowOk;
            main.post(() -> cb.done(ok));
        }
    }

    private void loadAsr() {
        OnlineRecognizer r = null;
        try {
            r = new OnlineRecognizer(assets, buildAsrConfig());
        } catch (Throwable t) {
            Log.e(TAG, "loadAsr failed", t);
        }
        final boolean ok = r != null;
        List<Cb> waiters;
        synchronized (this) {
            if (ok) asr = r;
            else asrFailed = true;
            asrLoading = false;
            waiters = new ArrayList<>(asrWaiters);
            asrWaiters.clear();
        }
        if (!waiters.isEmpty()) {
            main.post(() -> {
                for (Cb c : waiters) c.done(ok);
            });
        }
    }

    private void loadTts() {
        OfflineTts t = null;
        try {
            t = new OfflineTts(assets, buildTtsConfig());
        } catch (Throwable e) {
            Log.e(TAG, "loadTts failed", e);
        }
        final boolean ok = t != null;
        List<Cb> waiters;
        synchronized (this) {
            if (ok) tts = t;
            else ttsFailed = true;
            ttsLoading = false;
            waiters = new ArrayList<>(ttsWaiters);
            ttsWaiters.clear();
        }
        if (!waiters.isEmpty()) {
            main.post(() -> {
                for (Cb c : waiters) c.done(ok);
            });
        }
    }

    private static OnlineRecognizerConfig buildAsrConfig() {
        FeatureConfig feat = new FeatureConfig();
        feat.setSampleRate(16000);
        feat.setFeatureDim(80);

        OnlineZipformer2CtcModelConfig ctc = new OnlineZipformer2CtcModelConfig();
        ctc.setModel("asr/model.int8.onnx");

        OnlineModelConfig model = new OnlineModelConfig();
        model.setZipformer2Ctc(ctc);
        model.setTokens("asr/tokens.txt");
        model.setNumThreads(2);
        model.setDebug(false);
        model.setProvider("cpu");

        // 默认要停 2.4 秒才断句，太久了；老人说话慢，停 1.2 秒算说完。
        EndpointConfig ep = new EndpointConfig();
        ep.setRule1(new EndpointRule(false, 6.0f, 0.0f));   // 一直没人说话：6 秒后结束
        ep.setRule2(new EndpointRule(true, 1.2f, 0.0f));    // 说完了、停 1.2 秒：结束
        ep.setRule3(new EndpointRule(false, 0.0f, 15.0f));  // 最长听 15 秒

        OnlineRecognizerConfig cfg = new OnlineRecognizerConfig();
        cfg.setFeatConfig(feat);
        cfg.setModelConfig(model);
        cfg.setEndpointConfig(ep);
        cfg.setEnableEndpoint(true);
        cfg.setDecodingMethod("greedy_search");
        cfg.setMaxActivePaths(4);
        return cfg;
    }

    private static OfflineTtsConfig buildTtsConfig() {
        OfflineTtsVitsModelConfig v = new OfflineTtsVitsModelConfig();
        v.setModel("tts/voice.onnx");
        v.setLexicon("tts/lexicon.txt");
        v.setTokens("tts/tokens.txt");
        v.setNoiseScale(0.667f);
        v.setNoiseScaleW(0.8f);
        v.setLengthScale(1.0f);

        OfflineTtsModelConfig m = new OfflineTtsModelConfig();
        m.setVits(v);
        m.setNumThreads(2);
        m.setDebug(false);
        m.setProvider("cpu");

        OfflineTtsConfig c = new OfflineTtsConfig();
        c.setModel(m);
        c.setMaxNumSentences(1);
        c.setSilenceScale(0.2f);
        return c;
    }
}
