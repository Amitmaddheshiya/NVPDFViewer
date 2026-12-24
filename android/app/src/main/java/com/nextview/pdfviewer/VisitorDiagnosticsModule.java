package com.nextview.pdfviewer;

import android.Manifest;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.BitmapFactory;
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
import android.speech.RecognitionListener;
import android.speech.RecognizerIntent;
import android.speech.SpeechRecognizer;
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
import org.json.JSONArray;
import org.json.JSONObject;

/** On-device hardware checks used by the Visitor Assistant compatibility page. */
public final class VisitorDiagnosticsModule extends ReactContextBaseJavaModule {
    private static final String VISITOR_PREFS = "nv_visitor_assistant";
    private static final String WELCOME_MESSAGE_KEY = "welcome_message";
    private static final String WELCOME_LANGUAGE_KEY = "welcome_language";
    private static final String CAMERA_FACING_KEY = "camera_facing";
    private static final String WALL_TITLE_KEY = "wall_title";
    private static final String WALL_SUBTITLE_KEY = "wall_subtitle";
    private static final String WALL_TEXT_COLOR_KEY = "wall_text_color";
    private static final String WALL_LOGO_URI_KEY = "wall_logo_uri";
    private static final String WELCOME_CARD_IMAGE_URI_KEY = "welcome_card_image_uri";
    private static final String WELCOME_CARD_STYLE_KEY = "welcome_card_style";
    private static final String AVATAR_MODE_KEY = "avatar_mode";
    private static final String FAQ_JSON_KEY = "faq_json";
    private static final String FAQ_DEFAULTS_INITIALIZED_KEY = "faq_defaults_v1_initialized";
    private static final String FAQ_DEFAULTS_VERSION_KEY = "faq_defaults_version";
    private static final int FAQ_DEFAULTS_VERSION = 2;
    private static final String WALL_HEADER_BACKGROUND_COLOR_KEY = "wall_header_background_color";
    private static final String WALL_HEADER_TEXT_COLOR_KEY = "wall_header_text_color";
    private static final String WALL_HEADER_FONT_SIZE_KEY = "wall_header_font_size";
    private static final String WELCOME_MESSAGE_FONT_SIZE_KEY = "welcome_message_font_size";
    private static final String AVATAR_SCREEN_BACKGROUND_COLOR_KEY = "avatar_screen_background_color";
    private static final String VISITOR_WELCOME_LAYOUT_X_KEY = "visitor_welcome_layout_x";
    private static final String VISITOR_WELCOME_LAYOUT_Y_KEY = "visitor_welcome_layout_y";
    private static final String VISITOR_WELCOME_LAYOUT_SCALE_KEY = "visitor_welcome_layout_scale";
    private static final String VISITOR_NAVBAR_LAYOUT_X_KEY = "visitor_navbar_layout_x";
    private static final String VISITOR_NAVBAR_LAYOUT_Y_KEY = "visitor_navbar_layout_y";
    private static final String VISITOR_NAVBAR_LAYOUT_SCALE_KEY = "visitor_navbar_layout_scale";
    private static final String VISITOR_ASK_LAYOUT_X_KEY = "visitor_ask_layout_x";
    private static final String VISITOR_ASK_LAYOUT_Y_KEY = "visitor_ask_layout_y";
    private static final String DEFAULT_WELCOME_MESSAGE = "Welcome to NextView, sir.";
    private static final String DEFAULT_WELCOME_LANGUAGE = "en-IN";
    private static final String DEFAULT_WALL_TITLE = "NEXTVIEW · WELCOME WALL";
    private static final String DEFAULT_WALL_SUBTITLE = "Capture this moment · #NextViewWelcome";
    private static final String DEFAULT_WALL_TEXT_COLOR = "#FFFFFF";
    private static final String[][] DEFAULT_VISITOR_FAQS = {
            {"How can I get help at the office?", "Please tell reception who you are meeting or which team you need. They can contact the right person."},
            {"What are the office hours?", "Office hours vary by location. Please check your appointment invitation or ask reception."},
            {"Where is the office located?", "Please use the address in your meeting invitation. Reception can confirm the correct entrance."},
            {"Do I need an appointment to visit?", "Please arrange an appointment before visiting so your host can prepare for your arrival."},
            {"How do I check in as a visitor?", "At reception, share your name, company, and host's name, then follow the visitor check-in instructions."},
            {"What identification should I bring?", "Please keep a valid photo ID ready. Site security may ask to verify your visit."},
            {"Where should I wear my visitor badge?", "Keep your visitor badge visible while inside the office and return it to reception when you leave."},
            {"How do I contact the person I am meeting?", "Please tell reception your host's name. They can contact your host and let them know you have arrived."},
            {"Where can I wait for my host?", "Please wait in the visitor area near reception until your host comes to meet you."},
            {"What should I do if I am running late?", "Please contact your host using the details in your appointment invitation, or let reception know when you arrive."},
            {"Is guest Wi-Fi available?", "Ask your host or reception for the approved guest Wi-Fi access instructions."},
            {"Where is the nearest restroom?", "Please ask reception for directions to the nearest visitor restroom."},
            {"Where is my meeting room?", "Your host or reception can confirm the meeting room and guide you there."},
            {"Where can visitors park?", "Please follow the visitor parking signs or check with your host or reception before parking."},
            {"Is there an accessible entrance?", "Please contact reception for the accessible entrance and any assistance you may need."},
            {"Where should I leave a delivery?", "Please hand deliveries to reception or the approved delivery point. Do not leave packages unattended."},
            {"Where can I report a lost item?", "Please report lost or found items to reception or the site security desk."},
            {"What should I do in an emergency?", "Follow the posted emergency instructions, alert site security, and contact local emergency services if needed."},
            {"Where can I get help from security?", "Please contact the site security desk or ask reception to reach the security team."},
            {"Can I bring food into the office?", "Please follow the office food and visitor policies. Your host or reception can confirm the rules for this site."},
            {"Where can I get drinking water?", "Please ask reception or your host where the nearest drinking water point is."},
            {"How do I find public transport nearby?", "Please check a local transport service for current routes, or ask reception for general directions."},
            {"How can I apply for a job here?", "Please check the company's official careers page for current openings and application instructions."},
            {"How do I contact Human Resources?", "Please ask reception to direct your enquiry to Human Resources. Employees can use the internal staff directory."},
            {"Who can help with a technical issue?", "Please contact your company IT support channel or ask your host to connect you with the support team."},
            {"Can I print or scan a document?", "Please ask your host or the office support team about visitor printing and scanning."},
            {"Can I access the office after hours?", "After-hours access may need prior approval. Please arrange it with your host and follow site security rules."},
            {"May I take photos inside the office?", "Please ask your host before taking photos and follow all posted privacy and security notices."},
            {"Where should I go for a job interview?", "Please check in at reception and share the interviewer's name. They can notify your interviewer."},
            {"How can I share feedback about my visit?", "Please share your feedback with reception or your host so it can be passed to the right team."}
    };
    private final ExecutorService cameraExecutor = Executors.newSingleThreadExecutor();
    private TextToSpeech tts;
    private boolean ttsReady;
    private SpeechRecognizer speechRecognizer;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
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
        stopRecognitionOnMainThread();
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
            JSONObject config = savedWelcomeConfigSnapshot(getReactApplicationContext());
            WritableMap result = Arguments.createMap();
            result.putString("message", config.optString("message", DEFAULT_WELCOME_MESSAGE));
            result.putString("language", config.optString("language", DEFAULT_WELCOME_LANGUAGE));
            result.putString("cameraFacing", config.optString("cameraFacing", "back"));
            result.putString("wallTitle", config.optString("wallTitle", DEFAULT_WALL_TITLE));
            result.putString("wallSubtitle", config.optString("wallSubtitle", DEFAULT_WALL_SUBTITLE));
            result.putString("wallTextColor", config.optString("wallTextColor", DEFAULT_WALL_TEXT_COLOR));
            result.putString("wallHeaderBackgroundColor", config.optString("wallHeaderBackgroundColor", "#142238"));
            result.putString("wallHeaderTextColor", config.optString("wallHeaderTextColor", "#FFFFFF"));
            result.putInt("wallHeaderFontSize", config.optInt("wallHeaderFontSize", 28));
            result.putInt("welcomeMessageFontSize", config.optInt("welcomeMessageFontSize", 52));
            result.putString("avatarScreenBackgroundColor", config.optString("avatarScreenBackgroundColor", "#0B1020"));
            result.putString("avatarMode", config.optString("avatarMode", "welcome"));
            result.putString("faqJson", config.optString("faqJson", "[]"));
            if (config.isNull("wallLogoUri")) result.putNull("wallLogoUri"); else result.putString("wallLogoUri", config.optString("wallLogoUri"));
            result.putString("welcomeCardStyle", config.optString("welcomeCardStyle", "birthday"));
            if (config.isNull("welcomeImageUri")) result.putNull("welcomeImageUri"); else result.putString("welcomeImageUri", config.optString("welcomeImageUri"));
            promise.resolve(result);
        } catch (Exception e) { promise.reject("WELCOME_CONFIG_READ_FAILED", e); }
    }

    @com.facebook.react.bridge.ReactMethod
    public void getVisitorLayout(Promise promise) {
        try {
            android.content.SharedPreferences prefs = getReactApplicationContext().getSharedPreferences(VISITOR_PREFS, Context.MODE_PRIVATE);
            WritableMap result = Arguments.createMap();
            boolean saved = prefs.contains(VISITOR_WELCOME_LAYOUT_X_KEY) && prefs.contains(VISITOR_WELCOME_LAYOUT_Y_KEY);
            result.putBoolean("welcomeSaved", saved);
            result.putDouble("welcomeX", prefs.getFloat(VISITOR_WELCOME_LAYOUT_X_KEY, 0f));
            result.putDouble("welcomeY", prefs.getFloat(VISITOR_WELCOME_LAYOUT_Y_KEY, 0f));
            result.putDouble("welcomeScale", prefs.getFloat(VISITOR_WELCOME_LAYOUT_SCALE_KEY, 1f));
            boolean navbarSaved = prefs.contains(VISITOR_NAVBAR_LAYOUT_X_KEY) && prefs.contains(VISITOR_NAVBAR_LAYOUT_Y_KEY);
            result.putBoolean("navbarSaved", navbarSaved);
            result.putDouble("navbarX", prefs.getFloat(VISITOR_NAVBAR_LAYOUT_X_KEY, 0.5f));
            result.putDouble("navbarY", prefs.getFloat(VISITOR_NAVBAR_LAYOUT_Y_KEY, 0f));
            result.putDouble("navbarScale", prefs.getFloat(VISITOR_NAVBAR_LAYOUT_SCALE_KEY, 1f));
            boolean askSaved = prefs.contains(VISITOR_ASK_LAYOUT_X_KEY) && prefs.contains(VISITOR_ASK_LAYOUT_Y_KEY);
            result.putBoolean("askSaved", askSaved);
            result.putDouble("askX", prefs.getFloat(VISITOR_ASK_LAYOUT_X_KEY, 0.5f));
            result.putDouble("askY", prefs.getFloat(VISITOR_ASK_LAYOUT_Y_KEY, 0.5f));
            promise.resolve(result);
        } catch (Exception error) { promise.reject("VISITOR_LAYOUT_READ_FAILED", error); }
    }

    @com.facebook.react.bridge.ReactMethod
    public void saveVisitorWelcomeLayout(double x, double y, double scale, Promise promise) {
        if (!isValidVisitorLayout(x, y, scale, 0.5, 2.0)) {
            promise.reject("VISITOR_LAYOUT_INVALID", "Welcome layout position or size is outside the supported range.");
            return;
        }
        try {
            boolean saved = getReactApplicationContext().getSharedPreferences(VISITOR_PREFS, Context.MODE_PRIVATE).edit()
                    .putFloat(VISITOR_WELCOME_LAYOUT_X_KEY, (float) x)
                    .putFloat(VISITOR_WELCOME_LAYOUT_Y_KEY, (float) y)
                    .putFloat(VISITOR_WELCOME_LAYOUT_SCALE_KEY, (float) scale)
                    .commit();
            if (!saved) throw new IllegalStateException("Android could not save the welcome layout.");
            promise.resolve(true);
        } catch (Exception error) { promise.reject("VISITOR_LAYOUT_SAVE_FAILED", error); }
    }

    @com.facebook.react.bridge.ReactMethod
    public void saveVisitorNavbarLayout(double x, double y, double scale, Promise promise) {
        if (!isValidVisitorLayout(x, y, scale, 0.5, 1.4)) {
            promise.reject("VISITOR_LAYOUT_INVALID", "Navbar position or size is outside the supported range.");
            return;
        }
        try {
            boolean saved = getReactApplicationContext().getSharedPreferences(VISITOR_PREFS, Context.MODE_PRIVATE).edit()
                    .putFloat(VISITOR_NAVBAR_LAYOUT_X_KEY, (float) x)
                    .putFloat(VISITOR_NAVBAR_LAYOUT_Y_KEY, (float) y)
                    .putFloat(VISITOR_NAVBAR_LAYOUT_SCALE_KEY, (float) scale)
                    .commit();
            if (!saved) throw new IllegalStateException("Android could not save the navbar layout.");
            promise.resolve(true);
        } catch (Exception error) { promise.reject("VISITOR_LAYOUT_SAVE_FAILED", error); }
    }

    @com.facebook.react.bridge.ReactMethod
    public void saveVisitorAskLayout(double x, double y, Promise promise) {
        if (Double.isNaN(x) || Double.isInfinite(x) || Double.isNaN(y) || Double.isInfinite(y)
                || x < 0 || x > 1 || y < 0 || y > 1) {
            promise.reject("VISITOR_LAYOUT_INVALID", "Ask button position is outside the supported range.");
            return;
        }
        try {
            boolean saved = getReactApplicationContext().getSharedPreferences(VISITOR_PREFS, Context.MODE_PRIVATE).edit()
                    .putFloat(VISITOR_ASK_LAYOUT_X_KEY, (float) x)
                    .putFloat(VISITOR_ASK_LAYOUT_Y_KEY, (float) y)
                    .commit();
            if (!saved) throw new IllegalStateException("Android could not save the Ask button position.");
            promise.resolve(true);
        } catch (Exception error) { promise.reject("VISITOR_LAYOUT_SAVE_FAILED", error); }
    }

    private static boolean isValidVisitorLayout(double x, double y, double scale, double minScale, double maxScale) {
        return !Double.isNaN(x) && !Double.isInfinite(x) && !Double.isNaN(y) && !Double.isInfinite(y)
                && !Double.isNaN(scale) && !Double.isInfinite(scale)
                && x >= 0 && x <= 1 && y >= 0 && y <= 1 && scale >= minScale && scale <= maxScale;
    }

    @com.facebook.react.bridge.ReactMethod
    public void saveVisitorGreeting(String message, String language, Promise promise) {
        String cleanMessage = message == null ? "" : message.trim();
        String cleanLanguage = language == null ? "" : language.trim();
        if (cleanMessage.isEmpty() || cleanMessage.length() > 180) {
            promise.reject("WELCOME_CONFIG_INVALID", "Welcome message must contain 1 to 180 characters."); return;
        }
        if (!"en-IN".equals(cleanLanguage) && !"hi-IN".equals(cleanLanguage)) {
            promise.reject("WELCOME_CONFIG_LANGUAGE_INVALID", "Choose Hindi (India) or English (India)."); return;
        }
        try {
            boolean saved = getReactApplicationContext().getSharedPreferences(VISITOR_PREFS, Context.MODE_PRIVATE).edit()
                    .putString(WELCOME_MESSAGE_KEY, cleanMessage)
                    .putString(WELCOME_LANGUAGE_KEY, cleanLanguage)
                    .commit();
            if (!saved) throw new java.io.IOException("Could not save the welcome greeting on this TV.");
            WritableMap event = Arguments.createMap();
            event.putString("message", cleanMessage);
            event.putString("language", cleanLanguage);
            emit("visitorWelcomeConfigChanged", event);
            promise.resolve(true);
        } catch (Exception error) { promise.reject("WELCOME_CONFIG_SAVE_FAILED", error); }
    }

    static JSONObject savedWelcomeConfigSnapshot(Context context) throws Exception {
        android.content.SharedPreferences prefs = context.getSharedPreferences(VISITOR_PREFS, Context.MODE_PRIVATE);
        String faqJson = prefs.getString(FAQ_JSON_KEY, null);
        if (prefs.getInt(FAQ_DEFAULTS_VERSION_KEY, 0) < FAQ_DEFAULTS_VERSION) {
            faqJson = mergeDefaultVisitorFaqJson(faqJson);
            if (!prefs.edit().putString(FAQ_JSON_KEY, faqJson == null ? "[]" : faqJson)
                    .putBoolean(FAQ_DEFAULTS_INITIALIZED_KEY, true)
                    .putInt(FAQ_DEFAULTS_VERSION_KEY, FAQ_DEFAULTS_VERSION).commit()) {
                throw new IllegalStateException("Could not save the default office FAQ answers on this TV.");
            }
        }
        JSONObject result = new JSONObject();
        result.put("message", prefs.getString(WELCOME_MESSAGE_KEY, DEFAULT_WELCOME_MESSAGE));
        result.put("language", prefs.getString(WELCOME_LANGUAGE_KEY, DEFAULT_WELCOME_LANGUAGE));
        result.put("cameraFacing", prefs.getString(CAMERA_FACING_KEY, "back"));
        result.put("wallTitle", prefs.getString(WALL_TITLE_KEY, DEFAULT_WALL_TITLE));
        result.put("wallSubtitle", prefs.getString(WALL_SUBTITLE_KEY, DEFAULT_WALL_SUBTITLE));
        result.put("wallTextColor", prefs.getString(WALL_TEXT_COLOR_KEY, DEFAULT_WALL_TEXT_COLOR));
        result.put("wallHeaderBackgroundColor", prefs.getString(WALL_HEADER_BACKGROUND_COLOR_KEY, "#142238"));
        result.put("wallHeaderTextColor", prefs.getString(WALL_HEADER_TEXT_COLOR_KEY, "#FFFFFF"));
        result.put("wallHeaderFontSize", prefs.getInt(WALL_HEADER_FONT_SIZE_KEY, 28));
        result.put("welcomeMessageFontSize", prefs.getInt(WELCOME_MESSAGE_FONT_SIZE_KEY, 52));
        result.put("avatarScreenBackgroundColor", prefs.getString(AVATAR_SCREEN_BACKGROUND_COLOR_KEY, "#0B1020"));
        result.put("avatarMode", prefs.getString(AVATAR_MODE_KEY, "welcome"));
        result.put("faqJson", faqJson == null ? "[]" : faqJson);
        String logoUri = prefs.getString(WALL_LOGO_URI_KEY, null);
        result.put("wallLogoUri", logoUri == null ? JSONObject.NULL : logoUri);
        result.put("welcomeCardStyle", prefs.getString(WELCOME_CARD_STYLE_KEY, "birthday"));
        String welcomeImageUri = prefs.getString(WELCOME_CARD_IMAGE_URI_KEY, null);
        result.put("welcomeImageUri", welcomeImageUri == null ? JSONObject.NULL : welcomeImageUri);
        return result;
    }

    private static String mergeDefaultVisitorFaqJson(String existingJson) throws Exception {
        JSONArray merged = new JSONArray();
        List<String> questions = new ArrayList<>();
        if (existingJson != null && !existingJson.trim().isEmpty() && !isLegacySampleFaqJson(existingJson)) {
            try {
                JSONArray existing = new JSONArray(existingJson);
                for (int index = 0; index < existing.length() && merged.length() < 30; index++) {
                    JSONObject item = existing.optJSONObject(index);
                    if (item == null) continue;
                    String question = item.optString("question", "").trim();
                    String answer = item.optString("answer", "").trim();
                    if (question.isEmpty() || answer.isEmpty() || question.length() > 140 || answer.length() > 320) continue;
                    JSONObject clean = new JSONObject(); clean.put("question", question); clean.put("answer", answer); merged.put(clean);
                    questions.add(question.toLowerCase(Locale.ROOT));
                }
            } catch (Exception ignored) { merged = new JSONArray(); questions.clear(); }
        }
        for (String[] pair : DEFAULT_VISITOR_FAQS) {
            if (merged.length() >= 30) break;
            if (questions.contains(pair[0].toLowerCase(Locale.ROOT))) continue;
            JSONObject item = new JSONObject(); item.put("question", pair[0]); item.put("answer", pair[1]); merged.put(item);
            questions.add(pair[0].toLowerCase(Locale.ROOT));
        }
        return merged.toString();
    }

    private static boolean isLegacySampleFaqJson(String raw) {
        try {
            JSONArray faqs = new JSONArray(raw);
            if (faqs.length() != 2) return false;
            JSONObject first = faqs.optJSONObject(0), second = faqs.optJSONObject(1);
            return first != null && second != null
                    && "Hello?".equals(first.optString("question"))
                    && "Tell me sir, how can I help you?".equals(first.optString("answer"))
                    && "How do I connect?".equals(second.optString("question"))
                    && "Open Settings, choose Wi-Fi, and select your network.".equals(second.optString("answer"));
        } catch (Exception ignored) { return false; }
    }

    @com.facebook.react.bridge.ReactMethod
    public void saveWelcomeConfig(String message, String language, String cameraFacing, String wallTitle, String wallSubtitle,
                                  String wallTextColor, String logoBase64,
                                  String avatarMode, String faqJson, String wallHeaderBackgroundColor,
                                  String wallHeaderTextColor, int wallHeaderFontSize,
                                  String avatarScreenBackgroundColor, int welcomeMessageFontSize,
                                  String welcomeImageBase64, String welcomeCardStyle, boolean removeWelcomeImage,
                                  Promise promise) {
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
        String cleanAvatarMode = avatarMode == null ? "welcome" : avatarMode.trim().toLowerCase(Locale.ROOT);
        if (!"welcome".equals(cleanAvatarMode) && !"qna".equals(cleanAvatarMode)) {
            promise.reject("AVATAR_MODE_INVALID", "Choose Avatar Welcome or Avatar Q&A."); return;
        }
        String cleanFaqJson;
        try {
            JSONArray faqArray = new JSONArray(faqJson == null || faqJson.trim().isEmpty() ? "[]" : faqJson);
            if (faqArray.length() > 30) throw new IllegalArgumentException("Save no more than 30 Q&A answers.");
            JSONArray sanitizedFaqs = new JSONArray();
            for (int i = 0; i < faqArray.length(); i++) {
                JSONObject item = faqArray.optJSONObject(i);
                String question = item == null ? "" : item.optString("question", "").trim();
                String answer = item == null ? "" : item.optString("answer", "").trim();
                if (question.isEmpty() || question.length() > 140 || answer.isEmpty() || answer.length() > 320) {
                    throw new IllegalArgumentException("Each FAQ needs a question (up to 140 characters) and answer (up to 320 characters).");
                }
                JSONObject cleanItem = new JSONObject(); cleanItem.put("question", question); cleanItem.put("answer", answer); sanitizedFaqs.put(cleanItem);
            }
            cleanFaqJson = sanitizedFaqs.toString();
        } catch (Exception e) {
            promise.reject("VISITOR_FAQ_INVALID", e.getMessage() == null ? "Check the FAQ entries and try again." : e.getMessage()); return;
        }
        String cleanTitle = wallTitle == null ? "" : wallTitle.trim();
        String cleanSubtitle = wallSubtitle == null ? "" : wallSubtitle.trim();
        String cleanTextColor = normalizeColor(wallTextColor);
        String cleanHeaderBackgroundColor = normalizeColor(wallHeaderBackgroundColor);
        String cleanHeaderTextColor = normalizeColor(wallHeaderTextColor);
        String cleanAvatarScreenBackgroundColor = normalizeColor(avatarScreenBackgroundColor);
        if (cleanTitle.isEmpty() || cleanTitle.length() > 48 || cleanSubtitle.isEmpty() || cleanSubtitle.length() > 72) {
            promise.reject("WELCOME_WALL_TEXT_INVALID", "Welcome wall title must be 1–48 characters and subtitle 1–72 characters."); return;
        }
        if (cleanTextColor == null || cleanHeaderBackgroundColor == null || cleanHeaderTextColor == null || cleanAvatarScreenBackgroundColor == null) {
            promise.reject("WELCOME_WALL_COLOR_INVALID", "Choose valid welcome text, navbar, and avatar screen background colors."); return;
        }
        if (wallHeaderFontSize < 18 || wallHeaderFontSize > 100 || welcomeMessageFontSize < 18 || welcomeMessageFontSize > 100) {
            promise.reject("WELCOME_WALL_FONT_SIZE_INVALID", "Choose welcome and navbar font sizes from 18 to 100 pixels."); return;
        }
        String cleanWelcomeCardStyle = welcomeCardStyle == null ? "birthday" : welcomeCardStyle.trim().toLowerCase(Locale.ROOT);
        if (!"birthday".equals(cleanWelcomeCardStyle) && !"success".equals(cleanWelcomeCardStyle) && !"simple".equals(cleanWelcomeCardStyle)) {
            promise.reject("WELCOME_CARD_STYLE_INVALID", "Choose Birthday, Success, or Simple card style."); return;
        }
        try {
            android.content.SharedPreferences prefs = getReactApplicationContext().getSharedPreferences(VISITOR_PREFS, Context.MODE_PRIVATE);
            String logoUri = persistWelcomeLogo(logoBase64, prefs.getString(WALL_LOGO_URI_KEY, null));
            String welcomeImageUri = persistWelcomeCardImage(welcomeImageBase64, prefs.getString(WELCOME_CARD_IMAGE_URI_KEY, null), removeWelcomeImage);
            boolean configSaved = prefs.edit()
                    .putString(WELCOME_MESSAGE_KEY, cleanMessage)
                    .putString(WELCOME_LANGUAGE_KEY, cleanLanguage)
                    .putString(CAMERA_FACING_KEY, cleanFacing)
                    .putString(WALL_TITLE_KEY, cleanTitle)
                    .putString(WALL_SUBTITLE_KEY, cleanSubtitle)
                    .putString(WALL_TEXT_COLOR_KEY, cleanTextColor)
                    .putString(WALL_HEADER_BACKGROUND_COLOR_KEY, cleanHeaderBackgroundColor)
                    .putString(WALL_HEADER_TEXT_COLOR_KEY, cleanHeaderTextColor)
                    .putInt(WALL_HEADER_FONT_SIZE_KEY, wallHeaderFontSize)
                    .putInt(WELCOME_MESSAGE_FONT_SIZE_KEY, welcomeMessageFontSize)
                    .putString(AVATAR_SCREEN_BACKGROUND_COLOR_KEY, cleanAvatarScreenBackgroundColor)
                    .putString(WALL_LOGO_URI_KEY, logoUri)
                    .putString(WELCOME_CARD_IMAGE_URI_KEY, welcomeImageUri)
                    .putString(WELCOME_CARD_STYLE_KEY, cleanWelcomeCardStyle)
                    .putString(AVATAR_MODE_KEY, cleanAvatarMode)
                    .putString(FAQ_JSON_KEY, cleanFaqJson)
                    .putBoolean(FAQ_DEFAULTS_INITIALIZED_KEY, true)
                    .putInt(FAQ_DEFAULTS_VERSION_KEY, FAQ_DEFAULTS_VERSION)
                    .remove("corner_frame_style")
                    .remove("corner_frame_color")
                    .remove("wall_frame_style")
                    .remove("wall_frame_color")
                    .commit();
            if (!configSaved) throw new java.io.IOException("Could not save the Welcome Wall settings on this TV.");
            java.io.File savedImageFile = welcomeImageUri == null ? null : new java.io.File(Uri.parse(welcomeImageUri).getPath());
            try { deleteWelcomeCardImages(getReactApplicationContext().getFilesDir(), savedImageFile); }
            catch (java.io.IOException cleanupError) { android.util.Log.w("VisitorDiagnosticsModule", "Could not remove an older welcome image file.", cleanupError); }
            WritableMap event = Arguments.createMap(); event.putString("message", cleanMessage); event.putString("language", cleanLanguage); event.putString("cameraFacing", cleanFacing);
            event.putString("wallTitle", cleanTitle); event.putString("wallSubtitle", cleanSubtitle);
            event.putString("wallTextColor", cleanTextColor);
            event.putString("wallHeaderBackgroundColor", cleanHeaderBackgroundColor); event.putString("wallHeaderTextColor", cleanHeaderTextColor); event.putInt("wallHeaderFontSize", wallHeaderFontSize); event.putInt("welcomeMessageFontSize", welcomeMessageFontSize);
            event.putString("avatarScreenBackgroundColor", cleanAvatarScreenBackgroundColor);
            event.putString("avatarMode", cleanAvatarMode); event.putString("faqJson", cleanFaqJson);
            event.putString("welcomeCardStyle", cleanWelcomeCardStyle);
            if (welcomeImageUri == null) event.putNull("welcomeImageUri"); else event.putString("welcomeImageUri", welcomeImageUri);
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

    private String persistWelcomeCardImage(String encoded, String existingUri, boolean removeImage) throws Exception {
        java.io.File filesDir = getReactApplicationContext().getFilesDir();
        if (removeImage) return null;
        if (encoded == null || encoded.trim().isEmpty()) return existingUri;
        if (encoded.length() > 2_400_000) throw new IllegalArgumentException("Welcome image is too large after resizing. Choose a smaller image.");
        byte[] bytes = Base64.decode(encoded, Base64.DEFAULT);
        if (bytes.length == 0 || bytes.length > 1_800_000) throw new IllegalArgumentException("Welcome image is too large after resizing. Choose a smaller image.");
        BitmapFactory.Options bounds = new BitmapFactory.Options();
        bounds.inJustDecodeBounds = true;
        BitmapFactory.decodeByteArray(bytes, 0, bytes.length, bounds);
        if (!"image/jpeg".equalsIgnoreCase(bounds.outMimeType) || bounds.outWidth <= 0 || bounds.outHeight <= 0
                || bounds.outWidth > 1280 || bounds.outHeight > 960 || (long) bounds.outWidth * bounds.outHeight > 1_228_800L) {
            throw new IllegalArgumentException("Choose a valid image no larger than 1280 × 960 pixels.");
        }
        String fileName = "welcome-card-image-" + java.util.UUID.randomUUID().toString().replace("-", "") + ".jpg";
        java.io.File destination = new java.io.File(filesDir, fileName);
        java.io.File temporary = new java.io.File(filesDir, fileName + ".tmp");
        try (java.io.FileOutputStream output = new java.io.FileOutputStream(temporary)) {
            output.write(bytes); output.flush(); output.getFD().sync();
        }
        try {
            android.system.Os.rename(temporary.getAbsolutePath(), destination.getAbsolutePath());
        } catch (Exception error) {
            temporary.delete();
            throw new java.io.IOException("Could not save the welcome card image.", error);
        }
        return Uri.fromFile(destination).toString();
    }

    private static void deleteWelcomeCardImages(java.io.File directory, java.io.File keep) throws java.io.IOException {
        java.io.File[] images = directory.listFiles((parent, name) -> name.startsWith("welcome-card-image-") && (name.endsWith(".jpg") || name.endsWith(".tmp")));
        if (images == null) return;
        long staleBefore = System.currentTimeMillis() - 24L * 60 * 60 * 1000;
        for (java.io.File image : images) {
            if (keep != null && image.equals(keep)) continue;
            if (image.getName().endsWith(".tmp") && image.lastModified() > staleBefore) continue;
            if (image.exists() && !image.delete()) throw new java.io.IOException("Could not remove an older welcome card image.");
        }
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
                else promise.resolve(utteranceId);
            } catch (Exception e) { promise.reject("TTS_WELCOME_FAILED", e); }
        }});
    }

    @com.facebook.react.bridge.ReactMethod
    public void speakVisitorResponse(String message, String languageTag, String requestId, Promise promise) {
        String cleanMessage = message == null ? "" : message.trim();
        if (cleanMessage.isEmpty() || cleanMessage.length() > 500) {
            promise.reject("VISITOR_RESPONSE_INVALID", "The answer must contain 1 to 500 characters."); return;
        }
        Locale requested = Locale.forLanguageTag(languageTag == null ? DEFAULT_WELCOME_LANGUAGE : languageTag);
        if (!"hi".equals(requested.getLanguage()) && !"en".equals(requested.getLanguage())) {
            promise.reject("VISITOR_LANGUAGE_INVALID", "Visitor assistant language is not supported."); return;
        }
        getTts(new TtsReady() { @Override public void ready(TextToSpeech engine, int status) {
            if (status != TextToSpeech.SUCCESS || engine == null) { promise.reject("TTS_INIT_FAILED", "Android text-to-speech engine could not start."); return; }
            try {
                Voice selected = chooseOfflineVoice(engine, requested);
                if (selected == null) { promise.reject("OFFLINE_VOICE_MISSING", "No offline voice for this language is installed on this device."); return; }
                if (engine.setVoice(selected) == TextToSpeech.ERROR) { promise.reject("OFFLINE_VOICE_UNAVAILABLE", "Android could not activate the selected offline voice."); return; }
                engine.setSpeechRate(0.96f); engine.setPitch(1.02f);
                String utteranceId = requestId != null && requestId.matches("visitor-answer-[A-Za-z0-9_-]{1,80}")
                        ? requestId : "visitor-answer-" + System.currentTimeMillis();
                if (engine.speak(cleanMessage, TextToSpeech.QUEUE_FLUSH, new Bundle(), utteranceId) == TextToSpeech.ERROR) promise.reject("TTS_SPEAK_FAILED", "The visitor answer could not be queued.");
                else promise.resolve(utteranceId);
            } catch (Exception e) { promise.reject("TTS_RESPONSE_FAILED", e); }
        }});
    }

    @com.facebook.react.bridge.ReactMethod
    public void startVisitorSpeechRecognition(String languageTag, Promise promise) {
        if (ContextCompat.checkSelfPermission(getReactApplicationContext(), Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            promise.reject("MIC_PERMISSION_REQUIRED", "Grant microphone permission before asking a question."); return;
        }
        mainHandler.post(() -> {
            Context context = getReactApplicationContext();
            if (!SpeechRecognizer.isRecognitionAvailable(context)) {
                promise.reject("SPEECH_RECOGNITION_UNAVAILABLE", "This TV does not have a speech recognition service installed."); return;
            }
            try {
                stopRecognitionOnMainThread();
                speechRecognizer = SpeechRecognizer.createSpeechRecognizer(context);
                if (speechRecognizer == null) { promise.reject("SPEECH_RECOGNIZER_CREATE_FAILED", "Android could not start speech recognition."); return; }
                speechRecognizer.setRecognitionListener(new RecognitionListener() {
                    @Override public void onReadyForSpeech(Bundle params) { emitRecognition("listening", "Listening for your question.", null); }
                    @Override public void onBeginningOfSpeech() { emitRecognition("speech_started", "I heard speech.", null); }
                    @Override public void onRmsChanged(float rmsdB) { }
                    @Override public void onBufferReceived(byte[] buffer) { }
                    @Override public void onEndOfSpeech() { emitRecognition("processing", "Checking your question.", null); }
                    @Override public void onError(int error) { emitRecognition("error", recognitionError(error), null); stopRecognitionOnMainThread(); }
                    @Override public void onResults(Bundle results) {
                        ArrayList<String> matches = results == null ? null : results.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
                        String transcript = matches == null || matches.isEmpty() ? "" : matches.get(0);
                        emitRecognition(transcript.isEmpty() ? "error" : "result", transcript.isEmpty() ? "I could not understand that question. Please try again." : "Question recognized.", transcript.isEmpty() ? null : transcript);
                        stopRecognitionOnMainThread();
                    }
                    @Override public void onPartialResults(Bundle partialResults) { }
                    @Override public void onEvent(int eventType, Bundle params) { }
                });
                String language = languageTag == null ? DEFAULT_WELCOME_LANGUAGE : languageTag;
                Intent intent = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
                intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
                intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE, language);
                intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, language);
                intent.putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3);
                speechRecognizer.startListening(intent);
                promise.resolve(true);
            } catch (Exception e) { stopRecognitionOnMainThread(); promise.reject("SPEECH_RECOGNITION_START_FAILED", e); }
        });
    }

    @com.facebook.react.bridge.ReactMethod
    public void stopVisitorSpeechRecognition(Promise promise) {
        mainHandler.post(() -> { stopRecognitionOnMainThread(); promise.resolve(true); });
    }

    private void emitRecognition(String state, String message, String transcript) {
        WritableMap event = Arguments.createMap(); event.putString("state", state); event.putString("message", message);
        if (transcript == null) event.putNull("transcript"); else event.putString("transcript", transcript);
        emit("visitorSpeechRecognition", event);
    }

    private String recognitionError(int code) {
        switch (code) {
            case SpeechRecognizer.ERROR_AUDIO: return "Microphone audio could not be read.";
            case SpeechRecognizer.ERROR_CLIENT: return "Speech recognition was stopped. Please try again.";
            case SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS: return "Allow microphone permission in Android settings.";
            case SpeechRecognizer.ERROR_NETWORK: case SpeechRecognizer.ERROR_NETWORK_TIMEOUT: return "Speech recognition service could not connect. Check the TV network.";
            case SpeechRecognizer.ERROR_NO_MATCH: case SpeechRecognizer.ERROR_SPEECH_TIMEOUT: return "I could not hear a question. Please speak and try again.";
            case SpeechRecognizer.ERROR_RECOGNIZER_BUSY: return "Speech recognition is busy. Try again in a moment.";
            default: return "Speech recognition failed (" + code + "). Please try again.";
        }
    }

    private void stopRecognitionOnMainThread() {
        if (Looper.myLooper() != Looper.getMainLooper()) { mainHandler.post(this::stopRecognitionOnMainThread); return; }
        SpeechRecognizer current = speechRecognizer; speechRecognizer = null;
        if (current != null) { try { current.cancel(); } catch (Exception ignored) { } try { current.destroy(); } catch (Exception ignored) { } }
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
