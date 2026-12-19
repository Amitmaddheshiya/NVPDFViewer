package com.nextview.pdfviewer;

import android.app.Activity;
import android.graphics.Color;
import android.net.Uri;
import android.os.Build;
import android.view.View;
import android.view.ViewParent;
import android.view.Window;
import android.webkit.SslErrorHandler;
import android.net.http.SslError;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceError;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;
import android.widget.TextView;

import com.facebook.react.uimanager.ThemedReactContext;
import com.facebook.react.bridge.Arguments;
import com.facebook.react.bridge.WritableMap;
import com.facebook.react.modules.core.DeviceEventManagerModule;

import java.util.Locale;

/** Full-screen browser surface controlled by authenticated CMS commands. */
final class CmsWebPlaybackView extends FrameLayout {
    private final WebView webView;
    private final TextView errorOverlay;
    private final Activity activity;
    private final ThemedReactContext reactContext;
    private int previousSystemUiVisibility;
    private boolean immersiveModeApplied;
    private String loadedKey = "";
    private long lastPlaybackErrorAt;
    private String lastPlaybackError = "";
    private View customFullscreenView;
    private WebChromeClient.CustomViewCallback customViewCallback;

    CmsWebPlaybackView(ThemedReactContext context) {
        super(context);
        reactContext = context;
        activity = context.getCurrentActivity();
        setBackgroundColor(Color.BLACK);
        setFocusable(true);
        setFocusableInTouchMode(true);
        setImmersiveMode(true);

        webView = new WebView(context);
        webView.setBackgroundColor(Color.BLACK);
        webView.setLayerType(View.LAYER_TYPE_HARDWARE, null);
        WebSettings settings = webView.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setUseWideViewPort(true);
        settings.setLoadWithOverviewMode(true);
        settings.setMediaPlaybackRequiresUserGesture(false);
        settings.setAllowFileAccess(false);
        settings.setAllowContentAccess(false);
        settings.setJavaScriptCanOpenWindowsAutomatically(false);
        settings.setSupportMultipleWindows(false);
        settings.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) settings.setSafeBrowsingEnabled(true);
        android.webkit.CookieManager.getInstance().setAcceptThirdPartyCookies(webView, true);
        webView.setWebChromeClient(new WebChromeClient() {
            @Override public void onShowCustomView(View view, CustomViewCallback callback) {
                showFullscreenView(view, callback);
            }

            @Override public void onHideCustomView() {
                hideFullscreenView();
            }
        });
        webView.setWebViewClient(new WebViewClient() {
            @Override public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                return !isWebScheme(request.getUrl().getScheme());
            }

            @SuppressWarnings("deprecation")
            @Override public boolean shouldOverrideUrlLoading(WebView view, String url) {
                return !isWebScheme(Uri.parse(url).getScheme());
            }

            @Override public void onPageStarted(WebView view, String url, android.graphics.Bitmap favicon) {
                errorOverlay.setVisibility(GONE);
            }

            @Override public void onReceivedError(WebView view, WebResourceRequest request, WebResourceError error) {
                if (request.isForMainFrame()) {
                    showLoadError();
                    emitPlaybackError("Web playback", String.valueOf(error.getDescription()));
                }
            }

            @SuppressWarnings("deprecation")
            @Override public void onReceivedError(WebView view, int errorCode, String description, String failingUrl) {
                if (failingUrl == null || failingUrl.equals(view.getUrl())) {
                    showLoadError();
                    emitPlaybackError("Web playback", description);
                }
            }

            @Override public void onReceivedSslError(WebView view, SslErrorHandler handler, SslError error) {
                handler.cancel();
                showLoadError();
                emitPlaybackError("Web playback", "The site's security certificate was rejected.");
            }
        });
        webView.setVerticalScrollBarEnabled(false);
        webView.setHorizontalScrollBarEnabled(false);
        webView.setOverScrollMode(View.OVER_SCROLL_NEVER);

        addView(webView, new FrameLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));
        errorOverlay = new TextView(context);
        errorOverlay.setText("Unable to load this page. Check the link and TV internet connection.");
        errorOverlay.setTextColor(Color.WHITE);
        errorOverlay.setTextSize(18);
        errorOverlay.setGravity(android.view.Gravity.CENTER);
        errorOverlay.setPadding(32, 24, 32, 24);
        errorOverlay.setBackgroundColor(Color.rgb(4, 9, 22));
        errorOverlay.setVisibility(GONE);
        addView(errorOverlay, new FrameLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));
    }

    void setPlayback(String kind, String url, String videoId) {
        String normalizedKind = kind == null ? "" : kind.toLowerCase(Locale.ROOT);
        String normalizedUrl = url == null ? "" : url.trim();
        String normalizedVideoId = videoId == null ? "" : videoId.trim();
        String key = normalizedKind + "|" + normalizedUrl + "|" + normalizedVideoId;
        if (key.equals(loadedKey)) return;
        loadedKey = key;
        errorOverlay.setVisibility(GONE);
        webView.requestFocus(View.FOCUS_DOWN);
        if ("youtube".equals(normalizedKind) && normalizedVideoId.matches("[A-Za-z0-9_-]{11}")) {
            webView.getSettings().setUseWideViewPort(false);
            webView.getSettings().setLoadWithOverviewMode(false);
            loadYoutube(normalizedVideoId);
        } else if ("web".equals(normalizedKind) && isValidWebUrl(normalizedUrl)) {
            webView.getSettings().setUseWideViewPort(true);
            webView.getSettings().setLoadWithOverviewMode(true);
            webView.loadUrl(normalizedUrl);
        } else {
            showLoadError();
        }
    }

    private void loadYoutube(String videoId) {
        String html = "<!doctype html><html><head><meta name=\"viewport\" content=\"width=device-width,initial-scale=1,maximum-scale=1,user-scalable=no\">"
                + "<style>html,body{margin:0;width:100%;height:100%;overflow:hidden;background:#000}"
                + "iframe{position:fixed;left:50%;top:50%;width:max(100vw,177.78vh);height:max(100vh,56.25vw);"
                + "transform:translate(-50%,-50%) scale(1.04);border:0}</style></head><body>"
                + "<iframe src=\"https://www.youtube-nocookie.com/embed/" + videoId
                + "?autoplay=1&amp;playsinline=1&amp;controls=1&amp;rel=0&amp;loop=1&amp;playlist=" + videoId
                + "&amp;origin=https%3A%2F%2Flocalhost\" "
                + "title=\"YouTube video player\" allow=\"autoplay; encrypted-media; picture-in-picture; web-share\" "
                + "referrerpolicy=\"strict-origin-when-cross-origin\" allowfullscreen></iframe></body></html>";
        webView.loadDataWithBaseURL("https://localhost/", html, "text/html", "UTF-8", null);
    }

    private void showFullscreenView(View view, WebChromeClient.CustomViewCallback callback) {
        if (customFullscreenView != null) hideFullscreenView();
        ViewParent parent = view.getParent();
        if (parent instanceof android.view.ViewGroup) ((android.view.ViewGroup) parent).removeView(view);
        customFullscreenView = view;
        customViewCallback = callback;
        webView.setVisibility(GONE);
        errorOverlay.setVisibility(GONE);
        addView(view, new FrameLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));
        view.setBackgroundColor(Color.BLACK);
        view.requestFocus();
    }

    private void hideFullscreenView() {
        View fullscreen = customFullscreenView;
        WebChromeClient.CustomViewCallback callback = customViewCallback;
        customFullscreenView = null;
        customViewCallback = null;
        if (fullscreen != null) removeView(fullscreen);
        webView.setVisibility(VISIBLE);
        if (callback != null) callback.onCustomViewHidden();
    }

    private void showLoadError() {
        if (customFullscreenView == null) errorOverlay.setVisibility(VISIBLE);
    }

    private void emitPlaybackError(String source, String message) {
        try {
            String safeMessage = message == null ? "Unable to load the page." : message;
            long now = System.currentTimeMillis();
            if (safeMessage.equals(lastPlaybackError) && now - lastPlaybackErrorAt < 3000L) return;
            lastPlaybackError = safeMessage;
            lastPlaybackErrorAt = now;
            WritableMap payload = Arguments.createMap();
            payload.putString("source", source);
            payload.putString("message", safeMessage);
            reactContext.getJSModule(DeviceEventManagerModule.RCTDeviceEventEmitter.class)
                    .emit("cmsPlaybackError", payload);
        } catch (Exception ignored) { }
    }

    private void setImmersiveMode(boolean enabled) {
        if (activity == null || activity.getWindow() == null) return;
        Window window = activity.getWindow();
        View decor = window.getDecorView();
        if (enabled) {
            if (!immersiveModeApplied) previousSystemUiVisibility = decor.getSystemUiVisibility();
            int flags = View.SYSTEM_UI_FLAG_FULLSCREEN
                    | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                    | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                    | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                    | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                    | View.SYSTEM_UI_FLAG_LAYOUT_STABLE;
            decor.setSystemUiVisibility(flags);
            immersiveModeApplied = true;
        } else if (immersiveModeApplied) {
            decor.setSystemUiVisibility(previousSystemUiVisibility);
            immersiveModeApplied = false;
        }
    }

    private static boolean isWebScheme(String scheme) {
        return "http".equalsIgnoreCase(scheme) || "https".equalsIgnoreCase(scheme);
    }

    private static boolean isValidWebUrl(String value) {
        Uri uri = Uri.parse(value);
        return isWebScheme(uri.getScheme()) && uri.getHost() != null && !uri.getHost().isEmpty()
                && uri.getUserInfo() == null;
    }

    void release() {
        hideFullscreenView();
        setImmersiveMode(false);
        webView.stopLoading();
        webView.loadUrl("about:blank");
        webView.setWebChromeClient(null);
        webView.setWebViewClient(null);
        webView.removeAllViews();
        removeView(webView);
        webView.destroy();
    }
}
