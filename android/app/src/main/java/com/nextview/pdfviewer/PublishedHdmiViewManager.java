package com.nextview.pdfviewer;

import androidx.annotation.NonNull;
import com.facebook.react.uimanager.PointerEvents;
import com.facebook.react.uimanager.SimpleViewManager;
import com.facebook.react.uimanager.ThemedReactContext;
import com.facebook.react.uimanager.annotations.ReactProp;

final class PublishedHdmiViewManager extends SimpleViewManager<PublishedHdmiView> {
    @NonNull @Override public String getName() { return "PublishedHdmiView"; }
    @NonNull @Override protected PublishedHdmiView createViewInstance(@NonNull ThemedReactContext context) {
        return new PublishedHdmiView(context);
    }
    @ReactProp(name = "port", defaultInt = 1)
    public void setPort(PublishedHdmiView view, int value) { view.setPort(value); }
    @ReactProp(name = "muted", defaultBoolean = true)
    public void setMuted(PublishedHdmiView view, boolean value) { view.setMuted(value); }
    @ReactProp(name = "pointerEvents")
    public void setPointerEvents(PublishedHdmiView view, String value) {
        view.setPointerEvents(PointerEvents.parsePointerEvents(value));
    }
    @Override public void onDropViewInstance(@NonNull PublishedHdmiView view) {
        view.release();
        super.onDropViewInstance(view);
    }
}
