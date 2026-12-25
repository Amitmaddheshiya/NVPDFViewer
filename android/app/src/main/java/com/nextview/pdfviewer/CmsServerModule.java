package com.nextview.pdfviewer;

import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.net.ConnectivityManager;
import android.net.LinkAddress;
import android.net.LinkProperties;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.Uri;
import android.util.Base64;

import androidx.annotation.NonNull;

import com.facebook.react.bridge.Arguments;
import com.facebook.react.bridge.Promise;
import com.facebook.react.bridge.ReactApplicationContext;
import com.facebook.react.bridge.ReactContextBaseJavaModule;
import com.facebook.react.bridge.ReactMethod;
import com.facebook.react.bridge.ReadableMap;
import com.facebook.react.bridge.ReadableArray;
import com.facebook.react.bridge.WritableArray;
import com.facebook.react.bridge.WritableMap;
import com.facebook.react.modules.core.DeviceEventManagerModule;
import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.ByteArrayOutputStream;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.NetworkInterface;
import java.security.SecureRandom;
import java.util.Collections;
import java.util.Enumeration;
import java.util.HashSet;
import java.util.UUID;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;
import com.google.zxing.BarcodeFormat;
import com.google.zxing.MultiFormatWriter;
import com.google.zxing.common.BitMatrix;

/** Local-network CMS bridge. The HTTP server never executes viewer actions itself;
 * it emits a command to React Native, where the active viewer owns all state. */
public class CmsServerModule extends ReactContextBaseJavaModule {
    private static final String MODULE_NAME = "CmsServerModule";
    private static final int PORT = 8081;
    private static final int SECURE_PORT = 18443;
    private static CmsHttpServer server;
    private static CmsHttpServer secureServer;
    private static CmsTlsIdentity tlsIdentity;
    private static String secureServerIp;
    private static DeviceDiscoveryManager deviceDiscovery;
    private static final String PREFS_NAME = "cms_library";
    private static final String CMS_SESSION_PREFS = "cms_sessions";
    // This value intentionally lives in normal app-private storage. Android
    // clears it on either Clear data or uninstall, which restores first-login
    // password validation on the next launch.
    private static final String APP_LOGIN_PASSWORD_KEY = "app_login_password";
    private static final String DISPLAY_DEVICE_ID_KEY = "display_device_id";
    private static final String PLAYLIST_KEY = "playlist";
    private static final String TIMER_ENABLED_KEY = "timer_enabled";
    private static final String TIMER_SECONDS_KEY = "timer_seconds";
    private static final String VIEWER_ROTATION_KEY = "viewer_rotation";
    private static final String ADS_ROTATION_KEY = "ads_rotation";
    private static final String WEB_PLAYBACK_KEY = "web_playback";
    private static final String PLAYBACK_ERRORS_KEY = "playback_error_log";
    private static final String LAST_PLAYBACK_INTENT_KEY = "last_playback_intent";
    private static final String PUBLISHED_SCREEN_KEY = "published_screen_v1";
    private static final long UNUSED_UPLOAD_RETENTION_MS = 24L * 60 * 60 * 1000;
    private final ReactApplicationContext reactContext;
    private ScreenPreviewCapture screenPreviewCapture;
    private volatile String screenPreviewSessionId;
    // Commands stay in this outbox until JavaScript explicitly acknowledges
    // them. The old poll-and-remove queue could lose a button press if the
    // React bridge was busy or reloading at the instant it polled.
    private static final ConcurrentLinkedQueue<String> COMMAND_ORDER = new ConcurrentLinkedQueue<>();
    private static final ConcurrentHashMap<String, JSONObject> COMMAND_OUTBOX = new ConcurrentHashMap<>();
    private static final Set<String> SESSIONS = ConcurrentHashMap.newKeySet();

    public CmsServerModule(ReactApplicationContext context) {
        super(context);
        reactContext = context;
        startServer();
    }

    @NonNull
    @Override
    public String getName() {
        return MODULE_NAME;
    }

    private synchronized void startServer() {
        if (server != null) {
            // The React bridge can be recreated after a reload or an Activity
            // recreation. Keep the already-bound HTTP port, but always deliver
            // commands to this active module instance and its JS polling queue.
            server.setCommandListener(this::queueCommand);
            server.setAuthHandler(authHandler());
            server.setDeviceProvider(this::deviceSnapshot);
            server.setCmsCertificateProvider(this::loadCmsCaCertificate);
            pruneUnreferencedLibraryUploads(new File(reactContext.getFilesDir(), "cms-uploads"));
            server.pruneStaleUploadWorkspaces();
            startSecureServer(new File(reactContext.getFilesDir(), "cms-uploads"));
            updateHttpCmsCertificate();
            startDeviceDiscovery();
            return;
        }
        try {
            File uploadDirectory = new File(reactContext.getFilesDir(), "cms-uploads");
            if (!uploadDirectory.exists()) uploadDirectory.mkdirs();
            pruneUnreferencedLibraryUploads(uploadDirectory);
            server = new CmsHttpServer(reactContext, PORT, uploadDirectory, authHandler(),
                    this::queueCommand, this::deviceSnapshot, null, false);
            server.setCmsCertificateProvider(this::loadCmsCaCertificate);
            server.pruneStaleUploadWorkspaces();
            server.start(5000, false);
            startSecureServer(uploadDirectory);
            updateHttpCmsCertificate();
            startDeviceDiscovery();
        } catch (IOException ignored) {
            // JS can surface unavailable state through getStatus().
        }
    }

    private void updateHttpCmsCertificate() {
        if (server == null || tlsIdentity == null) return;
        try { server.setCmsCaCertificate(tlsIdentity.getCaCertificateBytes()); }
        catch (Exception ignored) { /* HTTP CMS remains available without the download. */ }
    }

    private synchronized byte[] loadCmsCaCertificate() throws Exception {
        if (tlsIdentity == null) tlsIdentity = new CmsTlsIdentity(reactContext);
        return tlsIdentity.getCaCertificateBytes();
    }

    private synchronized void startSecureServer(File uploadDirectory) {
        try {
            if (tlsIdentity == null) tlsIdentity = new CmsTlsIdentity(reactContext);
        } catch (Exception unavailable) {
            android.util.Log.e("CmsServerModule", "Could not initialize secure CMS certificate identity", unavailable);
            return;
        }
        String ipAddress;
        try { ipAddress = localIpAddress(); }
        catch (Exception unavailable) {
            android.util.Log.e("CmsServerModule", "Could not find TV IP for secure CMS", unavailable);
            return;
        }
        if (secureServer != null && ipAddress.equals(secureServerIp)) {
            secureServer.setCommandListener(this::queueCommand);
            secureServer.setAuthHandler(authHandler());
            secureServer.setDeviceProvider(this::deviceSnapshot);
            return;
        }
        try {
            if (secureServer != null) {
                secureServer.stop();
                secureServer = null;
                secureServerIp = null;
            }
            byte[] caCertificate = tlsIdentity.getCaCertificateBytes();
            CmsHttpServer candidate = new CmsHttpServer(reactContext, SECURE_PORT, uploadDirectory,
                    authHandler(), this::queueCommand, this::deviceSnapshot, caCertificate, true);
            candidate.makeSecure(tlsIdentity.createServerSocketFactory(ipAddress), null);
            candidate.start(5000, false);
            secureServer = candidate;
            secureServerIp = ipAddress;
        } catch (Exception error) {
            android.util.Log.e("CmsServerModule", "Could not start secure CMS on port " + SECURE_PORT, error);
            // Keep the existing HTTP CMS available if secure identity setup fails.
        }
    }

    private synchronized void startDeviceDiscovery() {
        if (deviceDiscovery == null) deviceDiscovery = new DeviceDiscoveryManager(reactContext, BuildConfig.VERSION_NAME);
        deviceDiscovery.start(PORT);
    }

    private JSONObject deviceSnapshot() {
        DeviceDiscoveryManager discovery = deviceDiscovery;
        return discovery == null ? new JSONObject() : discovery.snapshot(PORT);
    }

    @ReactMethod
    public void refreshDeviceDiscovery(Promise promise) {
        try {
            startDeviceDiscovery();
            promise.resolve(deviceSnapshot().optBoolean("discoveryAvailable", false));
        } catch (Exception error) {
            promise.reject("DEVICE_DISCOVERY_ERROR", error.getMessage(), error);
        }
    }

    /** Returns a stable, display-only dummy TV identifier (12 digits + 2 letters). */
    @ReactMethod
    public void getDisplayDeviceId(Promise promise) {
        try {
            android.content.SharedPreferences preferences = reactContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
            String id = preferences.getString(DISPLAY_DEVICE_ID_KEY, null);
            if (id == null || !id.matches("NVTV-\\d{12}[A-Z]{2}")) {
                SecureRandom random = new SecureRandom();
                StringBuilder generated = new StringBuilder("NVTV-");
                for (int index = 0; index < 12; index++) generated.append(random.nextInt(10));
                generated.append((char) ('A' + random.nextInt(26)));
                generated.append((char) ('A' + random.nextInt(26)));
                id = generated.toString();
                preferences.edit().putString(DISPLAY_DEVICE_ID_KEY, id).apply();
            }
            promise.resolve(id);
        } catch (Exception error) {
            promise.reject("DISPLAY_DEVICE_ID_ERROR", error.getMessage(), error);
        }
    }

    private void queueCommand(JSONObject command) {
        String commandId = command.optString("id");
        if (commandId.isEmpty()) return;
        COMMAND_OUTBOX.put(commandId, command);
        COMMAND_ORDER.offer(commandId);
        emitCommandToJs(command);
    }

    private void emitCommandToJs(JSONObject command) {
        // Deliver immediately when the active React bridge is available. The
        // JS polling queue remains as a fallback for a bridge that is loading.
        try {
            WritableMap payload = Arguments.createMap();
            payload.putString("type", command.optString("type"));
            payload.putString("id", command.optString("id"));
            payload.putString("payload", command.optJSONObject("payload") == null
                    ? "{}" : command.optJSONObject("payload").toString());
            reactContext.runOnJSQueueThread(() -> reactContext
                    .getJSModule(DeviceEventManagerModule.RCTDeviceEventEmitter.class)
                    .emit("cmsCommand", payload));
        } catch (Exception ignored) {
            // Queue polling will handle this command after the bridge is ready.
        }
    }

    private CmsHttpServer.AuthHandler authHandler() {
        return new CmsHttpServer.AuthHandler() {
            @Override
            public String createSession(String password) {
                return CmsServerModule.this.createSession(password);
            }

            @Override
            public boolean isSessionValid(String token) {
                return CmsServerModule.this.isSessionValid(token);
            }

            @Override
            public void revokeSession(String token) {
                CmsServerModule.this.revokeSession(token);
            }
        };
    }

    private String createSession(String password) {
        try {
            if (!isLoginPasswordValid(password)) return null;
        } catch (IOException error) {
            return null;
        }
        String token = UUID.randomUUID().toString();
        SESSIONS.add(token);
        reactContext.getSharedPreferences(CMS_SESSION_PREFS, Context.MODE_PRIVATE)
                .edit().putBoolean(token, true).apply();
        return token;
    }

    private boolean isSessionValid(String token) {
        if (token == null || token.isEmpty()) return false;
        if (SESSIONS.contains(token)) return true;
        boolean valid = reactContext.getSharedPreferences(CMS_SESSION_PREFS, Context.MODE_PRIVATE)
                .getBoolean(token, false);
        if (valid) SESSIONS.add(token);
        return valid;
    }

    private void revokeSession(String token) {
        if (token == null || token.isEmpty()) return;
        SESSIONS.remove(token);
        reactContext.getSharedPreferences(CMS_SESSION_PREFS, Context.MODE_PRIVATE)
                .edit().remove(token).apply();
    }

    @ReactMethod
    public void updateState(ReadableMap state) {
        if (server != null) {
            // updateState is the heartbeat from the currently visible React
            // instance. Rebind here as well as at startup: on some TV
            // launchers the Activity/bridge is recreated while the static
            // HTTP server remains alive.
            server.setCommandListener(this::queueCommand);
            server.setAuthHandler(authHandler());
            server.setState(state.toHashMap());
            if (secureServer != null) {
                secureServer.setCommandListener(this::queueCommand);
                secureServer.setAuthHandler(authHandler());
                secureServer.setDeviceProvider(this::deviceSnapshot);
                secureServer.setState(state.toHashMap());
            }
            // A command submitted while Android was recreating the Activity
            // is re-pushed to this now-confirmed live bridge. It remains in
            // the outbox until completeCommand() acknowledges it.
            for (JSONObject command : COMMAND_OUTBOX.values()) emitCommandToJs(command);
        }
    }

    @ReactMethod
    public void completeCommand(String id, boolean ok, String error) {
        // Remove only after the viewer has actually applied (or explicitly
        // rejected) the command. Until then polling can safely retry it.
        COMMAND_OUTBOX.remove(id);
        COMMAND_ORDER.remove(id);
        if (server != null) server.completeCommand(id, ok, error);
        if (secureServer != null) secureServer.completeCommand(id, ok, error);
    }

    @ReactMethod
    public void getNextCommand(Promise promise) {
        JSONObject command = null;
        for (String commandId : COMMAND_ORDER) {
            JSONObject candidate = COMMAND_OUTBOX.get(commandId);
            if (candidate != null) {
                command = candidate;
                break;
            }
            // Remove stale order entries left after an acknowledgement.
            COMMAND_ORDER.remove(commandId);
        }
        if (command == null) { promise.resolve(null); return; }
        WritableMap payload = Arguments.createMap();
        payload.putString("type", command.optString("type"));
        payload.putString("id", command.optString("id"));
        payload.putString("payload", command.optJSONObject("payload") == null
                ? "{}" : command.optJSONObject("payload").toString());
        promise.resolve(payload);
    }

    @ReactMethod
    public void getStatus(Promise promise) {
        WritableMap result = Arguments.createMap();
        result.putBoolean("running", server != null && server.wasStarted());
        result.putInt("port", PORT);
        promise.resolve(result);
    }

    @ReactMethod
    public void getCmsScreenShareState(Promise promise) {
        try {
            JSONObject state = CmsHttpServer.screenShareStateSnapshot();
            WritableMap result = Arguments.createMap();
            result.putBoolean("active", state.optBoolean("active", false));
            result.putString("sessionId", state.optString("sessionId", ""));
            promise.resolve(result);
        } catch (Exception error) {
            promise.reject("SCREEN_SHARE_STATE_ERROR", error.getMessage(), error);
        }
    }

    @ReactMethod
    public synchronized void startScreenPreview(String sessionId, Promise promise) {
        try {
            if (sessionId == null || !sessionId.matches("[A-Za-z0-9_-]{12,80}")) throw new IllegalArgumentException("Invalid preview session.");
            if (screenPreviewCapture == null) screenPreviewCapture = new ScreenPreviewCapture(reactContext);
            screenPreviewCapture.start(sessionId);
            screenPreviewSessionId = sessionId;
            promise.resolve(true);
        } catch (Exception error) {
            promise.reject("PREVIEW_START_ERROR", error.getMessage(), error);
        }
    }

    @ReactMethod
    public synchronized void stopScreenPreview(String sessionId, Promise promise) {
        try {
            if (sessionId != null && sessionId.equals(screenPreviewSessionId)) {
                if (screenPreviewCapture != null) screenPreviewCapture.stop();
                screenPreviewSessionId = null;
                CmsHttpServer.clearPreview(sessionId);
            }
            promise.resolve(true);
        } catch (Exception error) {
            promise.reject("PREVIEW_STOP_ERROR", error.getMessage(), error);
        }
    }

    @ReactMethod
    public void startTvLivePreview(String sessionId, Promise promise) {
        try {
            if (sessionId == null || !sessionId.matches("[A-Za-z0-9_-]{12,80}")) throw new IllegalArgumentException("Invalid live-preview session.");
            android.app.Activity activity = getCurrentActivity();
            if (activity == null || activity.isFinishing()) throw new IllegalStateException("The TV app is not ready to request live preview.");
            Intent intent = new Intent(activity, TvLivePreviewActivity.class).putExtra(TvLivePreviewActivity.EXTRA_SESSION_ID, sessionId);
            activity.startActivity(intent);
            promise.resolve(true);
        } catch (Exception error) { promise.reject("LIVE_PREVIEW_START_ERROR", error.getMessage(), error); }
    }

    @ReactMethod
    public void stopTvLivePreview(String sessionId, Promise promise) {
        try {
            CmsHttpServer.clearLivePreview(sessionId);
            Intent stop = new Intent(reactContext, MobileScreenShareService.class).setAction(MobileScreenShareService.ACTION_STOP);
            reactContext.startService(stop);
            promise.resolve(true);
        } catch (Exception error) { promise.reject("LIVE_PREVIEW_STOP_ERROR", error.getMessage(), error); }
    }

    @ReactMethod
    public void getViewerSettings(Promise promise) {
        android.content.SharedPreferences prefs = reactContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        WritableMap result = Arguments.createMap();
        result.putBoolean("timerEnabled", prefs.getBoolean(TIMER_ENABLED_KEY, false));
        result.putInt("timerSeconds", prefs.getInt(TIMER_SECONDS_KEY, 5));
        result.putInt("rotation", prefs.getInt(VIEWER_ROTATION_KEY, 0));
        result.putInt("adsRotation", prefs.getInt(ADS_ROTATION_KEY, 0));
        promise.resolve(result);
    }

    @ReactMethod
    public void saveViewerSettings(boolean timerEnabled, int timerSeconds, int rotation, int adsRotation) {
        reactContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit()
                .putBoolean(TIMER_ENABLED_KEY, timerEnabled)
                .putInt(TIMER_SECONDS_KEY, Math.max(1, Math.min(3600, timerSeconds)))
                .putInt(VIEWER_ROTATION_KEY, ((rotation % 360) + 360) % 360)
                .putInt(ADS_ROTATION_KEY, ((adsRotation % 360) + 360) % 360)
                .apply();
    }

    @ReactMethod
    public void saveWebPlayback(String kind, String url, String videoId, int rotation) {
        if (!("web".equals(kind) || "youtube".equals(kind)) || url == null || url.trim().isEmpty()) return;
        try {
            JSONObject playback = new JSONObject();
            playback.put("kind", kind);
            playback.put("url", url.trim());
            playback.put("videoId", videoId == null ? "" : videoId.trim());
            playback.put("rotation", ((rotation % 360) + 360) % 360);
            reactContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit()
                    .putString(WEB_PLAYBACK_KEY, playback.toString()).apply();
        } catch (Exception ignored) { }
    }

    @ReactMethod
    public void getSavedWebPlayback(Promise promise) {
        try {
            String raw = reactContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                    .getString(WEB_PLAYBACK_KEY, null);
            if (raw == null) { promise.resolve(null); return; }
            JSONObject playback = new JSONObject(raw);
            String kind = playback.optString("kind", "");
            String url = playback.optString("url", "");
            if (!("web".equals(kind) || "youtube".equals(kind)) || url.isEmpty()) {
                promise.resolve(null);
                return;
            }
            WritableMap result = Arguments.createMap();
            result.putString("kind", kind);
            result.putString("url", url);
            result.putString("videoId", playback.optString("videoId", ""));
            result.putInt("rotation", playback.optInt("rotation", 0));
            promise.resolve(result);
        } catch (Exception error) {
            reactContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit()
                    .remove(WEB_PLAYBACK_KEY).apply();
            promise.resolve(null);
        }
    }

    @ReactMethod
    public void clearSavedWebPlayback() {
        reactContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit()
                .remove(WEB_PLAYBACK_KEY).apply();
    }

    @ReactMethod
    public void saveLastPlaybackIntent(String rawIntent, Promise promise) {
        if (rawIntent == null || rawIntent.length() > 4096) {
            promise.reject("PLAYBACK_INTENT_INVALID", "Playback mode data is missing or too large.");
            return;
        }
        try {
            JSONObject intent = new JSONObject(rawIntent);
            String type = intent.optString("type", "");
            if (!("web".equals(type) || "pdf".equals(type) || "ads".equals(type) || "home".equals(type)
                    || "published".equals(type) || "visitor".equals(type))) {
                promise.reject("PLAYBACK_INTENT_INVALID", "Playback mode is not supported.");
                return;
            }
            if ("visitor".equals(type)) {
                String mode = intent.optString("mode", "");
                if (!("camera".equals(mode) || "avatar".equals(mode))) {
                    promise.reject("PLAYBACK_INTENT_INVALID", "Visitor mode must be Face Scan or Avatar Welcome.");
                    return;
                }
            }
            android.content.SharedPreferences preferences = reactContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
            JSONObject previous = null;
            try {
                String previousRaw = preferences.getString(LAST_PLAYBACK_INTENT_KEY, null);
                if (previousRaw != null) previous = new JSONObject(previousRaw);
            } catch (Exception ignored) { }
            boolean modeChanged = previous == null
                    || !type.equals(previous.optString("type", ""))
                    || ("visitor".equals(type) && !intent.optString("mode", "").equals(previous.optString("mode", "")));
            android.content.SharedPreferences.Editor editor = preferences.edit().putString(LAST_PLAYBACK_INTENT_KEY, intent.toString());
            // Commit actual mode changes before acknowledging the CMS command.
            // Repeated page/ad position updates stay asynchronous to avoid UI stalls.
            if (modeChanged) {
                if (!editor.commit()) {
                    promise.reject("PLAYBACK_INTENT_SAVE", "TV could not save the active playback mode.");
                    return;
                }
                pruneUnreferencedLibraryUploads(new File(reactContext.getFilesDir(), "cms-uploads"));
            } else editor.apply();
            promise.resolve(true);
        } catch (Exception error) {
            promise.reject("PLAYBACK_INTENT_SAVE", "TV could not save the active playback mode.", error);
        }
    }

    @ReactMethod
    public void getLastPlaybackIntent(Promise promise) {
        promise.resolve(reactContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .getString(LAST_PLAYBACK_INTENT_KEY, null));
    }

    @ReactMethod
    public void hasOverlayPermission(Promise promise) {
        promise.resolve(android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.M
                || android.provider.Settings.canDrawOverlays(reactContext));
    }

    @ReactMethod
    public void openOverlayPermissionSettings(Promise promise) {
        try {
            Intent settings = new Intent(android.provider.Settings.ACTION_MANAGE_OVERLAY_PERMISSION);
            // Android 11+ ignores the package URI and opens the complete list.
            if (android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.R) {
                settings.setData(Uri.parse("package:" + reactContext.getPackageName()));
            }
            settings.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            reactContext.startActivity(settings);
            promise.resolve(true);
        } catch (Exception error) {
            promise.reject("OVERLAY_SETTINGS_OPEN_FAILED", "Android could not open Display over other apps settings.", error);
        }
    }

    @ReactMethod
    public void isDefaultHomeApp(Promise promise) {
        try {
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) {
                android.app.role.RoleManager roleManager =
                        (android.app.role.RoleManager) reactContext.getSystemService(Context.ROLE_SERVICE);
                promise.resolve(roleManager != null
                        && roleManager.isRoleAvailable(android.app.role.RoleManager.ROLE_HOME)
                        && roleManager.isRoleHeld(android.app.role.RoleManager.ROLE_HOME));
                return;
            }
            Intent homeIntent = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME);
            android.content.pm.ResolveInfo resolved = reactContext.getPackageManager()
                    .resolveActivity(homeIntent, PackageManager.MATCH_DEFAULT_ONLY);
            promise.resolve(resolved != null && resolved.activityInfo != null
                    && reactContext.getPackageName().equals(resolved.activityInfo.packageName));
        } catch (Exception error) {
            promise.reject("HOME_ROLE_CHECK_FAILED", "Could not check the TV Home app setting.", error);
        }
    }

    @ReactMethod
    public void openHomeRoleSettings(Promise promise) {
        try {
            Intent settings;
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) {
                android.app.role.RoleManager roleManager =
                        (android.app.role.RoleManager) reactContext.getSystemService(Context.ROLE_SERVICE);
                if (roleManager != null && roleManager.isRoleAvailable(android.app.role.RoleManager.ROLE_HOME)) {
                    settings = roleManager.createRequestRoleIntent(android.app.role.RoleManager.ROLE_HOME);
                } else {
                    settings = new Intent(android.provider.Settings.ACTION_HOME_SETTINGS);
                }
            } else {
                settings = new Intent(android.provider.Settings.ACTION_HOME_SETTINGS);
            }
            settings.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            reactContext.startActivity(settings);
            promise.resolve(true);
        } catch (Exception error) {
            promise.reject("HOME_SETTINGS_OPEN_FAILED", "Android could not open the TV Home app chooser.", error);
        }
    }

    @ReactMethod
    public void savePublishedScreen(String rawConfig, Promise promise) {
        if (rawConfig == null || rawConfig.length() > 65536) { promise.reject("SCREEN_CONFIG_INVALID", "Screen configuration is too large."); return; }
        try {
            JSONObject config = new JSONObject(rawConfig);
            if (config.optInt("version", 0) != 1 || config.optJSONArray("sections") == null) { promise.reject("SCREEN_CONFIG_INVALID", "Screen configuration is invalid."); return; }
            // Commit synchronously: a power loss immediately after CMS publish
            // must not leave the previous screen revision as the active one.
            boolean committed = reactContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit()
                    .putString(PUBLISHED_SCREEN_KEY, config.toString()).commit();
            if (committed) {
                pruneUnreferencedLibraryUploads(new File(reactContext.getFilesDir(), "cms-uploads"));
                promise.resolve(true);
            } else promise.reject("SCREEN_CONFIG_SAVE", "Could not save the published screen on TV.");
        } catch (Exception error) { promise.reject("SCREEN_CONFIG_INVALID", error.getMessage(), error); }
    }

    @ReactMethod
    public void getPublishedScreen(Promise promise) {
        promise.resolve(reactContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .getString(PUBLISHED_SCREEN_KEY, null));
    }

    @ReactMethod
    public void clearPublishedScreen(Promise promise) {
        boolean cleared = reactContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit()
                .remove(PUBLISHED_SCREEN_KEY).commit();
        if (cleared) {
            pruneUnreferencedLibraryUploads(new File(reactContext.getFilesDir(), "cms-uploads"));
            promise.resolve(true);
        } else promise.reject("SCREEN_CONFIG_CLEAR", "Could not clear the published screen.");
    }

    @ReactMethod
    public void recordPlaybackError(String source, String message) {
        if (message == null || message.trim().isEmpty()) return;
        try {
            android.content.SharedPreferences prefs = reactContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
            JSONArray errors = new JSONArray(prefs.getString(PLAYBACK_ERRORS_KEY, "[]"));
            JSONArray updated = new JSONArray();
            long cutoff = System.currentTimeMillis() - 15_000L;
            for (int index = 0; index < errors.length(); index++) {
                JSONObject oldEntry = errors.optJSONObject(index);
                if (oldEntry != null && oldEntry.optLong("at", 0) > cutoff) updated.put(oldEntry);
            }
            while (updated.length() > 24) {
                JSONArray bounded = new JSONArray();
                for (int index = updated.length() - 24; index < updated.length(); index++) bounded.put(updated.get(index));
                updated = bounded;
            }
            JSONObject entry = new JSONObject();
            entry.put("at", System.currentTimeMillis());
            entry.put("source", source == null || source.trim().isEmpty() ? "Playback" : source.trim());
            String safeMessage = message.trim();
            entry.put("message", safeMessage.length() > 300 ? safeMessage.substring(0, 300) : safeMessage);
            updated.put(entry);
            prefs.edit().putString(PLAYBACK_ERRORS_KEY, updated.toString()).apply();
        } catch (Exception ignored) { }
    }

    @ReactMethod
    public void getCmsQrCode(Promise promise) {
        try {
            startSecureServer(new File(reactContext.getFilesDir(), "cms-uploads"));
            // The QR opens the HTTP onboarding page where a PC can download
            // and install the local CA before visiting the HTTPS CMS.
            String url = "http://" + localIpAddress() + ":" + PORT;
            BitMatrix matrix = new MultiFormatWriter().encode(url, BarcodeFormat.QR_CODE, 180, 180);
            Bitmap bitmap = Bitmap.createBitmap(180, 180, Bitmap.Config.ARGB_8888);
            for (int y = 0; y < 180; y++) for (int x = 0; x < 180; x++)
                bitmap.setPixel(x, y, matrix.get(x, y) ? 0xFF000000 : 0xFFFFFFFF);
            ByteArrayOutputStream output = new ByteArrayOutputStream();
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, output);
            bitmap.recycle();
            WritableMap result = Arguments.createMap();
            result.putString("url", url);
            result.putString("base64", "data:image/png;base64," + Base64.encodeToString(output.toByteArray(), Base64.NO_WRAP));
            promise.resolve(result);
        } catch (Exception error) {
            promise.reject("QR_ERROR", error.getMessage(), error);
        }
    }

    @ReactMethod
    public void validateLogin(String password, Promise promise) {
        try {
            promise.resolve(isLoginPasswordValid(password));
        } catch (Exception error) {
            promise.reject("LOGIN_ERROR", error.getMessage(), error);
        }
    }

    @ReactMethod
    public void getSavedLoginPassword(Promise promise) {
        try {
            String savedPassword = getSavedOrMigrateLoginPassword(
                    reactContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE));
            promise.resolve(savedPassword);
        } catch (Exception error) {
            promise.reject("LOGIN_PASSWORD_ERROR", error.getMessage(), error);
        }
    }

    private boolean isLoginPasswordValid(String password) throws IOException {
        String enteredPassword = password == null ? "" : password.trim();
        if (enteredPassword.regionMatches(true, 0, "NV", 0, 2))
            enteredPassword = "NV" + enteredPassword.substring(2);
        android.content.SharedPreferences prefs = reactContext
                .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        String savedPassword = getSavedOrMigrateLoginPassword(prefs);

        // The first successful login is retained for future logins in both the
        // TV app and browser CMS.
        if (savedPassword != null) return savedPassword.equals(enteredPassword);

        boolean valid = loginPassword().equals(enteredPassword);
        if (valid) prefs.edit().putString(APP_LOGIN_PASSWORD_KEY, enteredPassword).apply();
        return valid;
    }

    private String loginPassword() throws IOException {
        String[] octets = localIpAddress().split("\\.");
        if (octets.length != 4) throw new IOException("Unable to verify login password");
        int sum = 0;
        for (String octet : octets) sum += Integer.parseInt(octet);
        return "NV" + sum + "0";
    }

    private String getSavedOrMigrateLoginPassword(android.content.SharedPreferences prefs) {
        String savedPassword = prefs.getString(APP_LOGIN_PASSWORD_KEY, null);
        if (savedPassword != null && savedPassword.matches("\\d+")) {
            savedPassword = "NV" + savedPassword;
            prefs.edit().putString(APP_LOGIN_PASSWORD_KEY, savedPassword).apply();
        }
        return savedPassword;
    }

    private String localIpAddress() throws IOException {
        ConnectivityManager connectivity = (ConnectivityManager) reactContext.getSystemService(Context.CONNECTIVITY_SERVICE);
        if (connectivity != null) {
            Network activeNetwork = connectivity.getActiveNetwork();
            NetworkCapabilities capabilities = activeNetwork == null ? null : connectivity.getNetworkCapabilities(activeNetwork);
            LinkProperties properties = activeNetwork == null ? null : connectivity.getLinkProperties(activeNetwork);
            boolean isLocalTransport = capabilities != null
                    && (capabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)
                    || capabilities.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET));
            if (properties != null && isLocalTransport) {
                for (LinkAddress linkAddress : properties.getLinkAddresses()) {
                    InetAddress address = linkAddress.getAddress();
                    if (isUsableIpv4(address)) return address.getHostAddress();
                }
            }
        }
        // Fallback for TV firmware that does not report an active Network.
        try {
            Enumeration<NetworkInterface> interfaces = NetworkInterface.getNetworkInterfaces();
            if (interfaces != null) for (NetworkInterface networkInterface : Collections.list(interfaces)) {
                if (!networkInterface.isUp() || networkInterface.isLoopback() || networkInterface.isVirtual()) continue;
                String interfaceName = networkInterface.getName().toLowerCase();
                if (!(interfaceName.startsWith("wlan") || interfaceName.startsWith("eth") || interfaceName.startsWith("en"))) continue;
                for (InetAddress address : Collections.list(networkInterface.getInetAddresses())) {
                    if (isUsableIpv4(address)) return address.getHostAddress();
                }
            }
        } catch (Exception ignored) { }
        throw new IOException("TV is not connected to a local network");
    }

    private boolean isUsableIpv4(InetAddress address) {
        return address instanceof Inet4Address && !address.isLoopbackAddress() && !address.isLinkLocalAddress();
    }

    @ReactMethod
    public void importPdf(String sourceUri, String displayName, Promise promise) {
        try {
            File directory = getUploadDirectory();
            String safeName = displayName.replaceAll("[^a-zA-Z0-9._ -]", "_");
            if (!safeName.toLowerCase().endsWith(".pdf")) safeName += ".pdf";
            File destination = new File(directory, UUID.randomUUID() + "-" + safeName);
            Uri uri = Uri.parse(sourceUri);
            InputStream input = "file".equals(uri.getScheme())
                    ? new FileInputStream(new File(uri.getPath()))
                    : reactContext.getContentResolver().openInputStream(uri);
            if (input == null) throw new IOException("Unable to read selected PDF");
            copy(input, new FileOutputStream(destination));
            WritableMap result = Arguments.createMap();
            result.putString("uri", Uri.fromFile(destination).toString());
            result.putString("name", safeName);
            promise.resolve(result);
        } catch (Exception error) {
            promise.reject("IMPORT_ERROR", error.getMessage(), error);
        }
    }

    @ReactMethod
    public void savePlaylist(ReadableArray items) {
        try {
            org.json.JSONArray saved = new org.json.JSONArray();
            for (int index = 0; index < items.size(); index++) {
                ReadableMap item = items.getMap(index);
                if (item != null) {
                    String uri = item.getString("uri");
                    Uri parsed = uri == null ? null : Uri.parse(uri);
                    boolean usable = parsed != null && ("content".equals(parsed.getScheme())
                            || ("file".equals(parsed.getScheme()) && new File(parsed.getPath()).exists()));
                    if (usable) {
                        org.json.JSONObject entry = new org.json.JSONObject();
                        entry.put("uri", uri);
                        entry.put("name", item.hasKey("name") ? item.getString("name") : "PDF document");
                        entry.put("type", item.hasKey("type") ? item.getString("type") : "pdf");
                        saved.put(entry);
                    }
                }
            }
            reactContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                    .edit().putString(PLAYLIST_KEY, saved.toString()).apply();
            pruneUnreferencedLibraryUploads(new File(reactContext.getFilesDir(), "cms-uploads"));
        } catch (Exception ignored) { }
    }

    /** Delete only aged app-private uploads no longer referenced by saved playback data. */
    private synchronized void pruneUnreferencedLibraryUploads(File uploadDirectory) {
        try {
            File root = uploadDirectory.getCanonicalFile();
            if (!root.isDirectory()) return;
            android.content.SharedPreferences preferences = reactContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
            Set<String> retainedPaths = new HashSet<>();
            String[] keys = { PLAYLIST_KEY, LAST_PLAYBACK_INTENT_KEY, PUBLISHED_SCREEN_KEY };
            for (String key : keys) {
                String raw = preferences.getString(key, null);
                if (raw == null || raw.trim().isEmpty()) continue;
                Object parsed = new org.json.JSONTokener(raw).nextValue();
                collectReferencedUploadFiles(parsed, root, retainedPaths);
            }

            long cutoff = System.currentTimeMillis() - UNUSED_UPLOAD_RETENTION_MS;
            File[] files = root.listFiles();
            if (files == null) return;
            String rootPath = root.getPath();
            for (File file : files) {
                if (!file.isFile() || file.lastModified() <= 0 || file.lastModified() >= cutoff) continue;
                File canonical = file.getCanonicalFile();
                if (!rootPath.equals(canonical.getParent())) continue;
                if (retainedPaths.contains(canonical.getPath())) continue;
                if (!canonical.delete()) android.util.Log.w("CmsServerModule", "Could not remove unused aged CMS upload: " + canonical.getName());
            }
        } catch (Exception error) {
            // If stored references cannot be read safely, preserve files rather than risk deleting active content.
            android.util.Log.w("CmsServerModule", "Skipped unused CMS upload cleanup because saved references could not be checked", error);
        }
    }

    private void collectReferencedUploadFiles(Object value, File uploadRoot, Set<String> retainedPaths) throws IOException {
        if (value instanceof JSONObject) {
            JSONObject object = (JSONObject) value;
            java.util.Iterator<String> keys = object.keys();
            while (keys.hasNext()) collectReferencedUploadFiles(object.opt(keys.next()), uploadRoot, retainedPaths);
            return;
        }
        if (value instanceof JSONArray) {
            JSONArray array = (JSONArray) value;
            for (int index = 0; index < array.length(); index++) collectReferencedUploadFiles(array.opt(index), uploadRoot, retainedPaths);
            return;
        }
        if (!(value instanceof String)) return;
        Uri uri;
        try { uri = Uri.parse((String) value); }
        catch (Exception ignored) { return; }
        if (!"file".equals(uri.getScheme()) || uri.getPath() == null) return;
        File referenced = new File(uri.getPath()).getCanonicalFile();
        String rootPath = uploadRoot.getPath();
        if (referenced.getPath().startsWith(rootPath + File.separator)) retainedPaths.add(referenced.getPath());
    }

    @ReactMethod
    public void getSavedPlaylist(Promise promise) {
        try {
            String raw = reactContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                    .getString(PLAYLIST_KEY, "[]");
            org.json.JSONArray saved = new org.json.JSONArray(raw);
            WritableArray result = Arguments.createArray();
            for (int index = 0; index < saved.length(); index++) {
                org.json.JSONObject entry = saved.getJSONObject(index);
                String uri = entry.optString("uri");
                Uri parsed = Uri.parse(uri);
                if (("content".equals(parsed.getScheme())
                        || ("file".equals(parsed.getScheme()) && new File(parsed.getPath()).exists()))) {
                    WritableMap item = Arguments.createMap();
                    item.putString("uri", uri);
                    item.putString("name", entry.optString("name", "PDF document"));
                    String type = entry.optString("type", "");
                    if (type.isEmpty()) {
                        String lowerName = item.getString("name").toLowerCase(java.util.Locale.ROOT);
                        type = lowerName.endsWith(".pdf") ? "pdf"
                                : (lowerName.endsWith(".mp4") || lowerName.endsWith(".m4v") || lowerName.endsWith(".webm")
                                || lowerName.endsWith(".3gp") || lowerName.endsWith(".mkv") || lowerName.endsWith(".avi")
                                || lowerName.endsWith(".mov") || lowerName.endsWith(".mpeg") || lowerName.endsWith(".ts")) ? "video" : "image";
                    }
                    item.putString("type", type);
                    result.pushMap(item);
                }
            }
            promise.resolve(result);
        } catch (Exception error) {
            promise.reject("LIBRARY_ERROR", error.getMessage(), error);
        }
    }

    @ReactMethod
    public void clearLibrary(Promise promise) {
        try {
            File directory = getUploadDirectory();
            File[] files = directory.listFiles();
            if (files != null) for (File file : files) if (!file.delete()) throw new IOException("Could not delete " + file.getName());
            reactContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                    .edit().remove(PLAYLIST_KEY).apply();
            promise.resolve(null);
        } catch (Exception error) {
            promise.reject("CLEAR_ERROR", error.getMessage(), error);
        }
    }

    private File getUploadDirectory() throws IOException {
        File directory = new File(reactContext.getFilesDir(), "cms-uploads");
        if (!directory.exists() && !directory.mkdirs()) throw new IOException("Could not create PDF library");
        return directory;
    }

    private void copy(InputStream input, FileOutputStream output) throws IOException {
        try (InputStream source = input; FileOutputStream target = output) {
            byte[] buffer = new byte[8192];
            int length;
            while ((length = source.read(buffer)) != -1) target.write(buffer, 0, length);
        }
    }

    // Required by React Native's EventEmitter contract.
    @ReactMethod public void addListener(String eventName) { }
    @ReactMethod public void removeListeners(double count) { }

    @ReactMethod
    public void reloadApp() {
        // Launch the package's real launcher entry point and replace the task.
        // Reusing the current Activity intent and then finishing that Activity
        // could leave some TV launchers with no resumed root Activity.
        new android.os.Handler(android.os.Looper.getMainLooper()).postDelayed(() -> {
            try {
                android.content.Context appContext = reactContext.getApplicationContext();
                android.content.Intent launchIntent = appContext.getPackageManager()
                        .getLaunchIntentForPackage(appContext.getPackageName());
                if (launchIntent == null) {
                    launchIntent = new android.content.Intent(appContext, MainActivity.class);
                    launchIntent.setAction(android.content.Intent.ACTION_MAIN);
                    launchIntent.addCategory(android.content.Intent.CATEGORY_LAUNCHER);
                    launchIntent.addCategory(android.content.Intent.CATEGORY_LEANBACK_LAUNCHER);
                }
                launchIntent.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK
                        | android.content.Intent.FLAG_ACTIVITY_CLEAR_TASK);
                appContext.startActivity(launchIntent);
            } catch (Exception ignored) { }
        }, 500);
    }

    @Override
    public void invalidate() {
        if (screenPreviewCapture != null) screenPreviewCapture.stop();
        screenPreviewSessionId = null;
        CmsHttpServer.clearActivePreview();
        super.invalidate();
    }
}
