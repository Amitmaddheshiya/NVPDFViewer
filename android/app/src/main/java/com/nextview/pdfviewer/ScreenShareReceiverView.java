package com.nextview.pdfviewer;

import android.graphics.Color;
import android.webkit.JavascriptInterface;
import android.webkit.WebChromeClient;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;
import android.widget.TextView;

import com.facebook.react.uimanager.ThemedReactContext;

import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;

/** WebRTC receiver surface for the PC browser's live screen stream. */
final class ScreenShareReceiverView extends FrameLayout {
    private final WebView webView;
    private String sessionId = "";
    private boolean pageLoaded;

    ScreenShareReceiverView(ThemedReactContext context) {
        super(context);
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
        webView.addJavascriptInterface(new ReceiverBridge(), "ScreenReceiver");
        addView(webView, new FrameLayout.LayoutParams(
                LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));
        loadReceiverPage(context);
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
        TextView label = new TextView(context);
        label.setText(message);
        label.setTextColor(Color.WHITE);
        label.setBackgroundColor(Color.BLACK);
        label.setGravity(android.view.Gravity.CENTER);
        addView(label, new FrameLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));
    }

    void release() {
        pageLoaded = false;
        try { webView.evaluateJavascript("window.stopScreenShareReceiver && window.stopScreenShareReceiver()", null); }
        catch (Exception ignored) { }
        webView.stopLoading();
        webView.loadUrl("about:blank");
        webView.removeJavascriptInterface("ScreenReceiver");
        webView.destroy();
    }

    private static final class ReceiverBridge {
        @JavascriptInterface
        public String getOffer(String sessionId, long knownVersion) {
            return CmsHttpServer.screenShareOfferSnapshot(sessionId, knownVersion).toString();
        }

        @JavascriptInterface
        public boolean submitAnswer(String sessionId, long version, String sdp) {
            return CmsHttpServer.submitScreenShareAnswer(sessionId, version, sdp);
        }
    }
}
