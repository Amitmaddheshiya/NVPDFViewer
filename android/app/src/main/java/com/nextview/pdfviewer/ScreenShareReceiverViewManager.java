package com.nextview.pdfviewer;

import androidx.annotation.NonNull;

import com.facebook.react.uimanager.SimpleViewManager;
import com.facebook.react.uimanager.ThemedReactContext;
import com.facebook.react.uimanager.annotations.ReactProp;

final class ScreenShareReceiverViewManager extends SimpleViewManager<ScreenShareReceiverView> {
    @NonNull @Override public String getName() { return "ScreenShareReceiver"; }

    @NonNull @Override
    protected ScreenShareReceiverView createViewInstance(@NonNull ThemedReactContext context) {
        return new ScreenShareReceiverView(context);
    }

    @ReactProp(name = "sessionId")
    public void setSessionId(ScreenShareReceiverView view, String sessionId) {
        view.setSessionId(sessionId);
    }

    @Override
    public void onDropViewInstance(@NonNull ScreenShareReceiverView view) {
        view.release();
        super.onDropViewInstance(view);
    }
}
