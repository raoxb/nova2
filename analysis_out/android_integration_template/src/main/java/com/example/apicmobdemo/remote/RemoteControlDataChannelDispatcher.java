package com.example.apicmobdemo.remote;

import android.os.SystemClock;
import android.util.Log;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.webkit.WebView;

import com.example.apicmobdemo.bridge.ReconstructedApicmobBridge;

import org.json.JSONObject;
import org.webrtc.DataChannel;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;

public final class RemoteControlDataChannelDispatcher {
    private static final String TAG = "RemoteCtrlDispatcher";
    private static final long DRAG_GAP_MS = 500L;

    public interface SessionControl {
        void onCloseRequested(String reason);
    }

    private final WebView webView;
    private final ReconstructedApicmobBridge.UiThread ui;
    private final SessionControl sessionControl;

    private boolean dragging;
    private float lastDragX;
    private float lastDragY;
    private long lastMessageAt;

    public RemoteControlDataChannelDispatcher(
            WebView webView,
            ReconstructedApicmobBridge.UiThread ui,
            SessionControl sessionControl
    ) {
        this.webView = webView;
        this.ui = ui;
        this.sessionControl = sessionControl;
    }

    public void onDataChannelBuffer(DataChannel.Buffer buffer) {
        if (buffer == null || buffer.data == null) {
            return;
        }
        try {
            String message = byteBufferToUtf8(buffer.data);
            JSONObject json = new JSONObject(message);
            String action = json.optString("action", "");
            double x = json.optDouble("x", 0.0);
            double y = json.optDouble("y", 0.0);
            double dx = json.optDouble("deltaX", 0.0);
            double dy = json.optDouble("deltaY", 0.0);
            String text = json.optString("text", "");

            long now = SystemClock.uptimeMillis();
            if (lastMessageAt > 0
                    && (now - lastMessageAt) > DRAG_GAP_MS
                    && ("drag".equals(action) || "dragEnd".equals(action))
                    && dragging) {
                Log.w(TAG, "Detected potential network gap, treating as click instead of dragEnd");
                performClickNorm((float) x, (float) y);
                dragging = false;
                lastMessageAt = now;
                return;
            }
            lastMessageAt = now;

            switch (action) {
                case "dragStart":
                    performDragStartNorm((float) x, (float) y);
                    break;
                case "drag":
                    performDragNorm((float) x, (float) y, (float) dx, (float) dy);
                    break;
                case "dragEnd":
                    performDragEndNorm((float) x, (float) y);
                    break;
                case "click":
                    performClickNorm((float) x, (float) y);
                    break;
                case "keyInput":
                    performKeyInput(text);
                    break;
                case "paste":
                    performPaste(text, (float) x, (float) y);
                    break;
                case "goBack":
                    ui.post(() -> {
                        if (webView.canGoBack()) {
                            webView.goBack();
                        }
                    });
                    break;
                case "close":
                    if (sessionControl != null) {
                        sessionControl.onCloseRequested("remote_close");
                    }
                    break;
                default:
                    Log.w(TAG, "Unknown action received: " + action);
                    break;
            }
        } catch (Throwable e) {
            Log.e(TAG, "Error parsing control message: " + e.getMessage());
        }
    }

    private void performClickNorm(float rx, float ry) {
        ui.post(() -> {
            float x = rx * webView.getWidth();
            float y = ry * webView.getHeight();
            long t = SystemClock.uptimeMillis();
            MotionEvent down = MotionEvent.obtain(t, t, MotionEvent.ACTION_DOWN, x, y, 0);
            MotionEvent up = MotionEvent.obtain(t, t + 12, MotionEvent.ACTION_UP, x, y, 0);
            webView.dispatchTouchEvent(down);
            webView.dispatchTouchEvent(up);
            down.recycle();
            up.recycle();
            Log.i(TAG, "Performing click at (" + x + "," + y + ")");
        });
    }

    private void performDragStartNorm(float rx, float ry) {
        ui.post(() -> {
            float x = rx * webView.getWidth();
            float y = ry * webView.getHeight();
            long t = SystemClock.uptimeMillis();
            MotionEvent down = MotionEvent.obtain(t, t, MotionEvent.ACTION_DOWN, x, y, 0);
            webView.dispatchTouchEvent(down);
            down.recycle();
            dragging = true;
            lastDragX = x;
            lastDragY = y;
            Log.i(TAG, "Drag start at (" + x + "," + y + ")");
        });
    }

    private void performDragNorm(float rx, float ry, float deltaX, float deltaY) {
        ui.post(() -> {
            if (!dragging) {
                performDragStartNorm(rx, ry);
                return;
            }
            float tx = rx * webView.getWidth();
            float ty = ry * webView.getHeight();
            float x = (Math.abs(deltaX) > 0.00001f || Math.abs(deltaY) > 0.00001f)
                    ? lastDragX + (deltaX * webView.getWidth())
                    : tx;
            float y = (Math.abs(deltaX) > 0.00001f || Math.abs(deltaY) > 0.00001f)
                    ? lastDragY + (deltaY * webView.getHeight())
                    : ty;
            long t = SystemClock.uptimeMillis();
            MotionEvent move = MotionEvent.obtain(t, t, MotionEvent.ACTION_MOVE, x, y, 0);
            webView.dispatchTouchEvent(move);
            move.recycle();
            lastDragX = x;
            lastDragY = y;
        });
    }

    private void performDragEndNorm(float rx, float ry) {
        ui.post(() -> {
            float x = rx * webView.getWidth();
            float y = ry * webView.getHeight();
            long t = SystemClock.uptimeMillis();
            MotionEvent up = MotionEvent.obtain(t, t, MotionEvent.ACTION_UP, x, y, 0);
            webView.dispatchTouchEvent(up);
            up.recycle();
            dragging = false;
            Log.i(TAG, "Ending drag at (" + x + "," + y + ")");
        });
    }

    private void performKeyInput(String text) {
        if (text == null) {
            return;
        }
        switch (text) {
            case "↑":
                dispatchKey(KeyEvent.KEYCODE_DPAD_UP);
                return;
            case "↓":
                dispatchKey(KeyEvent.KEYCODE_DPAD_DOWN);
                return;
            case "←":
                dispatchKey(KeyEvent.KEYCODE_DPAD_LEFT);
                return;
            case "→":
                dispatchKey(KeyEvent.KEYCODE_DPAD_RIGHT);
                return;
            case "\u007f":
            case "\\u007f":
            case "DEL":
                dispatchKey(KeyEvent.KEYCODE_FORWARD_DEL);
                return;
            case "BACKSPACE":
                dispatchKey(KeyEvent.KEYCODE_DEL);
                return;
            default:
                break;
        }

        if (text.length() == 1) {
            injectTextByJs(text);
            return;
        }
        injectTextByJs(text);
    }

    private void dispatchKey(int keyCode) {
        ui.post(() -> {
            long t = SystemClock.uptimeMillis();
            KeyEvent down = new KeyEvent(t, t, KeyEvent.ACTION_DOWN, keyCode, 0);
            KeyEvent up = new KeyEvent(t, t, KeyEvent.ACTION_UP, keyCode, 0);
            webView.dispatchKeyEvent(down);
            webView.dispatchKeyEvent(up);
        });
    }

    private void performPaste(String text, float rx, float ry) {
        final String escaped = JSONObject.quote(text == null ? "" : text);
        String activeEditableJs =
                "(function(){var el=document.activeElement;"
                        + "if(!el){return false;}"
                        + "var tag=(el.tagName||'').toUpperCase();"
                        + "return tag==='INPUT'||tag==='TEXTAREA'||el.isContentEditable===true;"
                        + "})()";
        ui.post(() -> webView.evaluateJavascript(activeEditableJs, editable -> {
            if ("true".equals(editable)) {
                injectTextByJs(text);
                return;
            }
            performClickNorm(rx, ry);
            ui.postDelayed(() -> {
                String focusByPoint =
                        "(function(){"
                                + "var x=" + (rx * webView.getWidth()) + ";"
                                + "var y=" + (ry * webView.getHeight()) + ";"
                                + "var e=document.elementFromPoint(x,y);"
                                + "while(e){"
                                + "var t=(e.tagName||'').toUpperCase();"
                                + "if(t==='INPUT'||t==='TEXTAREA'||e.isContentEditable===true){e.focus();return true;}"
                                + "e=e.parentElement;"
                                + "}"
                                + "return false;"
                                + "})()";
                webView.evaluateJavascript(focusByPoint, result -> {
                    if ("true".equals(result)) {
                        injectTextByJs(text);
                        Log.i(TAG, "Direct paste success: " + text);
                    } else {
                        Log.w(TAG, "Direct paste failed, no focused editable element");
                    }
                });
            }, 100L);
        }));
    }

    private void injectTextByJs(String text) {
        String escaped = JSONObject.quote(text == null ? "" : text);
        String script =
                "(function(v){"
                        + "var el=document.activeElement;"
                        + "if(!el){return false;}"
                        + "if(el.isContentEditable===true){document.execCommand('insertText',false,v);return true;}"
                        + "var tag=(el.tagName||'').toUpperCase();"
                        + "if(tag==='INPUT'||tag==='TEXTAREA'){"
                        + "var s=el.selectionStart||0,e=el.selectionEnd||0;"
                        + "var old=el.value||'';"
                        + "el.value=old.slice(0,s)+v+old.slice(e);"
                        + "var n=s+v.length;el.selectionStart=n;el.selectionEnd=n;"
                        + "el.dispatchEvent(new Event('input',{bubbles:true}));"
                        + "return true;}"
                        + "return false;"
                        + "})(" + escaped + ");";
        ui.post(() -> webView.evaluateJavascript(script, null));
    }

    private static String byteBufferToUtf8(ByteBuffer src) {
        ByteBuffer copy = src.slice();
        byte[] data = new byte[copy.remaining()];
        copy.get(data);
        return new String(data, StandardCharsets.UTF_8);
    }
}
