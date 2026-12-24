package com.nextview.pdfviewer;

import android.content.Context;
import android.graphics.Color;
import android.graphics.SurfaceTexture;
import android.view.Surface;
import android.view.TextureView;
import android.widget.FrameLayout;
import com.facebook.react.uimanager.PointerEvents;
import com.facebook.react.uimanager.ReactPointerEventsView;

/** Live camera image surface used by the native face detector. */
final class VisitorCameraPreviewView extends FrameLayout implements TextureView.SurfaceTextureListener, ReactPointerEventsView {
    private final TextureView texture;
    private Surface surface;
    private PointerEvents pointerEvents = PointerEvents.AUTO;

    VisitorCameraPreviewView(Context context) {
        super(context);
        setBackgroundColor(Color.BLACK);
        setClickable(false);
        setLongClickable(false);
        setFocusable(false);
        texture = new TextureView(context);
        texture.setClickable(false);
        texture.setLongClickable(false);
        texture.setFocusable(false);
        texture.setSurfaceTextureListener(this);
        addView(texture, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));
    }

    @Override public void onSurfaceTextureAvailable(SurfaceTexture st, int width, int height) {
        st.setDefaultBufferSize(640, 480);
        surface = new Surface(st);
        VisitorFaceDetectionEngine.setPreviewSurface(surface);
    }
    @Override public void onSurfaceTextureSizeChanged(SurfaceTexture st, int width, int height) { }
    @Override public boolean onSurfaceTextureDestroyed(SurfaceTexture st) {
        VisitorFaceDetectionEngine.setPreviewSurface(null);
        if (surface != null) { surface.release(); surface = null; }
        return true;
    }
    @Override public void onSurfaceTextureUpdated(SurfaceTexture st) { }

    void release() {
        VisitorFaceDetectionEngine.setPreviewSurface(null);
        if (surface != null) { surface.release(); surface = null; }
    }

    @Override public PointerEvents getPointerEvents() { return pointerEvents; }
    void setPointerEvents(PointerEvents value) { pointerEvents = value == null ? PointerEvents.AUTO : value; }
}
