package com.nextview.pdfviewer;

import android.content.Context;
import android.content.res.AssetManager;
import android.graphics.Color;
import android.net.Uri;
import android.util.Log;
import android.view.View;
import android.view.MotionEvent;
import android.view.ViewConfiguration;
import android.view.ViewParent;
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
    private boolean dragging;
    private boolean touchSequenceActive;
    private boolean longPressArmed;
    private boolean movedBeforeLongPress;
    private boolean multiTouchSequence;
    private float touchDownRawX;
    private float touchDownRawY;
    private float dragStartRawX;
    private float dragStartRawY;
    private float dragStartTranslationX;
    private float dragStartTranslationY;
    private final int touchSlop;
    private final Runnable armAvatarMove = () -> {
        if (touchSequenceActive && !movedBeforeLongPress && !multiTouchSequence && !dragging) {
            longPressArmed = true;
        }
    };

    VisitorAvatarView(Context context) {
        super(context);
        touchSlop = ViewConfiguration.get(context).getScaledTouchSlop();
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

    @Override protected void onLayout(boolean changed, int left, int top, int right, int bottom) {
        super.onLayout(changed, left, top, right, bottom);
        if (changed && !dragging) applySavedOffset();
    }

    private void clearTouchSequence() {
        removeCallbacks(armAvatarMove);
        touchSequenceActive = false;
        longPressArmed = false;
        movedBeforeLongPress = false;
        multiTouchSequence = false;
    }

    private void applySavedOffset() {
        ViewParent parent = getParent();
        if (!(parent instanceof View)) return;
        View stage = (View) parent;
        int stageWidth = stage.getWidth();
        int stageHeight = stage.getHeight();
        if (stageWidth <= 0 || stageHeight <= 0) return;
        android.content.SharedPreferences prefs = getContext().getSharedPreferences("nv_visitor_assistant", Context.MODE_PRIVATE);
        if (!prefs.contains("visitor_avatar_offset_x") && !prefs.contains("visitor_avatar_offset_y")) return;
        float x = prefs.getFloat("visitor_avatar_offset_x", 0f) * stageWidth;
        float y = prefs.getFloat("visitor_avatar_offset_y", 0f) * stageHeight;
        setTranslationX(clamp(x, -getLeft(), Math.max(-getLeft(), stageWidth - getRight())));
        setTranslationY(clamp(y, -getTop(), Math.max(-getTop(), stageHeight - getBottom())));
    }

    @Override public boolean onInterceptTouchEvent(MotionEvent event) {
        if (dragging) return true;
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                dragging = false;
                clearTouchSequence();
                touchSequenceActive = true;
                touchDownRawX = event.getRawX();
                touchDownRawY = event.getRawY();
                postDelayed(armAvatarMove, ViewConfiguration.getLongPressTimeout());
                return false;
            case MotionEvent.ACTION_POINTER_DOWN:
                removeCallbacks(armAvatarMove);
                touchSequenceActive = false;
                longPressArmed = false;
                multiTouchSequence = true;
                return false;
            case MotionEvent.ACTION_MOVE:
                if (!touchSequenceActive || multiTouchSequence || event.getPointerCount() != 1) return false;
                float moveX = event.getRawX() - touchDownRawX;
                float moveY = event.getRawY() - touchDownRawY;
                boolean movedPastSlop = moveX * moveX + moveY * moveY >= touchSlop * touchSlop;
                if (!longPressArmed) {
                    if (movedPastSlop) {
                        movedBeforeLongPress = true;
                        removeCallbacks(armAvatarMove);
                    }
                    return false;
                }
                if (!movedPastSlop) return false;
                dragging = true;
                removeCallbacks(armAvatarMove);
                dragStartRawX = event.getRawX();
                dragStartRawY = event.getRawY();
                dragStartTranslationX = getTranslationX();
                dragStartTranslationY = getTranslationY();
                return true;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                clearTouchSequence();
                return false;
            default:
                return false;
        }
    }

    @Override public void requestDisallowInterceptTouchEvent(boolean disallowIntercept) {
        // Keep the WebView's normal rotate/zoom gestures, while allowing this
        // container to take over only after a stationary long press arms a move.
        if (disallowIntercept && !dragging) return;
        super.requestDisallowInterceptTouchEvent(disallowIntercept);
    }

    @Override public boolean onTouchEvent(MotionEvent event) {
        if (!dragging) return super.onTouchEvent(event);
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_MOVE:
                moveWithinStage(dragStartTranslationX + event.getRawX() - dragStartRawX,
                        dragStartTranslationY + event.getRawY() - dragStartRawY);
                return true;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                moveWithinStage(getTranslationX(), getTranslationY());
                saveOffset();
                dragging = false;
                clearTouchSequence();
                return true;
            default:
                return true;
        }
    }

    private void moveWithinStage(float x, float y) {
        ViewParent parent = getParent();
        if (!(parent instanceof View)) return;
        View stage = (View) parent;
        setTranslationX(clamp(x, -getLeft(), Math.max(-getLeft(), stage.getWidth() - getRight())));
        setTranslationY(clamp(y, -getTop(), Math.max(-getTop(), stage.getHeight() - getBottom())));
    }

    private void saveOffset() {
        ViewParent parent = getParent();
        if (!(parent instanceof View)) return;
        View stage = (View) parent;
        if (stage.getWidth() <= 0 || stage.getHeight() <= 0) return;
        boolean saved = getContext().getSharedPreferences("nv_visitor_assistant", Context.MODE_PRIVATE).edit()
                .putFloat("visitor_avatar_offset_x", getTranslationX() / stage.getWidth())
                .putFloat("visitor_avatar_offset_y", getTranslationY() / stage.getHeight())
                .commit();
        if (!saved) Log.e(TAG, "Could not save the avatar's on-screen position.");
    }

    private static float clamp(float value, float minimum, float maximum) {
        return Math.max(minimum, Math.min(maximum, value));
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
        dragging = false;
        clearTouchSequence();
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
