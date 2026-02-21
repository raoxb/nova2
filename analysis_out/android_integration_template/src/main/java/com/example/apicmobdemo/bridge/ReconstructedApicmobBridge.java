package com.example.apicmobdemo.bridge;

// Reconstructed from testBQ_nv_0915.apk analysis artifacts.
// Purpose: readable, behavior-equivalent model of the WebView JS bridge "apicmob".
// Note: external services are represented as interfaces to keep the logic explicit.

import android.graphics.Bitmap;
import android.graphics.Path;
import android.graphics.PathMeasure;
import android.graphics.PointF;
import android.os.SystemClock;
import android.util.Base64;
import android.view.InputDevice;
import android.view.MotionEvent;
import android.webkit.JavascriptInterface;
import android.webkit.WebView;
import org.json.JSONObject;

import java.io.BufferedWriter;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileWriter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Random;
import java.util.Timer;
import java.util.TimerTask;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

public class ReconstructedApicmobBridge {

    public interface UiThread {
        void runOnUiThread(Runnable r);
        void post(Runnable r);
        void postDelayed(Runnable r, long delayMs);
    }

    public interface DeviceInfo {
        String getGaid();
    }

    public interface Backend {
        String getGatewayBase();
        void reportDone(String gatewayBase, String sessionId, String result) throws Exception;
        void uploadEvents(String gatewayBase, String sessionId, List<String> events) throws Exception;
        void uploadLogs(String gatewayBase, String sessionId, List<String> logs) throws Exception;
        boolean isSignalingConnected();
        void reportSignalingStatus(String sessionId, SignalStatus status, String currentUrl, SignalCallback cb);
    }

    public interface SignalCallback {
        void onComplete(boolean success, Exception error);
    }

    public interface ScreenshotSource {
        Bitmap capture();
        void release();
    }

    public enum SignalStatus {
        UNKNOWN,
        IN_LANDING,
        OTHER
    }

    public static final class HumanScrollPersona {
        public static final class Snapshot {
            final float speedBias;
            final float jitterBias;
            final float pressureBias;
            final float arcBias;
            final float pauseBias;
            final float overshootBias;
            final float orientationBias;
            final float handedness;

            Snapshot(
                    float speedBias,
                    float jitterBias,
                    float pressureBias,
                    float arcBias,
                    float pauseBias,
                    float overshootBias,
                    float orientationBias,
                    float handedness
            ) {
                this.speedBias = speedBias;
                this.jitterBias = jitterBias;
                this.pressureBias = pressureBias;
                this.arcBias = arcBias;
                this.pauseBias = pauseBias;
                this.overshootBias = overshootBias;
                this.orientationBias = orientationBias;
                this.handedness = handedness;
            }
        }

        public static final class GestureStats {
            int frames;
            int stickyFrames;
            int correctiveBursts;
            int multiTouchBursts;
            int edgeTouchEvents;
            int misTouchEvents;
            long sumFrameMs;
            float avgPressure;
            float avgSize;
            float avgJitterMag;
            float maxJitterMag;
            float avgSpeedPx;
            float overshootAmountPx;
        }

        private final Object lock = new Object();
        private float speedBias;
        private float jitterBias;
        private float pressureBias;
        private float arcBias;
        private float pauseBias;
        private float overshootBias;
        private float orientationBias;
        private float handedness;

        private HumanScrollPersona() {
        }

        public static HumanScrollPersona forSession(String sessionId) {
            long seed = sessionId == null ? SystemClock.elapsedRealtime() : sessionId.hashCode() * 2654435761L;
            Random r = new Random(seed);
            HumanScrollPersona p = new HumanScrollPersona();
            p.speedBias = 0.90f + r.nextFloat() * 0.24f;       // 0.90 - 1.14
            p.jitterBias = 0.82f + r.nextFloat() * 0.36f;      // 0.82 - 1.18
            p.pressureBias = 0.88f + r.nextFloat() * 0.30f;    // 0.88 - 1.18
            p.arcBias = 0.86f + r.nextFloat() * 0.32f;         // 0.86 - 1.18
            p.pauseBias = 0.75f + r.nextFloat() * 0.60f;       // 0.75 - 1.35
            p.overshootBias = 0.72f + r.nextFloat() * 0.66f;   // 0.72 - 1.38
            p.orientationBias = (r.nextFloat() - 0.5f) * 0.35f;
            p.handedness = (r.nextFloat() - 0.5f) * 1.0f;      // [-0.5, 0.5]
            return p;
        }

        public Snapshot snapshot() {
            synchronized (lock) {
                return new Snapshot(
                        speedBias,
                        jitterBias,
                        pressureBias,
                        arcBias,
                        pauseBias,
                        overshootBias,
                        orientationBias,
                        handedness
                );
            }
        }

        public void updateFromGesture(GestureStats g) {
            if (g == null || g.frames <= 0) {
                return;
            }
            float avgFrame = g.sumFrameMs > 0 ? (g.sumFrameMs * 1.0f / g.frames) : 16.0f;
            float stickyRatio = g.stickyFrames / (float) g.frames;
            float correctiveRatio = g.correctiveBursts / (float) g.frames;
            float multiTouchRatio = g.multiTouchBursts / (float) g.frames;
            float edgeRatio = g.edgeTouchEvents / (float) g.frames;
            float misTouchRatio = g.misTouchEvents / (float) g.frames;
            synchronized (lock) {
                float targetSpeed = clamp(avgFrame > 19.0f ? 1.08f : 0.97f, 0.82f, 1.22f);
                float targetJitter = clamp(0.90f + (g.avgJitterMag / 5.5f), 0.75f, 1.30f);
                float targetPressure = clamp(0.88f + (g.avgPressure * 0.34f) + (multiTouchRatio * 0.10f), 0.80f, 1.28f);
                float targetPause = clamp(
                        0.78f + (stickyRatio * 1.05f) + (correctiveRatio * 0.60f) + (misTouchRatio * 0.70f),
                        0.72f,
                        1.45f
                );
                float targetArc = clamp(0.84f + (g.maxJitterMag / 9.0f) + (edgeRatio * 0.40f), 0.78f, 1.30f);
                float targetOvershoot = clamp(0.82f + (g.overshootAmountPx / 40.0f), 0.70f, 1.40f);
                float targetOrientation = clamp(orientationBias * 0.85f, -0.45f, 0.45f);

                speedBias = lerp(speedBias, targetSpeed, 0.08f);
                jitterBias = lerp(jitterBias, targetJitter, 0.07f);
                pressureBias = lerp(pressureBias, targetPressure, 0.07f);
                pauseBias = lerp(pauseBias, targetPause, 0.08f);
                arcBias = lerp(arcBias, targetArc, 0.06f);
                overshootBias = lerp(overshootBias, targetOvershoot, 0.07f);
                orientationBias = lerp(orientationBias, targetOrientation, 0.05f);

                speedBias = clamp(speedBias, 0.78f, 1.28f);
                jitterBias = clamp(jitterBias, 0.70f, 1.35f);
                pressureBias = clamp(pressureBias, 0.75f, 1.35f);
                pauseBias = clamp(pauseBias, 0.65f, 1.55f);
                arcBias = clamp(arcBias, 0.74f, 1.35f);
                overshootBias = clamp(overshootBias, 0.65f, 1.45f);
                orientationBias = clamp(orientationBias, -0.50f, 0.50f);
            }
        }

        private static float lerp(float a, float b, float t) {
            return a + ((b - a) * t);
        }

        private static float clamp(float v, float lo, float hi) {
            return Math.max(lo, Math.min(hi, v));
        }
    }

    public static abstract class ApicmobBridgeBase {
        protected static final String BRIDGE_NAME = "apicmob";

        protected final WebView webView;
        protected final UiThread ui;
        protected final Backend backend;
        protected final DeviceInfo deviceInfo;
        protected final Timer flushTimer = new Timer();
        protected final List<String> eventQueue = Collections.synchronizedList(new ArrayList<>());
        protected final List<String> logQueue = Collections.synchronizedList(new ArrayList<>());

        protected volatile JSONObject config;
        protected final String sessionId;
        protected volatile long bridgeTime;
        protected volatile boolean firstPageFinished = true;
        protected volatile GestureScrollTask currentScrollTask;
        protected long flushTick = 0;
        protected volatile GestureScrollTask.ScrollProfile scrollProfile = GestureScrollTask.ScrollProfile.NATURAL;
        protected final HumanScrollPersona scrollPersona;
        protected volatile GestureScrollTask.BehaviorConfig scrollBehaviorConfig = GestureScrollTask.BehaviorConfig.defaults();

        protected ApicmobBridgeBase(
                WebView webView,
                JSONObject config,
                String sessionId,
                UiThread ui,
                Backend backend,
                DeviceInfo deviceInfo
        ) {
            this.webView = webView;
            this.config = config;
            this.sessionId = sessionId;
            this.ui = ui;
            this.backend = backend;
            this.deviceInfo = deviceInfo;
            this.scrollPersona = HumanScrollPersona.forSession(sessionId);
        }

        public void attach() {
            webView.addJavascriptInterface(this, BRIDGE_NAME);
            initCapture();
            startFlushLoop();
        }

        protected abstract void initCapture();
        protected abstract Bitmap captureBitmap();
        protected abstract void onUpdateSignalStatus(int status);
        protected abstract boolean signalingEnabled();
        protected abstract void releaseCapture();

        public void setScrollProfile(GestureScrollTask.ScrollProfile profile) {
            if (profile != null) {
                this.scrollProfile = profile;
            }
        }

        public void setScrollBehaviorConfig(GestureScrollTask.BehaviorConfig behaviorConfig) {
            if (behaviorConfig != null) {
                this.scrollBehaviorConfig = behaviorConfig.copy();
            }
        }

        protected void startFlushLoop() {
            flushTimer.schedule(new TimerTask() {
                @Override
                public void run() {
                    flushQueues();
                }
            }, 1000L, 4000L);
        }

        protected void flushQueues() {
            if (!eventQueue.isEmpty()) {
                List<String> copy = new ArrayList<>(eventQueue);
                try {
                    backend.uploadEvents(backend.getGatewayBase(), sessionId, copy);
                    eventQueue.removeAll(copy);
                } catch (Exception ignore) {
                }
            }
            if (!logQueue.isEmpty() && (flushTick % 8 == 0)) {
                List<String> copy = new ArrayList<>(logQueue);
                try {
                    backend.uploadLogs(backend.getGatewayBase(), sessionId, copy);
                    logQueue.removeAll(copy);
                } catch (Exception ignore) {
                }
            }
            flushTick++;
        }

        protected void shutdown() {
            ui.post(() -> {
                try {
                    webView.removeJavascriptInterface(BRIDGE_NAME);
                } catch (Exception ignore) {
                }
                try {
                    webView.destroy();
                } catch (Exception ignore) {
                }
            });
            releaseCapture();
            new Thread(() -> {
                SystemClock.sleep(60000L);
                flushTimer.cancel();
            }).start();
        }

        @JavascriptInterface
        public void back() {
            if (webView.canGoBack()) {
                webView.goBack();
            }
        }

        @JavascriptInterface
        public void debugLog(String s) {
            // original behavior: local logging only
        }

        @JavascriptInterface
        public String detectCloseBtn() {
            // original code returns empty string (stub)
            return "";
        }

        @JavascriptInterface
        public void done(String result) {
            try {
                backend.reportDone(backend.getGatewayBase(), sessionId, result == null ? "" : result);
            } catch (Exception ignore) {
            }
            shutdown();
        }

        @JavascriptInterface
        public String getConfig() {
            return config.toString();
        }

        @JavascriptInterface
        public String getGAID() {
            String gaid = deviceInfo.getGaid();
            return gaid == null ? "" : gaid;
        }

        @JavascriptInterface
        public long getTime() {
            return bridgeTime;
        }

        @JavascriptInterface
        public boolean isSignaling() {
            return signalingEnabled();
        }

        @JavascriptInterface
        public String screenshot() {
            Bitmap bmp = captureBitmap();
            if (bmp == null) {
                return "";
            }
            try {
                ByteArrayOutputStream out = new ByteArrayOutputStream();
                bmp.compress(Bitmap.CompressFormat.PNG, 100, out);
                return Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP);
            } catch (Exception ignore) {
                return "";
            }
        }

        @JavascriptInterface
        public boolean scroll(float x1, float y1, float x2, float y2, long durationMs) {
            if (currentScrollTask != null && currentScrollTask.isRunning()) {
                return false;
            }
            currentScrollTask = new GestureScrollTask(
                    webView,
                    new PointF(x1, y1),
                    new PointF(x2, y2),
                    durationMs,
                    ui,
                    scrollProfile,
                    scrollPersona,
                    scrollBehaviorConfig
            );
            new Thread(currentScrollTask).start();
            return true;
        }

        @JavascriptInterface
        public void setConfig(String cfg, String unused) {
            try {
                config = new JSONObject(cfg == null ? "{}" : cfg);
            } catch (Throwable ignore) {
            }
        }

        @JavascriptInterface
        public void setScrollBehaviorConfig(String json) {
            scrollBehaviorConfig = GestureScrollTask.BehaviorConfig.fromJson(json);
        }

        @JavascriptInterface
        public String getScrollBehaviorConfig() {
            return scrollBehaviorConfig.toJson().toString();
        }

        @JavascriptInterface
        public void setTime(long t) {
            bridgeTime = t;
        }

        @JavascriptInterface
        public void touch(float x, float y) {
            ui.post(() -> injectTap(new PointF(x, y)));
        }

        @JavascriptInterface
        public void updateSignalStatus(int status) {
            onUpdateSignalStatus(status);
        }

        @JavascriptInterface
        public void upload_event(String s) {
            if (s != null) {
                eventQueue.add(s);
            }
        }

        @JavascriptInterface
        public void upload_log(String s) {
            if (s != null) {
                logQueue.add(s);
            }
        }

        protected void injectTap(PointF p) {
            long down = System.currentTimeMillis();
            Random random = new Random(SystemClock.elapsedRealtime());
            long up = down + 60 + random.nextInt(100);
            PointF jitter = new PointF((p.x + 3.0f) - random.nextInt(7), (p.y + 3.0f) - random.nextInt(7));
            webView.dispatchTouchEvent(MotionEvent.obtain(down, up, MotionEvent.ACTION_DOWN, p.x, p.y, 0));
            MotionEvent upEvent = MotionEvent.obtain(down, up, MotionEvent.ACTION_UP, jitter.x, jitter.y, 0);
            webView.dispatchTouchEvent(upEvent);
            upEvent.recycle();
        }
    }

    public static class SignalingApicmobBridge extends ApicmobBridgeBase {
        private final ScreenshotSource source;
        private volatile boolean inLandingReported = false;

        public SignalingApicmobBridge(
                WebView webView,
                JSONObject config,
                String sessionId,
                UiThread ui,
                Backend backend,
                DeviceInfo deviceInfo,
                ScreenshotSource source
        ) {
            super(webView, config, sessionId, ui, backend, deviceInfo);
            this.source = source;
        }

        @Override
        protected void initCapture() {
            // original creates signaling capture helper and delays init
        }

        @Override
        protected Bitmap captureBitmap() {
            return source.capture();
        }

        @Override
        protected void onUpdateSignalStatus(int status) {
            SignalStatus mapped = status == 1 ? SignalStatus.IN_LANDING : SignalStatus.OTHER;
            if (inLandingReported && mapped == SignalStatus.IN_LANDING) {
                return;
            }
            String url = mapped == SignalStatus.IN_LANDING && webView.getUrl() != null ? webView.getUrl() : "";
            backend.reportSignalingStatus(sessionId, mapped, url, (ok, error) -> {
                if (ok && mapped == SignalStatus.IN_LANDING) {
                    inLandingReported = true;
                }
            });
        }

        @Override
        protected boolean signalingEnabled() {
            return backend.isSignalingConnected();
        }

        @Override
        protected void releaseCapture() {
            source.release();
        }
    }

    public static class LocalApicmobBridge extends ApicmobBridgeBase {
        private final ScreenshotSource source;
        private final Runnable onFinished;

        public LocalApicmobBridge(
                WebView webView,
                JSONObject config,
                String sessionId,
                UiThread ui,
                Backend backend,
                DeviceInfo deviceInfo,
                ScreenshotSource source,
                Runnable onFinished
        ) {
            super(webView, config, sessionId, ui, backend, deviceInfo);
            this.source = source;
            this.onFinished = onFinished;
        }

        @Override
        protected void initCapture() {
            // original creates local screenshot helper and delays startup
        }

        @Override
        protected Bitmap captureBitmap() {
            return source.capture();
        }

        @Override
        protected void onUpdateSignalStatus(int status) {
            // original local branch: no-op
        }

        @Override
        protected boolean signalingEnabled() {
            return false;
        }

        @Override
        protected void releaseCapture() {
            try {
                source.release();
            } catch (Exception ignore) {
            }
            SystemClock.sleep(1000L);
            onFinished.run();
        }
    }

    public static class GestureScrollTask implements Runnable {
        public enum ScrollProfile {
            NATURAL,
            AGGRESSIVE
        }

        private enum EndMode {
            DIRECT_UP,
            SETTLE_AND_UP,
            MICRO_REBOUND
        }

        private static final ScrollProfile DEFAULT_PROFILE = ScrollProfile.NATURAL;
        private static final int FEEDBACK_SAMPLE_EVERY = 2;
        private static final int EDGE_NONE = 0;
        private static final int EDGE_LEFT = 1;
        private static final int EDGE_RIGHT = 2;
        private static final int EDGE_TOP = 3;
        private static final int EDGE_BOTTOM = 4;

        private final WebView webView;
        private final PointF from;
        private final PointF to;
        private final PointF mid1;
        private final PointF mid2;
        private final PointF overshoot;
        private final long durationMs;
        private final UiThread ui;
        private final Random random = new Random(SystemClock.elapsedRealtime());
        private volatile boolean running = true;
        private final boolean useOvershoot;
        private final ScrollProfile profile;
        private final HumanScrollPersona persona;
        private final HumanScrollPersona.Snapshot personaSnapshot;
        private final BehaviorConfig behaviorConfig;
        private final EndMode endMode;

        private static final class ScrollSnapshot {
            final int x;
            final int y;
            final long atMs;

            ScrollSnapshot(int x, int y, long atMs) {
                this.x = x;
                this.y = y;
                this.atMs = atMs;
            }
        }

        private static final class ViewMetrics {
            final int width;
            final int height;

            ViewMetrics(int width, int height) {
                this.width = width;
                this.height = height;
            }

            boolean valid() {
                return width > 2 && height > 2;
            }
        }

        private static final class SecondaryFingerState {
            boolean active;
            int pointerId = 1;
            float x;
            float y;
            float offsetX;
            float offsetY;
            int framesLeft;
        }

        private static final class ContactSample {
            float pressure;
            float size;
            float orientation;
            float touchMajor;
            float touchMinor;
            float toolMajor;
            float toolMinor;
            int toolType = MotionEvent.TOOL_TYPE_FINGER;
        }

        public static final class BehaviorConfig {
            public static final class ProfileParams {
                float multiTouchStartProb;
                float multiTouchMinDistancePx;
                float multiTouchStartProgressMin;
                float multiTouchStartProgressMax;
                int multiTouchFramesMin;
                int multiTouchFramesMax;

                float edgeEpisodeChance;
                float edgeEpisodeProgressMin;
                float edgeEpisodeProgressMax;
                int edgeEpisodeFramesMin;
                int edgeEpisodeFramesMax;
                float edgeBiasStrengthBase;
                float edgeBiasStrengthVar;
                float edgeBiasBandPx;
                float edgeNearBandPx;

                float misTouchChance;
                float misTouchProgressMin;
                float misTouchProgressMax;
                float misTouchLateralMinPx;
                float misTouchLateralVarPx;
                int misTouchCooldownMin;
                int misTouchCooldownMax;

                float correctiveChance;

                float secondaryBaseLateral;
                float secondaryLateralVar;
                float secondaryForwardMin;
                float secondaryForwardMax;
                float secondaryRelax;
                float secondaryDriftNoise;

                static ProfileParams defaults(boolean aggressive) {
                    ProfileParams p = new ProfileParams();
                    p.multiTouchStartProb = aggressive ? 0.085f : 0.050f;
                    p.multiTouchMinDistancePx = 95.0f;
                    p.multiTouchStartProgressMin = 0.12f;
                    p.multiTouchStartProgressMax = 0.92f;
                    p.multiTouchFramesMin = 2;
                    p.multiTouchFramesMax = aggressive ? 6 : 4;

                    p.edgeEpisodeChance = aggressive ? 0.11f : 0.07f;
                    p.edgeEpisodeProgressMin = 0.10f;
                    p.edgeEpisodeProgressMax = 0.94f;
                    p.edgeEpisodeFramesMin = 1;
                    p.edgeEpisodeFramesMax = aggressive ? 5 : 3;
                    p.edgeBiasStrengthBase = aggressive ? 0.52f : 0.42f;
                    p.edgeBiasStrengthVar = 0.16f;
                    p.edgeBiasBandPx = aggressive ? 9.5f : 7.0f;
                    p.edgeNearBandPx = aggressive ? 12.0f : 8.0f;

                    p.misTouchChance = aggressive ? 0.055f : 0.028f;
                    p.misTouchProgressMin = 0.10f;
                    p.misTouchProgressMax = 0.95f;
                    p.misTouchLateralMinPx = aggressive ? 10.0f : 7.0f;
                    p.misTouchLateralVarPx = 16.0f;
                    p.misTouchCooldownMin = 2;
                    p.misTouchCooldownMax = aggressive ? 5 : 4;

                    p.correctiveChance = aggressive ? 0.09f : 0.05f;

                    p.secondaryBaseLateral = aggressive ? 14.0f : 11.0f;
                    p.secondaryLateralVar = 18.0f;
                    p.secondaryForwardMin = -3.0f;
                    p.secondaryForwardMax = 5.0f;
                    p.secondaryRelax = aggressive ? 0.90f : 0.94f;
                    p.secondaryDriftNoise = 0.6f;
                    return p;
                }

                ProfileParams copy() {
                    ProfileParams p = new ProfileParams();
                    p.multiTouchStartProb = multiTouchStartProb;
                    p.multiTouchMinDistancePx = multiTouchMinDistancePx;
                    p.multiTouchStartProgressMin = multiTouchStartProgressMin;
                    p.multiTouchStartProgressMax = multiTouchStartProgressMax;
                    p.multiTouchFramesMin = multiTouchFramesMin;
                    p.multiTouchFramesMax = multiTouchFramesMax;
                    p.edgeEpisodeChance = edgeEpisodeChance;
                    p.edgeEpisodeProgressMin = edgeEpisodeProgressMin;
                    p.edgeEpisodeProgressMax = edgeEpisodeProgressMax;
                    p.edgeEpisodeFramesMin = edgeEpisodeFramesMin;
                    p.edgeEpisodeFramesMax = edgeEpisodeFramesMax;
                    p.edgeBiasStrengthBase = edgeBiasStrengthBase;
                    p.edgeBiasStrengthVar = edgeBiasStrengthVar;
                    p.edgeBiasBandPx = edgeBiasBandPx;
                    p.edgeNearBandPx = edgeNearBandPx;
                    p.misTouchChance = misTouchChance;
                    p.misTouchProgressMin = misTouchProgressMin;
                    p.misTouchProgressMax = misTouchProgressMax;
                    p.misTouchLateralMinPx = misTouchLateralMinPx;
                    p.misTouchLateralVarPx = misTouchLateralVarPx;
                    p.misTouchCooldownMin = misTouchCooldownMin;
                    p.misTouchCooldownMax = misTouchCooldownMax;
                    p.correctiveChance = correctiveChance;
                    p.secondaryBaseLateral = secondaryBaseLateral;
                    p.secondaryLateralVar = secondaryLateralVar;
                    p.secondaryForwardMin = secondaryForwardMin;
                    p.secondaryForwardMax = secondaryForwardMax;
                    p.secondaryRelax = secondaryRelax;
                    p.secondaryDriftNoise = secondaryDriftNoise;
                    return p;
                }

                void applyJson(JSONObject o) {
                    if (o == null) {
                        return;
                    }
                    multiTouchStartProb = optFloat(o, "multiTouchStartProb", multiTouchStartProb);
                    multiTouchMinDistancePx = optFloat(o, "multiTouchMinDistancePx", multiTouchMinDistancePx);
                    multiTouchStartProgressMin = optFloat(o, "multiTouchStartProgressMin", multiTouchStartProgressMin);
                    multiTouchStartProgressMax = optFloat(o, "multiTouchStartProgressMax", multiTouchStartProgressMax);
                    multiTouchFramesMin = optInt(o, "multiTouchFramesMin", multiTouchFramesMin);
                    multiTouchFramesMax = optInt(o, "multiTouchFramesMax", multiTouchFramesMax);
                    edgeEpisodeChance = optFloat(o, "edgeEpisodeChance", edgeEpisodeChance);
                    edgeEpisodeProgressMin = optFloat(o, "edgeEpisodeProgressMin", edgeEpisodeProgressMin);
                    edgeEpisodeProgressMax = optFloat(o, "edgeEpisodeProgressMax", edgeEpisodeProgressMax);
                    edgeEpisodeFramesMin = optInt(o, "edgeEpisodeFramesMin", edgeEpisodeFramesMin);
                    edgeEpisodeFramesMax = optInt(o, "edgeEpisodeFramesMax", edgeEpisodeFramesMax);
                    edgeBiasStrengthBase = optFloat(o, "edgeBiasStrengthBase", edgeBiasStrengthBase);
                    edgeBiasStrengthVar = optFloat(o, "edgeBiasStrengthVar", edgeBiasStrengthVar);
                    edgeBiasBandPx = optFloat(o, "edgeBiasBandPx", edgeBiasBandPx);
                    edgeNearBandPx = optFloat(o, "edgeNearBandPx", edgeNearBandPx);
                    misTouchChance = optFloat(o, "misTouchChance", misTouchChance);
                    misTouchProgressMin = optFloat(o, "misTouchProgressMin", misTouchProgressMin);
                    misTouchProgressMax = optFloat(o, "misTouchProgressMax", misTouchProgressMax);
                    misTouchLateralMinPx = optFloat(o, "misTouchLateralMinPx", misTouchLateralMinPx);
                    misTouchLateralVarPx = optFloat(o, "misTouchLateralVarPx", misTouchLateralVarPx);
                    misTouchCooldownMin = optInt(o, "misTouchCooldownMin", misTouchCooldownMin);
                    misTouchCooldownMax = optInt(o, "misTouchCooldownMax", misTouchCooldownMax);
                    correctiveChance = optFloat(o, "correctiveChance", correctiveChance);
                    secondaryBaseLateral = optFloat(o, "secondaryBaseLateral", secondaryBaseLateral);
                    secondaryLateralVar = optFloat(o, "secondaryLateralVar", secondaryLateralVar);
                    secondaryForwardMin = optFloat(o, "secondaryForwardMin", secondaryForwardMin);
                    secondaryForwardMax = optFloat(o, "secondaryForwardMax", secondaryForwardMax);
                    secondaryRelax = optFloat(o, "secondaryRelax", secondaryRelax);
                    secondaryDriftNoise = optFloat(o, "secondaryDriftNoise", secondaryDriftNoise);

                    multiTouchFramesMin = Math.max(1, multiTouchFramesMin);
                    multiTouchFramesMax = Math.max(multiTouchFramesMin, multiTouchFramesMax);
                    edgeEpisodeFramesMin = Math.max(1, edgeEpisodeFramesMin);
                    edgeEpisodeFramesMax = Math.max(edgeEpisodeFramesMin, edgeEpisodeFramesMax);
                    edgeEpisodeProgressMin = clamp(edgeEpisodeProgressMin, 0.0f, 1.0f);
                    edgeEpisodeProgressMax = clamp(edgeEpisodeProgressMax, edgeEpisodeProgressMin, 1.0f);
                    misTouchCooldownMin = Math.max(0, misTouchCooldownMin);
                    misTouchCooldownMax = Math.max(misTouchCooldownMin, misTouchCooldownMax);
                    multiTouchStartProgressMin = clamp(multiTouchStartProgressMin, 0.0f, 1.0f);
                    multiTouchStartProgressMax = clamp(multiTouchStartProgressMax, multiTouchStartProgressMin, 1.0f);
                    misTouchProgressMin = clamp(misTouchProgressMin, 0.0f, 1.0f);
                    misTouchProgressMax = clamp(misTouchProgressMax, misTouchProgressMin, 1.0f);
                }

                JSONObject toJson() {
                    JSONObject o = new JSONObject();
                    try {
                        o.put("multiTouchStartProb", multiTouchStartProb);
                        o.put("multiTouchMinDistancePx", multiTouchMinDistancePx);
                        o.put("multiTouchStartProgressMin", multiTouchStartProgressMin);
                        o.put("multiTouchStartProgressMax", multiTouchStartProgressMax);
                        o.put("multiTouchFramesMin", multiTouchFramesMin);
                        o.put("multiTouchFramesMax", multiTouchFramesMax);
                        o.put("edgeEpisodeChance", edgeEpisodeChance);
                        o.put("edgeEpisodeProgressMin", edgeEpisodeProgressMin);
                        o.put("edgeEpisodeProgressMax", edgeEpisodeProgressMax);
                        o.put("edgeEpisodeFramesMin", edgeEpisodeFramesMin);
                        o.put("edgeEpisodeFramesMax", edgeEpisodeFramesMax);
                        o.put("edgeBiasStrengthBase", edgeBiasStrengthBase);
                        o.put("edgeBiasStrengthVar", edgeBiasStrengthVar);
                        o.put("edgeBiasBandPx", edgeBiasBandPx);
                        o.put("edgeNearBandPx", edgeNearBandPx);
                        o.put("misTouchChance", misTouchChance);
                        o.put("misTouchProgressMin", misTouchProgressMin);
                        o.put("misTouchProgressMax", misTouchProgressMax);
                        o.put("misTouchLateralMinPx", misTouchLateralMinPx);
                        o.put("misTouchLateralVarPx", misTouchLateralVarPx);
                        o.put("misTouchCooldownMin", misTouchCooldownMin);
                        o.put("misTouchCooldownMax", misTouchCooldownMax);
                        o.put("correctiveChance", correctiveChance);
                        o.put("secondaryBaseLateral", secondaryBaseLateral);
                        o.put("secondaryLateralVar", secondaryLateralVar);
                        o.put("secondaryForwardMin", secondaryForwardMin);
                        o.put("secondaryForwardMax", secondaryForwardMax);
                        o.put("secondaryRelax", secondaryRelax);
                        o.put("secondaryDriftNoise", secondaryDriftNoise);
                    } catch (Exception ignore) {
                    }
                    return o;
                }
            }

            private final ProfileParams natural;
            private final ProfileParams aggressive;
            private boolean traceEnabled;
            private String tracePath;
            private int traceMaxRows;

            private BehaviorConfig(ProfileParams natural, ProfileParams aggressive, boolean traceEnabled, String tracePath, int traceMaxRows) {
                this.natural = natural;
                this.aggressive = aggressive;
                this.traceEnabled = traceEnabled;
                this.tracePath = tracePath;
                this.traceMaxRows = traceMaxRows;
            }

            public static BehaviorConfig defaults() {
                return new BehaviorConfig(
                        ProfileParams.defaults(false),
                        ProfileParams.defaults(true),
                        false,
                        "analysis_out/gesture_trace.csv",
                        12000
                );
            }

            public static BehaviorConfig fromJson(String json) {
                BehaviorConfig cfg = defaults();
                if (json == null || json.trim().isEmpty()) {
                    return cfg;
                }
                try {
                    JSONObject root = new JSONObject(json);
                    cfg.applyJson(root);
                } catch (Exception ignore) {
                }
                return cfg;
            }

            public BehaviorConfig copy() {
                return new BehaviorConfig(natural.copy(), aggressive.copy(), traceEnabled, tracePath, traceMaxRows);
            }

            public ProfileParams forProfile(ScrollProfile p) {
                return p == ScrollProfile.AGGRESSIVE ? aggressive : natural;
            }

            public boolean traceEnabled() {
                return traceEnabled;
            }

            public String tracePath() {
                return tracePath;
            }

            public int traceMaxRows() {
                return traceMaxRows;
            }

            public JSONObject toJson() {
                JSONObject root = new JSONObject();
                try {
                    root.put("natural", natural.toJson());
                    root.put("aggressive", aggressive.toJson());
                    JSONObject trace = new JSONObject();
                    trace.put("enabled", traceEnabled);
                    trace.put("path", tracePath);
                    trace.put("maxRows", traceMaxRows);
                    root.put("trace", trace);
                } catch (Exception ignore) {
                }
                return root;
            }

            private void applyJson(JSONObject root) {
                if (root == null) {
                    return;
                }
                natural.applyJson(root.optJSONObject("natural"));
                aggressive.applyJson(root.optJSONObject("aggressive"));
                JSONObject trace = root.optJSONObject("trace");
                if (trace != null) {
                    traceEnabled = trace.optBoolean("enabled", traceEnabled);
                    String path = trace.optString("path", tracePath);
                    if (path != null && !path.trim().isEmpty()) {
                        tracePath = path.trim();
                    }
                    traceMaxRows = Math.max(128, trace.optInt("maxRows", traceMaxRows));
                }
            }

            private static int optInt(JSONObject o, String key, int defaultValue) {
                try {
                    if (o.has(key)) {
                        return o.getInt(key);
                    }
                } catch (Exception ignore) {
                }
                return defaultValue;
            }

            private static float optFloat(JSONObject o, String key, float defaultValue) {
                try {
                    if (o.has(key)) {
                        return (float) o.getDouble(key);
                    }
                } catch (Exception ignore) {
                }
                return defaultValue;
            }
        }

        private static final class EventTraceCollector {
            private final boolean enabled;
            private final String outputPath;
            private final int maxRows;
            private final long baseTs;
            private final List<String> rows = new ArrayList<>();
            private int nextId = 0;
            private int droppedRows = 0;

            EventTraceCollector(boolean enabled, String outputPath, int maxRows) {
                this.enabled = enabled;
                this.outputPath = outputPath == null ? "analysis_out/gesture_trace.csv" : outputPath;
                this.maxRows = Math.max(128, maxRows);
                this.baseTs = SystemClock.elapsedRealtime();
            }

            void recordSingle(int action, float x, float y, ContactSample contact, String tag) {
                if (!enabled) {
                    return;
                }
                appendCsv(action, 1, x, y, contact, 0.0f, 0.0f, null, tag);
            }

            void recordMulti(
                    int action,
                    float p0x,
                    float p0y,
                    ContactSample p0,
                    float p1x,
                    float p1y,
                    ContactSample p1,
                    String tag
            ) {
                if (!enabled) {
                    return;
                }
                appendCsv(action, 2, p0x, p0y, p0, p1x, p1y, p1, tag);
            }

            void flush() {
                if (!enabled) {
                    return;
                }
                File out = new File(outputPath);
                try {
                    File parent = out.getParentFile();
                    if (parent != null && !parent.exists()) {
                        parent.mkdirs();
                    }
                    try (BufferedWriter writer = new BufferedWriter(new FileWriter(out, false))) {
                        writer.write("id,ts_ms,action,masked,pointer_count,p0_x,p0_y,p0_pressure,p0_size,p1_x,p1_y,p1_pressure,p1_size,tag\n");
                        for (String row : rows) {
                            writer.write(row);
                            writer.write('\n');
                        }
                        if (droppedRows > 0) {
                            writer.write("#dropped_rows,");
                            writer.write(String.valueOf(droppedRows));
                            writer.write('\n');
                        }
                    }
                } catch (Exception ignore) {
                }
            }

            private void appendCsv(
                    int action,
                    int pointerCount,
                    float p0x,
                    float p0y,
                    ContactSample p0,
                    float p1x,
                    float p1y,
                    ContactSample p1,
                    String tag
            ) {
                if (rows.size() >= maxRows) {
                    droppedRows++;
                    return;
                }
                long ts = SystemClock.elapsedRealtime() - baseTs;
                int masked = action & MotionEvent.ACTION_MASK;
                String safeTag = tag == null ? "" : tag.replace(',', ';');
                String p1xs = pointerCount > 1 ? fmt(p1x) : "";
                String p1ys = pointerCount > 1 ? fmt(p1y) : "";
                String p1ps = pointerCount > 1 && p1 != null ? fmt(p1.pressure) : "";
                String p1ss = pointerCount > 1 && p1 != null ? fmt(p1.size) : "";
                rows.add(
                        nextId++ + ","
                                + ts + ","
                                + actionName(action) + ","
                                + masked + ","
                                + pointerCount + ","
                                + fmt(p0x) + ","
                                + fmt(p0y) + ","
                                + fmt(p0 == null ? 0.0f : p0.pressure) + ","
                                + fmt(p0 == null ? 0.0f : p0.size) + ","
                                + p1xs + ","
                                + p1ys + ","
                                + p1ps + ","
                                + p1ss + ","
                                + safeTag
                );
            }

            private static String fmt(float v) {
                return String.format(Locale.US, "%.3f", v);
            }

            private static String actionName(int action) {
                int masked = action & MotionEvent.ACTION_MASK;
                switch (masked) {
                    case MotionEvent.ACTION_DOWN:
                        return "DOWN";
                    case MotionEvent.ACTION_UP:
                        return "UP";
                    case MotionEvent.ACTION_MOVE:
                        return "MOVE";
                    case MotionEvent.ACTION_POINTER_DOWN:
                        return "POINTER_DOWN";
                    case MotionEvent.ACTION_POINTER_UP:
                        return "POINTER_UP";
                    case MotionEvent.ACTION_CANCEL:
                        return "CANCEL";
                    default:
                        return "ACTION_" + masked;
                }
            }
        }

        public GestureScrollTask(WebView webView, PointF from, PointF to, long durationMs, UiThread ui) {
            this(
                    webView,
                    from,
                    to,
                    durationMs,
                    ui,
                    DEFAULT_PROFILE,
                    HumanScrollPersona.forSession("default"),
                    BehaviorConfig.defaults()
            );
        }

        public GestureScrollTask(
                WebView webView,
                PointF from,
                PointF to,
                long durationMs,
                UiThread ui,
                ScrollProfile profile,
                HumanScrollPersona persona
        ) {
            this(webView, from, to, durationMs, ui, profile, persona, BehaviorConfig.defaults());
        }

        public GestureScrollTask(
                WebView webView,
                PointF from,
                PointF to,
                long durationMs,
                UiThread ui,
                ScrollProfile profile,
                HumanScrollPersona persona,
                BehaviorConfig behaviorConfig
        ) {
            this.webView = webView;
            this.from = from;
            this.to = to;
            this.durationMs = durationMs;
            this.ui = ui;
            this.profile = profile == null ? DEFAULT_PROFILE : profile;
            this.persona = persona == null ? HumanScrollPersona.forSession("default") : persona;
            this.personaSnapshot = this.persona.snapshot();
            this.behaviorConfig = behaviorConfig == null ? BehaviorConfig.defaults() : behaviorConfig.copy();
            float dx = to.x - from.x;
            float dy = to.y - from.y;
            float dist = (float) Math.hypot(dx, dy);
            float inv = dist > 0.0001f ? 1.0f / dist : 0.0f;
            float px = -dy * inv;
            float py = dx * inv;
            float amp1Base = this.profile == ScrollProfile.AGGRESSIVE ? 0.12f : 0.08f;
            float amp1Var = this.profile == ScrollProfile.AGGRESSIVE ? 0.10f : 0.08f;
            float amp2Base = this.profile == ScrollProfile.AGGRESSIVE ? 0.08f : 0.05f;
            float amp2Var = this.profile == ScrollProfile.AGGRESSIVE ? 0.09f : 0.07f;
            float amp1Cap = this.profile == ScrollProfile.AGGRESSIVE ? 60.0f : 42.0f;
            float amp2Cap = this.profile == ScrollProfile.AGGRESSIVE ? 42.0f : 28.0f;
            float arcBias = personaSnapshot.arcBias;
            float amp1 = clamp(dist * (amp1Base + random.nextFloat() * amp1Var) * arcBias, 3.0f, amp1Cap * arcBias);
            float amp2 = clamp(dist * (amp2Base + random.nextFloat() * amp2Var) * arcBias, 2.0f, amp2Cap * arcBias);
            float rightBias = clamp(0.5f + (personaSnapshot.handedness * 0.35f), 0.15f, 0.85f);
            float sign = random.nextFloat() < rightBias ? 1.0f : -1.0f;
            float t1 = 0.16f + random.nextFloat() * 0.16f;
            float t2 = 0.52f + random.nextFloat() * 0.20f;
            this.mid1 = new PointF(
                    from.x + (dx * t1) + (px * amp1 * sign),
                    from.y + (dy * t1) + (py * amp1 * sign)
            );
            this.mid2 = new PointF(
                    from.x + (dx * t2) - (px * amp2 * sign),
                    from.y + (dy * t2) - (py * amp2 * sign)
            );
            float overProb = (this.profile == ScrollProfile.AGGRESSIVE ? 0.66f : 0.45f) * personaSnapshot.overshootBias;
            this.useOvershoot = dist > 90.0f && random.nextFloat() < overProb;
            if (useOvershoot) {
                float overBase = this.profile == ScrollProfile.AGGRESSIVE ? 0.020f : 0.015f;
                float overVar = this.profile == ScrollProfile.AGGRESSIVE ? 0.045f : 0.035f;
                float overCap = this.profile == ScrollProfile.AGGRESSIVE ? 20.0f : 14.0f;
                float over = clamp(dist * (overBase + random.nextFloat() * overVar), 1.5f, overCap);
                this.overshoot = new PointF(
                        to.x + (dx * inv * over) + (px * sign * (0.6f + random.nextFloat() * 1.8f)),
                        to.y + (dy * inv * over) + (py * sign * (0.6f + random.nextFloat() * 1.8f))
                );
            } else {
                this.overshoot = to;
            }
            float settleProb = this.profile == ScrollProfile.AGGRESSIVE ? 0.46f : 0.62f;
            float reboundProb = this.profile == ScrollProfile.AGGRESSIVE ? 0.36f : 0.18f;
            float endRoll = random.nextFloat();
            if (endRoll < reboundProb) {
                this.endMode = EndMode.MICRO_REBOUND;
            } else if (endRoll < reboundProb + settleProb) {
                this.endMode = EndMode.SETTLE_AND_UP;
            } else {
                this.endMode = EndMode.DIRECT_UP;
            }
        }

        public boolean isRunning() {
            return running;
        }

        @Override
        public void run() {
            random.setSeed(SystemClock.elapsedRealtime());
            long total = Math.max(120L, Math.min(2800L, Math.round(durationMs * personaSnapshot.speedBias)));
            long downTime = System.currentTimeMillis();
            float distance = (float) Math.hypot(to.x - from.x, to.y - from.y);
            BehaviorConfig.ProfileParams behavior = behaviorConfig.forProfile(profile);
            EventTraceCollector traceCollector = new EventTraceCollector(
                    behaviorConfig.traceEnabled(),
                    behaviorConfig.tracePath(),
                    behaviorConfig.traceMaxRows()
            );
            float noiseScale = profile == ScrollProfile.AGGRESSIVE ? 0.009f : 0.006f;
            float noiseCap = profile == ScrollProfile.AGGRESSIVE ? 5.2f : 3.3f;
            float noiseAmp = clamp(distance * noiseScale * personaSnapshot.jitterBias, 0.20f, noiseCap * personaSnapshot.jitterBias);
            float split1 = profile == ScrollProfile.AGGRESSIVE
                    ? 0.18f + (random.nextFloat() * 0.12f)
                    : 0.22f + (random.nextFloat() * 0.10f);
            float split2 = profile == ScrollProfile.AGGRESSIVE
                    ? 0.62f + (random.nextFloat() * 0.18f)
                    : 0.70f + (random.nextFloat() * 0.14f);
            float accel = profile == ScrollProfile.AGGRESSIVE
                    ? 0.50f + (random.nextFloat() * 0.45f)
                    : 0.58f + (random.nextFloat() * 0.35f);
            float cruise = profile == ScrollProfile.AGGRESSIVE
                    ? 0.85f + (random.nextFloat() * 0.65f)
                    : 0.95f + (random.nextFloat() * 0.40f);
            float decel = profile == ScrollProfile.AGGRESSIVE
                    ? 1.10f + (random.nextFloat() * 1.20f)
                    : 1.35f + (random.nextFloat() * 1.05f);
            float pauseProb = (profile == ScrollProfile.AGGRESSIVE ? 0.52f : 0.35f) * personaSnapshot.pauseBias;
            int pausesLeft = (distance > 120 && random.nextFloat() < pauseProb) ? (profile == ScrollProfile.AGGRESSIVE ? 2 : 1) : 0;
            float jitterXState = 0.0f;
            float jitterYState = 0.0f;
            float lastProgress = 0.0f;
            float pressureState = (profile == ScrollProfile.AGGRESSIVE ? 0.66f : 0.58f) * personaSnapshot.pressureBias;
            float sizeState = profile == ScrollProfile.AGGRESSIVE ? 0.23f : 0.18f;
            float orientationState = ((random.nextFloat() - 0.5f) * 0.25f) + personaSnapshot.orientationBias;
            float adaptiveSpeed = clamp(personaSnapshot.speedBias, 0.72f, 1.34f);
            float adaptivePressure = clamp(personaSnapshot.pressureBias, 0.72f, 1.40f);
            float adaptiveForwardPx = 0.0f;
            float lastX = from.x;
            float lastY = from.y;
            ViewMetrics viewMetrics = sampleViewMetrics(28);
            int edgeMode = EDGE_NONE;
            int edgeFramesLeft = 0;
            int misTouchCooldown = 0;
            SecondaryFingerState secondary = new SecondaryFingerState();
            int tick = 0;
            ScrollSnapshot prevSnap = sampleScrollSnapshot(24);
            HumanScrollPersona.GestureStats stats = new HumanScrollPersona.GestureStats();
            float pressureAccum = 0.0f;
            float sizeAccum = 0.0f;
            float jitterAccum = 0.0f;
            float speedAccum = 0.0f;
            float maxJitter = 0.0f;
            int sampleCount = 0;

            Path path = new Path();
            path.moveTo(from.x, from.y);
            float c1x = (from.x + mid1.x) * 0.5f;
            float c1y = (from.y + mid1.y) * 0.5f;
            float c2x = (mid1.x + mid2.x) * 0.5f;
            float c2y = (mid1.y + mid2.y) * 0.5f;
            float c3x = mid2.x + (mid2.x - mid1.x) * (0.20f + random.nextFloat() * 0.25f);
            float c3y = mid2.y + (mid2.y - mid1.y) * (0.20f + random.nextFloat() * 0.25f);
            path.cubicTo(c1x, c1y, c2x, c2y, mid2.x, mid2.y);
            path.cubicTo(c3x, c3y, (mid2.x + overshoot.x) * 0.55f, (mid2.y + overshoot.y) * 0.55f, overshoot.x, overshoot.y);
            if (useOvershoot) {
                path.quadTo(
                        overshoot.x + ((to.x - overshoot.x) * 0.40f),
                        overshoot.y + ((to.y - overshoot.y) * 0.40f),
                        to.x,
                        to.y
                );
            }
            PathMeasure pm = new PathMeasure(path, false);
            float length = pm.getLength();
            float[] pos = new float[2];
            float[] tan = new float[2];
            AtomicReference<MotionEvent> last = new AtomicReference<>();
            boolean downSent = false;
            long elapsed = 0L;
            while (elapsed < total || !downSent) {
                float t = clamp((elapsed * 1.0f) / total, 0.0f, 1.0f);
                float p = humanProgress(t, split1, split2, accel, cruise, decel);
                if (p < lastProgress) {
                    p = lastProgress;
                }
                lastProgress = p;
                float d = p * length;
                if (pm.getPosTan(d, pos, tan)) {
                    float envelope = (float) Math.pow(Math.sin(Math.PI * p), 1.20);
                    // Correlated hand jitter (AR-like) to avoid white-noise look.
                    float corr = profile == ScrollProfile.AGGRESSIVE ? 0.64f : 0.72f;
                    float jitterGain = profile == ScrollProfile.AGGRESSIVE ? 0.62f : 0.45f;
                    jitterXState = (jitterXState * corr) + ((random.nextFloat() * 2.0f - 1.0f) * noiseAmp * jitterGain);
                    jitterYState = (jitterYState * corr) + ((random.nextFloat() * 2.0f - 1.0f) * noiseAmp * jitterGain);
                    float jitterX = jitterXState * envelope;
                    float jitterY = jitterYState * envelope;
                    float jitterMag = (float) Math.hypot(jitterX, jitterY);
                    float tanNorm = (float) Math.hypot(tan[0], tan[1]);
                    float tanX = tanNorm > 0.0001f ? tan[0] / tanNorm : 0.0f;
                    float tanY = tanNorm > 0.0001f ? tan[1] / tanNorm : 0.0f;
                    float x = pos[0] + jitterX + (tanX * adaptiveForwardPx);
                    float y = pos[1] + jitterY + (tanY * adaptiveForwardPx);
                    if (viewMetrics.valid()) {
                        if (edgeFramesLeft <= 0) {
                            if (random.nextFloat() < behavior.edgeEpisodeChance
                                    && p > behavior.edgeEpisodeProgressMin
                                    && p < behavior.edgeEpisodeProgressMax) {
                                edgeMode = chooseEdgeMode(x, y, viewMetrics, personaSnapshot.handedness);
                                edgeFramesLeft = randBetween(behavior.edgeEpisodeFramesMin, behavior.edgeEpisodeFramesMax);
                            }
                        }
                        if (edgeFramesLeft > 0) {
                            float edgeStrength = behavior.edgeBiasStrengthBase + (random.nextFloat() * behavior.edgeBiasStrengthVar);
                            float edgeBand = behavior.edgeBiasBandPx;
                            x = applyEdgeBiasX(x, viewMetrics, edgeMode, edgeBand, edgeStrength);
                            y = applyEdgeBiasY(y, viewMetrics, edgeMode, edgeBand, edgeStrength);
                            edgeFramesLeft--;
                            stats.edgeTouchEvents++;
                        }
                        x = clamp(x, 0.0f, viewMetrics.width - 1.0f);
                        y = clamp(y, 0.0f, viewMetrics.height - 1.0f);
                        if (isNearEdge(x, y, viewMetrics, behavior.edgeNearBandPx)) {
                            stats.edgeTouchEvents++;
                        }
                    }
                    float pointerDelta = (float) Math.hypot(x - lastX, y - lastY);
                    float phaseVelocity = clamp(pointerDelta / 18.0f, 0.0f, 1.6f);
                    float targetPressure = clamp((0.50f + (0.22f * envelope) + (0.08f * phaseVelocity)) * adaptivePressure, 0.20f, 1.0f);
                    float pressureNoise = (random.nextFloat() * 2.0f - 1.0f) * 0.025f;
                    pressureState = clamp((pressureState * 0.68f) + (targetPressure * 0.32f) + pressureNoise, 0.18f, 1.0f);
                    float targetSize = clamp((profile == ScrollProfile.AGGRESSIVE ? 0.20f : 0.16f) + (0.10f * envelope) + (0.04f * phaseVelocity), 0.05f, 0.95f);
                    float sizeNoise = (random.nextFloat() * 2.0f - 1.0f) * 0.012f;
                    sizeState = clamp((sizeState * 0.74f) + (targetSize * 0.26f) + sizeNoise, 0.05f, 0.95f);
                    float orientNoise = (random.nextFloat() * 2.0f - 1.0f) * (profile == ScrollProfile.AGGRESSIVE ? 0.14f : 0.10f);
                    orientationState = clamp((orientationState * 0.80f) + orientNoise, -0.85f, 0.85f);
                    int action = downSent ? MotionEvent.ACTION_MOVE : MotionEvent.ACTION_DOWN;
                    downSent = true;
                    ContactSample contact = buildContact(action, pressureState, sizeState, orientationState);
                    if (action == MotionEvent.ACTION_DOWN) {
                        emitSingle(last, downTime, action, x, y, contact, traceCollector, "main_down");
                    } else {
                        boolean shouldStartMultiTouch = !secondary.active
                                && distance > behavior.multiTouchMinDistancePx
                                && p > behavior.multiTouchStartProgressMin
                                && p < behavior.multiTouchStartProgressMax
                                && random.nextFloat() < behavior.multiTouchStartProb;
                        if (shouldStartMultiTouch) {
                            beginSecondaryFinger(secondary, x, y, tanX, tanY, viewMetrics, behavior);
                            ContactSample secondaryDown = buildContact(
                                    MotionEvent.ACTION_MOVE,
                                    pressureState * 0.78f,
                                    sizeState * 0.92f,
                                    orientationState + ((random.nextFloat() - 0.5f) * 0.12f)
                            );
                            int pointerDown = MotionEvent.ACTION_POINTER_DOWN | (1 << MotionEvent.ACTION_POINTER_INDEX_SHIFT);
                            emitMulti(last, downTime, pointerDown, x, y, contact, secondary.pointerId, secondary.x, secondary.y, secondaryDown, traceCollector, "secondary_down");
                            stats.multiTouchBursts++;
                        } else if (secondary.active) {
                            updateSecondaryFinger(secondary, x, y, tanX, tanY, viewMetrics, behavior);
                            ContactSample secondaryMove = buildContact(
                                    MotionEvent.ACTION_MOVE,
                                    pressureState * 0.74f,
                                    sizeState * 0.90f,
                                    orientationState + ((random.nextFloat() - 0.5f) * 0.16f)
                            );
                            emitMulti(last, downTime, MotionEvent.ACTION_MOVE, x, y, contact, secondary.pointerId, secondary.x, secondary.y, secondaryMove, traceCollector, "secondary_move");
                            secondary.framesLeft--;
                            if (secondary.framesLeft <= 0 || p > 0.90f) {
                                ContactSample secondaryUp = buildContact(
                                        MotionEvent.ACTION_UP,
                                        pressureState * 0.26f,
                                        sizeState * 0.88f,
                                        orientationState
                                );
                                int pointerUp = MotionEvent.ACTION_POINTER_UP | (1 << MotionEvent.ACTION_POINTER_INDEX_SHIFT);
                                emitMulti(last, downTime, pointerUp, x, y, contact, secondary.pointerId, secondary.x, secondary.y, secondaryUp, traceCollector, "secondary_up");
                                secondary.active = false;
                            }
                        } else {
                            emitSingle(last, downTime, action, x, y, contact, traceCollector, "main_move");
                        }
                    }
                    if (action == MotionEvent.ACTION_MOVE) {
                        if (misTouchCooldown > 0) {
                            misTouchCooldown--;
                        } else {
                            float misTouchChance = behavior.misTouchChance * personaSnapshot.jitterBias;
                            if (random.nextFloat() < misTouchChance && p > behavior.misTouchProgressMin && p < behavior.misTouchProgressMax) {
                                float lateral = behavior.misTouchLateralMinPx + (random.nextFloat() * behavior.misTouchLateralVarPx);
                                float sign = random.nextFloat() < 0.5f ? -1.0f : 1.0f;
                                float mx = x + ((-tanY * lateral) * sign);
                                float my = y + ((tanX * lateral) * sign);
                                if (viewMetrics.valid()) {
                                    mx = clamp(mx, 0.0f, viewMetrics.width - 1.0f);
                                    my = clamp(my, 0.0f, viewMetrics.height - 1.0f);
                                }
                                ContactSample misTouch = buildContact(
                                        MotionEvent.ACTION_MOVE,
                                        pressureState * 0.72f,
                                        sizeState * 0.96f,
                                        orientationState + ((random.nextFloat() - 0.5f) * 0.24f)
                                );
                                if (secondary.active) {
                                    ContactSample secondaryMove = buildContact(
                                            MotionEvent.ACTION_MOVE,
                                            pressureState * 0.70f,
                                            sizeState * 0.90f,
                                            orientationState
                                    );
                                    emitMulti(last, downTime, MotionEvent.ACTION_MOVE, mx, my, misTouch, secondary.pointerId, secondary.x, secondary.y, secondaryMove, traceCollector, "mistouch_offtrack");
                                    emitMulti(last, downTime, MotionEvent.ACTION_MOVE, x, y, contact, secondary.pointerId, secondary.x, secondary.y, secondaryMove, traceCollector, "mistouch_return");
                                } else {
                                    emitSingle(last, downTime, MotionEvent.ACTION_MOVE, mx, my, misTouch, traceCollector, "mistouch_offtrack");
                                    emitSingle(last, downTime, MotionEvent.ACTION_MOVE, x, y, contact, traceCollector, "mistouch_return");
                                }
                                stats.misTouchEvents++;
                                if (viewMetrics.valid() && isNearEdge(mx, my, viewMetrics, behavior.edgeNearBandPx)) {
                                    stats.edgeTouchEvents++;
                                }
                                misTouchCooldown = randBetween(behavior.misTouchCooldownMin, behavior.misTouchCooldownMax);
                            }
                        }
                        float correctionChance = behavior.correctiveChance;
                        if (random.nextFloat() < correctionChance) {
                            float back = Math.min(2.4f, 0.8f + (random.nextFloat() * 1.8f));
                            float cx = x - (tanX * back) + ((random.nextFloat() * 2.0f - 1.0f) * 0.6f);
                            float cy = y - (tanY * back) + ((random.nextFloat() * 2.0f - 1.0f) * 0.6f);
                            if (viewMetrics.valid()) {
                                cx = clamp(cx, 0.0f, viewMetrics.width - 1.0f);
                                cy = clamp(cy, 0.0f, viewMetrics.height - 1.0f);
                            }
                            ContactSample corrective = buildContact(MotionEvent.ACTION_MOVE, pressureState * 0.97f, sizeState, orientationState);
                            if (secondary.active) {
                                ContactSample secondaryMove = buildContact(
                                        MotionEvent.ACTION_MOVE,
                                        pressureState * 0.72f,
                                        sizeState * 0.90f,
                                        orientationState
                                );
                                emitMulti(last, downTime, MotionEvent.ACTION_MOVE, cx, cy, corrective, secondary.pointerId, secondary.x, secondary.y, secondaryMove, traceCollector, "corrective");
                            } else {
                                emitSingle(last, downTime, MotionEvent.ACTION_MOVE, cx, cy, corrective, traceCollector, "corrective");
                            }
                            stats.correctiveBursts++;
                        }
                    }
                    lastX = x;
                    lastY = y;
                    pressureAccum += contact.pressure;
                    sizeAccum += contact.size;
                    jitterAccum += jitterMag;
                    maxJitter = Math.max(maxJitter, jitterMag);
                    speedAccum += pointerDelta;
                    sampleCount++;
                    if (action != MotionEvent.ACTION_DOWN && (tick % FEEDBACK_SAMPLE_EVERY == 0)) {
                        ScrollSnapshot nowSnap = sampleScrollSnapshot(20);
                        if (nowSnap != null && prevSnap != null) {
                            int scrollDelta = Math.abs(nowSnap.x - prevSnap.x) + Math.abs(nowSnap.y - prevSnap.y);
                            boolean sticky = pointerDelta > 1.2f && scrollDelta < 1;
                            if (sticky) {
                                stats.stickyFrames++;
                                adaptivePressure = clamp(adaptivePressure + (profile == ScrollProfile.AGGRESSIVE ? 0.08f : 0.05f), 0.78f, 1.45f);
                                adaptiveForwardPx = clamp(adaptiveForwardPx + (profile == ScrollProfile.AGGRESSIVE ? 0.50f : 0.28f), 0.0f, profile == ScrollProfile.AGGRESSIVE ? 12.0f : 7.0f);
                                adaptiveSpeed = clamp(adaptiveSpeed * 0.92f, 0.64f, 1.34f);
                            } else if (scrollDelta > 2) {
                                adaptivePressure = clamp(adaptivePressure - 0.03f, 0.72f, 1.45f);
                                adaptiveForwardPx = clamp(adaptiveForwardPx - 0.20f, 0.0f, profile == ScrollProfile.AGGRESSIVE ? 12.0f : 7.0f);
                                adaptiveSpeed = clamp(adaptiveSpeed * 1.05f, 0.64f, 1.34f);
                            } else {
                                adaptivePressure = lerp(adaptivePressure, 1.0f, 0.10f);
                                adaptiveForwardPx = lerp(adaptiveForwardPx, 0.0f, 0.12f);
                                adaptiveSpeed = lerp(adaptiveSpeed, 1.0f, 0.10f);
                            }
                            prevSnap = nowSnap;
                        }
                    }
                }
                long frame = nextFrameDeltaMs(t, profile);
                elapsed += Math.max(6L, Math.round(frame * adaptiveSpeed));
                stats.sumFrameMs += frame;
                stats.frames++;
                if (elapsed < total) {
                    float microPauseChance = profile == ScrollProfile.AGGRESSIVE ? 0.14f : 0.08f;
                    if (pausesLeft > 0 && elapsed > total * 0.30f && elapsed < total * 0.90f && random.nextFloat() < microPauseChance) {
                        frame += (profile == ScrollProfile.AGGRESSIVE ? 24 : 30) + random.nextInt(profile == ScrollProfile.AGGRESSIVE ? 88 : 61);
                        pausesLeft--;
                    }
                    SystemClock.sleep(frame);
                }
                tick++;
            }
            if (secondary.active) {
                ContactSample primarySettle = buildContact(MotionEvent.ACTION_MOVE, pressureState * 0.86f, sizeState, orientationState);
                ContactSample secondaryUp = buildContact(MotionEvent.ACTION_UP, pressureState * 0.24f, sizeState * 0.90f, orientationState);
                int pointerUp = MotionEvent.ACTION_POINTER_UP | (1 << MotionEvent.ACTION_POINTER_INDEX_SHIFT);
                emitMulti(last, downTime, pointerUp, lastX, lastY, primarySettle, secondary.pointerId, secondary.x, secondary.y, secondaryUp, traceCollector, "secondary_up_finalize");
                secondary.active = false;
            }
            applyEndMode(downTime, noiseAmp, pressureState, sizeState, orientationState, last, traceCollector);

            MotionEvent ev = last.get();
            if (ev != null) {
                ev.recycle();
            }
            if (sampleCount > 0) {
                stats.avgPressure = pressureAccum / sampleCount;
                stats.avgSize = sizeAccum / sampleCount;
                stats.avgJitterMag = jitterAccum / sampleCount;
                stats.maxJitterMag = maxJitter;
                stats.avgSpeedPx = speedAccum / sampleCount;
            }
            stats.overshootAmountPx = useOvershoot ? (float) Math.hypot(overshoot.x - to.x, overshoot.y - to.y) : 0.0f;
            persona.updateFromGesture(stats);
            traceCollector.flush();
            running = false;
        }

        private void applyEndMode(
                long downTime,
                float noiseAmp,
                float pressureState,
                float sizeState,
                float orientationState,
                AtomicReference<MotionEvent> last,
                EventTraceCollector traceCollector
        ) {
            if (endMode == EndMode.DIRECT_UP) {
                ContactSample up = buildContact(MotionEvent.ACTION_UP, pressureState * 0.22f, sizeState * 0.95f, orientationState);
                emitSingle(last, downTime, MotionEvent.ACTION_UP, to.x, to.y, up, traceCollector, "end_direct_up");
                return;
            }
            if (endMode == EndMode.MICRO_REBOUND) {
                float settleCap = profile == ScrollProfile.AGGRESSIVE ? 1.8f : 1.0f;
                float settleScale = profile == ScrollProfile.AGGRESSIVE ? 0.58f : 0.40f;
                float sx = to.x + ((random.nextFloat() * 2.0f - 1.0f) * Math.min(settleCap, noiseAmp * settleScale));
                float sy = to.y + ((random.nextFloat() * 2.0f - 1.0f) * Math.min(settleCap, noiseAmp * settleScale));
                ContactSample s = buildContact(MotionEvent.ACTION_MOVE, pressureState * 0.90f, sizeState, orientationState);
                emitSingle(last, downTime, MotionEvent.ACTION_MOVE, sx, sy, s, traceCollector, "end_rebound_settle");
                SystemClock.sleep(6 + random.nextInt(18));
                float rx = to.x - ((random.nextFloat() * 2.0f - 1.0f) * Math.min(1.2f, noiseAmp * 0.30f));
                float ry = to.y - ((random.nextFloat() * 2.0f - 1.0f) * Math.min(1.2f, noiseAmp * 0.30f));
                ContactSample r = buildContact(MotionEvent.ACTION_MOVE, pressureState * 0.70f, sizeState * 0.98f, orientationState);
                emitSingle(last, downTime, MotionEvent.ACTION_MOVE, rx, ry, r, traceCollector, "end_rebound_micro");
                SystemClock.sleep(10 + random.nextInt(24));
                ContactSample up = buildContact(MotionEvent.ACTION_UP, pressureState * 0.18f, sizeState * 0.92f, orientationState);
                emitSingle(last, downTime, MotionEvent.ACTION_UP, to.x, to.y, up, traceCollector, "end_rebound_up");
                return;
            }
            // EndMode.SETTLE_AND_UP
            float settleCap = profile == ScrollProfile.AGGRESSIVE ? 1.4f : 0.8f;
            float settleScale = profile == ScrollProfile.AGGRESSIVE ? 0.50f : 0.35f;
            float settleX = to.x + ((random.nextFloat() * 2.0f - 1.0f) * Math.min(settleCap, noiseAmp * settleScale));
            float settleY = to.y + ((random.nextFloat() * 2.0f - 1.0f) * Math.min(settleCap, noiseAmp * settleScale));
            ContactSample settle = buildContact(MotionEvent.ACTION_MOVE, pressureState * 0.92f, sizeState, orientationState);
            emitSingle(last, downTime, MotionEvent.ACTION_MOVE, settleX, settleY, settle, traceCollector, "end_settle");
            SystemClock.sleep(8 + random.nextInt(24));
            ContactSample up = buildContact(MotionEvent.ACTION_UP, pressureState * 0.25f, sizeState * 0.95f, orientationState);
            emitSingle(last, downTime, MotionEvent.ACTION_UP, to.x, to.y, up, traceCollector, "end_settle_up");
        }

        private static float clamp(float v, float lo, float hi) {
            return Math.max(lo, Math.min(hi, v));
        }

        private static float lerp(float a, float b, float t) {
            return a + ((b - a) * t);
        }

        private float humanProgress(float t, float split1, float split2, float accel, float cruise, float decel) {
            if (t <= 0.0f) {
                return 0.0f;
            }
            if (t >= 1.0f) {
                return 1.0f;
            }
            float base;
            if (t < split1) {
                float u = t / split1;
                base = 0.30f * (float) Math.pow(u, accel);
            } else if (t < split2) {
                float u = (t - split1) / (split2 - split1);
                base = 0.30f + 0.50f * (float) Math.pow(u, cruise);
            } else {
                float u = (t - split2) / (1.0f - split2);
                base = 0.80f + 0.20f * (1.0f - (float) Math.pow(1.0f - u, decel));
            }
            // Mix with minimum-jerk profile to avoid hard kinks.
            float jerk = (10.0f * t * t * t) - (15.0f * t * t * t * t) + (6.0f * t * t * t * t * t);
            return clamp((base * 0.78f) + (jerk * 0.22f), 0.0f, 1.0f);
        }

        private long nextFrameDeltaMs(float progress, ScrollProfile profile) {
            // Early/late stages are slower and less dense than mid-stroke.
            float phase = clamp(progress, 0.0f, 1.0f);
            float r = random.nextFloat();
            if (profile == ScrollProfile.AGGRESSIVE) {
                if (phase < 0.18f) {
                    return 12 + random.nextInt(18);
                }
                if (phase > 0.84f) {
                    return 12 + random.nextInt(18);
                }
                if (r < 0.24f) {
                    return 9 + random.nextInt(6);
                }
                if (r < 0.82f) {
                    return 14 + random.nextInt(10);
                }
                return 22 + random.nextInt(12);
            }
            if (phase < 0.18f) {
                return 15 + random.nextInt(14);
            }
            if (phase > 0.82f) {
                return 14 + random.nextInt(16);
            }
            if (r < 0.20f) {
                return 11 + random.nextInt(5);
            }
            if (r < 0.86f) {
                return 15 + random.nextInt(9);
            }
            return 24 + random.nextInt(9);
        }

        private ScrollSnapshot sampleScrollSnapshot(int timeoutMs) {
            CountDownLatch latch = new CountDownLatch(1);
            AtomicInteger sx = new AtomicInteger();
            AtomicInteger sy = new AtomicInteger();
            ui.post(() -> {
                try {
                    sx.set(webView.getScrollX());
                    sy.set(webView.getScrollY());
                } finally {
                    latch.countDown();
                }
            });
            try {
                if (latch.await(timeoutMs, TimeUnit.MILLISECONDS)) {
                    return new ScrollSnapshot(sx.get(), sy.get(), SystemClock.elapsedRealtime());
                }
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            return null;
        }

        private ViewMetrics sampleViewMetrics(int timeoutMs) {
            CountDownLatch latch = new CountDownLatch(1);
            AtomicInteger width = new AtomicInteger();
            AtomicInteger height = new AtomicInteger();
            ui.post(() -> {
                try {
                    width.set(webView.getWidth());
                    height.set(webView.getHeight());
                } finally {
                    latch.countDown();
                }
            });
            try {
                if (latch.await(timeoutMs, TimeUnit.MILLISECONDS)) {
                    return new ViewMetrics(width.get(), height.get());
                }
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            return new ViewMetrics(0, 0);
        }

        private int chooseEdgeMode(float x, float y, ViewMetrics viewMetrics, float handedness) {
            if (!viewMetrics.valid()) {
                return EDGE_NONE;
            }
            float handednessAbs = Math.abs(handedness);
            if (handednessAbs > 0.10f && random.nextFloat() < 0.62f) {
                return handedness >= 0.0f ? EDGE_RIGHT : EDGE_LEFT;
            }
            float left = x;
            float right = (viewMetrics.width - 1.0f) - x;
            float top = y;
            float bottom = (viewMetrics.height - 1.0f) - y;
            float min = Math.min(Math.min(left, right), Math.min(top, bottom));
            if (min == left) {
                return EDGE_LEFT;
            }
            if (min == right) {
                return EDGE_RIGHT;
            }
            if (min == top) {
                return EDGE_TOP;
            }
            return EDGE_BOTTOM;
        }

        private float applyEdgeBiasX(float x, ViewMetrics viewMetrics, int edgeMode, float edgeBandPx, float strength) {
            if (!viewMetrics.valid()) {
                return x;
            }
            float s = clamp(strength, 0.20f, 0.88f);
            if (edgeMode == EDGE_LEFT) {
                return lerp(x, 1.0f + (random.nextFloat() * edgeBandPx), s);
            }
            if (edgeMode == EDGE_RIGHT) {
                return lerp(x, (viewMetrics.width - 2.0f) - (random.nextFloat() * edgeBandPx), s);
            }
            return x + ((random.nextFloat() * 2.0f - 1.0f) * 0.9f);
        }

        private float applyEdgeBiasY(float y, ViewMetrics viewMetrics, int edgeMode, float edgeBandPx, float strength) {
            if (!viewMetrics.valid()) {
                return y;
            }
            float s = clamp(strength, 0.20f, 0.88f);
            if (edgeMode == EDGE_TOP) {
                return lerp(y, 1.0f + (random.nextFloat() * edgeBandPx), s);
            }
            if (edgeMode == EDGE_BOTTOM) {
                return lerp(y, (viewMetrics.height - 2.0f) - (random.nextFloat() * edgeBandPx), s);
            }
            return y + ((random.nextFloat() * 2.0f - 1.0f) * 0.9f);
        }

        private static boolean isNearEdge(float x, float y, ViewMetrics viewMetrics, float edgeBandPx) {
            if (!viewMetrics.valid()) {
                return false;
            }
            return x < edgeBandPx
                    || y < edgeBandPx
                    || x > (viewMetrics.width - 1.0f - edgeBandPx)
                    || y > (viewMetrics.height - 1.0f - edgeBandPx);
        }

        private void beginSecondaryFinger(
                SecondaryFingerState secondary,
                float primaryX,
                float primaryY,
                float tanX,
                float tanY,
                ViewMetrics viewMetrics,
                BehaviorConfig.ProfileParams behavior
        ) {
            float handedSign = personaSnapshot.handedness >= 0.0f ? 1.0f : -1.0f;
            float lateralSign = random.nextFloat() < 0.70f ? handedSign : -handedSign;
            float lateral = behavior.secondaryBaseLateral + (random.nextFloat() * behavior.secondaryLateralVar);
            float forward = behavior.secondaryForwardMin + (random.nextFloat() * (behavior.secondaryForwardMax - behavior.secondaryForwardMin));
            secondary.offsetX = ((-tanY * lateral) * lateralSign) + (tanX * forward);
            secondary.offsetY = ((tanX * lateral) * lateralSign) + (tanY * forward);
            secondary.framesLeft = randBetween(behavior.multiTouchFramesMin, behavior.multiTouchFramesMax);
            secondary.active = true;
            secondary.x = primaryX + secondary.offsetX;
            secondary.y = primaryY + secondary.offsetY;
            if (viewMetrics.valid()) {
                secondary.x = clamp(secondary.x, 0.0f, viewMetrics.width - 1.0f);
                secondary.y = clamp(secondary.y, 0.0f, viewMetrics.height - 1.0f);
            }
        }

        private void updateSecondaryFinger(
                SecondaryFingerState secondary,
                float primaryX,
                float primaryY,
                float tanX,
                float tanY,
                ViewMetrics viewMetrics,
                BehaviorConfig.ProfileParams behavior
        ) {
            float relax = behavior.secondaryRelax;
            secondary.offsetX *= relax;
            secondary.offsetY *= relax;
            secondary.offsetX += ((-tanY) * (random.nextFloat() * (2.0f * behavior.secondaryDriftNoise) - behavior.secondaryDriftNoise));
            secondary.offsetY += ((tanX) * (random.nextFloat() * (2.0f * behavior.secondaryDriftNoise) - behavior.secondaryDriftNoise));
            secondary.x = primaryX + secondary.offsetX + ((random.nextFloat() * 2.0f - 1.0f) * 1.0f);
            secondary.y = primaryY + secondary.offsetY + ((random.nextFloat() * 2.0f - 1.0f) * 1.0f);
            if (viewMetrics.valid()) {
                secondary.x = clamp(secondary.x, 0.0f, viewMetrics.width - 1.0f);
                secondary.y = clamp(secondary.y, 0.0f, viewMetrics.height - 1.0f);
            }
        }

        private int randBetween(int minInclusive, int maxInclusive) {
            int lo = Math.min(minInclusive, maxInclusive);
            int hi = Math.max(minInclusive, maxInclusive);
            return lo + random.nextInt((hi - lo) + 1);
        }

        private ContactSample buildContact(int action, float pressure, float size, float orientation) {
            ContactSample c = new ContactSample();
            float p = action == MotionEvent.ACTION_UP ? Math.min(0.12f, pressure) : pressure;
            c.pressure = clamp(p, 0.01f, 1.0f);
            c.size = clamp(size, 0.05f, 0.95f);
            c.orientation = clamp(orientation, -0.90f, 0.90f);
            float baseMajor = 7.5f + (c.size * 20.0f);
            float baseMinor = 6.0f + (c.size * 15.0f);
            c.touchMajor = baseMajor;
            c.touchMinor = baseMinor;
            c.toolMajor = baseMajor * (0.95f + random.nextFloat() * 0.12f);
            c.toolMinor = baseMinor * (0.95f + random.nextFloat() * 0.12f);
            return c;
        }

        private void emitSingle(
                AtomicReference<MotionEvent> last,
                long downTime,
                int action,
                float x,
                float y,
                ContactSample contact,
                EventTraceCollector traceCollector,
                String tag
        ) {
            traceCollector.recordSingle(action, x, y, contact, tag);
            postEvent(ui, webView, last, downTime, action, x, y, contact);
        }

        private void emitMulti(
                AtomicReference<MotionEvent> last,
                long downTime,
                int action,
                float primaryX,
                float primaryY,
                ContactSample primary,
                int secondaryId,
                float secondaryX,
                float secondaryY,
                ContactSample secondary,
                EventTraceCollector traceCollector,
                String tag
        ) {
            traceCollector.recordMulti(action, primaryX, primaryY, primary, secondaryX, secondaryY, secondary, tag);
            postMultiTouchEvent(
                    ui,
                    webView,
                    last,
                    downTime,
                    action,
                    primaryX,
                    primaryY,
                    primary,
                    secondaryId,
                    secondaryX,
                    secondaryY,
                    secondary
            );
        }

        private static void postEvent(
                UiThread ui,
                WebView webView,
                AtomicReference<MotionEvent> last,
                long downTime,
                int action,
                float x,
                float y,
                ContactSample contact
        ) {
            ui.post(() -> {
                long now = System.currentTimeMillis();
                MotionEvent.PointerProperties pp = new MotionEvent.PointerProperties();
                pp.id = 0;
                pp.toolType = contact.toolType;
                MotionEvent.PointerCoords pc = new MotionEvent.PointerCoords();
                pc.x = x;
                pc.y = y;
                pc.pressure = contact.pressure;
                pc.size = contact.size;
                pc.orientation = contact.orientation;
                pc.touchMajor = contact.touchMajor;
                pc.touchMinor = contact.touchMinor;
                pc.toolMajor = contact.toolMajor;
                pc.toolMinor = contact.toolMinor;
                MotionEvent ev = MotionEvent.obtain(
                        downTime,
                        now,
                        action,
                        1,
                        new MotionEvent.PointerProperties[]{pp},
                        new MotionEvent.PointerCoords[]{pc},
                        0,
                        0,
                        1.0f,
                        1.0f,
                        0,
                        0,
                        InputDevice.SOURCE_TOUCHSCREEN,
                        0
                );
                last.set(ev);
                webView.dispatchTouchEvent(ev);
            });
        }

        private static void postMultiTouchEvent(
                UiThread ui,
                WebView webView,
                AtomicReference<MotionEvent> last,
                long downTime,
                int action,
                float primaryX,
                float primaryY,
                ContactSample primary,
                int secondaryId,
                float secondaryX,
                float secondaryY,
                ContactSample secondary
        ) {
            ui.post(() -> {
                long now = System.currentTimeMillis();
                MotionEvent.PointerProperties pp0 = new MotionEvent.PointerProperties();
                pp0.id = 0;
                pp0.toolType = primary.toolType;
                MotionEvent.PointerCoords pc0 = new MotionEvent.PointerCoords();
                pc0.x = primaryX;
                pc0.y = primaryY;
                pc0.pressure = primary.pressure;
                pc0.size = primary.size;
                pc0.orientation = primary.orientation;
                pc0.touchMajor = primary.touchMajor;
                pc0.touchMinor = primary.touchMinor;
                pc0.toolMajor = primary.toolMajor;
                pc0.toolMinor = primary.toolMinor;

                MotionEvent.PointerProperties pp1 = new MotionEvent.PointerProperties();
                pp1.id = secondaryId;
                pp1.toolType = secondary.toolType;
                MotionEvent.PointerCoords pc1 = new MotionEvent.PointerCoords();
                pc1.x = secondaryX;
                pc1.y = secondaryY;
                pc1.pressure = secondary.pressure;
                pc1.size = secondary.size;
                pc1.orientation = secondary.orientation;
                pc1.touchMajor = secondary.touchMajor;
                pc1.touchMinor = secondary.touchMinor;
                pc1.toolMajor = secondary.toolMajor;
                pc1.toolMinor = secondary.toolMinor;

                MotionEvent ev = MotionEvent.obtain(
                        downTime,
                        now,
                        action,
                        2,
                        new MotionEvent.PointerProperties[]{pp0, pp1},
                        new MotionEvent.PointerCoords[]{pc0, pc1},
                        0,
                        0,
                        1.0f,
                        1.0f,
                        0,
                        0,
                        InputDevice.SOURCE_TOUCHSCREEN,
                        0
                );
                last.set(ev);
                webView.dispatchTouchEvent(ev);
            });
        }
    }
}
