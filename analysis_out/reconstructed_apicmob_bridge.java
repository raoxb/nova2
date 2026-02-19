// Reconstructed from testBQ_nv_0915.apk analysis artifacts.
// Purpose: readable, behavior-equivalent model of the WebView JS bridge "apicmob".
// Note: external services are represented as interfaces to keep the logic explicit.

import android.graphics.Bitmap;
import android.graphics.Path;
import android.graphics.PathMeasure;
import android.graphics.PointF;
import android.os.SystemClock;
import android.view.MotionEvent;
import android.view.animation.AccelerateDecelerateInterpolator;
import android.webkit.JavascriptInterface;
import android.webkit.WebView;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Collections;
import java.util.List;
import java.util.Random;
import java.util.Timer;
import java.util.TimerTask;
import java.util.concurrent.atomic.AtomicReference;

public class reconstructed_apicmob_bridge {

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
                return Base64.getEncoder().encodeToString(out.toByteArray());
            } catch (Exception ignore) {
                return "";
            }
        }

        @JavascriptInterface
        public boolean scroll(float x1, float y1, float x2, float y2, long durationMs) {
            if (currentScrollTask != null && currentScrollTask.isRunning()) {
                return false;
            }
            currentScrollTask = new GestureScrollTask(webView, new PointF(x1, y1), new PointF(x2, y2), durationMs, ui);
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
        private final WebView webView;
        private final PointF from;
        private final PointF to;
        private final PointF control;
        private final long durationMs;
        private final UiThread ui;
        private final Random random = new Random(SystemClock.elapsedRealtime());
        private volatile boolean running = true;

        public GestureScrollTask(WebView webView, PointF from, PointF to, long durationMs, UiThread ui) {
            this.webView = webView;
            this.from = from;
            this.to = to;
            this.durationMs = durationMs;
            this.ui = ui;
            this.control = new PointF(
                    ((random.nextInt(100) / 100.0f) * (to.x - from.x)) + from.x,
                    ((random.nextInt(100) / 100.0f) * (to.y - from.y)) + from.y
            );
        }

        public boolean isRunning() {
            return running;
        }

        @Override
        public void run() {
            random.setSeed(SystemClock.elapsedRealtime());
            AccelerateDecelerateInterpolator interpolator = new AccelerateDecelerateInterpolator();
            Path path = new Path();
            path.moveTo(from.x, from.y);
            path.quadTo(control.x, control.y, to.x, to.y);
            PathMeasure pm = new PathMeasure(path, false);
            float length = pm.getLength();
            float[] pos = new float[2];
            float[] tan = new float[2];
            AtomicReference<MotionEvent> last = new AtomicReference<>();
            int steps = (int) Math.ceil(durationMs / 20.0);
            long elapsed = 0;
            for (int i = 0; i < steps; i++) {
                float d = interpolator.getInterpolation((elapsed * 1.0f) / durationMs) * length;
                if (pm.getPosTan(d, pos, tan)) {
                    int action;
                    if (i == 0) {
                        action = MotionEvent.ACTION_DOWN;
                    } else if (i == steps - 1) {
                        action = MotionEvent.ACTION_UP;
                    } else {
                        action = MotionEvent.ACTION_MOVE;
                    }
                    final int a = action;
                    final float x = pos[0];
                    final float y = pos[1];
                    ui.post(() -> {
                        long now = System.currentTimeMillis();
                        MotionEvent ev = MotionEvent.obtain(now, now + 2, a, x, y, 0);
                        last.set(ev);
                        webView.dispatchTouchEvent(ev);
                    });
                }
                elapsed += 20;
                if (i < steps - 1) {
                    SystemClock.sleep(20);
                }
            }
            MotionEvent ev = last.get();
            if (ev != null) {
                ev.recycle();
            }
            running = false;
        }
    }
}

