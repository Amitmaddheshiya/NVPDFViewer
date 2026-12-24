# NV PDF Viewer

Android TV / Google TV app for displaying PDFs and USB advertising media, with a local-network browser CMS.

## 1. What it does

- Opens one or more PDFs and keeps the playlist on the TV.
- Supports remote-friendly previous/next, rotation, fullscreen, clear, and timed page looping controls.
- Plays images, videos, and PDF pages from a pendrive `Ads` folder in a continuous loop.
- Provides a QR code and local CMS page for controlling the TV from a phone or computer on the same Wi-Fi network.

## 2. Main features

- Android TV / Google TV launcher support with a dedicated 16:9 TV banner.
- PDF rendering at TV resolution, with playlist persistence after restart.
- USB Ads auto-scan: put supported files in `Pendrive/Ads/`; images and PDF pages use the selected duration, while videos advance after completion.
- Local CMS: PDF upload, viewer controls, timer controls, USB Ads controls, current playback status, and dark/light theme.
- TV health and playback errors fit the visible TV card to its content; multiple selected TVs remain one card per scroll-snap page.
- Published Screen supports one to four positioned sections, including Face Scan or Avatar Welcome as a selectable `Content` type. Those visitor sections use the TV's saved welcome settings and share its single face detection camera session, so a layout can contain at most one. Their camera preview, greeting, avatar, title, and Ask Q controls scale to the section bounds. Visitor sections do not require `NVScreenMedia` folders; storage checks apply only to media sections.
- Face Scan keeps the saved CMS welcome panel hidden until a visitor is detected, then hides it about 1.6 seconds after the visitor leaves. Avatar Welcome keeps the panel visible all the time. In both modes, face detection triggers the saved spoken greeting and a short celebratory animation. CMS can save a welcome image and choose Birthday, Success, or Simple card styling; the image appears as a larger circle with two differently colored rotating dotted rings, close to the greeting text, and replaces the prior TV copy.
- The CMS image upload accepts PNG, JPG, and WebP; it compresses the image to fit the TV welcome card and keeps one app-private image per TV.
- CMS has independent welcome-message and navbar font-size controls from 18 to 100 px. The title sits in a full-width strip attached to the top edge with extra top and bottom padding, and its circle logo scales in proportion to the navbar text. Full-screen and full-canvas published visitor sections use saved sizes; smaller embedded sections scale them with their viewport. The title wraps before auto-fitting, and the greeting panel/navbar grow with larger settings.
- Avatar Welcome and Face Scan use a locally bundled Three.js full-body cartoon greeter. A detected visitor triggers a smooth Namaste bow, a transparent canvas fireworks/balloon/flower burst, and the CMS welcome message. The celebration runs only for a new visitor; it has no background, controls, audio, network calls, or repeating timer, and it is drawn behind the navbar and greeting text. A normal drag rotates the avatar; pinch or mouse wheel zooms it. Hold one finger on the avatar for 500 ms, then drag to move it; release saves its position on that TV. Hold the welcome panel or navbar and drag to move it; pinch with two fingers to resize either one. Hold and drag the **Ask** button to reposition it; its size stays fixed. Release saves these positions in the TV's private app preferences. The saved-camera-unavailable notice uses tiny text near the bottom of the screen; other camera errors keep their responsive readable size. The Three.js runtime and OrbitControls are bundled into the APK, so the avatar does not need TV internet access. TVs with WebGL show the 3D version; an inline SVG fallback keeps the avatar visible and interactive if WebGL cannot start. Microphone access is requested only if a visitor taps **Ask by voice**; selecting a saved question does not need the microphone.
- Password-protected CMS sessions and app login.
- TV stays awake while the viewer is open.
- Stale partial upload chunks are cleaned after 24 hours; old app-private uploads are removed only when saved playback and published content no longer reference them.
- The circular **Ask** button has a speech-bubble question icon and no surrounding panel. It aligns with the greeting panel's bottom edge and opens a full-screen scrollable FAQ list; tapping a question shows and speaks its answer without microphone permission, then returns to the list. Voice questions use a separate action and the page closes after 12 seconds without activity.
- The Welcome Wall FAQ editor starts with 30 editable corporate office questions and answers, then reads saved FAQs from every selected connected TV. TVs with fewer than 30 legacy FAQ pairs merge in missing defaults once while keeping saved custom pairs; CMS reports any differences or unavailable TVs. Editing stays local until **Save Welcome Wall** applies the list to selected TVs.
- TV action buttons support touch and remote input; the **Ask** button stays enabled even when no FAQ has been saved and displays microphone/speech-service errors.
- Remote control support for Ads mode: DOWN button rotates content, LEFT/RIGHT buttons seek videos by 10 seconds.
- Video rotation support using ExoPlayer with TextureView for proper content rotation.

## 3. How it works

1. `App.js` is the React Native TV interface and owns viewer/playback state.
2. Native Android modules import files, render PDF pages, scan USB media, and serve the CMS.
3. The CMS server starts inside the TV app on port `8081`.
4. Scan the QR code shown on TV, or open `http://TV-IP:8081` from a device on the same network.
5. CMS actions are sent to React Native, which changes the active PDF or ads playback.

## 4. Tech used

- React Native 0.86 and React 19
- Java Android native modules
- Android `PdfRenderer` for PDF pages
- Android `VideoView` / `MediaPlayer` for video ads
- NanoHTTPD for the local CMS server
- ZXing for QR-code generation
- Hermes JavaScript engine

## 5. Requirements

- Node.js 22.11 or newer
- JDK 17
- Android SDK with API 36 / Build Tools 36
- Android TV, Google TV, or compatible Android smart TV
- Phone/computer and TV on the same Wi-Fi network for CMS use

## 6. Setup and run

```powershell
npm install
npm run build:visitor-avatar
npm run start
```

In a second terminal, connect a TV/device through ADB and run:

```powershell
npm run android
```

To create a release APK:

```powershell
cd android
.\gradlew.bat assembleRelease
```

The APK is created under `android/app/build/outputs/apk/release/`.

## 7. Using USB Ads

1. Create an `Ads` folder at the root of a pendrive.
2. Add supported files: PDF (`.pdf`), images (`.jpg`, `.jpeg`, `.png`, `.webp`, `.gif`, `.bmp`, `.heic`), or videos (`.mp4`, `.m4v`, `.webm`, `.3gp`, `.mkv`, `.avi`, `.mov`, `.mpeg`, `.ts`).
3. On first use, allow storage access on the TV when requested.
4. Insert the pendrive; the app scans the folder and starts the loop automatically.

## 8. Important project files

- `App.js` - TV UI, PDF viewer, ads player, and CMS command handling.
- `android/app/src/main/assets/cms.html` - browser-based CMS interface.
- `tools/visitor-avatar-renderer.js`, `android/app/src/main/assets/visitor_avatar.html`, and `android/app/src/main/assets/visitor_avatar_runtime.js` - Three.js avatar renderer source, local WebView shell, and bundled runtime. Run `npm run build:visitor-avatar` after changing the renderer. The bundled library's MIT notice is in `THREE_LICENSE.txt`.
- `VisitorAvatarView.java` and `VisitorAvatarViewManager.java` - Android WebView bridge for the local avatar, greeting gesture, and speaking state.
- `CmsServerModule.java` / `CmsHttpServer.java` - local CMS server and authentication.
- `PDFRendererModule.java` - native PDF rendering.
- `FilePickerModule.java` - PDF import and USB Ads scanning.
- `tv_banner.xml` - scalable Android TV launcher banner.

## 9. Notes

- For TV power-on launch, install an APK with the overlay-access declaration, open NVPDF, and select **Allow TV boot launch** on its home screen. Enable NVPDF in Android's **Display over other apps** settings. After Android completes startup and unlocks the user, the boot receiver opens the viewer and it restores the last saved mode: published screen, Ads scan/playback, Face Scan, or Avatar Welcome. The app does not draw a floating window; Android may permit its boot receiver to open the viewer when this special access is granted. Some TV firmware also requires its own Auto-start setting or NVPDF as the Home app.
- CMS is intended for the same trusted local network as the TV.
- A normal Android APK cannot silently install other APKs; that requires managed-device or OEM support.
- Test the release APK on each target TV model because Android TV launchers and USB-storage behavior vary by manufacturer.
