package com.nextview.pdfviewer;

import android.content.Context;
import android.graphics.Color;
import android.media.tv.TvInputInfo;
import android.media.tv.TvInputManager;
import android.media.tv.TvContract;
import android.media.tv.TvView;
import android.net.Uri;
import android.util.Log;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import com.facebook.react.uimanager.PointerEvents;
import com.facebook.react.uimanager.ReactPointerEventsView;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Renders a TV's own HDMI passthrough source in a published screen section. */
final class PublishedHdmiView extends FrameLayout implements ReactPointerEventsView {
    private static final String TAG = "PublishedHdmiView";
    private final TvView tvView;
    private final TvInputManager inputManager;
    private int port = 1;
    private boolean muted = true;
    private String tunedInputId;
    private PointerEvents pointerEvents = PointerEvents.AUTO;

    PublishedHdmiView(Context context) {
        super(context);
        setBackgroundColor(Color.BLACK);
        inputManager = (TvInputManager) context.getSystemService(Context.TV_INPUT_SERVICE);
        tvView = new TvView(context);
        tvView.setCallback(new TvView.TvInputCallback() {
            @Override public void onConnectionFailed(String inputId) {
                Log.e(TAG, "HDMI input connection failed: " + inputId);
            }
            @Override public void onDisconnected(String inputId) {
                Log.w(TAG, "HDMI input disconnected: " + inputId);
            }
            @Override public void onVideoAvailable(String inputId) {
                Log.i(TAG, "HDMI video available: " + inputId);
            }
            @Override public void onVideoUnavailable(String inputId, int reason) {
                Log.w(TAG, "HDMI video unavailable: " + inputId + " reason=" + reason);
            }
        });
        addView(tvView, new LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
    }

    void setPort(int value) {
        int next = Math.max(1, Math.min(4, value));
        if (port != next) { port = next; tuneInput(); }
    }

    void setMuted(boolean value) {
        muted = value;
        tvView.setStreamVolume(muted ? 0f : 1f);
    }

    @Override protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        tuneInput();
    }

    private void tuneInput() {
        if (!isAttachedToWindow() || inputManager == null) return;
        try {
            List<TvInputInfo> inputs = inputManager.getTvInputList();
            for (TvInputInfo input : inputs) {
                if (input.getType() != TvInputInfo.TYPE_HDMI || getPortId(input) != port) continue;
                String id = input.getId();
                if (id.equals(tunedInputId)) return;
                tunedInputId = id;
                tvView.setStreamVolume(muted ? 0f : 1f);
                Uri passthroughUri = TvContract.buildChannelUriForPassthroughInput(id);
                tvView.tune(id, passthroughUri);
                Log.i(TAG, "Tuning HDMI port " + port + " using " + id);
                return;
            }
            tunedInputId = null;
            Log.e(TAG, "No accessible HDMI TV input found for port " + port);
        } catch (SecurityException error) {
            tunedInputId = null;
            Log.e(TAG, "TV firmware denied access to HDMI passthrough input", error);
        } catch (RuntimeException error) {
            tunedInputId = null;
            Log.e(TAG, "Could not tune HDMI port " + port, error);
        }
    }

    private int getPortId(TvInputInfo input) {
        // getHdmiDeviceInfo is hidden on several Android TV API levels even
        // though it is present on some vendor builds, so use reflection first.
        try {
            Object info = input.getClass().getMethod("getHdmiDeviceInfo").invoke(input);
            if (info != null) return (Integer) info.getClass().getMethod("getPortId").invoke(info);
        } catch (Exception ignored) { }
        // AOSP/vendor TIF IDs conventionally retain the source service name,
        // e.g. ...Hdmi1InputService/HW5, including on this target TV.
        Matcher matcher = Pattern.compile("(?i)hdmi(?:input)?[^0-9]{0,8}([1-4])").matcher(input.getId());
        return matcher.find() ? Integer.parseInt(matcher.group(1)) : -1;
    }

    void release() {
        try { tvView.reset(); } catch (RuntimeException ignored) { }
        tunedInputId = null;
    }

    @Override public PointerEvents getPointerEvents() { return pointerEvents; }
    void setPointerEvents(PointerEvents value) { pointerEvents = value == null ? PointerEvents.AUTO : value; }
}
