package com.nextview.pdfviewer;

import android.app.Activity;
import android.graphics.Bitmap;
import android.graphics.Rect;
import android.os.Build;
import android.os.Handler;
import android.os.HandlerThread;
import android.view.PixelCopy;
import android.view.View;
import android.view.Window;

import com.facebook.react.bridge.ReactApplicationContext;

import java.io.ByteArrayOutputStream;

/** Low-rate, app-window preview. Android's PixelCopy preserves secure-surface restrictions. */
final class ScreenPreviewCapture {
    private static final int MAX_WIDTH = 800;
    private static final long FRAME_INTERVAL_MS = 600;
    private final ReactApplicationContext context;
    private HandlerThread thread;
    private Handler handler;
    private volatile String sessionId;
    private Runnable captureTask;

    ScreenPreviewCapture(ReactApplicationContext context) { this.context = context; }

    synchronized void start(String requestedSessionId) throws Exception {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) throw new IllegalStateException("Live preview requires Android 8 or later.");
        Activity activity = context.getCurrentActivity();
        if (activity == null || activity.isFinishing()) throw new IllegalStateException("The TV player is not ready for preview.");
        stop();
        sessionId = requestedSessionId;
        thread = new HandlerThread("NV-TV-LivePreview");
        thread.start();
        handler = new Handler(thread.getLooper());
        captureTask = new Runnable() {
            @Override public void run() {
                String currentSession = sessionId;
                if (currentSession == null || !CmsHttpServer.isPreviewActive(currentSession)) { stop(); return; }
                Activity currentActivity = context.getCurrentActivity();
                if (currentActivity == null || currentActivity.isFinishing()) { scheduleNext(this, 1500); return; }
                Window window = currentActivity.getWindow();
                View decor = window == null ? null : window.getDecorView();
                int width = decor == null ? 0 : decor.getWidth();
                int height = decor == null ? 0 : decor.getHeight();
                if (width < 2 || height < 2) { scheduleNext(this, 1200); return; }
                int targetWidth = Math.min(MAX_WIDTH, width);
                int targetHeight = Math.max(2, Math.round(height * (targetWidth / (float) width)));
                Bitmap source = Bitmap.createBitmap(targetWidth, targetHeight, Bitmap.Config.ARGB_8888);
                try {
                    PixelCopy.request(window, new Rect(0, 0, width, height), source, result -> {
                        try {
                            if (result == PixelCopy.SUCCESS && currentSession.equals(sessionId)
                                    && CmsHttpServer.isPreviewActive(currentSession)) {
                                ByteArrayOutputStream bytes = new ByteArrayOutputStream(48 * 1024);
                                source.compress(Bitmap.CompressFormat.JPEG, 48, bytes);
                                CmsHttpServer.publishPreviewFrame(currentSession, bytes.toByteArray());
                            }
                        } finally {
                            source.recycle();
                            scheduleNext(this, FRAME_INTERVAL_MS);
                        }
                    }, handler);
                } catch (RuntimeException error) {
                    source.recycle();
                    scheduleNext(this, 1500);
                }
            }
        };
        handler.post(captureTask);
    }

    private void scheduleNext(Runnable task, long delayMs) {
        Handler activeHandler = handler;
        if (activeHandler != null && task == captureTask && sessionId != null) activeHandler.postDelayed(task, delayMs);
    }

    synchronized void stop() {
        sessionId = null;
        if (handler != null) handler.removeCallbacksAndMessages(null);
        if (thread != null) thread.quitSafely();
        handler = null;
        thread = null;
        captureTask = null;
    }
}
