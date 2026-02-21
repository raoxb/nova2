package com.example.apicmobdemo.webrtc;

import org.json.JSONObject;

public final class NoopSignalingClient implements SignalingClient {
    private Listener listener;

    @Override
    public void connect(Listener listener) {
        this.listener = listener;
        if (listener != null) {
            listener.onOpen();
        }
    }

    @Override
    public void send(JSONObject request) {
        // demo stub
    }

    @Override
    public void close() {
        if (listener != null) {
            listener.onClosed();
        }
    }
}
