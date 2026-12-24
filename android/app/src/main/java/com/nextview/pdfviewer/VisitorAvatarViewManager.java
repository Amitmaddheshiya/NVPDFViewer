package com.nextview.pdfviewer;

import androidx.annotation.NonNull;
import com.facebook.react.uimanager.PointerEvents;
import com.facebook.react.uimanager.SimpleViewManager;
import com.facebook.react.uimanager.ThemedReactContext;
import com.facebook.react.uimanager.annotations.ReactProp;

final class VisitorAvatarViewManager extends SimpleViewManager<VisitorAvatarView> {
    @NonNull @Override public String getName() { return "VisitorAvatarView"; }

    @NonNull @Override protected VisitorAvatarView createViewInstance(@NonNull ThemedReactContext context) {
        return new VisitorAvatarView(context);
    }

    @ReactProp(name = "pointerEvents")
    public void setPointerEvents(VisitorAvatarView view, String value) {
        view.setPointerEvents(PointerEvents.parsePointerEvents(value));
    }

    @ReactProp(name = "mode")
    public void setMode(VisitorAvatarView view, String mode) { view.setMode(mode); }

    @ReactProp(name = "speaking", defaultBoolean = false)
    public void setSpeaking(VisitorAvatarView view, boolean speaking) { view.setSpeaking(speaking); }

    @ReactProp(name = "gestureCount", defaultInt = 0)
    public void setGestureCount(VisitorAvatarView view, int count) { view.setGestureCount(count); }

    @Override public void onDropViewInstance(@NonNull VisitorAvatarView view) {
        view.release();
        super.onDropViewInstance(view);
    }
}
