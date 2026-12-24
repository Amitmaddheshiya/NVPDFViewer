package com.nextview.pdfviewer;

import android.content.Context;
import android.content.res.AssetManager;
import android.graphics.Color;
import android.net.Uri;
import android.util.Log;
import android.view.View;
import android.webkit.ConsoleMessage;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;
import java.io.IOException;
import java.io.InputStream;
import java.util.Collections;
import com.facebook.react.uimanager.PointerEvents;
import com.facebook.react.uimanager.ReactPointerEventsView;

final class VisitorAvatarView extends FrameLayout implements ReactPointerEventsView {
    private static final String TAG = "VisitorAvatarView";
    private static final String ASSET_HOST = "appassets.androidplatform.net";
    private final WebView webView;
    private PointerEvents pointerEvents = PointerEvents.AUTO;
    private String mode = "welcome";
    private boolean speaking;
    private int gestureCount;
    private int appliedGestureCount;
    private boolean pageLoaded;

    VisitorAvatarView(Context context) {
        super(context);
        setBackgroundColor(Color.TRANSPARENT);
        setClickable(true);
        setLongClickable(false);
        setFocusable(false);
        webView = new WebView(context);
        webView.setClickable(true);
        webView.setLongClickable(false);
        webView.setFocusable(false);
        webView.setBackgroundColor(Color.TRANSPARENT);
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
        webView.setWebChromeClient(new WebChromeClient() {
            @Override public boolean onConsoleMessage(ConsoleMessage message) {
                Log.w(TAG, message.message() + " (" + message.sourceId() + ":" + message.lineNumber() + ")");
                return true;
            }
        });
        webView.setWebViewClient(new WebViewClient() {
            @Override public WebResourceResponse shouldInterceptRequest(WebView view, WebResourceRequest request) {
                return serveBundledAsset(request.getUrl());
            }

            @Override public void onPageFinished(WebView view, String url) {
                pageLoaded = true;
                applyState();
                if (gestureCount != appliedGestureCount && "welcome".equals(mode)) playGesture();
            }
        });
        addView(webView, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));
        webView.loadUrl("https://" + ASSET_HOST + "/assets/visitor_avatar.html");
    }

    private WebResourceResponse serveBundledAsset(Uri uri) {
        if (uri == null || !ASSET_HOST.equals(uri.getHost())) return null;
        String path = uri.getPath();
        if (path == null || !path.startsWith("/assets/")) return missingAsset();
        // APK assets are opened relative to the assets/ directory, so the
        // public URL prefix must not be included in AssetManager's path.
        String assetPath = path.substring("/assets/".length());
        if (assetPath.contains("..") || assetPath.contains("\\")) return missingAsset();
        try {
            InputStream stream = getContext().getAssets().open(assetPath, AssetManager.ACCESS_STREAMING);
            String lower = assetPath.toLowerCase(java.util.Locale.ROOT);
            String mime = lower.endsWith(".html") ? "text/html"
                    : lower.endsWith(".js") ? "application/javascript"
                    : lower.endsWith(".glb") ? "model/gltf-binary"
                    : lower.endsWith(".json") ? "application/json" : "application/octet-stream";
            return new WebResourceResponse(mime, lower.endsWith(".html") || lower.endsWith(".js") ? "UTF-8" : null, stream);
        } catch (IOException error) {
            Log.e(TAG, "Could not load bundled avatar asset: " + assetPath, error);
            return missingAsset();
        }
    }

    private WebResourceResponse missingAsset() {
        return new WebResourceResponse("text/plain", "UTF-8", 404, "Not Found", Collections.emptyMap(), null);
    }

    void setMode(String value) {
        mode = "qna".equals(value) ? "qna" : "welcome";
        applyState();
    }

    void setSpeaking(boolean value) {
        speaking = value;
        applyState();
    }

    void setGestureCount(int value) {
        if (gestureCount == value) return;
        gestureCount = value;
        if (pageLoaded && "welcome".equals(mode)) playGesture();
    }

    private void applyState() {
        if (!pageLoaded) return;
        String script = "window.nextViewSetAvatarMode&&window.nextViewSetAvatarMode('" + mode + "');"
                + "window.nextViewSetAvatarSpeaking&&window.nextViewSetAvatarSpeaking(" + speaking + ");";
        webView.evaluateJavascript(script, null);
    }

    private void playGesture() {
        appliedGestureCount = gestureCount;
        webView.evaluateJavascript("window.nextViewPlayAvatarGesture&&window.nextViewPlayAvatarGesture()", null);
    }

    void release() {
        pageLoaded = false;
        webView.stopLoading();
        webView.loadUrl("about:blank");
        webView.setWebViewClient(null);
        webView.destroy();
        removeAllViews();
    }

    @Override public PointerEvents getPointerEvents() { return pointerEvents; }
    void setPointerEvents(PointerEvents value) { pointerEvents = value == null ? PointerEvents.AUTO : value; }
}
