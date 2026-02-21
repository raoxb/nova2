package com.example.apicmobdemo.webrtc;

import org.json.JSONObject;

public interface SignalingClient {
    interface Listener {
        void onOpen();
        void onMessage(JSONObject response);
        void onError(Exception error);
        void onClosed();
    }

    void connect(Listener listener);

    void send(JSONObject request);

    void close();
}
