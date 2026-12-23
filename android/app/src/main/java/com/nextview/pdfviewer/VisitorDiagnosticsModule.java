package com.nextview.pdfviewer;

import android.Manifest;
import android.content.Context;
import android.content.pm.PackageManager;
import android.hardware.camera2.CameraAccessException;
import android.hardware.camera2.CameraCharacteristics;
import android.hardware.camera2.CameraDevice;
import android.hardware.camera2.CameraManager;
import android.media.AudioFormat;
import android.media.AudioRecord;
import android.media.MediaRecorder;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.speech.tts.TextToSpeech;
import android.speech.tts.UtteranceProgressListener;
import android.speech.tts.Voice;
import android.net.Uri;
import android.util.Base64;
import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import com.facebook.react.bridge.Arguments;
import com.facebook.react.bridge.Promise;
import com.facebook.react.bridge.ReactApplicationContext;
import com.facebook.react.bridge.ReactContextBaseJavaModule;
import com.facebook.react.bridge.ReadableMap;
import com.facebook.react.bridge.WritableArray;
import com.facebook.react.bridge.WritableMap;
import com.facebook.react.modules.core.DeviceEventManagerModule;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;

/** On-device hardware checks used by the Visitor Assistant compatibility page. */
public final class VisitorDiagnosticsModule extends ReactContextBaseJavaModule {
    private static final String VISITOR_PREFS = "nv_visitor_assistant";
    private static final String WELCOME_MESSAGE_KEY = "welcome_message";
    private static final String WELCOME_LANGUAGE_KEY = "welcome_language";
    private static final String CAMERA_FACING_KEY = "camera_facing";
    private static final String WALL_TITLE_KEY = "wall_title";
    private static final String WALL_SUBTITLE_KEY = "wall_subtitle";
    private static final String WALL_TEXT_COLOR_KEY = "wall_text_color";
    private static final String CORNER_FRAME_STYLE_KEY = "corner_frame_style";
    private static final String CORNER_FRAME_COLOR_KEY = "corner_frame_color";
    private static final String WALL_LOGO_URI_KEY = "wall_logo_uri";
    private static final String DEFAULT_WELCOME_MESSAGE = "Welcome to NextView, sir.";
    private static final String DEFAULT_WELCOME_LANGUAGE = "en-IN";
    private static final String DEFAULT_WALL_TITLE = "NEXTVIEW · WELCOME WALL";
    private static final String DEFAULT_WALL_SUBTITLE = "Capture this moment · #NextViewWelcome";
    private static final String DEFAULT_WALL_TEXT_COLOR = "#FFFFFF";
    private static final String DEFAULT_CORNER_FRAME_STYLE = "neon";
    private static final String DEFAULT_CORNER_FRAME_COLOR = "#73F7E1";
    private final ExecutorService cameraExecutor = Executors.newSingleThreadExecutor();
    private TextToSpeech tts;
    private boolean ttsReady;
    private final List<TtsReady> ttsWaiters = new ArrayList<>();
    private final VisitorFaceDetectionEngine faceEngine;

    VisitorDiagnosticsModule(ReactApplicationContext context) {
        super(context);
        faceEngine = new VisitorFaceDetectionEngine(context, new VisitorFaceDetectionEngine.Listener() {
            @Override public void onStatus(String state, String cameraId, String message) {
                WritableMap event = Arguments.createMap(); event.putString("state", state); event.putString("message", message);
                if (cameraId == null) event.putNull("cameraId"); else event.putString("cameraId", cameraId);
                emit("visitorDetectionStatus", event);
            }
            @Override public void onPresence(String state, long timestampMs) {
                WritableMap event = Arguments.createMap(); event.putString("state", state); event.putDouble("timestampMs", timestampMs);
                emit("visitorPresence", event);
            }
        });
    }

    @NonNull @Override public String getName() { return "VisitorDiagnosticsModule"; }

    @Override public void invalidate() {
        if (tts != null) { tts.shutdown(); tts = null; }
        synchronized (this) { ttsReady = false; ttsWaiters.clear(); }
        faceEngine.close();
        cameraExecutor.shutdownNow();
        super.invalidate();
    }

    private void emit(String eventName, WritableMap event) {
        try { getReactApplicationContext().getJSModule(DeviceEventManagerModule.RCTDeviceEventEmitter.class).emit(eventName, event); }
        catch (Exception ignored) { }
    }

    @com.facebook.react.bridge.ReactMethod public void addListener(String eventName) { }
    @com.facebook.react.bridge.ReactMethod public void removeListeners(Integer count) { }

    @com.facebook.react.bridge.ReactMethod
    public void startFaceDetection(String preferredCameraId, ReadableMap options, Promise promise) {
        if (ContextCompat.checkSelfPermission(getReactApplicationContext(), Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
            promise.reject("CAMERA_PERMISSION_REQUIRED", "Grant camera permission before starting face detection."); return;
        }
        long arrival = options != null && options.hasKey("arrivalDebounceMs") ? (long) options.getDouble("arrivalDebounceMs") : 1100;
        long gone = options != null && options.hasKey("visitorGoneMs") ? (long) options.getDouble("visitorGoneMs") : 4500;
        long cooldown = options != null && options.hasKey("cooldownMs") ? (long) options.getDouble("cooldownMs") : 15000;
        faceEngine.start(preferredCameraId, arrival, gone, cooldown);
        WritableMap result = Arguments.createMap(); result.putBoolean("started", faceEngine.isRunning());
        promise.resolve(result);
    }

    @com.facebook.react.bridge.ReactMethod
    public void stopFaceDetection(Promise promise) {
        faceEngine.stop("Face detection stopped by the user.");
        promise.resolve(true);
    }

    @com.facebook.react.bridge.ReactMethod
    public void getDeviceInfo(Promise promise) {
        try {
            WritableMap result = Arguments.createMap();
            result.putString("manufacturer", Build.MANUFACTURER == null ? "Unknown" : Build.MANUFACTURER);
            result.putString("model", Build.MODEL == null ? "Unknown" : Build.MODEL);
            result.putString("device", Build.DEVICE == null ? "Unknown" : Build.DEVICE);
            result.putInt("androidApi", Build.VERSION.SDK_INT);
            result.putBoolean("television", getReactApplicationContext().getPackageManager().hasSystemFeature("android.software.leanback"));
            result.putBoolean("cameraPermission", ContextCompat.checkSelfPermission(getReactApplicationContext(), Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED);
            result.putBoolean("microphonePermission", ContextCompat.checkSelfPermission(getReactApplicationContext(), Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED);
            promise.resolve(result);
        } catch (Exception e) { promise.reject("DEVICE_INFO_FAILED", e); }
    }

    @com.facebook.react.bridge.ReactMethod
    public void listCameras(Promise promise) {
        if (ContextCompat.checkSelfPermission(getReactApplicationContext(), Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
            promise.reject("CAMERA_PERMISSION_REQUIRED", "Camera permission is required to inspect available cameras."); return;
        }
        try {
            CameraManager manager = (CameraManager) getReactApplicationContext().getSystemService(Context.CAMERA_SERVICE);
            WritableArray list = Arguments.createArray();
            for (String id : manager.getCameraIdList()) {
                CameraCharacteristics c = manager.getCameraCharacteristics(id);
                Integer lens = c.get(CameraCharacteristics.LENS_FACING);
                android.util.Size[] sizes = null;
                android.hardware.camera2.params.StreamConfigurationMap map = c.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP);
                if (map != null) sizes = map.getOutputSizes(android.graphics.SurfaceTexture.class);
                WritableMap item = Arguments.createMap();
                item.putString("id", id);
                item.putString("facing", lens == null ? "unknown" : lens == CameraCharacteristics.LENS_FACING_FRONT ? "front" : lens == CameraCharacteristics.LENS_FACING_BACK ? "back" : "external");
                item.putBoolean("external", lens != null && lens == CameraCharacteristics.LENS_FACING_EXTERNAL);
                WritableArray outputs = Arguments.createArray();
                if (sizes != null) {
                    List<android.util.Size> ordered = new ArrayList<>(); Collections.addAll(ordered, sizes);
                    Collections.sort(ordered, Comparator.comparingLong(s -> (long) s.getWidth() * s.getHeight()));
                    for (android.util.Size size : ordered) {
                        WritableMap entry = Arguments.createMap(); entry.putInt("width", size.getWidth()); entry.putInt("height", size.getHeight()); outputs.pushMap(entry);
                    }
                }
                item.putArray("previewSizes", outputs); list.pushMap(item);
            }
            promise.resolve(list);
        } catch (CameraAccessException e) { promise.reject("CAMERA_ENUMERATION_FAILED", e); }
        catch (Exception e) { promise.reject("CAMERA_ENUMERATION_FAILED", e); }
    }

    @com.facebook.react.bridge.ReactMethod
    public void testCamera(String cameraId, Promise promise) {
        if (ContextCompat.checkSelfPermission(getReactApplicationContext(), Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
            promise.reject("CAMERA_PERMISSION_REQUIRED", "Camera permission is required to open the camera."); return;
        }
        try {
            CameraManager manager = (CameraManager) getReactApplicationContext().getSystemService(Context.CAMERA_SERVICE);
            AtomicBoolean completed = new AtomicBoolean(false);
            manager.openCamera(cameraId, cameraExecutor, new CameraDevice.StateCallback() {
                private void finish(boolean ok, String message) {
                    if (!completed.compareAndSet(false, true)) return;
                    WritableMap result = Arguments.createMap(); result.putBoolean("opened", ok); result.putString("message", message);
                    promise.resolve(result);
                }
                @Override public void onOpened(@NonNull CameraDevice camera) { camera.close(); finish(true, "Camera opened successfully and was closed after the access check."); }
                @Override public void onDisconnected(@NonNull CameraDevice camera) { camera.close(); finish(false, "Camera disconnected while opening. Reconnect it and retry."); }
                @Override public void onError(@NonNull CameraDevice camera, int error) { camera.close(); finish(false, "Android camera open failed (code " + error + ")."); }
            });
            new Handler(Looper.getMainLooper()).postDelayed(() -> {
                if (completed.compareAndSet(false, true)) { WritableMap result = Arguments.createMap(); result.putBoolean("opened", false); result.putString("message", "Camera open timed out. Check USB power, camera compatibility, and TV firmware."); promise.resolve(result); }
            }, 5000);
        } catch (Exception e) { promise.reject("CAMERA_OPEN_FAILED", e); }
    }

    @com.facebook.react.bridge.ReactMethod
    public void testMicrophone(Promise promise) {
        if (ContextCompat.checkSelfPermission(getReactApplicationContext(), Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            promise.reject("MIC_PERMISSION_REQUIRED", "Microphone permission is required to test audio input."); return;
        }
        new Thread(() -> {
            AudioRecord recorder = null;
            try {
                int sampleRate = 16000;
                int min = AudioRecord.getMinBufferSize(sampleRate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT);
                if (min <= 0) throw new IllegalStateException("Android did not report a usable microphone buffer.");
                recorder = new AudioRecord(MediaRecorder.AudioSource.MIC, sampleRate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, Math.max(min, sampleRate));
                if (recorder.getState() != AudioRecord.STATE_INITIALIZED) throw new IllegalStateException("Android could not initialize microphone input.");
                recorder.startRecording();
                short[] samples = new short[2048]; double sum = 0; long count = 0; int reads = 0;
                long until = System.currentTimeMillis() + 1100;
                while (System.currentTimeMillis() < until) {
                    int n = recorder.read(samples, 0, samples.length);
                    if (n > 0) { reads += n; for (int i = 0; i < n; i++) { sum += (double) samples[i] * samples[i]; count++; } }
                }
                recorder.stop(); recorder.release(); recorder = null;
                double rms = count == 0 ? 0 : Math.sqrt(sum / count);
                WritableMap result = Arguments.createMap(); result.putBoolean("captured", reads > 0); result.putDouble("rms", rms);
                result.putString("message", reads == 0 ? "No microphone samples received." : rms < 18 ? "Audio input is available, but the room was quiet. Speak near the microphone and retry." : "Microphone captured live audio. No audio was saved.");
                promise.resolve(result);
            } catch (Exception e) { if (recorder != null) { try { recorder.release(); } catch (Exception ignored) {} } promise.reject("MIC_TEST_FAILED", e); }
        }, "visitor-mic-check").start();
    }

    @com.facebook.react.bridge.ReactMethod
    public void checkOfflineVoices(Promise promise) {
        getTts(new TtsReady() { @Override public void ready(TextToSpeech engine, int status) {
            if (status != TextToSpeech.SUCCESS || engine == null) { promise.reject("TTS_INIT_FAILED", "Android text-to-speech engine could not start."); return; }
            try {
                WritableArray voices = Arguments.createArray();
                Set<Voice> available = engine.getVoices();
                if (available != null) for (Voice voice : available) {
                    if (voice.isNetworkConnectionRequired()) continue;
                    Locale locale = voice.getLocale(); String language = locale.getLanguage();
                    if (!"hi".equals(language) && !"en".equals(language)) continue;
                    WritableMap item = Arguments.createMap(); item.putString("name", voice.getName()); item.putString("locale", locale.toLanguageTag()); item.putString("language", "hi".equals(language) ? "Hindi" : "English"); item.putInt("quality", voice.getQuality()); voices.pushMap(item);
                }
                promise.resolve(voices);
            } catch (Exception e) { promise.reject("TTS_VOICE_CHECK_FAILED", e); }
        }});
    }

    @com.facebook.react.bridge.ReactMethod
    public void speakOfflineSample(String languageCode, Promise promise) {
        getTts(new TtsReady() { @Override public void ready(TextToSpeech engine, int status) {
            if (status != TextToSpeech.SUCCESS || engine == null) { promise.reject("TTS_INIT_FAILED", "Android text-to-speech engine could not start."); return; }
            Locale requested = "hi".equalsIgnoreCase(languageCode) ? new Locale("hi", "IN") : new Locale("en", "IN");
            Voice selected = null; Set<Voice> available = engine.getVoices();
            if (available != null) for (Voice voice : available) if (!voice.isNetworkConnectionRequired() && voice.getLocale().getLanguage().equals(requested.getLanguage())) { selected = voice; break; }
            if (selected == null) { promise.reject("OFFLINE_VOICE_MISSING", "No offline " + ("hi".equals(requested.getLanguage()) ? "Hindi" : "English") + " voice is installed on this device."); return; }
            engine.setVoice(selected);
            int result = engine.speak("hi".equals(requested.getLanguage()) ? "Namaste. Hindi offline voice test." : "Hello. Offline voice test.", TextToSpeech.QUEUE_FLUSH, null, "visitor-offline-test");
            if (result == TextToSpeech.ERROR) promise.reject("TTS_SPEAK_FAILED", "The offline voice could not speak."); else promise.resolve(true);
        }});
    }

    @com.facebook.react.bridge.ReactMethod
    public void getWelcomeConfig(Promise promise) {
        try {
            android.content.SharedPreferences prefs = getReactApplicationContext().getSharedPreferences(VISITOR_PREFS, Context.MODE_PRIVATE);
            WritableMap result = Arguments.createMap();
            result.putString("message", prefs.getString(WELCOME_MESSAGE_KEY, DEFAULT_WELCOME_MESSAGE));
            result.putString("language", prefs.getString(WELCOME_LANGUAGE_KEY, DEFAULT_WELCOME_LANGUAGE));
            result.putString("cameraFacing", prefs.getString(CAMERA_FACING_KEY, "back"));
            result.putString("wallTitle", prefs.getString(WALL_TITLE_KEY, DEFAULT_WALL_TITLE));
            result.putString("wallSubtitle", prefs.getString(WALL_SUBTITLE_KEY, DEFAULT_WALL_SUBTITLE));
            result.putString("wallTextColor", prefs.getString(WALL_TEXT_COLOR_KEY, DEFAULT_WALL_TEXT_COLOR));
            result.putString("cornerFrameStyle", prefs.getString(CORNER_FRAME_STYLE_KEY, prefs.getString("wall_frame_style", DEFAULT_CORNER_FRAME_STYLE)));
            result.putString("cornerFrameColor", prefs.getString(CORNER_FRAME_COLOR_KEY, prefs.getString("wall_frame_color", DEFAULT_CORNER_FRAME_COLOR)));
            String logoUri = prefs.getString(WALL_LOGO_URI_KEY, null);
            if (logoUri == null) result.putNull("wallLogoUri"); else result.putString("wallLogoUri", logoUri);
            promise.resolve(result);
        } catch (Exception e) { promise.reject("WELCOME_CONFIG_READ_FAILED", e); }
    }

    @com.facebook.react.bridge.ReactMethod
    public void saveWelcomeConfig(String message, String language, String cameraFacing, String wallTitle, String wallSubtitle,
                                  String wallTextColor, String cornerFrameStyle, String cornerFrameColor, String logoBase64, Promise promise) {
        String cleanMessage = message == null ? "" : message.trim();
        String cleanLanguage = language == null ? "" : language.trim();
        if (cleanMessage.isEmpty() || cleanMessage.length() > 180) {
            promise.reject("WELCOME_CONFIG_INVALID", "Welcome message must contain 1 to 180 characters."); return;
        }
        if (!"en-IN".equals(cleanLanguage) && !"hi-IN".equals(cleanLanguage)) {
            promise.reject("WELCOME_CONFIG_LANGUAGE_INVALID", "Choose Hindi (India) or English (India)."); return;
        }
        String cleanFacing = cameraFacing == null ? "back" : cameraFacing.trim().toLowerCase(Locale.ROOT);
        if (!"front".equals(cleanFacing) && !"back".equals(cleanFacing)) {
            promise.reject("WELCOME_CAMERA_INVALID", "Choose the front or back camera."); return;
        }
        String cleanTitle = wallTitle == null ? "" : wallTitle.trim();
        String cleanSubtitle = wallSubtitle == null ? "" : wallSubtitle.trim();
        String cleanTextColor = normalizeColor(wallTextColor);
        String cleanFrameColor = normalizeColor(cornerFrameColor);
        String cleanFrameStyle = cornerFrameStyle == null ? "" : cornerFrameStyle.trim().toLowerCase(Locale.ROOT);
        if (cleanTitle.isEmpty() || cleanTitle.length() > 48 || cleanSubtitle.isEmpty() || cleanSubtitle.length() > 72) {
            promise.reject("WELCOME_WALL_TEXT_INVALID", "Welcome wall title must be 1–48 characters and subtitle 1–72 characters."); return;
        }
        if (cleanTextColor == null || cleanFrameColor == null) {
            promise.reject("WELCOME_WALL_COLOR_INVALID", "Choose valid text and corner frame colors."); return;
        }
        if (!"neon".equals(cleanFrameStyle) && !"double".equals(cleanFrameStyle) && !"dashed".equals(cleanFrameStyle) && !"full".equals(cleanFrameStyle)) {
            promise.reject("WELCOME_WALL_FRAME_INVALID", "Choose a supported welcome wall frame style."); return;
        }
        try {
            android.content.SharedPreferences prefs = getReactApplicationContext().getSharedPreferences(VISITOR_PREFS, Context.MODE_PRIVATE);
            String logoUri = persistWelcomeLogo(logoBase64, prefs.getString(WALL_LOGO_URI_KEY, null));
            prefs.edit()
                    .putString(WELCOME_MESSAGE_KEY, cleanMessage)
                    .putString(WELCOME_LANGUAGE_KEY, cleanLanguage)
                    .putString(CAMERA_FACING_KEY, cleanFacing)
                    .putString(WALL_TITLE_KEY, cleanTitle)
                    .putString(WALL_SUBTITLE_KEY, cleanSubtitle)
                    .putString(WALL_TEXT_COLOR_KEY, cleanTextColor)
                    .putString(CORNER_FRAME_STYLE_KEY, cleanFrameStyle)
                    .putString(CORNER_FRAME_COLOR_KEY, cleanFrameColor)
                    .putString(WALL_LOGO_URI_KEY, logoUri)
                    .apply();
            WritableMap event = Arguments.createMap(); event.putString("message", cleanMessage); event.putString("language", cleanLanguage); event.putString("cameraFacing", cleanFacing);
            event.putString("wallTitle", cleanTitle); event.putString("wallSubtitle", cleanSubtitle);
            event.putString("wallTextColor", cleanTextColor); event.putString("cornerFrameStyle", cleanFrameStyle); event.putString("cornerFrameColor", cleanFrameColor);
            if (logoUri == null) event.putNull("wallLogoUri"); else event.putString("wallLogoUri", logoUri);
            emit("visitorWelcomeConfigChanged", event);
            promise.resolve(true);
        } catch (Exception e) { promise.reject("WELCOME_CONFIG_SAVE_FAILED", e); }
    }

    private String persistWelcomeLogo(String encoded, String existingUri) throws Exception {
        if (encoded == null || encoded.trim().isEmpty()) return existingUri;
        if (encoded.length() > 650000) throw new IllegalArgumentException("Logo is too large. Choose a small image (maximum 256 × 256 pixels after resizing).");
        byte[] bytes = Base64.decode(encoded, Base64.DEFAULT);
        if (bytes.length == 0 || bytes.length > 480000) throw new IllegalArgumentException("Logo image is too large. Choose a smaller logo.");
        java.io.File destination = new java.io.File(getReactApplicationContext().getFilesDir(), "welcome-wall-logo.png");
        java.io.File temporary = new java.io.File(getReactApplicationContext().getFilesDir(), "welcome-wall-logo.tmp");
        try (java.io.FileOutputStream output = new java.io.FileOutputStream(temporary)) { output.write(bytes); output.flush(); }
        if (destination.exists() && !destination.delete()) throw new java.io.IOException("Could not replace the previous welcome wall logo.");
        if (!temporary.renameTo(destination)) throw new java.io.IOException("Could not save the welcome wall logo.");
        return Uri.fromFile(destination).toString();
    }

    private static String normalizeColor(String value) {
        if (value == null || !value.trim().matches("#[0-9a-fA-F]{6}")) return null;
        return value.trim().toUpperCase(Locale.ROOT);
    }

    @com.facebook.react.bridge.ReactMethod
    public void speakOfflineWelcome(String message, String languageTag, Promise promise) {
        String cleanMessage = message == null ? "" : message.trim();
        if (cleanMessage.isEmpty() || cleanMessage.length() > 180) {
            promise.reject("WELCOME_TEXT_INVALID", "Welcome message must contain 1 to 180 characters."); return;
        }
        Locale requested = Locale.forLanguageTag(languageTag == null ? DEFAULT_WELCOME_LANGUAGE : languageTag);
        if (!"hi".equals(requested.getLanguage()) && !"en".equals(requested.getLanguage())) {
            promise.reject("WELCOME_LANGUAGE_INVALID", "Welcome language is not supported."); return;
        }
        getTts(new TtsReady() { @Override public void ready(TextToSpeech engine, int status) {
            if (status != TextToSpeech.SUCCESS || engine == null) { promise.reject("TTS_INIT_FAILED", "Android text-to-speech engine could not start."); return; }
            try {
                Voice selected = chooseOfflineVoice(engine, requested);
                if (selected == null) {
                    promise.reject("OFFLINE_VOICE_MISSING", "No offline " + ("hi".equals(requested.getLanguage()) ? "Hindi" : "English") + " voice is installed on this device."); return;
                }
                if (engine.setVoice(selected) == TextToSpeech.ERROR) {
                    promise.reject("OFFLINE_VOICE_UNAVAILABLE", "Android could not activate the selected offline voice."); return;
                }
                // A slightly slower rate and warmer pitch make a short greeting sound welcoming.
                engine.setSpeechRate(0.92f);
                engine.setPitch(1.06f);
                String utteranceId = "visitor-welcome-" + System.currentTimeMillis();
                int result = engine.speak(cleanMessage, TextToSpeech.QUEUE_FLUSH, new Bundle(), utteranceId);
                if (result == TextToSpeech.ERROR) promise.reject("TTS_SPEAK_FAILED", "The offline welcome message could not be queued.");
                else promise.resolve(true);
            } catch (Exception e) { promise.reject("TTS_WELCOME_FAILED", e); }
        }});
    }

    private Voice chooseOfflineVoice(TextToSpeech engine, Locale requested) {
        Set<Voice> available = engine.getVoices();
        if (available == null) return null;
        Voice best = null; int bestScore = Integer.MIN_VALUE;
        for (Voice voice : available) {
            if (voice.isNetworkConnectionRequired() || !voice.getLocale().getLanguage().equals(requested.getLanguage())) continue;
            int score = voice.getQuality();
            if (voice.getLocale().getCountry().equalsIgnoreCase(requested.getCountry())) score += 100;
            if (voice.getLatency() <= Voice.LATENCY_NORMAL) score += 5;
            if (score > bestScore) { best = voice; bestScore = score; }
        }
        return best;
    }

    private void attachTtsListener(TextToSpeech engine) {
        engine.setOnUtteranceProgressListener(new UtteranceProgressListener() {
            @Override public void onStart(String utteranceId) { emitSpeech(utteranceId, "speaking", "Welcome message is speaking."); }
            @Override public void onDone(String utteranceId) { emitSpeech(utteranceId, "done", "Welcome message finished."); }
            @Override public void onError(String utteranceId) { emitSpeech(utteranceId, "error", "Android could not speak the welcome message."); }
            @Override public void onError(String utteranceId, int errorCode) { emitSpeech(utteranceId, "error", "Offline voice error " + errorCode + "."); }
        });
    }

    private void emitSpeech(String utteranceId, String state, String message) {
        WritableMap event = Arguments.createMap(); event.putString("utteranceId", utteranceId); event.putString("state", state); event.putString("message", message);
        emit("visitorSpeechStatus", event);
    }

    private interface TtsReady { void ready(TextToSpeech engine, int status); }
    private synchronized void getTts(TtsReady callback) {
        if (ttsReady && tts != null) { callback.ready(tts, TextToSpeech.SUCCESS); return; }
        ttsWaiters.add(callback);
        if (tts != null) return;
        try {
            tts = new TextToSpeech(getReactApplicationContext(), status -> finishTtsInitialization(status));
        } catch (RuntimeException error) {
            tts = null;
            ttsReady = false;
            List<TtsReady> callbacks = new ArrayList<>(ttsWaiters);
            ttsWaiters.clear();
            for (TtsReady waiting : callbacks) waiting.ready(null, TextToSpeech.ERROR);
        }
    }

    private void finishTtsInitialization(int status) {
        List<TtsReady> callbacks;
        TextToSpeech engine;
        synchronized (this) {
            engine = tts;
            ttsReady = status == TextToSpeech.SUCCESS && engine != null;
            callbacks = new ArrayList<>(ttsWaiters); ttsWaiters.clear();
            if (!ttsReady) tts = null;
        }
        if (status == TextToSpeech.SUCCESS && engine != null) attachTtsListener(engine);
        else if (engine != null) engine.shutdown();
        for (TtsReady callback : callbacks) callback.ready(engine, status);
    }
}
