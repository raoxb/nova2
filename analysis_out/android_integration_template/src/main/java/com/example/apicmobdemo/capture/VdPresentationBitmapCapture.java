package com.example.apicmobdemo.capture;

import android.app.Presentation;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.PixelFormat;
import android.hardware.display.DisplayManager;
import android.hardware.display.VirtualDisplay;
import android.media.Image;
import android.media.ImageReader;
import android.os.Handler;
import android.os.Looper;
import android.view.Display;
import android.view.Surface;
import android.view.ViewGroup;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;

import com.example.apicmobdemo.bridge.ReconstructedApicmobBridge;

import java.nio.ByteBuffer;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

public final class VdPresentationBitmapCapture implements ReconstructedApicmobBridge.ScreenshotSource {
    private static final int MAIN_THREAD_TIMEOUT_MS = 2000;

    private final Context appContext;
    private final int width;
    private final int height;
    private final int densityDpi;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());

    private ImageReader imageReader;
    private VirtualDisplay virtualDisplay;
    private CapturePresentation presentation;
    private WebView webView;

    public VdPresentationBitmapCapture(Context context, int width, int height, int densityDpi) {
        this.appContext = context.getApplicationContext();
        this.width = width;
        this.height = height;
        this.densityDpi = densityDpi;
        initOnMainThread();
    }

    public WebView getWebView() {
        return webView;
    }

    @Override
    public Bitmap capture() {
        Image image = null;
        try {
            if (imageReader != null) {
                image = imageReader.acquireLatestImage();
            }
            if (image != null) {
                return imageToBitmap(image, width, height);
            }
        } catch (Throwable ignore) {
        } finally {
            if (image != null) {
                image.close();
            }
        }
        return drawWebViewFallback();
    }

    @Override
    public void release() {
        runOnMainThreadSync(() -> {
            if (presentation != null) {
                try {
                    presentation.dismiss();
                } catch (Throwable ignore) {
                }
                presentation = null;
            }
            if (webView != null) {
                try {
                    webView.stopLoading();
                    webView.destroy();
                } catch (Throwable ignore) {
                }
                webView = null;
            }
            if (virtualDisplay != null) {
                try {
                    virtualDisplay.release();
                } catch (Throwable ignore) {
                }
                virtualDisplay = null;
            }
            if (imageReader != null) {
                try {
                    imageReader.close();
                } catch (Throwable ignore) {
                }
                imageReader = null;
            }
        });
    }

    private void initOnMainThread() {
        runOnMainThreadSync(() -> {
            DisplayManager dm = (DisplayManager) appContext.getSystemService(Context.DISPLAY_SERVICE);
            imageReader = ImageReader.newInstance(width, height, PixelFormat.RGBA_8888, 3);
            Surface surface = imageReader.getSurface();
            int flags = DisplayManager.VIRTUAL_DISPLAY_FLAG_OWN_CONTENT_ONLY
                    | DisplayManager.VIRTUAL_DISPLAY_FLAG_PRESENTATION;
            virtualDisplay = dm.createVirtualDisplay(
                    "apicmob-vd-capture",
                    width,
                    height,
                    densityDpi,
                    surface,
                    flags
            );
            Display display = virtualDisplay.getDisplay();
            presentation = new CapturePresentation(appContext, display, width, height);
            presentation.show();
            webView = presentation.getWebView();
        });
    }

    private Bitmap drawWebViewFallback() {
        if (webView == null) {
            return null;
        }
        AtomicReference<Bitmap> out = new AtomicReference<>();
        runOnMainThreadSync(() -> {
            try {
                Bitmap bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
                Canvas canvas = new Canvas(bmp);
                webView.draw(canvas);
                out.set(bmp);
            } catch (Throwable ignore) {
            }
        });
        return out.get();
    }

    private static Bitmap imageToBitmap(Image image, int targetWidth, int targetHeight) {
        Image.Plane[] planes = image.getPlanes();
        if (planes == null || planes.length == 0) {
            return null;
        }
        ByteBuffer buffer = planes[0].getBuffer();
        int pixelStride = planes[0].getPixelStride();
        int rowStride = planes[0].getRowStride();
        int rowPadding = rowStride - pixelStride * targetWidth;

        Bitmap wide = Bitmap.createBitmap(
                targetWidth + Math.max(0, rowPadding / Math.max(1, pixelStride)),
                targetHeight,
                Bitmap.Config.ARGB_8888
        );
        wide.copyPixelsFromBuffer(buffer);
        Bitmap out = Bitmap.createBitmap(wide, 0, 0, targetWidth, targetHeight);
        wide.recycle();
        return out;
    }

    private void runOnMainThreadSync(Runnable runnable) {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            runnable.run();
            return;
        }
        CountDownLatch latch = new CountDownLatch(1);
        mainHandler.post(() -> {
            try {
                runnable.run();
            } finally {
                latch.countDown();
            }
        });
        try {
            latch.await(MAIN_THREAD_TIMEOUT_MS, TimeUnit.MILLISECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    private static final class CapturePresentation extends Presentation {
        private final int width;
        private final int height;
        private WebView webView;

        CapturePresentation(Context outerContext, Display display, int width, int height) {
            super(outerContext, display);
            this.width = width;
            this.height = height;
        }

        WebView getWebView() {
            return webView;
        }

        @Override
        protected void onCreate(android.os.Bundle savedInstanceState) {
            super.onCreate(savedInstanceState);
            FrameLayout root = new FrameLayout(getContext());
            root.setLayoutParams(new FrameLayout.LayoutParams(width, height));

            webView = new WebView(getContext());
            FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT
            );
            webView.setLayoutParams(lp);
            WebSettings settings = webView.getSettings();
            settings.setJavaScriptEnabled(true);
            settings.setDomStorageEnabled(true);
            settings.setLoadsImagesAutomatically(true);
            webView.setWebViewClient(new WebViewClient());
            root.addView(webView);
            setContentView(root);
        }
    }
}
