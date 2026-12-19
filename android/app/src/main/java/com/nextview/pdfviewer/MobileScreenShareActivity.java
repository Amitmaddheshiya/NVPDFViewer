package com.nextview.pdfviewer;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.media.projection.MediaProjectionManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Opens only from the explicit mobile-CMS handoff and asks Android to capture the phone display. */
public final class MobileScreenShareActivity extends Activity {
    private static final int REQUEST_CAPTURE = 7401;
    private String host;
    private int port;
    private String code;
    private TextView message;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        Uri link = getIntent() == null ? null : getIntent().getData();
        host = link == null ? "" : link.getQueryParameter("host");
        code = link == null ? "" : link.getQueryParameter("code");
        try { port = Integer.parseInt(link == null ? "" : link.getQueryParameter("port")); }
        catch (Exception ignored) { port = 8081; }
        if (port < 1 || port > 65535) port = 8081;
        if (host == null || !host.matches("[A-Za-z0-9:.%_-]{2,80}") || code == null || !code.matches("[A-Fa-f0-9]{32}")) {
            showMessage("This screen-share link is invalid or expired. Start again from the CMS.", null, null);
            return;
        }
        Button start = new Button(this);
        start.setText("Start phone screen sharing");
        start.setOnClickListener(view -> requestCapturePermission());
        showMessage("Share your phone screen with the selected TVs. Android will show its screen-capture confirmation before sharing starts.", start, null);
    }

    private void requestCapturePermission() {
        MediaProjectionManager manager = (MediaProjectionManager) getSystemService(Context.MEDIA_PROJECTION_SERVICE);
        if (manager == null) { setMessage("Screen capture is not available on this Android device."); return; }
        startActivityForResult(manager.createScreenCaptureIntent(), REQUEST_CAPTURE);
    }

    @Override protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode != REQUEST_CAPTURE) return;
        if (resultCode != RESULT_OK || data == null) {
            Intent cancel = new Intent(this, MobileScreenShareService.class).setAction(MobileScreenShareService.ACTION_CANCEL_SETUP)
                    .putExtra(MobileScreenShareService.EXTRA_HOST, host).putExtra(MobileScreenShareService.EXTRA_PORT, port)
                    .putExtra(MobileScreenShareService.EXTRA_CODE, code);
            startService(cancel);
            setMessage("Screen sharing was cancelled. Return to the CMS and try again."); return;
        }
        Intent service = new Intent(this, MobileScreenShareService.class)
                .setAction(MobileScreenShareService.ACTION_START)
                .putExtra(MobileScreenShareService.EXTRA_HOST, host)
                .putExtra(MobileScreenShareService.EXTRA_PORT, port)
                .putExtra(MobileScreenShareService.EXTRA_CODE, code)
                .putExtra(MobileScreenShareService.EXTRA_RESULT_CODE, resultCode)
                .putExtra(MobileScreenShareService.EXTRA_RESULT_DATA, data);
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) startForegroundService(service); else startService(service);
        } catch (RuntimeException error) {
            Intent cancel = new Intent(this, MobileScreenShareService.class).setAction(MobileScreenShareService.ACTION_CANCEL_SETUP)
                    .putExtra(MobileScreenShareService.EXTRA_HOST, host).putExtra(MobileScreenShareService.EXTRA_PORT, port)
                    .putExtra(MobileScreenShareService.EXTRA_CODE, code);
            startService(cancel);
            setMessage("Android could not start screen sharing: " + (error.getMessage() == null ? "permission or foreground-service restriction" : error.getMessage()));
            return;
        }
        Button home = new Button(this);
        home.setText("Go to phone home screen");
        home.setOnClickListener(view -> {
            Intent homeIntent = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(homeIntent);
        });
        Button stop = new Button(this);
        stop.setText("Stop sharing");
        stop.setOnClickListener(view -> {
            startService(new Intent(this, MobileScreenShareService.class).setAction(MobileScreenShareService.ACTION_STOP));
            finish();
        });
        showMessage("Phone screen sharing is active. Switch to any app to show it on the selected TVs. A notification stays visible while sharing.", home, stop);
    }

    private void showMessage(String text, View first, View second) {
        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setGravity(Gravity.CENTER);
        int padding = (int) (24 * getResources().getDisplayMetrics().density);
        layout.setPadding(padding, padding, padding, padding);
        layout.setBackgroundColor(0xff101722);
        message = new TextView(this);
        message.setTextColor(0xfff4f7fb);
        message.setTextSize(18);
        message.setGravity(Gravity.CENTER);
        message.setText(text);
        layout.addView(message, new LinearLayout.LayoutParams(-1, -2));
        if (first != null) layout.addView(first);
        if (second != null) layout.addView(second);
        setContentView(layout);
    }

    private void setMessage(String text) { if (message != null) message.setText(text); }
}
