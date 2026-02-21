package com.example.apicmobdemo.app;

import android.app.Activity;
import android.os.Bundle;
import android.util.DisplayMetrics;
import android.widget.TextView;

import com.example.apicmobdemo.bridge.ReconstructedApicmobBridge;
import com.example.apicmobdemo.capture.VdPresentationBitmapCapture;

import org.json.JSONObject;

import java.io.File;
import java.util.UUID;

public class BridgeHostActivity extends Activity {
    private ReconstructedApicmobBridge.LocalApicmobBridge bridge;
    private VdPresentationBitmapCapture capture;
    private boolean closed;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        TextView tv = new TextView(this);
        tv.setText("Bridge running in VirtualDisplay Presentation. Check logs and CSV trace file.");
        setContentView(tv);

        DisplayMetrics dm = getResources().getDisplayMetrics();
        int width = dm.widthPixels;
        int height = dm.heightPixels;
        int densityDpi = dm.densityDpi;

        capture = new VdPresentationBitmapCapture(this, width, height, densityDpi);

        JSONObject cfg = new JSONObject();
        String sessionId = UUID.randomUUID().toString();

        bridge = new ReconstructedApicmobBridge.LocalApicmobBridge(
                capture.getWebView(),
                cfg,
                sessionId,
                new BridgeRuntimeDeps.MainThreadUi(),
                new BridgeRuntimeDeps.LoggingBackend(),
                new BridgeRuntimeDeps.StaticDeviceInfo(""),
                capture,
                this::finish
        );
        bridge.attach();
        bridge.setScrollProfile(ReconstructedApicmobBridge.GestureScrollTask.ScrollProfile.NATURAL);
        bridge.setScrollBehaviorConfig(buildBehaviorConfig());

        String url = getIntent().getStringExtra("url");
        if (url == null || url.isEmpty()) {
            url = "https://example.org";
        }
        capture.getWebView().loadUrl(url);
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (!closed) {
            closed = true;
            if (bridge != null) {
                try {
                    bridge.done("host_destroy");
                } catch (Throwable ignore) {
                }
            } else if (capture != null) {
                try {
                    capture.release();
                } catch (Throwable ignore) {
                }
            }
        }
    }

    private String buildBehaviorConfig() {
        try {
            JSONObject natural = new JSONObject();
            natural.put("multiTouchStartProb", 0.05);
            natural.put("edgeEpisodeChance", 0.08);
            natural.put("misTouchChance", 0.03);

            JSONObject aggressive = new JSONObject();
            aggressive.put("multiTouchStartProb", 0.10);
            aggressive.put("edgeEpisodeChance", 0.14);
            aggressive.put("misTouchChance", 0.06);

            JSONObject trace = new JSONObject();
            trace.put("enabled", true);
            String tracePath = new File(getFilesDir(), "gesture_trace.csv").getAbsolutePath();
            trace.put("path", tracePath);
            trace.put("maxRows", 20000);

            JSONObject root = new JSONObject();
            root.put("natural", natural);
            root.put("aggressive", aggressive);
            root.put("trace", trace);
            return root.toString();
        } catch (Exception ignore) {
            return "{}";
        }
    }
}
