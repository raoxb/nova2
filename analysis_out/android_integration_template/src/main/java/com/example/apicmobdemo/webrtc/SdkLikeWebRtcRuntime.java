package com.example.apicmobdemo.webrtc;

import android.content.Context;
import android.util.Log;
import android.webkit.WebView;

import com.example.apicmobdemo.bridge.ReconstructedApicmobBridge;
import com.example.apicmobdemo.remote.RemoteControlDataChannelDispatcher;

import org.json.JSONObject;
import org.webrtc.DataChannel;
import org.webrtc.EglBase;
import org.webrtc.IceCandidate;
import org.webrtc.MediaConstraints;
import org.webrtc.PeerConnection;
import org.webrtc.PeerConnectionFactory;
import org.webrtc.RtpReceiver;
import org.webrtc.RtpSender;
import org.webrtc.SessionDescription;
import org.webrtc.SurfaceTextureHelper;
import org.webrtc.SdpObserver;
import org.webrtc.VideoSource;
import org.webrtc.VideoTrack;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public final class SdkLikeWebRtcRuntime {
    private static final String TAG = "SdkLikeWebRtcRuntime";

    public interface SessionControl {
        void onCloseFromRemote(String reason);
    }

    private final Context context;
    private final WebView webView;
    private final ReconstructedApicmobBridge.UiThread ui;
    private final SessionControl sessionControl;

    private PeerConnectionFactory factory;
    private PeerConnection peerConnection;
    private SurfaceTextureHelper surfaceTextureHelper;
    private WebViewVdVideoCapturer capturer;
    private VideoSource videoSource;
    private VideoTrack videoTrack;
    private SignalingClient signalingClient;
    private SignalingMessageRouter signalingRouter;
    private RemoteControlDataChannelDispatcher remoteDispatcher;

    public SdkLikeWebRtcRuntime(
            Context context,
            WebView webView,
            ReconstructedApicmobBridge.UiThread ui,
            SessionControl sessionControl
    ) {
        this.context = context.getApplicationContext();
        this.webView = webView;
        this.ui = ui;
        this.sessionControl = sessionControl;
    }

    public void start(
            PeerConnectionFactory factory,
            EglBase.Context eglContext,
            List<PeerConnection.IceServer> iceServers,
            SignalingClient signalingClient,
            int width,
            int height,
            int densityDpi
    ) {
        this.factory = factory;
        this.signalingClient = signalingClient;

        remoteDispatcher = new RemoteControlDataChannelDispatcher(webView, ui, reason -> {
            if (sessionControl != null) {
                sessionControl.onCloseFromRemote(reason);
            }
        });

        List<PeerConnection.IceServer> servers = iceServers == null ? Collections.emptyList() : new ArrayList<>(iceServers);
        PeerConnection.RTCConfiguration rtcConfig = new PeerConnection.RTCConfiguration(servers);
        peerConnection = factory.createPeerConnection(rtcConfig, buildPeerObserver());
        if (peerConnection == null) {
            throw new IllegalStateException("peerConnection create failed");
        }

        videoSource = factory.createVideoSource(false);
        surfaceTextureHelper = SurfaceTextureHelper.create("apicmob-capture-thread", eglContext);
        capturer = new WebViewVdVideoCapturer(context, webView, densityDpi);
        capturer.initialize(surfaceTextureHelper, context, videoSource.getCapturerObserver());
        capturer.startCapture(width, height, 15);

        videoTrack = factory.createVideoTrack("apicmob-video", videoSource);
        List<String> streamIds = Collections.singletonList("apicmob-stream");
        RtpSender sender = peerConnection.addTrack(videoTrack, streamIds);
        Log.i(TAG, "video track sender=" + sender);

        signalingRouter = new SignalingMessageRouter(new SignalingMessageRouter.Callback() {
            @Override
            public void onSdpOffer(JSONObject offer) {
                applyRemoteOfferAndAnswer(offer);
            }

            @Override
            public void onSdpAnswer(JSONObject answer) {
                applyRemoteAnswer(answer);
            }

            @Override
            public void onIceCandidate(JSONObject candidate) {
                applyRemoteIceCandidate(candidate);
            }

            @Override
            public void onStatus(JSONObject status) {
                Log.i(TAG, "signaling status=" + status);
            }

            @Override
            public void onPong(JSONObject pong) {
                Log.d(TAG, "signaling pong=" + pong);
            }

            @Override
            public void onDone() {
                Log.i(TAG, "signaling done");
                close();
            }

            @Override
            public void onError(Exception error) {
                Log.e(TAG, "signaling error", error);
            }
        });

        signalingClient.connect(new SignalingClient.Listener() {
            @Override
            public void onOpen() {
                Log.i(TAG, "signaling connected");
            }

            @Override
            public void onMessage(JSONObject response) {
                signalingRouter.onSignalingResponse(response);
            }

            @Override
            public void onError(Exception error) {
                Log.e(TAG, "signaling transport error", error);
            }

            @Override
            public void onClosed() {
                Log.i(TAG, "signaling closed");
            }
        });
    }

    public void close() {
        try {
            if (signalingClient != null) {
                signalingClient.close();
            }
        } catch (Throwable ignore) {
        }
        try {
            if (capturer != null) {
                capturer.stopCapture();
                capturer.dispose();
            }
        } catch (Throwable ignore) {
        }
        try {
            if (videoTrack != null) {
                videoTrack.dispose();
            }
        } catch (Throwable ignore) {
        }
        try {
            if (videoSource != null) {
                videoSource.dispose();
            }
        } catch (Throwable ignore) {
        }
        try {
            if (surfaceTextureHelper != null) {
                surfaceTextureHelper.dispose();
            }
        } catch (Throwable ignore) {
        }
        try {
            if (peerConnection != null) {
                peerConnection.close();
                peerConnection.dispose();
            }
        } catch (Throwable ignore) {
        }
    }

    private PeerConnection.Observer buildPeerObserver() {
        return new PeerConnection.Observer() {
            @Override
            public void onSignalingChange(PeerConnection.SignalingState newState) {
                Log.d(TAG, "signaling state=" + newState);
            }

            @Override
            public void onIceConnectionChange(PeerConnection.IceConnectionState newState) {
                Log.d(TAG, "ice state=" + newState);
            }

            @Override
            public void onIceConnectionReceivingChange(boolean receiving) {
            }

            @Override
            public void onIceGatheringChange(PeerConnection.IceGatheringState newState) {
            }

            @Override
            public void onIceCandidate(IceCandidate candidate) {
                sendLocalIceCandidate(candidate);
            }

            @Override
            public void onIceCandidatesRemoved(IceCandidate[] candidates) {
            }

            @Override
            public void onAddStream(org.webrtc.MediaStream stream) {
            }

            @Override
            public void onRemoveStream(org.webrtc.MediaStream stream) {
            }

            @Override
            public void onDataChannel(DataChannel dataChannel) {
                dataChannel.registerObserver(new DataChannel.Observer() {
                    @Override
                    public void onBufferedAmountChange(long previousAmount) {
                    }

                    @Override
                    public void onStateChange() {
                        Log.i(TAG, "data channel state=" + dataChannel.state());
                    }

                    @Override
                    public void onMessage(DataChannel.Buffer buffer) {
                        remoteDispatcher.onDataChannelBuffer(buffer);
                    }
                });
            }

            @Override
            public void onRenegotiationNeeded() {
            }

            @Override
            public void onAddTrack(RtpReceiver receiver, org.webrtc.MediaStream[] mediaStreams) {
            }
        };
    }

    private void applyRemoteOfferAndAnswer(JSONObject offer) {
        if (offer == null || peerConnection == null) {
            return;
        }
        String sdp = offer.optString("sdp", "");
        SessionDescription remote = new SessionDescription(SessionDescription.Type.OFFER, sdp);
        peerConnection.setRemoteDescription(new LoggingSdpObserver("setRemoteOffer"), remote);

        MediaConstraints constraints = new MediaConstraints();
        peerConnection.createAnswer(new SdpObserver() {
            @Override
            public void onCreateSuccess(SessionDescription sdp) {
                peerConnection.setLocalDescription(new LoggingSdpObserver("setLocalAnswer"), sdp);
                sendLocalAnswer(sdp);
            }

            @Override
            public void onSetSuccess() {
            }

            @Override
            public void onCreateFailure(String error) {
                Log.e(TAG, "createAnswer failed: " + error);
            }

            @Override
            public void onSetFailure(String error) {
                Log.e(TAG, "setLocalAnswer failed: " + error);
            }
        }, constraints);
    }

    private void applyRemoteAnswer(JSONObject answer) {
        if (answer == null || peerConnection == null) {
            return;
        }
        String sdp = answer.optString("sdp", "");
        SessionDescription remote = new SessionDescription(SessionDescription.Type.ANSWER, sdp);
        peerConnection.setRemoteDescription(new LoggingSdpObserver("setRemoteAnswer"), remote);
    }

    private void applyRemoteIceCandidate(JSONObject candidate) {
        if (candidate == null || peerConnection == null) {
            return;
        }
        String sdpMid = candidate.optString("sdpMid", "0");
        int sdpMLineIndex = candidate.optInt("sdpMLineIndex", 0);
        String sdp = candidate.optString("candidate", "");
        peerConnection.addIceCandidate(new IceCandidate(sdpMid, sdpMLineIndex, sdp));
    }

    private void sendLocalAnswer(SessionDescription sdp) {
        if (signalingClient == null || sdp == null) {
            return;
        }
        try {
            JSONObject content = new JSONObject();
            JSONObject answer = new JSONObject();
            answer.put("type", "answer");
            answer.put("sdp", sdp.description);
            content.put("sdpAnswer", answer);

            JSONObject req = new JSONObject();
            req.put("content", content);
            signalingClient.send(req);
        } catch (Exception e) {
            Log.e(TAG, "sendLocalAnswer failed", e);
        }
    }

    private void sendLocalIceCandidate(IceCandidate c) {
        if (signalingClient == null || c == null) {
            return;
        }
        try {
            JSONObject content = new JSONObject();
            JSONObject candidate = new JSONObject();
            candidate.put("candidate", c.sdp);
            candidate.put("sdpMid", c.sdpMid);
            candidate.put("sdpMLineIndex", c.sdpMLineIndex);
            content.put("iceCandidate", candidate);

            JSONObject req = new JSONObject();
            req.put("content", content);
            signalingClient.send(req);
        } catch (Exception e) {
            Log.e(TAG, "sendLocalIceCandidate failed", e);
        }
    }

    private static final class LoggingSdpObserver implements SdpObserver {
        private final String label;

        LoggingSdpObserver(String label) {
            this.label = label;
        }

        @Override
        public void onCreateSuccess(SessionDescription sessionDescription) {
        }

        @Override
        public void onSetSuccess() {
            Log.d(TAG, label + " success");
        }

        @Override
        public void onCreateFailure(String error) {
            Log.e(TAG, label + " create failed: " + error);
        }

        @Override
        public void onSetFailure(String error) {
            Log.e(TAG, label + " set failed: " + error);
        }
    }
}
