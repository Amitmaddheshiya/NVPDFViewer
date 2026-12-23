package com.nextview.pdfviewer;

import android.Manifest;
import android.content.Context;
import android.content.pm.PackageManager;
import android.graphics.ImageFormat;
import android.hardware.camera2.CameraAccessException;
import android.hardware.camera2.CameraCaptureSession;
import android.hardware.camera2.CameraCharacteristics;
import android.hardware.camera2.CameraDevice;
import android.hardware.camera2.CameraManager;
import android.hardware.camera2.CaptureRequest;
import android.media.Image;
import android.media.ImageReader;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.SystemClock;
import android.util.Size;
import android.view.Surface;
import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import com.facebook.react.bridge.ReactApplicationContext;
import com.google.mlkit.vision.common.InputImage;
import com.google.mlkit.vision.face.FaceDetection;
import com.google.mlkit.vision.face.FaceDetector;
import com.google.mlkit.vision.face.FaceDetectorOptions;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;

/** Native-only Camera2 + bundled ML Kit pipeline. Image pixels never cross the RN bridge. */
final class VisitorFaceDetectionEngine {
    private static volatile VisitorFaceDetectionEngine activeEngine;
    private static volatile Surface latestPreviewSurface;
    private volatile Surface previewSurface;
    static void setPreviewSurface(Surface surface) {
        latestPreviewSurface = surface;
        VisitorFaceDetectionEngine engine = activeEngine;
        if (engine != null) engine.replacePreviewSurface(surface);
    }
    private synchronized void replacePreviewSurface(Surface surface) {
        previewSurface = surface;
        if (running && camera != null) {
            if (captureSession != null) {
                try { captureSession.stopRepeating(); } catch (Exception ignored) { }
                try { captureSession.close(); } catch (Exception ignored) { }
                captureSession = null;
            }
            createPreviewSession(camera);
        }
    }
    interface Listener {
        void onStatus(String state, String cameraId, String message);
        void onPresence(String state, long timestampMs);
    }

    private static final long FRAME_INTERVAL_MS = 300;
    private static final long RETRY_INTERVAL_MS = 2500;
    private final Context context;
    private final ReactApplicationContext reactContext;
    private final CameraManager cameraManager;
    private final Listener listener;
    private final Handler mainHandler = new Handler(android.os.Looper.getMainLooper());
    private final ExecutorService visionExecutor = Executors.newSingleThreadExecutor();
    private final AtomicBoolean frameInFlight = new AtomicBoolean(false);
    private final FaceDetector detector;
    private HandlerThread cameraThread;
    private Handler cameraHandler;
    private CameraDevice camera;
    private CameraCaptureSession captureSession;
    private ImageReader imageReader;
    private CameraManager.AvailabilityCallback availabilityCallback;
    private final Runnable retryRunnable;
    private String cameraId;
    private boolean running;
    private boolean opening;
    private boolean closed;
    private int rotationDegrees;
    private long lastFrameAt;
    private long firstFaceAt;
    private long lastFaceAt;
    private long cooldownUntil;
    private boolean visitorPresent;
    private long arrivalDebounceMs = 1100;
    private long visitorGoneMs = 4500;
    private long cooldownMs = 15000;

    VisitorFaceDetectionEngine(ReactApplicationContext context, Listener listener) {
        this.reactContext = context;
        this.context = context.getApplicationContext();
        this.listener = listener;
        activeEngine = this;
        previewSurface = latestPreviewSurface;
        this.cameraManager = (CameraManager) context.getSystemService(Context.CAMERA_SERVICE);
        this.retryRunnable = () -> {
            synchronized (VisitorFaceDetectionEngine.this) {
                if (!running || closed) return;
                if (ContextCompat.checkSelfPermission(this.context, Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
                    stopInternal(); emitStatus("permission_required", "Camera permission was revoked. Grant it again in Android Settings."); return;
                }
                openCamera();
            }
        };
        FaceDetectorOptions options = new FaceDetectorOptions.Builder()
                .setPerformanceMode(FaceDetectorOptions.PERFORMANCE_MODE_FAST)
                .setLandmarkMode(FaceDetectorOptions.LANDMARK_MODE_NONE)
                .setClassificationMode(FaceDetectorOptions.CLASSIFICATION_MODE_NONE)
                .setContourMode(FaceDetectorOptions.CONTOUR_MODE_NONE)
                .enableTracking()
                .build();
        this.detector = FaceDetection.getClient(options);
    }

    synchronized void start(String preferredCameraId, long arrivalMs, long goneMs, long cooldown) {
        if (closed) { emitStatus("error", "Detection engine has already been closed."); return; }
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
            emitStatus("permission_required", "Camera permission was revoked or has not been granted."); return;
        }
        if (running) { emitStatus(camera == null ? "reconnecting" : "running", "Face detection is already active."); return; }
        running = true;
        arrivalDebounceMs = clamp(arrivalMs, 300, 5000, 1100);
        visitorGoneMs = clamp(goneMs, 1000, 30000, 4500);
        cooldownMs = clamp(cooldown, 0, 120000, 15000);
        visitorPresent = false; firstFaceAt = 0; lastFaceAt = 0; cooldownUntil = 0;
        cameraThread = new HandlerThread("NVVisitorCamera"); cameraThread.start(); cameraHandler = new Handler(cameraThread.getLooper());
        try {
            cameraId = preferredCameraId == null || preferredCameraId.trim().isEmpty() ? chooseCamera() : preferredCameraId;
            if (cameraId == null) { running = false; emitStatus("unavailable", "Android did not expose a camera through Camera2."); return; }
            availabilityCallback = new CameraManager.AvailabilityCallback() {
                @Override public void onCameraAvailable(@NonNull String id) {
                    synchronized (VisitorFaceDetectionEngine.this) { if (id.equals(cameraId) && running && camera == null) openCamera(); }
                }
                @Override public void onCameraUnavailable(@NonNull String id) { if (id.equals(cameraId) && running && camera != null) emitStatus("busy", "Camera is temporarily in use by Android or another app."); }
            };
            cameraManager.registerAvailabilityCallback(availabilityCallback, cameraHandler);
            emitStatus("starting", "Starting on-device face detection.");
            openCamera();
        } catch (Exception e) {
            stopInternal(); emitStatus("error", safeMessage(e, "Could not start Android camera."));
        }
    }

    synchronized void stop(String reason) {
        if (!running && cameraThread == null) { emitStatus("stopped", reason == null ? "Face detection stopped." : reason); return; }
        stopInternal();
        emitStatus("stopped", reason == null ? "Face detection stopped." : reason);
    }

    synchronized boolean isRunning() { return running; }

    private String chooseCamera() throws CameraAccessException {
        boolean tv = context.getPackageManager().hasSystemFeature("android.software.leanback");
        String fallback = null;
        for (String id : cameraManager.getCameraIdList()) {
            Integer facing = cameraManager.getCameraCharacteristics(id).get(CameraCharacteristics.LENS_FACING);
            if (fallback == null) fallback = id;
            if (tv && facing != null && facing == CameraCharacteristics.LENS_FACING_EXTERNAL) return id;
            if (!tv && facing != null && facing == CameraCharacteristics.LENS_FACING_FRONT) return id;
        }
        return fallback;
    }

    private void openCamera() {
        if (!running || closed || camera != null || opening) return;
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
            stopInternal(); emitStatus("permission_required", "Camera permission is off. Grant it again in Android Settings."); return;
        }
        try {
            CameraCharacteristics characteristics = cameraManager.getCameraCharacteristics(cameraId);
            android.hardware.camera2.params.StreamConfigurationMap map = characteristics.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP);
            if (map == null) { stopInternal(); emitStatus("unavailable", "The camera driver did not report video stream sizes."); return; }
            Size size = chooseSize(map.getOutputSizes(ImageFormat.YUV_420_888));
            if (size == null) { stopInternal(); emitStatus("unavailable", "The camera has no supported YUV frame size for face detection."); return; }
            Integer sensor = characteristics.get(CameraCharacteristics.SENSOR_ORIENTATION);
            rotationDegrees = sensor == null ? 0 : sensor;
            android.app.Activity activity = reactContext.getCurrentActivity();
            if (activity != null) {
                int rotation = activity.getWindowManager().getDefaultDisplay().getRotation();
                int displayDegrees = rotation == Surface.ROTATION_90 ? 90 : rotation == Surface.ROTATION_180 ? 180 : rotation == Surface.ROTATION_270 ? 270 : 0;
                Integer facing = characteristics.get(CameraCharacteristics.LENS_FACING);
                rotationDegrees = facing != null && facing == CameraCharacteristics.LENS_FACING_FRONT
                        ? (rotationDegrees + displayDegrees) % 360
                        : (rotationDegrees - displayDegrees + 360) % 360;
            }
            imageReader = ImageReader.newInstance(size.getWidth(), size.getHeight(), ImageFormat.YUV_420_888, 2);
            imageReader.setOnImageAvailableListener(this::onImageAvailable, cameraHandler);
            opening = true;
            cameraManager.openCamera(cameraId, new CameraDevice.StateCallback() {
                @Override public void onOpened(@NonNull CameraDevice opened) {
                    synchronized (VisitorFaceDetectionEngine.this) {
                        opening = false;
                        if (!running || closed) { opened.close(); return; }
                        camera = opened;
                        createPreviewSession(opened);
                    }
                }
                @Override public void onDisconnected(@NonNull CameraDevice disconnected) {
                    synchronized (VisitorFaceDetectionEngine.this) {
                        opening = false;
                        if (camera == disconnected) camera = null;
                        disconnected.close(); releaseSessionAndReader();
                        if (running) handleCameraLoss("Camera disconnected. Waiting for it to reconnect.");
                    }
                }
                @Override public void onError(@NonNull CameraDevice failed, int error) {
                    synchronized (VisitorFaceDetectionEngine.this) {
                        opening = false;
                        if (camera == failed) camera = null;
                        failed.close(); releaseSessionAndReader();
                        if (!running) return;
                        if (ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
                            stopInternal(); emitStatus("permission_required", "Camera permission was revoked. Grant it again in Android Settings.");
                        } else handleCameraLoss("Camera error " + error + ". Retrying automatically.");
                    }
                }
            }, cameraHandler);
        } catch (SecurityException e) {
            opening = false;
            stopInternal(); emitStatus("permission_required", "Camera permission was revoked. Grant it again in Android Settings.");
        } catch (Exception e) {
            opening = false;
            releaseSessionAndReader(); handleCameraLoss(safeMessage(e, "Could not open the camera."));
        }
    }

    private Size chooseSize(Size[] sizes) {
        if (sizes == null || sizes.length == 0) return null;
        Size best = null; long bestDistance = Long.MAX_VALUE;
        for (Size size : sizes) {
            if (size.getWidth() > 1280 || size.getHeight() > 720) continue;
            long distance = Math.abs((long) size.getWidth() * size.getHeight() - 640L * 480L);
            if (distance < bestDistance) { best = size; bestDistance = distance; }
        }
        return best == null ? sizes[0] : best;
    }

    private void createPreviewSession(CameraDevice opened) {
        if (!running || imageReader == null) return;
        try {
            java.util.ArrayList<Surface> outputs = new java.util.ArrayList<>();
            outputs.add(imageReader.getSurface());
            Surface preview = previewSurface;
            if (preview != null && preview.isValid()) outputs.add(preview);
            opened.createCaptureSession(outputs, new CameraCaptureSession.StateCallback() {
                @Override public void onConfigured(@NonNull CameraCaptureSession session) {
                    synchronized (VisitorFaceDetectionEngine.this) {
                        if (!running || camera != opened) { session.close(); return; }
                        captureSession = session;
                        try {
                            CaptureRequest.Builder request = opened.createCaptureRequest(CameraDevice.TEMPLATE_PREVIEW);
                            request.addTarget(imageReader.getSurface());
                            if (preview != null && preview.isValid()) request.addTarget(preview);
                            request.set(CaptureRequest.CONTROL_MODE, CaptureRequest.CONTROL_MODE_AUTO);
                            session.setRepeatingRequest(request.build(), null, cameraHandler);
                            emitStatus("running", "Camera frames are being checked locally. Image data stays on this device.");
                        } catch (Exception e) { handleCameraLoss(safeMessage(e, "Could not start camera frame capture.")); }
                    }
                }
                @Override public void onConfigureFailed(@NonNull CameraCaptureSession session) {
                    session.close(); synchronized (VisitorFaceDetectionEngine.this) { releaseSessionAndReader(); handleCameraLoss("Android could not configure a face-detection camera stream."); }
                }
            }, cameraHandler);
        } catch (Exception e) { releaseSessionAndReader(); handleCameraLoss(safeMessage(e, "Could not configure camera frames.")); }
    }

    private void onImageAvailable(ImageReader source) {
        Image image;
        try { image = source.acquireLatestImage(); }
        catch (SecurityException e) {
            synchronized (this) {
                if (running && ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
                    stopInternal(); emitStatus("permission_required", "Camera permission was revoked. Grant it again in Android Settings.");
                }
            }
            return;
        } catch (Exception e) { return; }
        if (image == null) return;
        long now = SystemClock.elapsedRealtime();
        if (!running || now - lastFrameAt < FRAME_INTERVAL_MS || !frameInFlight.compareAndSet(false, true)) { image.close(); return; }
        lastFrameAt = now;
        try {
            InputImage input = InputImage.fromMediaImage(image, rotationDegrees);
            detector.process(input)
                    .addOnSuccessListener(visionExecutor, faces -> {
                        updatePresence(!faces.isEmpty());
                    })
                    .addOnFailureListener(visionExecutor, error -> emitStatus("running", "Face detector skipped a frame: " + safeMessage(error, "unknown detector error")))
                    .addOnCompleteListener(visionExecutor, task -> { try { image.close(); } catch (Exception ignored) {} frameInFlight.set(false); });
        } catch (Exception e) { try { image.close(); } catch (Exception ignored) {} frameInFlight.set(false); }
    }

    private synchronized void updatePresence(boolean hasFace) {
        if (!running) return;
        long now = SystemClock.elapsedRealtime();
        if (hasFace) {
            lastFaceAt = now;
            if (visitorPresent) return;
            if (now < cooldownUntil) { firstFaceAt = 0; return; }
            if (firstFaceAt == 0) firstFaceAt = now;
            if (now - firstFaceAt >= arrivalDebounceMs) {
                visitorPresent = true;
                listener.onPresence("present", System.currentTimeMillis());
            }
        } else {
            firstFaceAt = 0;
            if (visitorPresent && now - lastFaceAt >= visitorGoneMs) {
                visitorPresent = false;
                cooldownUntil = now + cooldownMs;
                listener.onPresence("left", System.currentTimeMillis());
            }
        }
    }

    private void handleCameraLoss(String message) {
        if (!running) return;
        opening = false;
        if (camera != null) { try { camera.close(); } catch (Exception ignored) {} camera = null; }
        releaseSessionAndReader();
        if (visitorPresent) {
            visitorPresent = false; firstFaceAt = 0; lastFaceAt = 0;
            cooldownUntil = SystemClock.elapsedRealtime() + cooldownMs;
            listener.onPresence("unknown", System.currentTimeMillis());
        }
        emitStatus("reconnecting", message);
        if (cameraHandler != null) cameraHandler.removeCallbacks(retryRunnable);
        if (cameraHandler != null) cameraHandler.postDelayed(retryRunnable, RETRY_INTERVAL_MS);
    }

    private void releaseSessionAndReader() {
        if (captureSession != null) { try { captureSession.stopRepeating(); } catch (Exception ignored) {} try { captureSession.close(); } catch (Exception ignored) {} captureSession = null; }
        if (imageReader != null) { try { imageReader.close(); } catch (Exception ignored) {} imageReader = null; }
    }

    private void stopInternal() {
        running = false;
        opening = false;
        if (cameraHandler != null) cameraHandler.removeCallbacksAndMessages(null);
        if (availabilityCallback != null) { try { cameraManager.unregisterAvailabilityCallback(availabilityCallback); } catch (Exception ignored) {} availabilityCallback = null; }
        if (camera != null) { try { camera.close(); } catch (Exception ignored) {} camera = null; }
        releaseSessionAndReader();
        if (cameraThread != null) { cameraThread.quitSafely(); cameraThread = null; cameraHandler = null; }
        frameInFlight.set(false); firstFaceAt = 0; lastFaceAt = 0; visitorPresent = false;
    }

    synchronized void close() {
        stopInternal(); closed = true; detector.close(); visionExecutor.shutdownNow();
        if (activeEngine == this) activeEngine = null;
    }

    private void emitStatus(String state, String message) { listener.onStatus(state, cameraId, message); }
    private static long clamp(long value, long min, long max, long fallback) { return value < min || value > max ? fallback : value; }
    private static String safeMessage(Exception error, String fallback) { return error.getMessage() == null || error.getMessage().trim().isEmpty() ? fallback : error.getMessage(); }
}
