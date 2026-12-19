package com.nextview.pdfviewer;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.facebook.react.bridge.ReadableMap;
import com.facebook.react.uimanager.SimpleViewManager;
import com.facebook.react.uimanager.ThemedReactContext;
import com.facebook.react.uimanager.annotations.ReactProp;

final class CmsWebPlaybackViewManager extends SimpleViewManager<CmsWebPlaybackView> {
    @NonNull @Override public String getName() { return "CmsWebPlayback"; }

    @NonNull @Override
    protected CmsWebPlaybackView createViewInstance(@NonNull ThemedReactContext context) {
        return new CmsWebPlaybackView(context);
    }

    @ReactProp(name = "playback")
    public void setPlayback(CmsWebPlaybackView view, @Nullable ReadableMap playback) {
        if (playback == null) return;
        String kind = playback.hasKey("kind") && !playback.isNull("kind") ? playback.getString("kind") : "";
        String url = playback.hasKey("url") && !playback.isNull("url") ? playback.getString("url") : "";
        String videoId = playback.hasKey("videoId") && !playback.isNull("videoId") ? playback.getString("videoId") : "";
        view.setPlayback(kind, url, videoId);
    }

    @Override
    public void onDropViewInstance(@NonNull CmsWebPlaybackView view) {
        view.release();
        super.onDropViewInstance(view);
    }
}
