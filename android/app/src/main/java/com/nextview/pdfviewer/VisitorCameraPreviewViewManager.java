package com.nextview.pdfviewer;

import androidx.annotation.NonNull;
import com.facebook.react.uimanager.PointerEvents;
import com.facebook.react.uimanager.SimpleViewManager;
import com.facebook.react.uimanager.ThemedReactContext;
import com.facebook.react.uimanager.annotations.ReactProp;

final class VisitorCameraPreviewViewManager extends SimpleViewManager<VisitorCameraPreviewView> {
    @NonNull @Override public String getName() { return "VisitorCameraPreview"; }
    @NonNull @Override protected VisitorCameraPreviewView createViewInstance(@NonNull ThemedReactContext context) {
        return new VisitorCameraPreviewView(context);
    }
    @ReactProp(name = "pointerEvents")
    public void setPointerEvents(VisitorCameraPreviewView view, String value) {
        view.setPointerEvents(PointerEvents.parsePointerEvents(value));
    }
    @Override public void onDropViewInstance(@NonNull VisitorCameraPreviewView view) {
        view.release();
        super.onDropViewInstance(view);
    }
}
