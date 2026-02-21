package com.example.apicmobdemo.webrtc;

import android.app.Presentation;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.PixelFormat;
import android.hardware.display.DisplayManager;
import android.hardware.display.VirtualDisplay;
import android.media.Image;
import android.media.ImageReader;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.view.Display;
import android.view.PixelCopy;
import android.view.Surface;
import android.view.SurfaceTexture;
import android.view.ViewGroup;
import android.webkit.WebView;
import android.widget.FrameLayout;

import org.webrtc.CapturerObserver;
import org.webrtc.SurfaceTextureHelper;
import org.webrtc.VideoCapturer;

import java.nio.ByteBuffer;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

public final class WebViewVdVideoCapturer implements VideoCapturer {
    private static final int MAIN_TIMEOUT_MS = 3000;

    private final Context appContext;
    private final WebView webView;
    private final int densityDpi;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());

    private SurfaceTextureHelper surfaceTextureHelper;
    private CapturerObserver capturerObserver;
    private VirtualDisplay virtualDisplay;
    private Surface outputSurface;
    private WebViewPresentation presentation;
    private boolean started;
    private int width;
    private int height;

    public WebViewVdVideoCapturer(Context context, WebView webView, int densityDpi) {
        this.appContext = context.getApplicationContext();
        this.webView = webView;
        this.densityDpi = densityDpi;
    }

    @Override
    public void initialize(
            SurfaceTextureHelper surfaceTextureHelper,
            Context context,
            CapturerObserver capturerObserver
    ) {
        this.surfaceTextureHelper = surfaceTextureHelper;
        this.capturerObserver = capturerObserver;
        this.surfaceTextureHelper.startListening(frame -> {
            if (this.capturerObserver != null) {
                this.capturerObserver.onFrameCaptured(frame);
            }
        });
    }

    @Override
    public void startCapture(int width, int height, int fps) {
        this.width = width;
        this.height = height;
        runOnMainThreadSync(() -> {
            if (started) {
                return;
            }
            SurfaceTexture surfaceTexture = surfaceTextureHelper.getSurfaceTexture();
            surfaceTexture.setDefaultBufferSize(width, height);
            outputSurface = new Surface(surfaceTexture);

            DisplayManager dm = (DisplayManager) appContext.getSystemService(Context.DISPLAY_SERVICE);
            int flags = DisplayManager.VIRTUAL_DISPLAY_FLAG_OWN_CONTENT_ONLY
                    | DisplayManager.VIRTUAL_DISPLAY_FLAG_PRESENTATION;
            virtualDisplay = dm.createVirtualDisplay(
                    "apicmob-vd-webrtc",
                    width,
                    height,
                    densityDpi,
                    outputSurface,
                    flags,
                    null,
                    null
            );
            Display display = virtualDisplay.getDisplay();
            presentation = new WebViewPresentation(appContext, display, webView, width, height);
            presentation.show();

            surfaceTexture.setOnFrameAvailableListener(
                    texture -> surfaceTextureHelper.forceFrame(),
                    mainHandler
            );

            if (capturerObserver != null) {
                capturerObserver.onCapturerStarted(true);
            }
            started = true;
        });
    }

    @Override
    public void stopCapture() {
        runOnMainThreadSync(this::releaseInternal);
    }

    @Override
    public void changeCaptureFormat(int width, int height, int fps) {
        stopCapture();
        startCapture(width, height, fps);
    }

    @Override
    public void dispose() {
        runOnMainThreadSync(() -> {
            releaseInternal();
            if (surfaceTextureHelper != null) {
                surfaceTextureHelper.stopListening();
            }
        });
    }

    @Override
    public boolean isScreencast() {
        return true;
    }

    public Bitmap captureBitmap(long timeoutMs) {
        if (!started) {
            return null;
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && outputSurface != null && outputSurface.isValid()) {
            Bitmap viaPixelCopy = captureByPixelCopy(timeoutMs);
            if (viaPixelCopy != null) {
                return viaPixelCopy;
            }
        }
        Bitmap viaImageReader = captureByTemporaryImageReader(timeoutMs);
        if (viaImageReader != null) {
            return viaImageReader;
        }
        return drawWebViewFallback();
    }

    private Bitmap captureByPixelCopy(long timeoutMs) {
        AtomicReference<Bitmap> result = new AtomicReference<>();
        AtomicBoolean success = new AtomicBoolean(false);
        CountDownLatch latch = new CountDownLatch(1);
        runOnMainThreadSync(() -> {
            Bitmap bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
            PixelCopy.request(outputSurface, bitmap, code -> {
                success.set(code == PixelCopy.SUCCESS);
                if (code == PixelCopy.SUCCESS) {
                    result.set(bitmap);
                } else {
                    bitmap.recycle();
                }
                latch.countDown();
            }, mainHandler);
        });
        awaitLatch(latch, timeoutMs);
        return success.get() ? result.get() : null;
    }

    private Bitmap captureByTemporaryImageReader(long timeoutMs) {
        final AtomicReference<Bitmap> out = new AtomicReference<>();
        final CountDownLatch latch = new CountDownLatch(1);
        final AtomicReference<VirtualDisplay> vdRef = new AtomicReference<>();
        runOnMainThreadSync(() -> {
            DisplayManager dm = (DisplayManager) appContext.getSystemService(Context.DISPLAY_SERVICE);
            ImageReader reader = ImageReader.newInstance(width, height, PixelFormat.RGBA_8888, 1);
            try {
                VirtualDisplay vd = dm.createVirtualDisplay(
                        "apicmob-vd-snapshot",
                        width,
                        height,
                        densityDpi,
                        reader.getSurface(),
                        DisplayManager.VIRTUAL_DISPLAY_FLAG_OWN_CONTENT_ONLY
                );
                vdRef.set(vd);
                reader.setOnImageAvailableListener(r -> {
                    Image image = null;
                    try {
                        image = r.acquireLatestImage();
                        if (image != null) {
                            out.set(imageToBitmap(image));
                        }
                    } catch (Throwable ignore) {
                    } finally {
                        if (image != null) {
                            image.close();
                        }
                        latch.countDown();
                    }
                }, mainHandler);
            } catch (Throwable ignore) {
                latch.countDown();
            }
            mainHandler.postDelayed(() -> {
                try {
                    VirtualDisplay vd = vdRef.getAndSet(null);
                    if (vd != null) {
                        vd.release();
                    }
                } catch (Throwable ignore) {
                }
                try {
                    reader.close();
                } catch (Throwable ignore) {
                }
            }, Math.max(16L, timeoutMs));
        });
        awaitLatch(latch, timeoutMs);
        return out.get();
    }

    private Bitmap drawWebViewFallback() {
        AtomicReference<Bitmap> result = new AtomicReference<>();
        runOnMainThreadSync(() -> {
            try {
                Bitmap bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
                Canvas canvas = new Canvas(bmp);
                webView.draw(canvas);
                result.set(bmp);
            } catch (Throwable ignore) {
            }
        });
        return result.get();
    }

    private Bitmap imageToBitmap(Image image) {
        Image.Plane[] planes = image.getPlanes();
        if (planes == null || planes.length == 0) {
            return null;
        }
        ByteBuffer buffer = planes[0].getBuffer();
        int pixelStride = planes[0].getPixelStride();
        int rowStride = planes[0].getRowStride();
        int rowPadding = rowStride - pixelStride * width;

        Bitmap wide = Bitmap.createBitmap(
                width + Math.max(0, rowPadding / Math.max(1, pixelStride)),
                height,
                Bitmap.Config.ARGB_8888
        );
        wide.copyPixelsFromBuffer(buffer);
        Bitmap out = Bitmap.createBitmap(wide, 0, 0, width, height);
        wide.recycle();
        return out;
    }

    private void releaseInternal() {
        if (!started) {
            return;
        }
        if (presentation != null) {
            try {
                presentation.dismiss();
            } catch (Throwable ignore) {
            }
            presentation = null;
        }
        if (virtualDisplay != null) {
            try {
                virtualDisplay.release();
            } catch (Throwable ignore) {
            }
            virtualDisplay = null;
        }
        if (outputSurface != null) {
            try {
                outputSurface.release();
            } catch (Throwable ignore) {
            }
            outputSurface = null;
        }
        if (capturerObserver != null) {
            capturerObserver.onCapturerStopped();
        }
        started = false;
    }

    private void runOnMainThreadSync(Runnable r) {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            r.run();
            return;
        }
        CountDownLatch latch = new CountDownLatch(1);
        mainHandler.post(() -> {
            try {
                r.run();
            } finally {
                latch.countDown();
            }
        });
        awaitLatch(latch, MAIN_TIMEOUT_MS);
    }

    private static void awaitLatch(CountDownLatch latch, long timeoutMs) {
        try {
            latch.await(Math.max(16L, timeoutMs), TimeUnit.MILLISECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    private static final class WebViewPresentation extends Presentation {
        private final WebView webView;
        private final int width;
        private final int height;

        WebViewPresentation(Context context, Display display, WebView webView, int width, int height) {
            super(context, display);
            this.webView = webView;
            this.width = width;
            this.height = height;
        }

        @Override
        protected void onCreate(android.os.Bundle savedInstanceState) {
            super.onCreate(savedInstanceState);
            if (webView.getParent() instanceof ViewGroup) {
                ((ViewGroup) webView.getParent()).removeView(webView);
            }
            FrameLayout root = new FrameLayout(getContext());
            root.setLayoutParams(new FrameLayout.LayoutParams(width, height));
            root.addView(webView, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT
            ));
            setContentView(root);
        }
    }
}
