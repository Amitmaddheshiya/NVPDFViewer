package com.nextview.pdfviewer;

import android.content.Context;
import android.graphics.Color;
import android.graphics.SurfaceTexture;
import android.view.Surface;
import android.view.TextureView;
import android.widget.FrameLayout;

/** Live camera image surface used by the native face detector. */
final class VisitorCameraPreviewView extends FrameLayout implements TextureView.SurfaceTextureListener {
    private final TextureView texture;
    private Surface surface;

    VisitorCameraPreviewView(Context context) {
        super(context);
        setBackgroundColor(Color.BLACK);
        texture = new TextureView(context);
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
}
