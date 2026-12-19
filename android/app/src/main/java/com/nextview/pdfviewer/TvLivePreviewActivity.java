package com.nextview.pdfviewer;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.media.projection.MediaProjectionManager;
import android.os.Build;
import android.os.Bundle;

/** Android system-consent handoff for a CMS-requested TV live preview. */
public final class TvLivePreviewActivity extends Activity {
    static final String EXTRA_SESSION_ID = "tvLivePreviewSessionId";
    private static final int REQUEST_CAPTURE = 7412;
    private String sessionId;

    @Override protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        sessionId = getIntent() == null ? "" : getIntent().getStringExtra(EXTRA_SESSION_ID);
        if (sessionId == null || !sessionId.matches("[A-Za-z0-9_-]{12,80}")) { finish(); return; }
        MediaProjectionManager manager = (MediaProjectionManager) getSystemService(Context.MEDIA_PROJECTION_SERVICE);
        if (manager == null) { CmsHttpServer.clearLivePreview(sessionId); finish(); return; }
        startActivityForResult(manager.createScreenCaptureIntent(), REQUEST_CAPTURE);
    }

    @Override protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode != REQUEST_CAPTURE) return;
        if (resultCode != RESULT_OK || data == null) {
            CmsHttpServer.clearLivePreview(sessionId); finish(); return;
        }
        Intent service = new Intent(this, MobileScreenShareService.class)
                .setAction(MobileScreenShareService.ACTION_START_TV_PREVIEW)
                .putExtra(MobileScreenShareService.EXTRA_SESSION_ID, sessionId)
                .putExtra(MobileScreenShareService.EXTRA_RESULT_CODE, resultCode)
                .putExtra(MobileScreenShareService.EXTRA_RESULT_DATA, data);
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) startForegroundService(service); else startService(service);
        } catch (RuntimeException error) { CmsHttpServer.clearLivePreview(sessionId); }
        finish();
    }
}
