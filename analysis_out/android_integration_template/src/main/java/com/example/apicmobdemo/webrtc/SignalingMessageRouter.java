package com.example.apicmobdemo.webrtc;

import org.json.JSONObject;

public final class SignalingMessageRouter {

    public interface Callback {
        void onSdpOffer(JSONObject offer);
        void onSdpAnswer(JSONObject answer);
        void onIceCandidate(JSONObject candidate);
        void onStatus(JSONObject status);
        void onPong(JSONObject pong);
        void onDone();
        void onError(Exception error);
    }

    private final Callback callback;

    public SignalingMessageRouter(Callback callback) {
        this.callback = callback;
    }

    public void onSignalingResponse(JSONObject response) {
        try {
            JSONObject error = response.optJSONObject("error");
            if (error != null) {
                int code = error.optInt("code", -1);
                String message = error.optString("message", "unknown");
                callback.onError(new Exception("Signaling error code=" + code + " message=" + message));
                return;
            }

            JSONObject content = response.optJSONObject("content");
            if (content == null) {
                return;
            }
            if (content.has("sdpOffer")) {
                callback.onSdpOffer(content.optJSONObject("sdpOffer"));
                return;
            }
            if (content.has("sdpAnswer")) {
                callback.onSdpAnswer(content.optJSONObject("sdpAnswer"));
                return;
            }
            if (content.has("iceCandidate")) {
                callback.onIceCandidate(content.optJSONObject("iceCandidate"));
                return;
            }
            if (content.has("status")) {
                callback.onStatus(content.optJSONObject("status"));
                return;
            }
            if (content.has("pong")) {
                callback.onPong(content.optJSONObject("pong"));
                return;
            }
            if (content.has("done")) {
                callback.onDone();
            }
        } catch (Exception e) {
            callback.onError(e);
        }
    }
}
