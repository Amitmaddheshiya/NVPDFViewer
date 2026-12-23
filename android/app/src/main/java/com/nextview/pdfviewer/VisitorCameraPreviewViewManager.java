package com.nextview.pdfviewer;

import androidx.annotation.NonNull;
import com.facebook.react.uimanager.SimpleViewManager;
import com.facebook.react.uimanager.ThemedReactContext;

final class VisitorCameraPreviewViewManager extends SimpleViewManager<VisitorCameraPreviewView> {
    @NonNull @Override public String getName() { return "VisitorCameraPreview"; }
    @NonNull @Override protected VisitorCameraPreviewView createViewInstance(@NonNull ThemedReactContext context) {
        return new VisitorCameraPreviewView(context);
    }
    @Override public void onDropViewInstance(@NonNull VisitorCameraPreviewView view) {
        view.release();
        super.onDropViewInstance(view);
    }
}
