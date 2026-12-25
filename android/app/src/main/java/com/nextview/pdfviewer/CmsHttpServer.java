package com.nextview.pdfviewer;

import android.net.Uri;
import android.content.Context;
import android.graphics.Bitmap;
import android.os.Build;
import android.os.Environment;
import android.os.StatFs;

import org.json.JSONObject;
import org.json.JSONArray;
import fi.iki.elonen.NanoHTTPD;

import java.io.File;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.Arrays;
import java.util.Comparator;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import com.google.zxing.BarcodeFormat;
import com.google.zxing.MultiFormatWriter;
import com.google.zxing.common.BitMatrix;

class CmsHttpServer extends NanoHTTPD {
    private static final long STALE_UPLOAD_WORKSPACE_AGE_MS = 24L * 60 * 60 * 1000;
    private static final long ADS_UPLOAD_CHUNK_BYTES = 5L * 1024 * 1024;
    private static final long MAX_ADS_UPLOAD_BYTES = 4L * 1024 * 1024 * 1024;
    private static final Object SCREEN_SHARE_LOCK = new Object();
    private static final long SCREEN_SHARE_IDLE_TIMEOUT_MS = 15_000L;
    private static volatile String activeScreenShareId;
    private static volatile long screenShareActivityAt;
    private static volatile long screenShareOfferVersion;
    private static volatile String screenShareOfferSdp;
    private static volatile String screenShareAnswerSdp;
    private static volatile String activePreviewSessionId;
    private static volatile long previewActivityAt;
    private static volatile byte[] previewJpeg;
    private static volatile String livePreviewSessionId;
    private static volatile long livePreviewActivityAt;
    private static volatile long livePreviewBrowserAt;
    private static volatile String livePreviewOfferSdp;
    private static volatile String livePreviewAnswerSdp;
    private static volatile boolean livePreviewPaused;
    private static final Map<String, MobileShareBootstrap> MOBILE_SHARE_BOOTSTRAPS = new ConcurrentHashMap<>();

    private static final class MobileShareBootstrap {
        final JSONObject config;
        final long expiresAt;
        MobileShareBootstrap(JSONObject config, long expiresAt) { this.config = config; this.expiresAt = expiresAt; }
    }

    interface CommandListener { void onCommand(JSONObject command); }
    interface AuthHandler {
        String createSession(String password);
        boolean isSessionValid(String token);
        void revokeSession(String token);
    }
    interface DeviceProvider { JSONObject snapshot(); }
    interface CmsCertificateProvider { byte[] getCertificate() throws Exception; }

    private final File uploadDirectory;
    private final Context context;
    private volatile byte[] cmsCaCertificate;
    private final boolean secureOrigin;
    private volatile AuthHandler authHandler;
    private volatile DeviceProvider deviceProvider;
    private volatile CmsCertificateProvider cmsCertificateProvider;
    private volatile CommandListener commandListener;
    private final Map<String, PendingCommand> pendingCommands = new ConcurrentHashMap<>();
    private volatile String stateJson = "{\"viewerOpen\":false}";

    CmsHttpServer(Context context, int port, File uploadDirectory, AuthHandler authHandler,
                  CommandListener commandListener, DeviceProvider deviceProvider, byte[] cmsCaCertificate,
                  boolean secureOrigin) {
        super(port);
        this.context = context;
        this.uploadDirectory = uploadDirectory;
        this.authHandler = authHandler;
        this.commandListener = commandListener;
        this.deviceProvider = deviceProvider;
        this.cmsCaCertificate = cmsCaCertificate;
        this.secureOrigin = secureOrigin;
    }

    void setCommandListener(CommandListener commandListener) {
        this.commandListener = commandListener;
    }

    void setAuthHandler(AuthHandler authHandler) {
        this.authHandler = authHandler;
    }

    void setDeviceProvider(DeviceProvider deviceProvider) {
        this.deviceProvider = deviceProvider;
    }

    void setCmsCaCertificate(byte[] cmsCaCertificate) {
        this.cmsCaCertificate = cmsCaCertificate;
    }

    void setCmsCertificateProvider(CmsCertificateProvider provider) {
        this.cmsCertificateProvider = provider;
    }

    void setState(Map<String, Object> state) {
        stateJson = new JSONObject(state).toString();
    }

    static JSONObject screenShareStateSnapshot() {
        JSONObject result = new JSONObject();
        synchronized (SCREEN_SHARE_LOCK) {
            expireScreenShareLocked();
            try {
                result.put("active", activeScreenShareId != null);
                result.put("sessionId", activeScreenShareId == null ? "" : activeScreenShareId);
            } catch (Exception ignored) { }
        }
        return result;
    }

    static JSONObject screenShareOfferSnapshot(String sessionId, long knownVersion) {
        JSONObject result = new JSONObject();
        synchronized (SCREEN_SHARE_LOCK) {
            expireScreenShareLocked();
            try {
                boolean ready = activeScreenShareId != null && activeScreenShareId.equals(sessionId)
                        && screenShareOfferSdp != null && screenShareOfferVersion > knownVersion;
                result.put("ready", ready);
                if (ready) {
                    result.put("sessionId", activeScreenShareId);
                    result.put("version", screenShareOfferVersion);
                    result.put("sdp", screenShareOfferSdp);
                }
            } catch (Exception ignored) { }
        }
        return result;
    }

    static boolean submitScreenShareAnswer(String sessionId, long offerVersion, String sdp) {
        if (sdp == null || sdp.isEmpty() || sdp.length() > 256_000) return false;
        synchronized (SCREEN_SHARE_LOCK) {
            expireScreenShareLocked();
            if (activeScreenShareId == null || !activeScreenShareId.equals(sessionId)
                    || screenShareOfferVersion != offerVersion || screenShareOfferSdp == null) return false;
            screenShareAnswerSdp = sdp;
            screenShareActivityAt = System.currentTimeMillis();
            return true;
        }
    }

    private static void expireScreenShareLocked() {
        if (activeScreenShareId != null && System.currentTimeMillis() - screenShareActivityAt > 15_000L) {
            clearScreenShareLocked();
        }
    }

    private static void clearScreenShareLocked() {
        activeScreenShareId = null;
        screenShareActivityAt = 0;
        screenShareOfferVersion = 0;
        screenShareOfferSdp = null;
        screenShareAnswerSdp = null;
    }

    @Override
    public Response serve(IHTTPSession session) {
        try {
            String uri = session.getUri();
            if (uri == null) uri = "";
            if (Method.OPTIONS.equals(session.getMethod())) return cors(newFixedLengthResponse(Response.Status.OK, "text/plain", ""));
            if ("".equals(uri) || "/".equals(uri) || "/index.html".equalsIgnoreCase(uri)
                    || (secureOrigin && Method.GET.equals(session.getMethod()) && !uri.startsWith("/api/"))) {
                return cors(asset("cms.html", "text/html; charset=utf-8"));
            }
            if ("/api/qr.png".equals(uri)) return cors(qrCode(session));
            if ("/api/cms-ca.crt".equals(uri) && Method.GET.equals(session.getMethod())) return cors(cmsCaCertificate());
            if ("/api/login".equals(uri) && Method.POST.equals(session.getMethod())) return cors(login(session));
            if ("/api/logout".equals(uri) && Method.POST.equals(session.getMethod())) return cors(logout(session));
            if ("/api/screen-share/start".equals(uri) && Method.POST.equals(session.getMethod())) return cors(startScreenShare(session));
            if ("/api/screen-share/offer".equals(uri) && Method.POST.equals(session.getMethod())) return cors(receiveScreenShareOffer(session));
            if ("/api/screen-share/answer".equals(uri) && Method.GET.equals(session.getMethod())) return cors(getScreenShareAnswer(session));
            if ("/api/screen-share/heartbeat".equals(uri) && Method.POST.equals(session.getMethod())) return cors(screenShareHeartbeat(session));
            if ("/api/screen-share/stop".equals(uri) && Method.POST.equals(session.getMethod())) return cors(stopScreenShare(session));
            if ("/api/screen-share/mobile-config".equals(uri) && Method.POST.equals(session.getMethod())) return cors(saveMobileShareConfig(session));
            if ("/api/screen-share/mobile-config".equals(uri) && Method.GET.equals(session.getMethod())) return cors(getMobileShareConfig(session));
            if ("/api/screen-share/mobile-config".equals(uri) && Method.DELETE.equals(session.getMethod())) return cors(deleteMobileShareConfig(session));
            if ("/api/preview/frame".equals(uri) && Method.GET.equals(session.getMethod())) return cors(previewFrame(session));
            if ("/api/live-preview/offer".equals(uri) && Method.POST.equals(session.getMethod())) return cors(saveLivePreviewOffer(session));
            if ("/api/live-preview/offer".equals(uri) && Method.GET.equals(session.getMethod())) return cors(getLivePreviewOffer(session));
            if ("/api/live-preview/answer".equals(uri) && Method.POST.equals(session.getMethod())) return cors(saveLivePreviewAnswer(session));
            if ("/api/live-preview/answer".equals(uri) && Method.GET.equals(session.getMethod())) return cors(getLivePreviewAnswer(session));
            if ("/api/live-preview/heartbeat".equals(uri) && Method.POST.equals(session.getMethod())) return cors(livePreviewHeartbeat(session));
            if ("/api/live-preview/stop".equals(uri) && Method.POST.equals(session.getMethod())) return cors(stopLivePreview(session));
            if ("/api/device-info".equals(uri) && Method.GET.equals(session.getMethod())) return cors(deviceInfo());
            // Status is polled by the CMS. A revoked or cleared session must
            // return 401 explicitly so the browser can discard its stale token.
            if ("/api/status".equals(uri)) {
                if (!authorized(session)) return cors(json(Response.Status.UNAUTHORIZED, "{\"error\":\"Please login again\"}"));
                JSONObject status = new JSONObject(stateJson);
                status.put("screenShare", screenShareStateSnapshot());
                return cors(json(Response.Status.OK, status.toString()));
            }
            if ("/api/health".equals(uri) && Method.GET.equals(session.getMethod())) return cors(deviceHealth(session));
            if ("/api/devices".equals(uri) && Method.GET.equals(session.getMethod())) {
                if (!authorized(session)) return cors(json(Response.Status.UNAUTHORIZED, "{\"error\":\"Please login again\"}"));
                DeviceProvider provider = deviceProvider;
                return cors(json(Response.Status.OK, provider == null ? "{\"devices\":[],\"discoveryAvailable\":false}" : provider.snapshot().toString()));
            }
            if ("/api/ads-upload".equals(uri) && Method.POST.equals(session.getMethod())) return cors(uploadAds(session));
            if ("/api/ads-upload-chunk".equals(uri) && Method.POST.equals(session.getMethod())) return cors(uploadAdsChunk(session));
            if ("/api/visitor-faqs".equals(uri) && Method.GET.equals(session.getMethod())) return cors(visitorFaqs(session));
            if ("/api/storage/list".equals(uri) && Method.GET.equals(session.getMethod())) return cors(storageList(session));
            if ("/api/storage/folder".equals(uri) && Method.POST.equals(session.getMethod())) return cors(storageFolder(session));
            if ("/api/storage/file".equals(uri) && Method.POST.equals(session.getMethod())) return cors(storageFile(session));
            if ("/api/storage/upload".equals(uri) && Method.POST.equals(session.getMethod())) return cors(storageUpload(session));
            if ("/api/storage/move".equals(uri) && Method.POST.equals(session.getMethod())) return cors(storageMove(session));
            if ("/api/command".equals(uri) && Method.POST.equals(session.getMethod())) return cors(command(session));
            if ("/api/reload".equals(uri) && Method.POST.equals(session.getMethod())) return cors(reloadApp(session));
            return cors(json(Response.Status.NOT_FOUND, "{\"error\":\"Not found\"}"));
        } catch (Exception error) {
            return cors(json(Response.Status.INTERNAL_ERROR, "{\"error\":\"" + escape(error.getMessage()) + "\"}"));
        }
    }

    private Response upload(IHTTPSession session) throws Exception {
        Map<String, String> files = new HashMap<>();
        try {
            session.parseBody(files);
        } catch (Exception e) {
            return json(Response.Status.INTERNAL_ERROR, "{\"error\":\"Failed to parse upload: " + escape(e.getMessage()) + "\"}");
        }
        if (!authorized(session)) return json(Response.Status.UNAUTHORIZED, "{\"error\":\"Please login again\"}");
        String temporaryPath = files.get("file");
        String requestedName = session.getParms().get("filename");
        if (temporaryPath == null || requestedName == null || !requestedName.toLowerCase().endsWith(".pdf")) {
            return json(Response.Status.BAD_REQUEST, "{\"error\":\"Upload a PDF file\"}");
        }
        String safeName = requestedName.replaceAll("[^a-zA-Z0-9._ -]", "_");
        File destination = new File(uploadDirectory, UUID.randomUUID() + "-" + safeName);
        // Copy then delete keeps the upload robust even if NanoHTTPD's
        // temporary file lives on a different Android filesystem provider.
        try {
            Files.copy(new File(temporaryPath).toPath(), destination.toPath());
            Files.deleteIfExists(new File(temporaryPath).toPath());
        } catch (Exception e) {
            return json(Response.Status.INTERNAL_ERROR, "{\"error\":\"Failed to save file: " + escape(e.getMessage()) + "\"}");
        }
        JSONObject payload = new JSONObject();
        payload.put("uri", Uri.fromFile(destination).toString());
        payload.put("name", safeName);
        JSONObject event = new JSONObject();
        event.put("id", UUID.randomUUID().toString());
        event.put("type", "uploadPdf");
        event.put("payload", payload);
        return dispatch(event, 12, "{\"name\":\"" + escape(safeName) + "\"}");
    }

    private Response uploadLibraryMedia(IHTTPSession session) throws Exception {
        Map<String, String> files = new HashMap<>();
        try { session.parseBody(files); }
        catch (Exception error) { return json(Response.Status.INTERNAL_ERROR, "{\"error\":\"Failed to parse upload: " + escape(error.getMessage()) + "\"}"); }
        if (!authorized(session)) return json(Response.Status.UNAUTHORIZED, "{\"error\":\"Please login again\"}");
        String temporaryPath = files.get("file");
        String requestedName = session.getParms().get("filename");
        if (temporaryPath == null || requestedName == null || !isSupportedLibraryMediaName(requestedName)) {
            return json(Response.Status.BAD_REQUEST, "{\"error\":\"Upload a supported image or video file\"}");
        }
        if (new File(temporaryPath).length() > 12L * 1024 * 1024) {
            return json(Response.Status.BAD_REQUEST, "{\"error\":\"Large media must be uploaded in chunks\"}");
        }
        String safeName = requestedName.replaceAll("[^a-zA-Z0-9._ -]", "_");
        File destination = new File(uploadDirectory, UUID.randomUUID() + "-" + safeName);
        try {
            Files.copy(new File(temporaryPath).toPath(), destination.toPath());
            Files.deleteIfExists(new File(temporaryPath).toPath());
        } catch (Exception error) {
            Files.deleteIfExists(destination.toPath());
            return json(Response.Status.INTERNAL_ERROR, "{\"error\":\"Failed to save media: " + escape(error.getMessage()) + "\"}");
        }
        JSONObject payload = new JSONObject();
        payload.put("uri", Uri.fromFile(destination).toString());
        payload.put("name", safeName);
        payload.put("type", isVideoName(safeName) ? "video" : "image");
        JSONObject event = new JSONObject(); event.put("id", UUID.randomUUID().toString());
        event.put("type", "uploadMedia"); event.put("payload", payload);
        return dispatch(event, 15, "{\"name\":\"" + escape(safeName) + "\"}");
    }

    private boolean isSupportedLibraryMediaName(String name) {
        String lower = name.toLowerCase(java.util.Locale.ROOT);
        return lower.endsWith(".jpg") || lower.endsWith(".jpeg") || lower.endsWith(".png")
                || lower.endsWith(".webp") || lower.endsWith(".gif") || lower.endsWith(".bmp")
                || lower.endsWith(".heic") || isVideoName(lower);
    }

    private boolean isVideoName(String name) {
        String lower = name.toLowerCase(java.util.Locale.ROOT);
        return lower.endsWith(".mp4") || lower.endsWith(".m4v") || lower.endsWith(".webm")
                || lower.endsWith(".3gp") || lower.endsWith(".mkv") || lower.endsWith(".avi")
                || lower.endsWith(".mov") || lower.endsWith(".mpeg") || lower.endsWith(".ts");
    }

    private Response uploadLibraryMediaChunk(IHTTPSession session) throws Exception {
        final long chunkBytes = 2L * 1024 * 1024;
        pruneStaleUploadWorkspaces();
        Map<String, String> files = new HashMap<>();
        try { session.parseBody(files); }
        catch (Exception error) { return json(Response.Status.INTERNAL_ERROR, "{\"error\":\"Failed to parse upload chunk: " + escape(error.getMessage()) + "\"}"); }
        if (!authorized(session)) return json(Response.Status.UNAUTHORIZED, "{\"error\":\"Please login again\"}");
        String temporaryPath = files.get("file");
        String uploadId = session.getParms().get("uploadId");
        String requestedName = session.getParms().get("filename");
        int chunkIndex; int totalChunks; long fileSize;
        try {
            chunkIndex = Integer.parseInt(session.getParms().get("chunkIndex"));
            totalChunks = Integer.parseInt(session.getParms().get("totalChunks"));
            fileSize = Long.parseLong(session.getParms().get("fileSize"));
        } catch (Exception error) { return json(Response.Status.BAD_REQUEST, "{\"error\":\"Invalid media upload details\"}"); }
        if (temporaryPath == null || uploadId == null || !uploadId.matches("[A-Za-z0-9_-]{16,80}")
                || requestedName == null || !isSupportedLibraryMediaName(requestedName)
                || totalChunks < 1 || totalChunks > 2048 || chunkIndex < 0 || chunkIndex >= totalChunks
                || fileSize <= 0 || fileSize > 4L * 1024 * 1024 * 1024
                || totalChunks != Math.max(1, (fileSize + chunkBytes - 1) / chunkBytes)) {
            return json(Response.Status.BAD_REQUEST, "{\"error\":\"Invalid image/video upload chunk\"}");
        }
        File temporaryChunk = new File(temporaryPath);
        long expectedChunkBytes = chunkIndex == totalChunks - 1 ? fileSize - chunkBytes * (totalChunks - 1) : chunkBytes;
        if (temporaryChunk.length() != expectedChunkBytes) {
            return json(Response.Status.BAD_REQUEST, "{\"error\":\"Media upload chunk has an invalid size\"}");
        }
        File chunksDir = new File(context.getCacheDir(), "library-media-" + uploadId);
        if (!chunksDir.exists() && !chunksDir.mkdirs()) return json(Response.Status.INTERNAL_ERROR, "{\"error\":\"Could not create upload workspace\"}");
        long alreadyReceivedBytes = 0;
        File[] previousChunks = chunksDir.listFiles((dir, name) -> name.endsWith(".chunk"));
        if (previousChunks != null) for (File chunk : previousChunks) alreadyReceivedBytes += chunk.length();
        if (new StatFs(context.getFilesDir().getAbsolutePath()).getAvailableBytes() + alreadyReceivedBytes
                < fileSize * 2 + 16L * 1024 * 1024) {
            return json(Response.Status.BAD_REQUEST, "{\"error\":\"The TV needs more free app storage to temporarily receive this video. Free storage and try again.\"}");
        }
        File chunkFile = new File(chunksDir, chunkIndex + ".chunk");
        try {
            Files.copy(new File(temporaryPath).toPath(), chunkFile.toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            Files.deleteIfExists(new File(temporaryPath).toPath());
        } catch (Exception error) {
            Files.deleteIfExists(chunkFile.toPath());
            return json(Response.Status.INTERNAL_ERROR, "{\"error\":\"Failed to save upload chunk: " + escape(error.getMessage()) + "\"}");
        }
        File[] received = chunksDir.listFiles((dir, name) -> name.endsWith(".chunk"));
        if (received == null || received.length != totalChunks) {
            return json(Response.Status.OK, "{\"ok\":true,\"chunkReceived\":" + chunkIndex + ",\"totalChunks\":" + totalChunks + "}");
        }
        String safeName = requestedName.replaceAll("[^a-zA-Z0-9._ -]", "_");
        File destination = new File(uploadDirectory, UUID.randomUUID() + "-" + safeName);
        try (java.io.FileOutputStream output = new java.io.FileOutputStream(destination)) {
            byte[] buffer = new byte[64 * 1024];
            for (int index = 0; index < totalChunks; index++) {
                File chunk = new File(chunksDir, index + ".chunk");
                if (!chunk.isFile()) throw new IOException("Upload chunk " + index + " is missing");
                try (java.io.FileInputStream input = new java.io.FileInputStream(chunk)) {
                    int count; while ((count = input.read(buffer)) != -1) output.write(buffer, 0, count);
                }
            }
        } catch (Exception error) {
            Files.deleteIfExists(destination.toPath());
            return json(Response.Status.INTERNAL_ERROR, "{\"error\":\"Could not finish media upload: " + escape(error.getMessage()) + "\"}");
        } finally {
            File[] leftovers = chunksDir.listFiles();
            if (leftovers != null) for (File file : leftovers) Files.deleteIfExists(file.toPath());
            Files.deleteIfExists(chunksDir.toPath());
        }
        if (destination.length() != fileSize) {
            Files.deleteIfExists(destination.toPath());
            return json(Response.Status.BAD_REQUEST, "{\"error\":\"Uploaded media size does not match the selected file\"}");
        }
        JSONObject payload = new JSONObject(); payload.put("uri", Uri.fromFile(destination).toString());
        payload.put("name", safeName); payload.put("type", isVideoName(safeName) ? "video" : "image");
        JSONObject event = new JSONObject(); event.put("id", UUID.randomUUID().toString());
        event.put("type", "uploadMedia"); event.put("payload", payload);
        return dispatch(event, 15, "{\"name\":\"" + escape(safeName) + "\"}");
    }

    /** Remove abandoned temporary uploads without touching active/recent transfers. */
    void pruneStaleUploadWorkspaces() {
        File cache = context.getCacheDir();
        File[] workspaces = cache.listFiles((directory, name) -> name.startsWith("library-media-")
                || name.startsWith("upload-chunks-"));
        if (workspaces == null) return;
        long cutoff = System.currentTimeMillis() - STALE_UPLOAD_WORKSPACE_AGE_MS;
        for (File workspace : workspaces) {
            if (workspace.isDirectory() && workspace.lastModified() > 0 && workspace.lastModified() < cutoff) {
                try { deleteRecursively(workspace); }
                catch (IOException error) { android.util.Log.w("CmsHttpServer", "Could not remove stale upload workspace", error); }
            }
        }
    }

    private Response uploadAds(IHTTPSession session) throws Exception {
        Map<String, String> files = new HashMap<>();
        try {
            session.parseBody(files);
        } catch (Exception e) {
            return json(Response.Status.INTERNAL_ERROR, "{\"error\":\"Failed to parse upload: " + escape(e.getMessage()) + "\"}");
        }
        if (!authorized(session)) return json(Response.Status.UNAUTHORIZED, "{\"error\":\"Please login again\"}");
        String temporaryPath = files.get("file");
        String requestedName = session.getParms().get("filename");
        if (temporaryPath == null || requestedName == null || !isSupportedAdName(requestedName)) {
            return json(Response.Status.BAD_REQUEST, "{\"error\":\"Upload a PDF, image, or supported video file\"}");
        }
        File directory = publicAdsDirectory();
        if (!directory.exists() && !directory.mkdirs()) {
            return json(Response.Status.INTERNAL_ERROR, "{\"error\":\"Could not create TV Ads storage\"}");
        }
        String safeName = requestedName.replaceAll("[^a-zA-Z0-9._ -]", "_");
        // The marker lets Clear TV Ads remove only CMS uploads without
        // deleting any files the owner manually put in the public Ads folder.
        File destination = new File(directory, "cms-" + UUID.randomUUID() + "-" + safeName);
        // The temporary upload lives in app-private storage while this target
        // is public TV main storage, so use cross-filesystem-safe copy/delete.
        try {
            Files.copy(new File(temporaryPath).toPath(), destination.toPath());
            Files.deleteIfExists(new File(temporaryPath).toPath());
        } catch (Exception e) {
            return json(Response.Status.INTERNAL_ERROR, "{\"error\":\"Failed to save file: " + escape(e.getMessage()) + "\"}");
        }
        JSONObject payload = new JSONObject();
        payload.put("uri", Uri.fromFile(destination).toString());
        payload.put("name", safeName);
        JSONObject event = new JSONObject();
        event.put("id", UUID.randomUUID().toString());
        event.put("type", "uploadAds");
        event.put("payload", payload);
        return dispatch(event, 15, "{\"name\":\"" + escape(safeName) + "\"}");
    }

    private boolean isSupportedAdName(String name) {
        String lower = name.toLowerCase();
        return lower.endsWith(".pdf") || lower.endsWith(".jpg") || lower.endsWith(".jpeg")
                || lower.endsWith(".png") || lower.endsWith(".webp") || lower.endsWith(".gif")
                || lower.endsWith(".bmp") || lower.endsWith(".heic") || lower.endsWith(".mp4")
                || lower.endsWith(".m4v") || lower.endsWith(".webm") || lower.endsWith(".3gp")
                || lower.endsWith(".mkv") || lower.endsWith(".avi") || lower.endsWith(".mov")
                || lower.endsWith(".mpeg") || lower.endsWith(".ts");
    }

    private Response uploadAdsChunk(IHTTPSession session) throws Exception {
        pruneStaleUploadWorkspaces();
        Map<String, String> files = new HashMap<>();
        try {
            session.parseBody(files);
        } catch (Exception e) {
            return json(Response.Status.INTERNAL_ERROR, "{\"error\":\"Failed to parse upload: " + escape(e.getMessage()) + "\"}");
        }
        if (!authorized(session)) return json(Response.Status.UNAUTHORIZED, "{\"error\":\"Please login again\"}");
        String temporaryPath = files.get("file");
        String uploadId = session.getParms().get("uploadId");
        String chunkIndexStr = session.getParms().get("chunkIndex");
        String totalChunksStr = session.getParms().get("totalChunks");
        String requestedName = session.getParms().get("filename");
        String fileSizeStr = session.getParms().get("fileSize");

        if (temporaryPath == null || uploadId == null || chunkIndexStr == null || totalChunksStr == null || requestedName == null || fileSizeStr == null) {
            return json(Response.Status.BAD_REQUEST, "{\"error\":\"Missing chunk upload parameters\"}");
        }

        int chunkIndex;
        int totalChunks;
        long fileSize;
        try {
            chunkIndex = Integer.parseInt(chunkIndexStr);
            totalChunks = Integer.parseInt(totalChunksStr);
            fileSize = Long.parseLong(fileSizeStr);
        } catch (NumberFormatException error) {
            return json(Response.Status.BAD_REQUEST, "{\"error\":\"Invalid Ads upload details\"}");
        }
        if (!uploadId.matches("[A-Za-z0-9_-]{16,80}") || !isSupportedAdName(requestedName)
                || fileSize <= 0 || fileSize > MAX_ADS_UPLOAD_BYTES
                || totalChunks < 1 || totalChunks > 1024 || chunkIndex < 0 || chunkIndex >= totalChunks
                || totalChunks != Math.max(1, (fileSize + ADS_UPLOAD_CHUNK_BYTES - 1) / ADS_UPLOAD_CHUNK_BYTES)) {
            return json(Response.Status.BAD_REQUEST, "{\"error\":\"Invalid Ads upload chunk\"}");
        }

        File temporaryChunk = new File(temporaryPath);
        long expectedChunkBytes = chunkIndex == totalChunks - 1
                ? fileSize - ADS_UPLOAD_CHUNK_BYTES * (totalChunks - 1L) : ADS_UPLOAD_CHUNK_BYTES;
        if (!temporaryChunk.isFile() || temporaryChunk.length() != expectedChunkBytes) {
            return json(Response.Status.BAD_REQUEST, "{\"error\":\"Ads upload chunk has an invalid size\"}");
        }

        File cacheRoot = context.getCacheDir().getCanonicalFile();
        File chunksDir = new File(cacheRoot, "upload-chunks-" + uploadId).getCanonicalFile();
        if (!cacheRoot.equals(chunksDir.getParentFile())) {
            return json(Response.Status.BAD_REQUEST, "{\"error\":\"Invalid Ads upload workspace\"}");
        }
        if (!chunksDir.exists() && !chunksDir.mkdirs()) {
            return json(Response.Status.INTERNAL_ERROR, "{\"error\":\"Could not create Ads upload workspace\"}");
        }
        long alreadyReceivedBytes = 0;
        File[] previousChunks = chunksDir.listFiles((directory, name) -> name.endsWith(".chunk"));
        if (previousChunks != null) for (File chunk : previousChunks) alreadyReceivedBytes += chunk.length();
        long availableBytes = new StatFs(cacheRoot.getAbsolutePath()).getAvailableBytes();
        if (availableBytes + alreadyReceivedBytes + temporaryChunk.length() < fileSize + 16L * 1024 * 1024) {
            return json(Response.Status.BAD_REQUEST, "{\"error\":\"The TV needs more free app storage to temporarily receive this Ad. Free storage and try again.\"}");
        }

        File chunkFile = new File(chunksDir, chunkIndex + ".chunk");
        try {
            Files.copy(temporaryChunk.toPath(), chunkFile.toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        } catch (Exception error) {
            return json(Response.Status.INTERNAL_ERROR, "{\"error\":\"Failed to save chunk: " + escape(error.getMessage()) + "\"}");
        } finally {
            Files.deleteIfExists(temporaryChunk.toPath());
        }

        File[] chunkFiles = chunksDir.listFiles((directory, name) -> name.endsWith(".chunk"));
        if (chunkFiles == null || chunkFiles.length != totalChunks) {
            return json(Response.Status.OK, "{\"ok\":true,\"chunkReceived\":" + chunkIndex + ",\"totalChunks\":" + totalChunks + "}");
        }

        String safeName = requestedName.replaceAll("[^a-zA-Z0-9._ -]", "_");
        File destination = null;
        try {
            for (int index = 0; index < totalChunks; index++) {
                File chunk = new File(chunksDir, index + ".chunk");
                long expected = index == totalChunks - 1
                        ? fileSize - ADS_UPLOAD_CHUNK_BYTES * (totalChunks - 1L) : ADS_UPLOAD_CHUNK_BYTES;
                if (!chunk.isFile() || chunk.length() != expected) throw new IOException("Ads upload chunk " + index + " is missing or invalid");
            }
            File directory = publicAdsDirectory();
            if (!directory.exists() && !directory.mkdirs()) throw new IOException("Could not create TV Ads storage");
            destination = new File(directory, "cms-" + UUID.randomUUID() + "-" + safeName);
            try (java.io.FileOutputStream output = new java.io.FileOutputStream(destination)) {
                byte[] buffer = new byte[64 * 1024];
                for (int index = 0; index < totalChunks; index++) {
                    try (java.io.FileInputStream input = new java.io.FileInputStream(new File(chunksDir, index + ".chunk"))) {
                        int count;
                        while ((count = input.read(buffer)) != -1) output.write(buffer, 0, count);
                    }
                }
            }
            if (destination.length() != fileSize) throw new IOException("Assembled Ads file size does not match the upload");
        } catch (Exception error) {
            if (destination != null) Files.deleteIfExists(destination.toPath());
            return json(Response.Status.INTERNAL_ERROR, "{\"error\":\"Failed to assemble file: " + escape(error.getMessage()) + "\"}");
        } finally {
            try { deleteRecursively(chunksDir); }
            catch (IOException error) { android.util.Log.w("CmsHttpServer", "Could not remove completed Ads upload workspace", error); }
        }

        JSONObject payload = new JSONObject();
        payload.put("uri", Uri.fromFile(destination).toString());
        payload.put("name", safeName);
        JSONObject event = new JSONObject();
        event.put("id", UUID.randomUUID().toString());
        event.put("type", "uploadAds");
        event.put("payload", payload);
        return dispatch(event, 15, "{\"name\":\"" + escape(safeName) + "\"}");
    }

    private File publicAdsDirectory() throws IOException {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && !Environment.isExternalStorageManager()) {
            throw new IOException("Allow All files access for NV PDF Viewer on the TV, then upload Ads again.");
        }
        return new File(Environment.getExternalStorageDirectory(), "Ads");
    }

    /** Main TV shared-storage browser used by the authenticated CMS. Every
     * request is resolved below this root; canonical path checking prevents
     * paths such as ../ from reaching private app or system directories. */
    private File storageRoot() throws IOException {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && !Environment.isExternalStorageManager()) {
            throw new IOException("Allow All files access for NV PDF Viewer on the TV, then use Storage Manager again.");
        }
        File root = Environment.getExternalStorageDirectory().getCanonicalFile();
        if (!root.exists() && !root.mkdirs()) throw new IOException("TV main storage is unavailable.");
        return root;
    }

    private File storagePath(String relativePath, boolean allowRoot) throws IOException {
        File root = storageRoot();
        String relative = relativePath == null ? "" : relativePath.trim().replace('\\', '/');
        while (relative.startsWith("/")) relative = relative.substring(1);
        File target = relative.isEmpty() ? root : new File(root, relative);
        File canonical = target.getCanonicalFile();
        String rootPath = root.getPath();
        if (!canonical.getPath().equals(rootPath) && !canonical.getPath().startsWith(rootPath + File.separator)) {
            throw new IOException("Invalid storage path.");
        }
        if (!allowRoot && canonical.equals(root)) throw new IOException("TV storage root cannot be changed.");
        return canonical;
    }

    private String storageRelativePath(File file) throws IOException {
        File root = storageRoot();
        String rootPath = root.getPath();
        String filePath = file.getCanonicalPath();
        if (filePath.equals(rootPath)) return "";
        return filePath.substring(rootPath.length() + 1).replace(File.separatorChar, '/');
    }

    private String safeStorageName(String value) throws IOException {
        String name = value == null ? "" : value.trim();
        if (name.isEmpty() || ".".equals(name) || "..".equals(name)
                || name.indexOf('/') >= 0 || name.indexOf('\\') >= 0 || name.indexOf('\u0000') >= 0) {
            throw new IOException("Enter a valid name without / or \\.");
        }
        return name;
    }

    private Response storageList(IHTTPSession session) throws Exception {
        if (!authorized(session)) return json(Response.Status.UNAUTHORIZED, "{\"error\":\"Please login again\"}");
        File directory = storagePath(session.getParms().get("path"), true);
        if (!directory.exists() || !directory.isDirectory()) return json(Response.Status.NOT_FOUND, "{\"error\":\"Folder not found\"}");
        File[] entries = directory.listFiles();
        if (entries == null) entries = new File[0];
        Arrays.sort(entries, Comparator.comparing(File::isFile).thenComparing(file -> file.getName().toLowerCase()));
        JSONArray items = new JSONArray();
        int limit = Math.min(entries.length, 500);
        for (int index = 0; index < limit; index++) {
            File entry = entries[index];
            JSONObject item = new JSONObject();
            item.put("name", entry.getName());
            item.put("path", storageRelativePath(entry));
            item.put("folder", entry.isDirectory());
            item.put("size", entry.isFile() ? entry.length() : 0);
            item.put("modified", entry.lastModified());
            items.put(item);
        }
        JSONObject result = new JSONObject();
        result.put("path", storageRelativePath(directory));
        result.put("items", items);
        result.put("truncated", entries.length > limit);
        return json(Response.Status.OK, result.toString());
    }

    private Response visitorFaqs(IHTTPSession session) throws Exception {
        if (!authorized(session)) return json(Response.Status.UNAUTHORIZED, "{\"error\":\"Please login again\"}");
        JSONObject config = VisitorDiagnosticsModule.savedWelcomeConfigSnapshot(context);
        JSONObject result = new JSONObject();
        result.put("faqJson", config.optString("faqJson", "[]"));
        result.put("welcomeCardStyle", config.optString("welcomeCardStyle", "birthday"));
        String welcomeImageUri = config.isNull("welcomeImageUri") ? "" : config.optString("welcomeImageUri", "");
        File welcomeImage = welcomeImageUri.isEmpty() ? null : new File(Uri.parse(welcomeImageUri).getPath());
        result.put("welcomeImageSaved", welcomeImage != null && welcomeImage.isFile());
        return json(Response.Status.OK, result.toString());
    }

    private JSONObject requestBody(IHTTPSession session) throws Exception {
        Map<String, String> files = new HashMap<>();
        session.parseBody(files);
        return new JSONObject(files.getOrDefault("postData", "{}"));
    }

    private Response storageFolder(IHTTPSession session) throws Exception {
        if (!authorized(session)) return json(Response.Status.UNAUTHORIZED, "{\"error\":\"Please login again\"}");
        JSONObject body = requestBody(session);
        String action = body.optString("action");
        if ("create".equals(action)) {
            File parent = storagePath(body.optString("path"), true);
            if (!parent.isDirectory()) throw new IOException("Choose an existing folder.");
            File folder = new File(parent, safeStorageName(body.optString("name")));
            if (folder.exists()) throw new IOException("A file or folder with that name already exists.");
            if (!folder.mkdir()) throw new IOException("Could not create folder.");
            notifyAdsStorageChange(folder);
        } else if ("rename".equals(action)) {
            renameStorageItem(body.optString("path"), body.optString("name"));
        } else if ("delete".equals(action)) {
            deleteStorageItem(body.optString("path"));
        } else return json(Response.Status.BAD_REQUEST, "{\"error\":\"Unsupported folder action\"}");
        return json(Response.Status.OK, "{\"ok\":true}");
    }

    private Response storageFile(IHTTPSession session) throws Exception {
        if (!authorized(session)) return json(Response.Status.UNAUTHORIZED, "{\"error\":\"Please login again\"}");
        JSONObject body = requestBody(session);
        String action = body.optString("action");
        if ("rename".equals(action)) renameStorageItem(body.optString("path"), body.optString("name"));
        else if ("delete".equals(action)) deleteStorageItem(body.optString("path"));
        else return json(Response.Status.BAD_REQUEST, "{\"error\":\"Unsupported file action\"}");
        return json(Response.Status.OK, "{\"ok\":true}");
    }

    private Response storageUpload(IHTTPSession session) throws Exception {
        Map<String, String> files = new HashMap<>();
        try {
            session.parseBody(files);
        } catch (Exception e) {
            return json(Response.Status.INTERNAL_ERROR, "{\"error\":\"Failed to parse upload: " + escape(e.getMessage()) + "\"}");
        }
        if (!authorized(session)) return json(Response.Status.UNAUTHORIZED, "{\"error\":\"Please login again\"}");
        String temporaryPath = files.get("file");
        String requestedName = session.getParms().get("filename");
        File directory = storagePath(session.getParms().get("path"), true);
        if (temporaryPath == null || !directory.isDirectory()) return json(Response.Status.BAD_REQUEST, "{\"error\":\"Choose an existing destination folder and file.\"}");
        File destination = new File(directory, safeStorageName(requestedName));
        if (destination.exists()) return json(Response.Status.BAD_REQUEST, "{\"error\":\"A file or folder with that name already exists.\"}");
        try {
            Files.copy(new File(temporaryPath).toPath(), destination.toPath());
            Files.deleteIfExists(new File(temporaryPath).toPath());
        } catch (Exception e) {
            return json(Response.Status.INTERNAL_ERROR, "{\"error\":\"Failed to save file: " + escape(e.getMessage()) + "\"}");
        }
        notifyAdsStorageChange(destination);
        return json(Response.Status.OK, "{\"ok\":true,\"path\":\"" + escape(storageRelativePath(destination)) + "\"}");
    }

    private Response storageMove(IHTTPSession session) throws Exception {
        if (!authorized(session)) return json(Response.Status.UNAUTHORIZED, "{\"error\":\"Please login again\"}");
        JSONObject body = requestBody(session);
        File source = storagePath(body.optString("sourcePath"), false);
        File destinationFolder = storagePath(body.optString("targetPath"), true);
        if (!source.exists()) throw new IOException("Source file or folder was not found.");
        if (!destinationFolder.isDirectory()) throw new IOException("Choose an existing destination folder.");
        if (source.isDirectory() && destinationFolder.getCanonicalPath().startsWith(source.getCanonicalPath() + File.separator)) {
            throw new IOException("A folder cannot be moved inside itself.");
        }
        File destination = new File(destinationFolder, source.getName()).getCanonicalFile();
        if (destination.exists()) throw new IOException("Destination already has a file or folder with that name.");
        boolean adsChanged = isAdsPath(source) || isAdsPath(destination);
        if (!source.renameTo(destination)) throw new IOException("Could not move item.");
        if (adsChanged) notifyAdsStorageChange(new File(storageRoot(), "Ads"));
        return json(Response.Status.OK, "{\"ok\":true}");
    }

    private void renameStorageItem(String path, String newName) throws Exception {
        File item = storagePath(path, false);
        if (!item.exists()) throw new IOException("File or folder not found.");
        File renamed = new File(item.getParentFile(), safeStorageName(newName));
        if (renamed.exists()) throw new IOException("A file or folder with that name already exists.");
        if (!item.renameTo(renamed)) throw new IOException("Could not rename item.");
        notifyAdsStorageChange(renamed);
    }

    private void deleteStorageItem(String path) throws Exception {
        File item = storagePath(path, false);
        if (!item.exists()) throw new IOException("File or folder not found.");
        boolean adsChanged = isAdsPath(item);
        deleteRecursively(item);
        if (adsChanged) notifyAdsStorageChange(new File(storageRoot(), "Ads"));
    }

    private void deleteRecursively(File item) throws IOException {
        if (item.isDirectory()) {
            File[] children = item.listFiles();
            if (children != null) for (File child : children) deleteRecursively(child);
        }
        if (!item.delete()) throw new IOException("Could not delete " + item.getName() + ".");
    }

    private boolean isAdsPath(File item) throws IOException {
        File ads = new File(storageRoot(), "Ads").getCanonicalFile();
        String adsPath = ads.getPath();
        String itemPath = item.getCanonicalPath();
        return itemPath.equals(adsPath) || itemPath.startsWith(adsPath + File.separator);
    }

    private void notifyAdsStorageChange(File item) {
        try {
            if (!isAdsPath(item) || commandListener == null) return;
            JSONObject payload = new JSONObject();
            payload.put("uri", Uri.fromFile(item).toString());
            JSONObject event = new JSONObject();
            event.put("id", UUID.randomUUID().toString());
            event.put("type", "uploadAds");
            event.put("payload", payload);
            commandListener.onCommand(event);
        } catch (Exception ignored) { }
    }

    private Response command(IHTTPSession session) throws Exception {
        Map<String, String> files = new HashMap<>();
        session.parseBody(files);
        JSONObject body = new JSONObject(files.getOrDefault("postData", "{}"));
        if (!authorized(session)) return json(Response.Status.UNAUTHORIZED, "{\"error\":\"Please login again\"}");
        String type = body.optString("type");
        if (!type.matches("close|adsMode|faceDetectionStart|avatarWelcomeStart|faceWelcomeConfig|adsScan|adsStart|adsStop|adsNext|adsPrevious|adsRotate|adsSeconds|clearAds|reloadApp|adsForward|adsBackward|screenShareStart|previewStart|previewStop|livePreviewStart|livePreviewStop|webPlay|webClose|publishScreen|screenStop|screenClearAndAds|screenRotate|screenSectionPrevious|screenSectionNext|screenSectionDuration|screenSectionSeek")) {
            return json(Response.Status.BAD_REQUEST, "{\"error\":\"Unsupported command\"}");
        }
        JSONObject payload = body.optJSONObject("payload") == null ? new JSONObject() : body.getJSONObject("payload");
        if ("previewStart".equals(type)) {
            String sessionId = payload.optString("sessionId", "");
            if (!sessionId.matches("[A-Za-z0-9_-]{12,80}")) return json(Response.Status.BAD_REQUEST, "{\"error\":\"Invalid preview session\"}");
            synchronized (SCREEN_SHARE_LOCK) {
                activePreviewSessionId = sessionId;
                previewActivityAt = System.currentTimeMillis();
                previewJpeg = null;
            }
        } else if ("previewStop".equals(type)) {
            String sessionId = payload.optString("sessionId", "");
            synchronized (SCREEN_SHARE_LOCK) {
                if (sessionId.equals(activePreviewSessionId)) clearPreviewLocked();
            }
        } else if ("livePreviewStart".equals(type)) {
            String sessionId = payload.optString("sessionId", "");
            if (!sessionId.matches("[A-Za-z0-9_-]{12,80}")) return json(Response.Status.BAD_REQUEST, "{\"error\":\"Invalid live-preview session\"}");
            synchronized (SCREEN_SHARE_LOCK) {
                livePreviewSessionId = sessionId; livePreviewActivityAt = System.currentTimeMillis();
                livePreviewBrowserAt = livePreviewActivityAt;
                livePreviewOfferSdp = null; livePreviewAnswerSdp = null; livePreviewPaused = false;
            }
        } else if ("livePreviewStop".equals(type)) {
            clearLivePreview(payload.optString("sessionId", ""));
        }
        if ("webPlay".equals(type)) {
            try {
                payload = sanitizeWebPlaybackPayload(payload);
            } catch (IllegalArgumentException error) {
                return json(Response.Status.BAD_REQUEST, "{\"error\":\"" + escape(error.getMessage()) + "\"}");
            }
        } else if ("publishScreen".equals(type)) {
            try {
                JSONObject config = payload.optJSONObject("config");
                if (config == null || config.optInt("version", 0) != 1) throw new IllegalArgumentException("Invalid screen layout version.");
                JSONArray sections = config.optJSONArray("sections");
                if (sections == null || sections.length() < 1 || sections.length() > 4) throw new IllegalArgumentException("Screen layout needs one to four sections.");
                int visitorSectionCount = 0;
                for (int index = 0; index < sections.length(); index++) {
                    JSONObject section = sections.optJSONObject(index);
                    if (section == null) throw new IllegalArgumentException("Invalid screen section.");
                    String kind = section.optString("type", "");
                    if ("faceScan".equals(kind) || "avatarWelcome".equals(kind)) {
                        visitorSectionCount++;
                        if (visitorSectionCount > 1) throw new IllegalArgumentException("Use only one Face Scan or Avatar Welcome section because the TV has one visitor camera session.");
                    }
                    double x = section.optDouble("x", -1), y = section.optDouble("y", -1);
                    double width = section.optDouble("width", -1), height = section.optDouble("height", -1);
                    if (x < 0 || y < 0 || width < 1 || height < 1 || x + width > 100.001 || y + height > 100.001) throw new IllegalArgumentException("Every section must fit inside the screen.");
                    if ("web".equals(kind) || "youtube".equals(kind)) {
                        JSONObject safe = sanitizeWebPlaybackPayload(new JSONObject().put("kind", kind).put("url", section.optString("url", "")));
                        section.put("url", safe.getString("url"));
                        section.put("videoId", safe.optString("videoId", ""));
                    } else if ("image".equals(kind) || "video".equals(kind)) {
                        String url = section.optString("url", "").trim();
                        if (url.startsWith("file:///storage/emulated/0/")) {
                            if (url.contains("..") || url.length() > 2048) throw new IllegalArgumentException("Invalid TV media path.");
                        } else {
                            Uri mediaUri = Uri.parse(url);
                            String scheme = mediaUri.getScheme();
                            if (mediaUri.getHost() == null || mediaUri.getUserInfo() != null || !("http".equalsIgnoreCase(scheme) || "https".equalsIgnoreCase(scheme))) throw new IllegalArgumentException("Use an HTTP URL or select media from TV storage.");
                        }
                        section.put("url", url);
                    } else if ("media".equals(kind)) {
                        JSONArray items = section.optJSONArray("items");
                        if (items == null || items.length() < 1 || items.length() > 100) throw new IllegalArgumentException("Each media section needs one to 100 uploaded files.");
                        for (int itemIndex = 0; itemIndex < items.length(); itemIndex++) {
                            JSONObject item = items.optJSONObject(itemIndex);
                            if (item == null || !("image".equals(item.optString("type")) || "video".equals(item.optString("type")))) throw new IllegalArgumentException("A media playlist item is invalid.");
                            String url = item.optString("url", "").trim();
                            if (url.startsWith("file:///storage/emulated/0/")) {
                                if (url.contains("..") || url.length() > 2048) throw new IllegalArgumentException("Invalid TV media path.");
                            } else {
                                Uri mediaUri = Uri.parse(url);
                                String scheme = mediaUri.getScheme();
                                if (mediaUri.getHost() == null || mediaUri.getUserInfo() != null || !("http".equalsIgnoreCase(scheme) || "https".equalsIgnoreCase(scheme))) throw new IllegalArgumentException("Use valid TV media files in each playlist.");
                            }
                            item.put("url", url);
                        }
                    } else if ("hdmi".equals(kind)) {
                        int port = section.optInt("hdmiPort", 1);
                        if (port < 1 || port > 4) throw new IllegalArgumentException("Choose an HDMI port from 1 to 4.");
                        section.put("hdmiPort", port);
                        if (section.has("muted") && !(section.opt("muted") instanceof Boolean)) throw new IllegalArgumentException("HDMI audio setting is invalid.");
                        section.put("muted", section.optBoolean("muted", true));
                    } else if (!("empty".equals(kind) || "share".equals(kind) || "faceScan".equals(kind) || "avatarWelcome".equals(kind))) throw new IllegalArgumentException("Unsupported screen section type.");
                }
                payload.put("config", config);
            } catch (IllegalArgumentException error) {
                return json(Response.Status.BAD_REQUEST, "{\"error\":\"" + escape(error.getMessage()) + "\"}");
            } catch (Exception error) {
                return json(Response.Status.BAD_REQUEST, "{\"error\":\"Invalid screen layout.\"}");
            }
        }
        JSONObject event = new JSONObject();
        event.put("id", UUID.randomUUID().toString());
        event.put("type", type);
        event.put("payload", payload);
        return dispatch(event, 5, "{}");
    }

    private Response previewFrame(IHTTPSession session) {
        if (!authorized(session)) return json(Response.Status.UNAUTHORIZED, "{\"error\":\"Please login again\"}");
        String sessionId = session.getParms().getOrDefault("sessionId", "");
        byte[] frame;
        synchronized (SCREEN_SHARE_LOCK) {
            expirePreviewLocked();
            if (activePreviewSessionId == null || !activePreviewSessionId.equals(sessionId)) {
                return json(Response.Status.GONE, "{\"error\":\"TV preview has ended\"}");
            }
            previewActivityAt = System.currentTimeMillis();
            frame = previewJpeg;
        }
        if (frame == null || frame.length == 0) {
            Response waiting = json(Response.Status.SERVICE_UNAVAILABLE, "{\"error\":\"TV preview is starting\"}");
            waiting.addHeader("Retry-After", "1");
            return waiting;
        }
        Response response = newFixedLengthResponse(Response.Status.OK, "image/jpeg", new ByteArrayInputStream(frame), frame.length);
        response.addHeader("Cache-Control", "no-store, max-age=0");
        return response;
    }

    static void publishPreviewFrame(String sessionId, byte[] jpeg) {
        if (jpeg == null || jpeg.length == 0 || jpeg.length > 1_000_000) return;
        synchronized (SCREEN_SHARE_LOCK) {
            expirePreviewLocked();
            if (sessionId != null && sessionId.equals(activePreviewSessionId)) previewJpeg = jpeg;
        }
    }

    static boolean isPreviewActive(String sessionId) {
        synchronized (SCREEN_SHARE_LOCK) {
            expirePreviewLocked();
            return sessionId != null && sessionId.equals(activePreviewSessionId);
        }
    }

    static void clearActivePreview() {
        synchronized (SCREEN_SHARE_LOCK) { clearPreviewLocked(); }
    }

    static void clearPreview(String sessionId) {
        synchronized (SCREEN_SHARE_LOCK) {
            if (sessionId != null && sessionId.equals(activePreviewSessionId)) clearPreviewLocked();
        }
    }

    private static void expirePreviewLocked() {
        if (activePreviewSessionId != null && System.currentTimeMillis() - previewActivityAt > 10_000L) clearPreviewLocked();
    }

    private static void clearPreviewLocked() {
        activePreviewSessionId = null;
        previewActivityAt = 0;
        previewJpeg = null;
    }

    private Response saveLivePreviewOffer(IHTTPSession session) throws Exception {
        if (!authorized(session)) return json(Response.Status.UNAUTHORIZED, "{\"error\":\"Please login again\"}");
        JSONObject body = requestBody(session); String id = body.optString("sessionId", "");
        String sdp = body.optString("sdp", "");
        if (!id.matches("[A-Za-z0-9_-]{12,80}") || sdp.isEmpty() || sdp.length() > 256_000) return json(Response.Status.BAD_REQUEST, "{\"error\":\"Invalid live-preview offer\"}");
        synchronized (SCREEN_SHARE_LOCK) {
            expireLivePreviewLocked();
            if (!id.equals(livePreviewSessionId)) return json(Response.Status.GONE, "{\"error\":\"Live preview ended\"}");
            livePreviewOfferSdp = sdp; livePreviewAnswerSdp = null; livePreviewActivityAt = System.currentTimeMillis(); livePreviewBrowserAt = livePreviewActivityAt;
        }
        return json(Response.Status.OK, "{\"ok\":true}");
    }

    private Response getLivePreviewOffer(IHTTPSession session) {
        String id = session.getParms().getOrDefault("sessionId", "");
        synchronized (SCREEN_SHARE_LOCK) {
            expireLivePreviewLocked();
            if (!id.equals(livePreviewSessionId) || !id.equals(session.getHeaders().get("x-cms-token"))) return json(Response.Status.GONE, "{\"error\":\"Live preview ended\"}");
            livePreviewActivityAt = System.currentTimeMillis();
            if (livePreviewOfferSdp == null) return json(Response.Status.OK, "{\"ready\":false}");
            JSONObject result = new JSONObject();
            try { result.put("ready", true); result.put("sdp", livePreviewOfferSdp); }
            catch (Exception ignored) { }
            return json(Response.Status.OK, result.toString());
        }
    }

    private Response saveLivePreviewAnswer(IHTTPSession session) throws Exception {
        JSONObject body = requestBody(session); String id = body.optString("sessionId", "");
        String sdp = body.optString("sdp", "");
        if (!id.matches("[A-Za-z0-9_-]{12,80}") || !id.equals(session.getHeaders().get("x-cms-token")) || sdp.isEmpty() || sdp.length() > 256_000) return json(Response.Status.BAD_REQUEST, "{\"error\":\"Invalid live-preview answer\"}");
        synchronized (SCREEN_SHARE_LOCK) {
            expireLivePreviewLocked();
            if (!id.equals(livePreviewSessionId) || livePreviewOfferSdp == null) return json(Response.Status.GONE, "{\"error\":\"Live preview ended\"}");
            livePreviewAnswerSdp = sdp; livePreviewActivityAt = System.currentTimeMillis();
        }
        return json(Response.Status.OK, "{\"ok\":true}");
    }

    private Response getLivePreviewAnswer(IHTTPSession session) {
        if (!authorized(session)) return json(Response.Status.UNAUTHORIZED, "{\"error\":\"Please login again\"}");
        String id = session.getParms().getOrDefault("sessionId", "");
        synchronized (SCREEN_SHARE_LOCK) {
            expireLivePreviewLocked();
            if (!id.equals(livePreviewSessionId)) return json(Response.Status.GONE, "{\"error\":\"Live preview ended\"}");
            livePreviewActivityAt = System.currentTimeMillis(); livePreviewBrowserAt = livePreviewActivityAt;
            if (livePreviewAnswerSdp == null) return json(Response.Status.OK, "{\"ready\":false}");
            JSONObject result = new JSONObject();
            try { result.put("ready", true); result.put("sdp", livePreviewAnswerSdp); }
            catch (Exception ignored) { }
            return json(Response.Status.OK, result.toString());
        }
    }

    private Response livePreviewHeartbeat(IHTTPSession session) throws Exception {
        JSONObject body = requestBody(session); String id = body.optString("sessionId", "");
        synchronized (SCREEN_SHARE_LOCK) {
            expireLivePreviewLocked();
            if (!id.equals(livePreviewSessionId)) return json(Response.Status.GONE, "{\"error\":\"Live preview ended\"}");
            if (authorized(session)) {
                livePreviewBrowserAt = System.currentTimeMillis();
                livePreviewPaused = body.optBoolean("paused", false);
            }
            else if (id.equals(session.getHeaders().get("x-cms-token"))) livePreviewActivityAt = System.currentTimeMillis();
            else return json(Response.Status.UNAUTHORIZED, "{\"error\":\"Please login again\"}");
        }
        return json(Response.Status.OK, "{\"ok\":true,\"paused\":" + livePreviewPaused + "}");
    }

    private Response stopLivePreview(IHTTPSession session) throws Exception {
        JSONObject body = requestBody(session); String id = body.optString("sessionId", "");
        if (!authorized(session) && !id.equals(session.getHeaders().get("x-cms-token"))) return json(Response.Status.UNAUTHORIZED, "{\"error\":\"Please login again\"}");
        clearLivePreview(id);
        return json(Response.Status.OK, "{\"ok\":true}");
    }

    private static void expireLivePreviewLocked() {
        if (livePreviewSessionId != null && System.currentTimeMillis() - livePreviewBrowserAt > 15_000L) clearLivePreviewLocked();
    }

    static void clearLivePreview(String id) {
        synchronized (SCREEN_SHARE_LOCK) { if (id != null && id.equals(livePreviewSessionId)) clearLivePreviewLocked(); }
    }

    private static void clearLivePreviewLocked() {
        livePreviewSessionId = null; livePreviewActivityAt = 0; livePreviewBrowserAt = 0; livePreviewOfferSdp = null; livePreviewAnswerSdp = null; livePreviewPaused = false;
    }

    static boolean isLivePreviewActive(String id) {
        synchronized (SCREEN_SHARE_LOCK) { expireLivePreviewLocked(); return id != null && id.equals(livePreviewSessionId); }
    }

    private JSONObject sanitizeWebPlaybackPayload(JSONObject payload) {
        String kind = payload.optString("kind", "").trim().toLowerCase(java.util.Locale.ROOT);
        String rawUrl = payload.optString("url", "").trim();
        if (rawUrl.isEmpty() || rawUrl.length() > 2048) {
            throw new IllegalArgumentException("Enter a valid web or YouTube link.");
        }
        for (int index = 0; index < rawUrl.length(); index++) {
            if (Character.isISOControl(rawUrl.charAt(index))) {
                throw new IllegalArgumentException("Enter a valid web or YouTube link.");
            }
        }
        Uri uri = Uri.parse(rawUrl);
        String scheme = uri.getScheme();
        String host = uri.getHost();
        if (host == null || host.isEmpty() || uri.getUserInfo() != null
                || !("http".equalsIgnoreCase(scheme) || "https".equalsIgnoreCase(scheme))) {
            throw new IllegalArgumentException("Use a valid HTTP or HTTPS link.");
        }
        JSONObject result = new JSONObject();
        try {
            if ("web".equals(kind)) {
                result.put("kind", "web");
                result.put("url", uri.toString());
                result.put("videoId", "");
                return result;
            }
            if (!"youtube".equals(kind) || !"https".equalsIgnoreCase(scheme)) {
                throw new IllegalArgumentException("Choose Web or enter a supported YouTube video link.");
            }
            String normalizedHost = host.toLowerCase(java.util.Locale.ROOT);
            if (!(normalizedHost.equals("youtube.com") || normalizedHost.endsWith(".youtube.com")
                    || normalizedHost.equals("youtu.be") || normalizedHost.equals("youtube-nocookie.com")
                    || normalizedHost.endsWith(".youtube-nocookie.com"))) {
                throw new IllegalArgumentException("Enter a YouTube video link.");
            }
            String videoId = uri.getQueryParameter("v");
            java.util.List<String> path = uri.getPathSegments();
            if (videoId == null || videoId.isEmpty()) {
                if (normalizedHost.equals("youtu.be")) {
                    videoId = path.isEmpty() ? "" : path.get(0);
                } else if (path.size() >= 2 && ("shorts".equals(path.get(0)) || "embed".equals(path.get(0))
                        || "live".equals(path.get(0)) || "v".equals(path.get(0)))) {
                    videoId = path.get(1);
                }
            }
            if (videoId == null || !videoId.matches("[A-Za-z0-9_-]{11}")) {
                throw new IllegalArgumentException("That YouTube link does not contain a supported video.");
            }
            result.put("kind", "youtube");
            result.put("videoId", videoId);
            result.put("url", "https://www.youtube-nocookie.com/embed/" + videoId);
            return result;
        } catch (org.json.JSONException error) {
            throw new IllegalArgumentException("Could not prepare this link for playback.");
        }
    }

    private Response reloadApp(IHTTPSession session) throws Exception {
        if (!authorized(session)) return json(Response.Status.UNAUTHORIZED, "{\"error\":\"Please login again\"}");
        JSONObject event = new JSONObject();
        event.put("id", UUID.randomUUID().toString());
        event.put("type", "reloadApp");
        event.put("payload", new JSONObject());
        return dispatch(event, 5, "{}");
    }

    void completeCommand(String id, boolean ok, String error) {
        PendingCommand pending = pendingCommands.get(id);
        if (pending != null) {
            pending.ok = ok;
            pending.error = error == null ? "" : error;
            pending.done.countDown();
        }
    }

    private Response dispatch(JSONObject event, int timeoutSeconds, String extraJsonFields) {
        String id = event.optString("id");
        PendingCommand pending = new PendingCommand();
        pendingCommands.put(id, pending);
        commandListener.onCommand(event);
        try {
            if (!pending.done.await(timeoutSeconds, TimeUnit.SECONDS)) {
                return json(Response.Status.REQUEST_TIMEOUT, "{\"error\":\"TV did not confirm the command. Keep the TV app open and try again.\"}");
            }
            if (!pending.ok) {
                return json(Response.Status.INTERNAL_ERROR, "{\"error\":\"" + escape(pending.error) + "\"}");
            }
            String suffix = "{}".equals(extraJsonFields) ? "" : "," + extraJsonFields.substring(1, extraJsonFields.length() - 1);
            return json(Response.Status.OK, "{\"ok\":true" + suffix + "}");
        } catch (InterruptedException error) {
            Thread.currentThread().interrupt();
            return json(Response.Status.INTERNAL_ERROR, "{\"error\":\"Command interrupted\"}");
        } finally {
            pendingCommands.remove(id);
        }
    }

    private static class PendingCommand {
        final CountDownLatch done = new CountDownLatch(1);
        volatile boolean ok;
        volatile String error = "Command was not applied";
    }

    private Response login(IHTTPSession session) throws Exception {
        Map<String, String> files = new HashMap<>();
        session.parseBody(files);
        JSONObject body = new JSONObject(files.getOrDefault("postData", "{}"));
        String token = authHandler.createSession(body.optString("password"));
        if (token == null) return json(Response.Status.UNAUTHORIZED, "{\"error\":\"Invalid login code\"}");
        return json(Response.Status.OK, "{\"ok\":true,\"token\":\"" + escape(token) + "\"}");
    }

    private Response logout(IHTTPSession session) {
        String token = session.getHeaders().get("x-cms-token");
        if (token == null || !authHandler.isSessionValid(token)) {
            return json(Response.Status.UNAUTHORIZED, "{\"error\":\"Please login again\"}");
        }
        authHandler.revokeSession(token);
        return json(Response.Status.OK, "{\"ok\":true}");
    }

    private Response cmsCaCertificate() {
        byte[] certificate = cmsCaCertificate;
        CmsCertificateProvider provider = cmsCertificateProvider;
        if ((certificate == null || certificate.length == 0) && provider != null) {
            try {
                certificate = provider.getCertificate();
                cmsCaCertificate = certificate;
            } catch (Exception error) {
                android.util.Log.e("CmsHttpServer", "Could not initialize the CMS CA certificate", error);
            }
        }
        if (certificate == null || certificate.length == 0) {
            return json(Response.Status.SERVICE_UNAVAILABLE, "{\"error\":\"Secure CMS certificate is unavailable\"}");
        }
        Response response = newFixedLengthResponse(Response.Status.OK, "application/x-x509-ca-cert",
                new ByteArrayInputStream(certificate), certificate.length);
        response.addHeader("Content-Disposition", "attachment; filename=nv-pdf-viewer-local-ca.crt");
        return response;
    }

    private Response startScreenShare(IHTTPSession session) throws Exception {
        if (!authorized(session)) return json(Response.Status.UNAUTHORIZED, "{\"error\":\"Please login again\"}");
        JSONObject body = requestBody(session);
        String streamId = body.optString("streamId", "");
        if (!streamId.matches("[A-Za-z0-9_-]{12,80}")) {
            return json(Response.Status.BAD_REQUEST, "{\"error\":\"Invalid screen-share session\"}");
        }
        synchronized (SCREEN_SHARE_LOCK) {
            long now = System.currentTimeMillis();
            long lastActivity = screenShareActivityAt;
            if (activeScreenShareId != null && now - lastActivity <= SCREEN_SHARE_IDLE_TIMEOUT_MS
                    && !activeScreenShareId.equals(streamId)) {
                return json(Response.Status.CONFLICT, "{\"error\":\"Another PC is already sharing to this TV\"}");
            }
            activeScreenShareId = streamId;
            screenShareActivityAt = now;
            screenShareOfferVersion = 0;
            screenShareOfferSdp = null;
            screenShareAnswerSdp = null;
        }
        return json(Response.Status.OK, "{\"ok\":true}");
    }

    private Response receiveScreenShareOffer(IHTTPSession session) throws Exception {
        if (!authorized(session)) return json(Response.Status.UNAUTHORIZED, "{\"error\":\"Please login again\"}");
        JSONObject body = requestBody(session);
        String streamId = body.optString("streamId", "");
        String sdp = body.optString("sdp", "");
        if (!streamId.matches("[A-Za-z0-9_-]{12,80}") || sdp.isEmpty() || sdp.length() > 256_000) {
            return json(Response.Status.BAD_REQUEST, "{\"error\":\"Invalid screen-share offer\"}");
        }
        synchronized (SCREEN_SHARE_LOCK) {
            long now = System.currentTimeMillis();
            if (activeScreenShareId == null || !activeScreenShareId.equals(streamId)
                    || now - screenShareActivityAt > 15_000L) {
                return json(Response.Status.CONFLICT, "{\"error\":\"Screen-share session expired. Start sharing again.\"}");
            }
            screenShareOfferSdp = sdp;
            screenShareOfferVersion++;
            screenShareAnswerSdp = null;
            screenShareActivityAt = now;
        }
        return json(Response.Status.OK, "{\"ok\":true}");
    }

    private Response getScreenShareAnswer(IHTTPSession session) {
        if (!authorized(session)) return json(Response.Status.UNAUTHORIZED, "{\"error\":\"Please login again\"}");
        String streamId = session.getParms().get("streamId");
        long offerVersion;
        try { offerVersion = Long.parseLong(session.getParms().getOrDefault("version", "0")); }
        catch (Exception error) { return json(Response.Status.BAD_REQUEST, "{\"error\":\"Invalid screen-share offer version\"}"); }
        synchronized (SCREEN_SHARE_LOCK) {
            expireScreenShareLocked();
            if (activeScreenShareId == null || !activeScreenShareId.equals(streamId)
                    || offerVersion != screenShareOfferVersion) {
                return json(Response.Status.CONFLICT, "{\"error\":\"Screen-share session changed.\"}");
            }
            if (screenShareAnswerSdp == null) return json(Response.Status.OK, "{\"ready\":false}");
            JSONObject result = new JSONObject();
            try {
                result.put("ready", true);
                result.put("version", screenShareOfferVersion);
                result.put("sdp", screenShareAnswerSdp);
            } catch (Exception ignored) { }
            return json(Response.Status.OK, result.toString());
        }
    }

    private Response screenShareHeartbeat(IHTTPSession session) throws Exception {
        if (!authorized(session)) return json(Response.Status.UNAUTHORIZED, "{\"error\":\"Please login again\"}");
        JSONObject body = requestBody(session);
        String streamId = body.optString("streamId", "");
        synchronized (SCREEN_SHARE_LOCK) {
            expireScreenShareLocked();
            if (activeScreenShareId == null || !activeScreenShareId.equals(streamId)) {
                return json(Response.Status.CONFLICT, "{\"error\":\"Screen-share session expired.\"}");
            }
            screenShareActivityAt = System.currentTimeMillis();
        }
        return json(Response.Status.OK, "{\"ok\":true}");
    }

    private Response stopScreenShare(IHTTPSession session) throws Exception {
        if (!authorized(session)) return json(Response.Status.UNAUTHORIZED, "{\"error\":\"Please login again\"}");
        JSONObject body = requestBody(session);
        String streamId = body.optString("streamId", "");
        synchronized (SCREEN_SHARE_LOCK) {
            if (activeScreenShareId != null && activeScreenShareId.equals(streamId)) clearScreenShareLocked();
        }
        return json(Response.Status.OK, "{\"ok\":true}");
    }

    private Response saveMobileShareConfig(IHTTPSession session) throws Exception {
        if (!authorized(session)) return json(Response.Status.UNAUTHORIZED, "{\"error\":\"Please login again\"}");
        JSONObject body = requestBody(session);
        String code = body.optString("code", "");
        JSONObject config = body.optJSONObject("config");
        JSONArray targets = config == null ? null : config.optJSONArray("targets");
        if (!code.matches("[A-Fa-f0-9]{32}") || targets == null || targets.length() == 0 || targets.length() > 50) {
            return json(Response.Status.BAD_REQUEST, "{\"error\":\"Invalid mobile screen-share setup\"}");
        }
        for (int i = 0; i < targets.length(); i++) {
            JSONObject target = targets.optJSONObject(i);
            if (target == null || !target.optString("address", "").matches("[A-Za-z0-9:.%_-]{2,80}")
                    || target.optInt("port", 0) < 1 || target.optInt("port", 0) > 65535
                    || !target.optString("token", "").matches("[A-Fa-f0-9-]{16,80}")
                    || !target.optString("streamId", "").matches("[A-Za-z0-9_-]{12,80}")) {
                return json(Response.Status.BAD_REQUEST, "{\"error\":\"Invalid target in mobile screen-share setup\"}");
            }
        }
        long now = System.currentTimeMillis();
        MOBILE_SHARE_BOOTSTRAPS.entrySet().removeIf(entry -> entry.getValue().expiresAt <= now);
        if (MOBILE_SHARE_BOOTSTRAPS.size() >= 100) return json(Response.Status.SERVICE_UNAVAILABLE, "{\"error\":\"Too many pending mobile screen-share setups\"}");
        MOBILE_SHARE_BOOTSTRAPS.put(code, new MobileShareBootstrap(config, now + 120_000L));
        return json(Response.Status.OK, "{\"ok\":true}");
    }

    private Response getMobileShareConfig(IHTTPSession session) {
        String code = session.getParms().getOrDefault("code", "");
        if (!code.matches("[A-Fa-f0-9]{32}")) return json(Response.Status.BAD_REQUEST, "{\"error\":\"Invalid mobile screen-share code\"}");
        MobileShareBootstrap bootstrap = MOBILE_SHARE_BOOTSTRAPS.remove(code);
        if (bootstrap == null || bootstrap.expiresAt <= System.currentTimeMillis()) {
            return json(Response.Status.GONE, "{\"error\":\"Mobile screen-share setup expired. Start again from the CMS.\"}");
        }
        return json(Response.Status.OK, bootstrap.config.toString());
    }

    private Response deleteMobileShareConfig(IHTTPSession session) throws Exception {
        if (!authorized(session)) return json(Response.Status.UNAUTHORIZED, "{\"error\":\"Please login again\"}");
        String code = requestBody(session).optString("code", "");
        if (!code.matches("[A-Fa-f0-9]{32}")) return json(Response.Status.BAD_REQUEST, "{\"error\":\"Invalid mobile screen-share code\"}");
        MOBILE_SHARE_BOOTSTRAPS.remove(code);
        return json(Response.Status.OK, "{\"ok\":true}");
    }

    private boolean authorized(IHTTPSession session) {
        String token = session.getHeaders().get("x-cms-token");
        return token != null && authHandler.isSessionValid(token);
    }

    private Response asset(String name, String mimeType) throws IOException {
        return newChunkedResponse(Response.Status.OK, mimeType, context.getAssets().open(name));
    }

    private Response qrCode(IHTTPSession session) throws Exception {
        String host = session.getHeaders().get("host");
        if (host == null || host.trim().isEmpty()) host = "TV-IP:8081";
        BitMatrix matrix = new MultiFormatWriter().encode((secureOrigin ? "https://" : "http://") + host,
                BarcodeFormat.QR_CODE, 180, 180);
        Bitmap bitmap = Bitmap.createBitmap(180, 180, Bitmap.Config.ARGB_8888);
        for (int y = 0; y < 180; y++) for (int x = 0; x < 180; x++)
            bitmap.setPixel(x, y, matrix.get(x, y) ? 0xFF000000 : 0xFFFFFFFF);
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        bitmap.compress(Bitmap.CompressFormat.PNG, 100, output);
        bitmap.recycle();
        return newFixedLengthResponse(Response.Status.OK, "image/png", new ByteArrayInputStream(output.toByteArray()), output.size());
    }

    private Response deviceInfo() {
        DeviceProvider provider = deviceProvider;
        if (provider == null) return json(Response.Status.SERVICE_UNAVAILABLE, "{\"error\":\"Device info unavailable\"}");
        JSONObject snapshot = provider.snapshot();
        JSONArray devices = snapshot.optJSONArray("devices");
        if (devices != null) for (int index = 0; index < devices.length(); index++) {
            JSONObject device = devices.optJSONObject(index);
            if (device != null && device.optBoolean("self")) return json(Response.Status.OK, device.toString());
        }
        return json(Response.Status.SERVICE_UNAVAILABLE, "{\"error\":\"Device info unavailable\"}");
    }

    private Response deviceHealth(IHTTPSession session) {
        if (!authorized(session)) return json(Response.Status.UNAUTHORIZED, "{\"error\":\"Please login again\"}");
        try {
            JSONObject result = new JSONObject();
            result.put("appVersion", context.getPackageManager().getPackageInfo(context.getPackageName(), 0).versionName);
            result.put("checkedAt", System.currentTimeMillis());
            try {
                StatFs storage = new StatFs(Environment.getExternalStorageDirectory().getAbsolutePath());
                result.put("storageTotalBytes", storage.getTotalBytes());
                result.put("storageFreeBytes", storage.getAvailableBytes());
            } catch (Exception ignored) {
                result.put("storageTotalBytes", JSONObject.NULL);
                result.put("storageFreeBytes", JSONObject.NULL);
            }
            android.content.SharedPreferences preferences = context.getSharedPreferences("cms_library", Context.MODE_PRIVATE);
            JSONArray storedErrors = new JSONArray(preferences.getString("playback_error_log", "[]"));
            JSONArray freshErrors = new JSONArray();
            long errorCutoff = System.currentTimeMillis() - 15_000L;
            for (int index = 0; index < storedErrors.length(); index++) {
                JSONObject entry = storedErrors.optJSONObject(index);
                if (entry != null && entry.optLong("at", 0) > errorCutoff) freshErrors.put(entry);
            }
            if (freshErrors.length() != storedErrors.length()) {
                preferences.edit().putString("playback_error_log", freshErrors.toString()).apply();
            }
            result.put("playbackErrors", freshErrors);
            return json(Response.Status.OK, result.toString());
        } catch (Exception error) {
            return json(Response.Status.INTERNAL_ERROR, "{\"error\":\"TV health information is unavailable\"}");
        }
    }

    private Response json(Response.Status status, String value) { return newFixedLengthResponse(status, "application/json; charset=utf-8", value); }
    private Response cors(Response response) {
        response.addHeader("Access-Control-Allow-Origin", "*");
        response.addHeader("Access-Control-Allow-Headers", "Content-Type, X-CMS-TOKEN");
        response.addHeader("Access-Control-Allow-Methods", "GET, POST, DELETE, OPTIONS");
        response.addHeader("Access-Control-Allow-Private-Network", "true");
        response.addHeader("Cache-Control", "no-store, max-age=0");
        return response;
    }
    private String escape(String value) { return value == null ? "Unknown error" : value.replace("\\", "\\\\").replace("\"", "\\\""); }
}
