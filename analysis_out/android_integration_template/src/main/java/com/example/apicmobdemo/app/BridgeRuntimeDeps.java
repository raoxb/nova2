package com.example.apicmobdemo.app;

import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import com.example.apicmobdemo.bridge.ReconstructedApicmobBridge;

import java.util.List;

public final class BridgeRuntimeDeps {
    private BridgeRuntimeDeps() {
    }

    public static final class MainThreadUi implements ReconstructedApicmobBridge.UiThread {
        private final Handler main = new Handler(Looper.getMainLooper());

        @Override
        public void runOnUiThread(Runnable r) {
            main.post(r);
        }

        @Override
        public void post(Runnable r) {
            main.post(r);
        }

        @Override
        public void postDelayed(Runnable r, long delayMs) {
            main.postDelayed(r, delayMs);
        }
    }

    public static final class StaticDeviceInfo implements ReconstructedApicmobBridge.DeviceInfo {
        private final String gaid;

        public StaticDeviceInfo(String gaid) {
            this.gaid = gaid;
        }

        @Override
        public String getGaid() {
            return gaid;
        }
    }

    public static final class LoggingBackend implements ReconstructedApicmobBridge.Backend {
        private static final String TAG = "ApicmobDemo";

        @Override
        public String getGatewayBase() {
            return "https://example.invalid";
        }

        @Override
        public void reportDone(String gatewayBase, String sessionId, String result) {
            Log.i(TAG, "reportDone sessionId=" + sessionId + " result=" + result);
        }

        @Override
        public void uploadEvents(String gatewayBase, String sessionId, List<String> events) {
            Log.i(TAG, "uploadEvents sessionId=" + sessionId + " count=" + events.size());
        }

        @Override
        public void uploadLogs(String gatewayBase, String sessionId, List<String> logs) {
            Log.i(TAG, "uploadLogs sessionId=" + sessionId + " count=" + logs.size());
        }

        @Override
        public boolean isSignalingConnected() {
            return false;
        }

        @Override
        public void reportSignalingStatus(
                String sessionId,
                ReconstructedApicmobBridge.SignalStatus status,
                String currentUrl,
                ReconstructedApicmobBridge.SignalCallback cb
        ) {
            Log.i(TAG, "signalStatus sessionId=" + sessionId + " status=" + status + " url=" + currentUrl);
            if (cb != null) {
                cb.onComplete(true, null);
            }
        }
    }

    public static final class SignalingLoggingBackend extends LoggingBackend {
        @Override
        public boolean isSignalingConnected() {
            return true;
        }
    }

}
