package com.nextview.pdfviewer;

import android.app.ActivityOptions;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;
import android.provider.Settings;
import android.util.Log;

/** Restores the TV viewer after the user is unlocked and the device has booted. */
public class BootReceiver extends BroadcastReceiver {
    private static final String TAG = "NVPDFBootReceiver";
    private static final String ACTION_QUICKBOOT_POWERON = "android.intent.action.QUICKBOOT_POWERON";
    private static final String ACTION_HTC_QUICKBOOT_POWERON = "com.htc.intent.action.QUICKBOOT_POWERON";
    private static final String ACTION_REBOOT = "android.intent.action.REBOOT";

    @Override
    public void onReceive(Context context, Intent intent) {
        String action = intent == null ? "" : intent.getAction();
        if (!Intent.ACTION_BOOT_COMPLETED.equals(action)
                && !Intent.ACTION_USER_UNLOCKED.equals(action)
                && !ACTION_QUICKBOOT_POWERON.equals(action)
                && !ACTION_HTC_QUICKBOOT_POWERON.equals(action)
                && !ACTION_REBOOT.equals(action)
                && !Intent.ACTION_MY_PACKAGE_REPLACED.equals(action)) return;

        launchViewer(context, action);
    }

    private void launchViewer(Context context, String action) {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && !Settings.canDrawOverlays(context)) {
                Log.w(TAG, "Display over other apps access is off; Android may block this background launch.");
            }
            Intent launchIntent;
            try {
                PackageManager packageManager = context.getPackageManager();
                launchIntent = packageManager.getLaunchIntentForPackage(context.getPackageName());
            } catch (Exception ignored) {
                launchIntent = null;
            }
            if (launchIntent == null) {
                launchIntent = new Intent(context, MainActivity.class);
                launchIntent.setAction(Intent.ACTION_MAIN);
                launchIntent.addCategory(Intent.CATEGORY_LAUNCHER);
                launchIntent.addCategory(Intent.CATEGORY_LEANBACK_LAUNCHER);
            }
            launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                    | Intent.FLAG_ACTIVITY_CLEAR_TOP
                    | Intent.FLAG_ACTIVITY_SINGLE_TOP
                    | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED);
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                ActivityOptions creatorOptions = ActivityOptions.makeBasic();
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
                    // Android 15+ requires the PendingIntent creator to opt in
                    // separately. The sender opt-in below alone is not enough
                    // for apps targeting API 35 or newer (this app targets 36).
                    creatorOptions.setPendingIntentCreatorBackgroundActivityStartMode(
                            ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED);
                }
                PendingIntent launch = PendingIntent.getActivity(
                        context,
                        0,
                        launchIntent,
                        PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE,
                        creatorOptions.toBundle());
                ActivityOptions options = ActivityOptions.makeBasic();
                options.setPendingIntentBackgroundActivityStartMode(
                        ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED);
                launch.send(context, 0, null, null, null, null, options.toBundle());
                Log.i(TAG, "Sent boot launch PendingIntent with explicit background-start opt-in after " + action);
            } else {
                context.startActivity(launchIntent);
                Log.i(TAG, "Requested viewer launch after " + action);
            }
        } catch (Exception error) {
            Log.e(TAG, "Viewer boot launch failed after " + action, error);
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                try {
                    Intent fallback = new Intent(context, MainActivity.class);
                    fallback.setAction(Intent.ACTION_MAIN);
                    fallback.addCategory(Intent.CATEGORY_LAUNCHER);
                    fallback.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                            | Intent.FLAG_ACTIVITY_CLEAR_TOP
                            | Intent.FLAG_ACTIVITY_SINGLE_TOP
                            | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED);
                    context.startActivity(fallback);
                    Log.i(TAG, "Direct activity fallback requested after " + action);
                } catch (Exception fallbackError) {
                    Log.e(TAG, "Direct activity fallback also failed after " + action, fallbackError);
                }
            }
        }
    }
}
