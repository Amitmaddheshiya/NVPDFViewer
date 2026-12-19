package com.nextview.pdfviewer;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.media.projection.MediaProjection;
import android.os.Build;
import android.os.IBinder;
import android.util.DisplayMetrics;
import android.view.WindowManager;

import androidx.annotation.Nullable;

import org.json.JSONArray;
import org.json.JSONObject;
import org.webrtc.DefaultVideoDecoderFactory;
import org.webrtc.DefaultVideoEncoderFactory;
import org.webrtc.EglBase;
import org.webrtc.MediaConstraints;
import org.webrtc.PeerConnection;
import org.webrtc.PeerConnectionFactory;
import org.webrtc.RtpParameters;
import org.webrtc.RtpSender;
import org.webrtc.ScreenCapturerAndroid;
import org.webrtc.SessionDescription;
import org.webrtc.SdpObserver;
import org.webrtc.SurfaceTextureHelper;
import org.webrtc.VideoSource;
import org.webrtc.VideoTrack;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

/** Foreground MediaProjection + WebRTC sender for Android phones. */
public final class MobileScreenShareService extends Service {
    static final String ACTION_START = "com.nextview.pdfviewer.MOBILE_SHARE_START";
    static final String ACTION_STOP = "com.nextview.pdfviewer.MOBILE_SHARE_STOP";
    static final String ACTION_CANCEL_SETUP = "com.nextview.pdfviewer.MOBILE_SHARE_CANCEL_SETUP";
    static final String ACTION_START_TV_PREVIEW = "com.nextview.pdfviewer.TV_LIVE_PREVIEW_START";
    static final String EXTRA_HOST = "bootstrapHost";
    static final String EXTRA_PORT = "bootstrapPort";
    static final String EXTRA_CODE = "bootstrapCode";
    static final String EXTRA_SESSION_ID = "livePreviewSessionId";
    static final String EXTRA_RESULT_CODE = "projectionResultCode";
    static final String EXTRA_RESULT_DATA = "projectionResultData";
    private static final String CHANNEL_ID = "nv_phone_screen_share";
    private static final int NOTIFICATION_ID = 8461;
    private static final Object WEBRTC_INIT_LOCK = new Object();
    private static boolean webRtcInitialized;

    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private final AtomicBoolean stopped = new AtomicBoolean(false);
    private final List<TargetPeer> peers = Collections.synchronizedList(new ArrayList<>());
    private ScheduledExecutorService heartbeat;
    private EglBase eglBase;
    private PeerConnectionFactory factory;
    private VideoSource videoSource;
    private VideoTrack videoTrack;
    private ScreenCapturerAndroid capturer;
    private SurfaceTextureHelper textureHelper;
    private String status = "Starting phone screen share";
    private boolean tvPreviewMode;

    private static final class TargetPeer {
        final String host, token, streamId;
        final int port;
        volatile PeerConnection peer;
        TargetPeer(String host, int port, String token, String streamId, PeerConnection peer) {
            this.host = host; this.port = port; this.token = token; this.streamId = streamId; this.peer = peer;
        }
    }

    @Override public void onCreate() { super.onCreate(); createChannel(); }

    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent != null && ACTION_CANCEL_SETUP.equals(intent.getAction())) {
            String host = intent.getStringExtra(EXTRA_HOST); int port = intent.getIntExtra(EXTRA_PORT, 8081);
            String code = intent.getStringExtra(EXTRA_CODE);
            worker.execute(() -> cancelPreparedTargets(host, port, code));
            return START_NOT_STICKY;
        }
        if (intent != null && ACTION_STOP.equals(intent.getAction())) {
            stopShare(tvPreviewMode ? "TV live preview stopped" : "Phone screen sharing stopped");
            return START_NOT_STICKY;
        }
        if (intent != null && ACTION_START_TV_PREVIEW.equals(intent.getAction())) {
            startForegroundCompat();
            if (factory != null || stopped.get()) return START_NOT_STICKY;
            tvPreviewMode = true;
            int resultCode = intent.getIntExtra(EXTRA_RESULT_CODE, 0);
            Intent projectionData = intent.getParcelableExtra(EXTRA_RESULT_DATA);
            String sessionId = intent.getStringExtra(EXTRA_SESSION_ID);
            worker.execute(() -> startTvPreview(sessionId, resultCode, projectionData));
            return START_NOT_STICKY;
        }
        if (intent == null || !ACTION_START.equals(intent.getAction())) { stopSelf(); return START_NOT_STICKY; }
        startForegroundCompat();
        if (factory != null || stopped.get()) return START_NOT_STICKY;
        int resultCode = intent.getIntExtra(EXTRA_RESULT_CODE, 0);
        Intent projectionData = intent.getParcelableExtra(EXTRA_RESULT_DATA);
        String host = intent.getStringExtra(EXTRA_HOST);
        int port = intent.getIntExtra(EXTRA_PORT, 8081);
        String code = intent.getStringExtra(EXTRA_CODE);
        worker.execute(() -> startShare(host, port, code, resultCode, projectionData));
        return START_NOT_STICKY;
    }

    private void cancelPreparedTargets(String host, int port, String code) {
        try {
            JSONObject config = httpJson("GET", url(host, port, "/api/screen-share/mobile-config?code=" + URLEncoder.encode(code, "UTF-8")), null, null);
            JSONArray targets = config.optJSONArray("targets");
            if (targets == null) return;
            for (int index = 0; index < targets.length(); index++) {
                JSONObject target = targets.optJSONObject(index); if (target == null) continue;
                JSONObject body = new JSONObject(); body.put("streamId", target.optString("streamId"));
                httpJson("POST", url(target.optString("address"), target.optInt("port", 8081), "/api/screen-share/stop"), target.optString("token"), body);
            }
        } catch (Exception ignored) { }
        finally { stopped.set(true); stopSelf(); }
    }

    private void startShare(String bootstrapHost, int bootstrapPort, String code, int resultCode, Intent projectionData) {
        try {
            if (bootstrapHost == null || !bootstrapHost.matches("[A-Za-z0-9:.%_-]{2,80}")
                    || code == null || !code.matches("[A-Fa-f0-9]{32}") || projectionData == null) {
                throw new IllegalArgumentException("The phone screen-share setup is invalid or expired.");
            }
            JSONObject config = httpJson("GET", url(bootstrapHost, bootstrapPort, "/api/screen-share/mobile-config?code=" + URLEncoder.encode(code, "UTF-8")), null, null);
            JSONArray targets = config.optJSONArray("targets");
            if (targets == null || targets.length() == 0 || targets.length() > 50) throw new IllegalStateException("No selected TVs were found in the setup.");

            initializeWebRtc();
            capturer = new ScreenCapturerAndroid(projectionData, new MediaProjection.Callback() {
                @Override public void onStop() { stopShare("Android stopped screen capture"); }
            });
            videoSource = factory.createVideoSource(true);
            textureHelper = SurfaceTextureHelper.create("NVPhoneScreenCapture", eglBase.getEglBaseContext());
            capturer.initialize(textureHelper, getApplicationContext(), videoSource.getCapturerObserver());
            DisplayMetrics metrics = new DisplayMetrics();
            WindowManager windowManager = (WindowManager) getSystemService(WINDOW_SERVICE);
            if (windowManager != null) windowManager.getDefaultDisplay().getRealMetrics(metrics);
            int width = Math.max(2, Math.min(1920, metrics.widthPixels) & ~1);
            int height = Math.max(2, Math.min(1080, metrics.heightPixels) & ~1);
            capturer.startCapture(width, height, 20);
            videoTrack = factory.createVideoTrack("nv-phone-screen", videoSource);
            videoTrack.setEnabled(true);

            int connected = 0;
            for (int index = 0; index < targets.length() && !stopped.get(); index++) {
                JSONObject target = targets.optJSONObject(index);
                if (target == null) continue;
                try { connectTarget(target); connected++; }
                catch (Exception error) { setStatus("Connected to " + connected + " of " + targets.length() + " TVs. " + safeMessage(error)); }
            }
            if (stopped.get()) return;
            if (connected == 0) throw new IllegalStateException("Could not connect to any selected TV. Keep the phone and TVs on the same network.");
            setStatus("Sharing phone screen with " + connected + " TV" + (connected == 1 ? "" : "s"));
            startHeartbeat();
        } catch (Exception error) {
            stopShare("Phone screen share failed: " + safeMessage(error));
        }
    }

    private void startTvPreview(String sessionId, int resultCode, Intent projectionData) {
        try {
            if (sessionId == null || !sessionId.matches("[A-Za-z0-9_-]{12,80}") || projectionData == null) throw new IllegalArgumentException("Live preview setup expired. Start it again from the CMS.");
            initializeWebRtc();
            capturer = new ScreenCapturerAndroid(projectionData, new MediaProjection.Callback() {
                @Override public void onStop() { stopShare("Android stopped TV screen capture"); }
            });
            videoSource = factory.createVideoSource(true);
            textureHelper = SurfaceTextureHelper.create("NVTVLiveCapture", eglBase.getEglBaseContext());
            capturer.initialize(textureHelper, getApplicationContext(), videoSource.getCapturerObserver());
            DisplayMetrics metrics = new DisplayMetrics();
            WindowManager windowManager = (WindowManager) getSystemService(WINDOW_SERVICE);
            if (windowManager != null) windowManager.getDefaultDisplay().getRealMetrics(metrics);
            int width = Math.max(2, Math.min(1920, metrics.widthPixels) & ~1);
            int height = Math.max(2, Math.min(1080, metrics.heightPixels) & ~1);
            capturer.startCapture(width, height, 24);
            videoTrack = factory.createVideoTrack("nv-tv-live-preview", videoSource);
            videoTrack.setEnabled(true);
            PeerConnection.RTCConfiguration rtc = new PeerConnection.RTCConfiguration(new ArrayList<>());
            rtc.bundlePolicy = PeerConnection.BundlePolicy.MAXBUNDLE;
            PeerConnection peer = factory.createPeerConnection(rtc, createPeerObserver());
            if (peer == null) throw new IllegalStateException("Could not create the TV preview connection.");
            RtpSender sender = peer.addTrack(videoTrack, Collections.singletonList("nv-tv-preview-stream"));
            tuneVideo(sender);
            TargetPeer target = new TargetPeer("127.0.0.1", 8081, sessionId, sessionId, peer);
            peers.add(target);
            JSONObject offerResult = awaitLiveOffer(sessionId);
            setRemoteDescription(peer, new SessionDescription(SessionDescription.Type.OFFER, offerResult.getString("sdp")));
            SessionDescription answer = createAnswer(peer);
            setLocalDescription(peer, answer);
            awaitIceGathering(peer);
            JSONObject body = new JSONObject(); body.put("sessionId", sessionId); body.put("sdp", peer.getLocalDescription().description);
            httpJson("POST", url("127.0.0.1", 8081, "/api/live-preview/answer"), sessionId, body);
            setStatus("Live TV preview is streaming to CMS");
            startHeartbeat();
        } catch (Exception error) {
            stopShare("TV live preview failed: " + safeMessage(error));
        }
    }

    private JSONObject awaitLiveOffer(String sessionId) throws Exception {
        long deadline = System.currentTimeMillis() + 60_000;
        while (!stopped.get() && System.currentTimeMillis() < deadline) {
            JSONObject result = httpJson("GET", url("127.0.0.1", 8081, "/api/live-preview/offer?sessionId=" + URLEncoder.encode(sessionId, "UTF-8")), sessionId, null);
            if (result.optBoolean("ready") && !result.optString("sdp", "").isEmpty()) return result;
            Thread.sleep(200);
        }
        throw new IllegalStateException("CMS did not create the live video connection.");
    }

    private SessionDescription createAnswer(PeerConnection peer) throws Exception {
        final CountDownLatch latch = new CountDownLatch(1);
        final SessionDescription[] value = new SessionDescription[1]; final Exception[] failure = new Exception[1];
        peer.createAnswer(new SdpObserver() {
            @Override public void onCreateSuccess(SessionDescription sdp) { value[0] = sdp; latch.countDown(); }
            @Override public void onSetSuccess() { }
            @Override public void onCreateFailure(String error) { failure[0] = new IllegalStateException(error); latch.countDown(); }
            @Override public void onSetFailure(String error) { }
        }, new MediaConstraints());
        await(latch, 10, "WebRTC could not create the TV preview answer.");
        if (failure[0] != null) throw failure[0];
        return value[0];
    }

    private void initializeWebRtc() {
        synchronized (WEBRTC_INIT_LOCK) {
            if (!webRtcInitialized) {
                PeerConnectionFactory.initialize(PeerConnectionFactory.InitializationOptions.builder(getApplicationContext()).createInitializationOptions());
                webRtcInitialized = true;
            }
        }
        eglBase = EglBase.create();
        factory = PeerConnectionFactory.builder()
                .setVideoEncoderFactory(new DefaultVideoEncoderFactory(eglBase.getEglBaseContext(), true, true))
                .setVideoDecoderFactory(new DefaultVideoDecoderFactory(eglBase.getEglBaseContext()))
                .createPeerConnectionFactory();
    }

    private void connectTarget(JSONObject target) throws Exception {
        String host = target.optString("address", "");
        int port = target.optInt("port", 8081);
        String token = target.optString("token", "");
        String streamId = target.optString("streamId", "");
        if (!host.matches("[A-Za-z0-9:.%_-]{2,80}") || port < 1 || port > 65535
                || !token.matches("[A-Fa-f0-9-]{16,80}") || !streamId.matches("[A-Za-z0-9_-]{12,80}")) {
            throw new IllegalArgumentException("A selected TV has invalid connection details.");
        }
        TargetPeer targetPeer = new TargetPeer(host, port, token, streamId, null);
        boolean connected = false;
        boolean registered = false;
        try {
            JSONObject start = new JSONObject(); start.put("streamId", streamId);
            httpJson("POST", url(host, port, "/api/screen-share/start"), token, start);
            peers.add(targetPeer); registered = true;
            startHeartbeat();
            JSONObject command = new JSONObject(); command.put("type", "screenShareStart");
            JSONObject payload = new JSONObject(); payload.put("streamId", streamId); command.put("payload", payload);
            httpJson("POST", url(host, port, "/api/command"), token, command);

            PeerConnection.RTCConfiguration rtc = new PeerConnection.RTCConfiguration(new ArrayList<>());
            rtc.bundlePolicy = PeerConnection.BundlePolicy.MAXBUNDLE;
            PeerConnection peer = factory.createPeerConnection(rtc, createPeerObserver());
            if (peer == null) throw new IllegalStateException("WebRTC could not create a connection to a TV.");
            targetPeer.peer = peer;
            RtpSender sender = peer.addTrack(videoTrack, Collections.singletonList("nv-phone-screen-stream"));
            tuneVideo(sender);
            SessionDescription offer = createOffer(peer);
            setLocalDescription(peer, offer);
            awaitIceGathering(peer);
            JSONObject offerBody = new JSONObject(); offerBody.put("streamId", streamId); offerBody.put("sdp", peer.getLocalDescription().description);
            httpJson("POST", url(host, port, "/api/screen-share/offer"), token, offerBody);
            String answer = awaitAnswer(host, port, token, streamId);
            setRemoteDescription(peer, new SessionDescription(SessionDescription.Type.ANSWER, answer));
            connected = true;
        } finally {
            if (!connected) {
                if (registered) peers.remove(targetPeer);
                try { if (targetPeer.peer != null) targetPeer.peer.close(); } catch (Exception ignored) { }
                try {
                    JSONObject body = new JSONObject(); body.put("streamId", streamId);
                    httpJson("POST", url(host, port, "/api/screen-share/stop"), token, body);
                } catch (Exception ignored) { }
            }
        }
    }

    private void tuneVideo(RtpSender sender) {
        if (sender == null) return;
        try {
            RtpParameters parameters = sender.getParameters();
            if (parameters.encodings != null && !parameters.encodings.isEmpty()) {
                parameters.encodings.get(0).maxBitrateBps = 4_000_000;
                parameters.encodings.get(0).maxFramerate = 20;
                sender.setParameters(parameters);
            }
        } catch (Exception ignored) { }
    }

    private PeerConnection.Observer createPeerObserver() {
        return (PeerConnection.Observer) Proxy.newProxyInstance(PeerConnection.Observer.class.getClassLoader(),
                new Class<?>[]{PeerConnection.Observer.class}, (proxy, method, args) -> {
                    if ("hashCode".equals(method.getName())) return System.identityHashCode(proxy);
                    if ("equals".equals(method.getName())) return args != null && args.length == 1 && proxy == args[0];
                    if ("toString".equals(method.getName())) return "NVPhoneScreenSharePeerObserver";
                    if (("onIceConnectionChange".equals(method.getName()) || "onConnectionChange".equals(method.getName()))
                            && args != null && args.length > 0 && "FAILED".equals(String.valueOf(args[0]))) {
                        worker.execute(() -> stopShare("A TV WebRTC connection failed"));
                    }
                    return null;
                });
    }

    private SessionDescription createOffer(PeerConnection peer) throws Exception {
        final CountDownLatch latch = new CountDownLatch(1);
        final SessionDescription[] value = new SessionDescription[1]; final Exception[] failure = new Exception[1];
        peer.createOffer(new SdpObserver() {
            @Override public void onCreateSuccess(SessionDescription sdp) { value[0] = sdp; latch.countDown(); }
            @Override public void onSetSuccess() { }
            @Override public void onCreateFailure(String error) { failure[0] = new IllegalStateException(error); latch.countDown(); }
            @Override public void onSetFailure(String error) { }
        }, new MediaConstraints());
        await(latch, 10, "WebRTC could not create a screen-share offer.");
        if (failure[0] != null) throw failure[0];
        return value[0];
    }

    private void setLocalDescription(PeerConnection peer, SessionDescription sdp) throws Exception { setDescription(peer, sdp, true); }
    private void setRemoteDescription(PeerConnection peer, SessionDescription sdp) throws Exception { setDescription(peer, sdp, false); }
    private void setDescription(PeerConnection peer, SessionDescription sdp, boolean local) throws Exception {
        CountDownLatch latch = new CountDownLatch(1); Exception[] failure = new Exception[1];
        SdpObserver observer = new SdpObserver() {
            @Override public void onCreateSuccess(SessionDescription ignored) { }
            @Override public void onSetSuccess() { latch.countDown(); }
            @Override public void onCreateFailure(String error) { }
            @Override public void onSetFailure(String error) { failure[0] = new IllegalStateException(error); latch.countDown(); }
        };
        if (local) peer.setLocalDescription(observer, sdp); else peer.setRemoteDescription(observer, sdp);
        await(latch, 10, "WebRTC could not configure the TV connection.");
        if (failure[0] != null) throw failure[0];
    }

    private void awaitIceGathering(PeerConnection peer) throws Exception {
        long deadline = System.currentTimeMillis() + 8_000;
        while (!stopped.get() && peer.iceGatheringState() != PeerConnection.IceGatheringState.COMPLETE && System.currentTimeMillis() < deadline) Thread.sleep(50);
        if (stopped.get()) throw new IllegalStateException("Screen sharing stopped.");
    }

    private String awaitAnswer(String host, int port, String token, String streamId) throws Exception {
        long deadline = System.currentTimeMillis() + 25_000;
        String path = "/api/screen-share/answer?streamId=" + URLEncoder.encode(streamId, "UTF-8") + "&version=1";
        while (!stopped.get() && System.currentTimeMillis() < deadline) {
            JSONObject result = httpJson("GET", url(host, port, path), token, null);
            if (result.optBoolean("ready") && result.optInt("version") == 1 && !result.optString("sdp", "").isEmpty()) return result.optString("sdp");
            Thread.sleep(200);
        }
        throw new IllegalStateException("A TV did not answer the screen-share connection.");
    }

    private void startHeartbeat() {
        if (heartbeat != null && !heartbeat.isShutdown()) return;
        heartbeat = Executors.newSingleThreadScheduledExecutor();
        heartbeat.scheduleAtFixedRate(() -> {
            if (stopped.get()) return;
            synchronized (peers) {
                for (TargetPeer target : peers) try {
                    JSONObject body = new JSONObject();
                    if (tvPreviewMode) {
                        body.put("sessionId", target.streamId);
                        JSONObject liveState = httpJson("POST", url(target.host, target.port, "/api/live-preview/heartbeat"), target.token, body);
                        if (videoTrack != null) videoTrack.setEnabled(!liveState.optBoolean("paused", false));
                    } else {
                        body.put("streamId", target.streamId);
                        httpJson("POST", url(target.host, target.port, "/api/screen-share/heartbeat"), target.token, body);
                    }
                } catch (Exception error) {
                    stopShare("Screen-share connection to a TV was lost");
                    return;
                }
            }
        }, 0, tvPreviewMode ? 1 : 4, TimeUnit.SECONDS);
    }

    private JSONObject httpJson(String method, String targetUrl, String token, JSONObject body) throws Exception {
        HttpURLConnection connection = (HttpURLConnection) new URL(targetUrl).openConnection();
        connection.setRequestMethod(method); connection.setConnectTimeout(5000); connection.setReadTimeout(7000);
        connection.setUseCaches(false);
        if (token != null) connection.setRequestProperty("X-CMS-TOKEN", token);
        if (body != null) {
            connection.setDoOutput(true); connection.setRequestProperty("Content-Type", "application/json; charset=utf-8");
            byte[] bytes = body.toString().getBytes(StandardCharsets.UTF_8);
            try (OutputStream output = connection.getOutputStream()) { output.write(bytes); }
        }
        int status = connection.getResponseCode();
        InputStream input = status >= 200 && status < 300 ? connection.getInputStream() : connection.getErrorStream();
        StringBuilder text = new StringBuilder();
        if (input != null) try (BufferedReader reader = new BufferedReader(new InputStreamReader(input, StandardCharsets.UTF_8))) {
            String line; while ((line = reader.readLine()) != null) text.append(line);
        }
        connection.disconnect();
        if (status < 200 || status >= 300) {
            JSONObject error = new JSONObject(text.length() == 0 ? "{}" : text.toString());
            throw new IllegalStateException(error.optString("error", "TV request failed (" + status + ")."));
        }
        return new JSONObject(text.length() == 0 ? "{}" : text.toString());
    }

    private static String url(String host, int port, String path) {
        host = host.replace("%", "%25");
        String safeHost = host.contains(":") && !host.startsWith("[") ? "[" + host + "]" : host;
        return "http://" + safeHost + ":" + port + path;
    }

    private static void await(CountDownLatch latch, int seconds, String message) throws Exception {
        if (!latch.await(seconds, TimeUnit.SECONDS)) throw new IllegalStateException(message);
    }

    private void stopShare(String reason) {
        if (!stopped.compareAndSet(false, true)) return;
        status = reason; updateNotification();
        if (heartbeat != null) heartbeat.shutdownNow();
        synchronized (peers) {
            for (TargetPeer target : peers) {
                if (target.peer != null) try { target.peer.close(); } catch (Exception ignored) { }
            }
        }
        try { if (capturer != null) capturer.stopCapture(); } catch (Exception ignored) { }
        try { if (capturer != null) capturer.dispose(); } catch (Exception ignored) { }
        try { if (videoTrack != null) videoTrack.dispose(); } catch (Exception ignored) { }
        try { if (videoSource != null) videoSource.dispose(); } catch (Exception ignored) { }
        try { if (textureHelper != null) textureHelper.dispose(); } catch (Exception ignored) { }
        try { if (factory != null) factory.dispose(); } catch (Exception ignored) { }
        try { if (eglBase != null) eglBase.release(); } catch (Exception ignored) { }
        worker.execute(() -> {
            synchronized (peers) {
                for (TargetPeer target : peers) try {
                    JSONObject body = new JSONObject();
                    if (tvPreviewMode) {
                        body.put("sessionId", target.streamId);
                        httpJson("POST", url(target.host, target.port, "/api/live-preview/stop"), target.token, body);
                    } else {
                        body.put("streamId", target.streamId);
                        httpJson("POST", url(target.host, target.port, "/api/screen-share/stop"), target.token, body);
                    }
                } catch (Exception ignored) { }
                peers.clear();
            }
            stopForeground(true); stopSelf();
        });
    }

    private void setStatus(String value) { status = value; updateNotification(); }
    private void createChannel() {
        if (Build.VERSION.SDK_INT < 26) return;
        NotificationManager manager = getSystemService(NotificationManager.class);
        if (manager != null) manager.createNotificationChannel(new NotificationChannel(CHANNEL_ID, "Phone screen sharing", NotificationManager.IMPORTANCE_LOW));
    }

    private void startForegroundCompat() {
        Notification notification = buildNotification();
        if (Build.VERSION.SDK_INT >= 29) startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION);
        else startForeground(NOTIFICATION_ID, notification);
    }

    private Notification buildNotification() {
        Intent stop = new Intent(this, MobileScreenShareService.class).setAction(ACTION_STOP);
        PendingIntent stopPending = PendingIntent.getService(this, 0, stop, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        Notification.Builder builder = Build.VERSION.SDK_INT >= 26 ? new Notification.Builder(this, CHANNEL_ID) : new Notification.Builder(this);
        return builder.setSmallIcon(com.nextview.pdfviewer.R.mipmap.ic_launcher)
                .setContentTitle(tvPreviewMode ? "NVPDF TV live preview" : "NVPDF phone screen share").setContentText(status)
                .setOngoing(!stopped.get()).addAction(new Notification.Action.Builder(android.R.drawable.ic_media_pause, "Stop", stopPending).build()).build();
    }

    private void updateNotification() {
        NotificationManager manager = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        if (manager != null) manager.notify(NOTIFICATION_ID, buildNotification());
    }

    private static String safeMessage(Exception error) {
        String message = error.getMessage(); return message == null || message.trim().isEmpty() ? error.getClass().getSimpleName() : message;
    }

    @Nullable @Override public IBinder onBind(Intent intent) { return null; }
    @Override public void onDestroy() {
        if (!stopped.get()) stopShare("Phone screen sharing ended");
        worker.shutdownNow(); super.onDestroy();
    }
}
