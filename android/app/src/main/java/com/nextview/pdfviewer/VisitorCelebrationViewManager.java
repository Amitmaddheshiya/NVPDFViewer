package com.nextview.pdfviewer;

import androidx.annotation.NonNull;
import com.facebook.react.uimanager.PointerEvents;
import com.facebook.react.uimanager.SimpleViewManager;
import com.facebook.react.uimanager.ThemedReactContext;
import com.facebook.react.uimanager.annotations.ReactProp;

final class VisitorCelebrationViewManager extends SimpleViewManager<VisitorCelebrationView> {
    @NonNull @Override public String getName() { return "VisitorCelebrationView"; }

    @NonNull @Override protected VisitorCelebrationView createViewInstance(@NonNull ThemedReactContext context) {
        return new VisitorCelebrationView(context);
    }

    @ReactProp(name = "pointerEvents")
    public void setPointerEvents(VisitorCelebrationView view, String value) {
        view.setPointerEvents(PointerEvents.parsePointerEvents(value));
    }

    @ReactProp(name = "burstCount", defaultInt = 0)
    public void setBurstCount(VisitorCelebrationView view, int count) { view.setBurstCount(count); }

    @Override public void onDropViewInstance(@NonNull VisitorCelebrationView view) {
        view.release();
        super.onDropViewInstance(view);
    }
}
