package com.nextview.pdfviewer;

import android.app.Activity;
import android.graphics.Color;
import android.webkit.JavascriptInterface;
import android.webkit.WebChromeClient;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.TextView;

import com.facebook.react.uimanager.ThemedReactContext;
import com.facebook.react.bridge.Arguments;
import com.facebook.react.bridge.WritableMap;
import com.facebook.react.modules.core.DeviceEventManagerModule;

import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;

/** WebRTC receiver surface for the PC browser's live screen stream. */
final class ScreenShareReceiverView extends FrameLayout {
    private final WebView webView;
    private final Activity activity;
    private String sessionId = "";
    private boolean pageLoaded;
    private boolean immersiveModeApplied;
    private int previousSystemUiVisibility;

    ScreenShareReceiverView(ThemedReactContext context) {
        super(context);
        activity = context.getCurrentActivity();
        setClipToPadding(false);
        setClipChildren(false);
        setBackgroundColor(Color.BLACK);
        webView = new WebView(context);
        webView.setBackgroundColor(Color.BLACK);
        WebSettings settings = webView.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(false);
        settings.setMediaPlaybackRequiresUserGesture(false);
        settings.setAllowFileAccess(false);
        settings.setAllowContentAccess(false);
        webView.setWebChromeClient(new WebChromeClient());
        webView.setWebViewClient(new WebViewClient() {
            @Override public void onPageFinished(WebView view, String url) {
                pageLoaded = true;
                updateSession();
            }
        });
        webView.addJavascriptInterface(new ReceiverBridge(context), "ScreenReceiver");
        addView(webView, new FrameLayout.LayoutParams(
                LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));
        setImmersiveMode(true);
        loadReceiverPage(context);
    }

    @Override protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        setImmersiveMode(true);
    }

    @Override public void onWindowFocusChanged(boolean hasWindowFocus) {
        super.onWindowFocusChanged(hasWindowFocus);
        if (hasWindowFocus) setImmersiveMode(true);
    }

    void setSessionId(String value) {
        String normalized = value == null ? "" : value;
        if (normalized.equals(sessionId)) return;
        sessionId = normalized;
        updateSession();
    }

    private void loadReceiverPage(ThemedReactContext context) {
        try (InputStream input = context.getAssets().open("screen_receiver.html");
             ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            byte[] buffer = new byte[4096];
            int count;
            while ((count = input.read(buffer)) >= 0) output.write(buffer, 0, count);
            // localhost is a secure context, which exposes RTCPeerConnection in WebView.
            webView.loadDataWithBaseURL("https://localhost/", output.toString("UTF-8"),
                    "text/html", "UTF-8", null);
        } catch (Exception error) {
            showError(context, "Live screen receiver could not start.");
        }
    }

    private void updateSession() {
        if (!pageLoaded || sessionId.isEmpty()) return;
        try {
            webView.evaluateJavascript("window.setScreenShareSession(" + JSONObject.quote(sessionId) + ")", null);
        } catch (Exception ignored) { }
    }

    private void showError(ThemedReactContext context, String message) {
        emitPlaybackError(message);
        TextView label = new TextView(context);
        label.setText(message);
        label.setTextColor(Color.WHITE);
        label.setBackgroundColor(Color.BLACK);
        label.setGravity(android.view.Gravity.CENTER);
        addView(label, new FrameLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));
    }

    private void emitPlaybackError(String message) {
        try {
            WritableMap payload = Arguments.createMap();
            payload.putString("source", "PC screen share");
            payload.putString("message", message == null ? "Screen-share receiver failed." : message);
            ((ThemedReactContext) getContext()).getJSModule(DeviceEventManagerModule.RCTDeviceEventEmitter.class)
                    .emit("cmsPlaybackError", payload);
        } catch (Exception ignored) { }
    }

    void release() {
        pageLoaded = false;
        try { webView.evaluateJavascript("window.stopScreenShareReceiver && window.stopScreenShareReceiver()", null); }
        catch (Exception ignored) { }
        webView.stopLoading();
        webView.loadUrl("about:blank");
        webView.removeJavascriptInterface("ScreenReceiver");
        webView.destroy();
        setImmersiveMode(false);
    }

    private void setImmersiveMode(boolean enabled) {
        if (activity == null || activity.getWindow() == null) return;
        View decor = activity.getWindow().getDecorView();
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

    private static final class ReceiverBridge {
        private final ThemedReactContext context;
        ReceiverBridge(ThemedReactContext context) { this.context = context; }

        @JavascriptInterface
        public String getOffer(String sessionId, long knownVersion) {
            return CmsHttpServer.screenShareOfferSnapshot(sessionId, knownVersion).toString();
        }

        @JavascriptInterface
        public void recordError(String message) {
            try {
                WritableMap payload = Arguments.createMap();
                payload.putString("source", "PC screen share");
                payload.putString("message", message == null ? "Screen-share connection failed." : message);
                context.getJSModule(DeviceEventManagerModule.RCTDeviceEventEmitter.class).emit("cmsPlaybackError", payload);
            } catch (Exception ignored) { }
        }

        @JavascriptInterface
        public boolean submitAnswer(String sessionId, long version, String sdp) {
            return CmsHttpServer.submitScreenShareAnswer(sessionId, version, sdp);
        }
    }
}
