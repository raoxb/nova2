package com.example.apicmobdemo.app;

import android.app.Activity;
import android.os.Bundle;
import android.util.DisplayMetrics;
import android.webkit.WebSettings;
import android.webkit.WebView;

import com.example.apicmobdemo.bridge.ReconstructedApicmobBridge;
import com.example.apicmobdemo.webrtc.NoopSignalingClient;
import com.example.apicmobdemo.webrtc.SdkLikeWebRtcRuntime;
import com.example.apicmobdemo.webrtc.WebViewVdVideoCapturer;

import org.json.JSONObject;
import org.webrtc.DefaultVideoDecoderFactory;
import org.webrtc.DefaultVideoEncoderFactory;
import org.webrtc.EglBase;
import org.webrtc.PeerConnection;
import org.webrtc.PeerConnectionFactory;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

public class RtcHostActivity extends Activity {
    private WebView webView;
    private WebViewVdVideoCapturer rtcCapturer;
    private SdkLikeWebRtcRuntime runtime;
    private EglBase eglBase;
    private PeerConnectionFactory factory;
    private ReconstructedApicmobBridge.LocalApicmobBridge bridge;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        webView = new WebView(this);
        WebSettings settings = webView.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        setContentView(webView);

        DisplayMetrics dm = getResources().getDisplayMetrics();
        int width = dm.widthPixels;
        int height = dm.heightPixels;
        int densityDpi = dm.densityDpi;

        initWebRtcFactory();

        rtcCapturer = new WebViewVdVideoCapturer(this, webView, densityDpi);
        runtime = new SdkLikeWebRtcRuntime(
                this,
                webView,
                new BridgeRuntimeDeps.MainThreadUi(),
                reason -> finish()
        );

        bridge = new ReconstructedApicmobBridge.LocalApicmobBridge(
                webView,
                new JSONObject(),
                UUID.randomUUID().toString(),
                new BridgeRuntimeDeps.MainThreadUi(),
                new BridgeRuntimeDeps.LoggingBackend(),
                new BridgeRuntimeDeps.StaticDeviceInfo(""),
                new ReconstructedApicmobBridge.ScreenshotSource() {
                    @Override
                    public android.graphics.Bitmap capture() {
                        return rtcCapturer.captureBitmap(1000L);
                    }

                    @Override
                    public void release() {
                    }
                },
                this::finish
        );
        bridge.attach();

        List<PeerConnection.IceServer> iceServers = new ArrayList<>();
        runtime.start(
                factory,
                eglBase.getEglBaseContext(),
                iceServers,
                new NoopSignalingClient(),
                width,
                height,
                densityDpi
        );

        String url = getIntent().getStringExtra("url");
        if (url == null || url.isEmpty()) {
            url = "https://example.org";
        }
        webView.loadUrl(url);
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        try {
            if (bridge != null) {
                bridge.done("rtc_host_destroy");
            }
        } catch (Throwable ignore) {
        }
        try {
            if (runtime != null) {
                runtime.close();
            }
        } catch (Throwable ignore) {
        }
        try {
            if (factory != null) {
                factory.dispose();
            }
        } catch (Throwable ignore) {
        }
        try {
            if (eglBase != null) {
                eglBase.release();
            }
        } catch (Throwable ignore) {
        }
        if (webView != null) {
            try {
                webView.destroy();
            } catch (Throwable ignore) {
            }
        }
    }

    private void initWebRtcFactory() {
        PeerConnectionFactory.initialize(
                PeerConnectionFactory.InitializationOptions.builder(getApplicationContext()).createInitializationOptions()
        );
        eglBase = EglBase.create();
        DefaultVideoEncoderFactory encoderFactory =
                new DefaultVideoEncoderFactory(eglBase.getEglBaseContext(), true, true);
        DefaultVideoDecoderFactory decoderFactory =
                new DefaultVideoDecoderFactory(eglBase.getEglBaseContext());

        factory = PeerConnectionFactory.builder()
                .setVideoEncoderFactory(encoderFactory)
                .setVideoDecoderFactory(decoderFactory)
                .createPeerConnectionFactory();
    }
}
