package com.nextview.pdfviewer;

import android.content.Context;
import android.content.res.AssetManager;
import android.graphics.Color;
import android.net.Uri;
import android.util.Log;
import android.view.View;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;
import androidx.annotation.Nullable;
import com.facebook.react.uimanager.PointerEvents;
import com.facebook.react.uimanager.ReactPointerEventsView;
import java.io.IOException;
import java.io.InputStream;
import java.util.Collections;

final class VisitorCelebrationView extends FrameLayout implements ReactPointerEventsView {
    private static final String TAG = "VisitorCelebrationView";
    private static final String ASSET_HOST = "appassets.androidplatform.net";
    private final WebView webView;
    private PointerEvents pointerEvents = PointerEvents.NONE;
    private int burstCount;
    private int appliedBurstCount;
    private boolean pageLoaded;

    VisitorCelebrationView(Context context) {
        super(context);
        setBackgroundColor(Color.TRANSPARENT);
        setClickable(false);
        setFocusable(false);
        webView = new WebView(context);
        webView.setBackgroundColor(Color.TRANSPARENT);
        webView.setClickable(false);
        webView.setFocusable(false);
        webView.setLayerType(View.LAYER_TYPE_HARDWARE, null);
        WebSettings settings = webView.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setAllowFileAccess(false);
        settings.setAllowFileAccessFromFileURLs(false);
        settings.setAllowUniversalAccessFromFileURLs(false);
        settings.setAllowContentAccess(false);
        settings.setDomStorageEnabled(false);
        settings.setSupportZoom(false);
        webView.setVerticalScrollBarEnabled(false);
        webView.setHorizontalScrollBarEnabled(false);
        webView.setOverScrollMode(View.OVER_SCROLL_NEVER);
        webView.setWebViewClient(new WebViewClient() {
            @Override public WebResourceResponse shouldInterceptRequest(WebView view, WebResourceRequest request) {
                return serveBundledAsset(request.getUrl());
            }

            @Override public void onPageFinished(WebView view, String url) {
                pageLoaded = true;
                if (burstCount > appliedBurstCount) playBurst();
            }
        });
        addView(webView, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));
        webView.loadUrl("https://" + ASSET_HOST + "/assets/visitor_celebration.html");
    }

    private @Nullable WebResourceResponse serveBundledAsset(Uri uri) {
        if (uri == null || !ASSET_HOST.equals(uri.getHost())) return null;
        if (!"/assets/visitor_celebration.html".equals(uri.getPath())) {
            return new WebResourceResponse("text/plain", "UTF-8", 404, "Not Found", Collections.emptyMap(), null);
        }
        try {
            InputStream stream = getContext().getAssets().open("visitor_celebration.html", AssetManager.ACCESS_STREAMING);
            return new WebResourceResponse("text/html", "UTF-8", stream);
        } catch (IOException error) {
            Log.e(TAG, "Could not load bundled celebration effect.", error);
            return new WebResourceResponse("text/plain", "UTF-8", 404, "Not Found", Collections.emptyMap(), null);
        }
    }

    void setBurstCount(int value) {
        int next = Math.max(0, value);
        if (next == burstCount) return;
        burstCount = next;
        if (pageLoaded && burstCount > appliedBurstCount) playBurst();
    }

    private void playBurst() {
        appliedBurstCount = burstCount;
        webView.evaluateJavascript("window.nextViewCelebrate&&window.nextViewCelebrate()", null);
    }

    void release() {
        pageLoaded = false;
        webView.evaluateJavascript("window.nextViewStopCelebration&&window.nextViewStopCelebration()", null);
        webView.stopLoading();
        webView.loadUrl("about:blank");
        webView.setWebViewClient(null);
        webView.destroy();
        removeAllViews();
    }

    @Override public PointerEvents getPointerEvents() { return pointerEvents; }
    void setPointerEvents(PointerEvents value) { pointerEvents = value == null ? PointerEvents.NONE : value; }
}
