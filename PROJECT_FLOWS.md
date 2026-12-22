# NV PDF Viewer: Project and User Guide

This is a practical guide to how the project is organized, how its main flows work, and how to run and maintain it. It describes the current code; if behavior changes, update this guide with the code.

## Contents

1. [What the app does](#what-the-app-does)
2. [Architecture at a glance](#architecture-at-a-glance)
3. [Project map](#project-map)
4. [How to use the TV app](#how-to-use-the-tv-app)
5. [PDF flow](#pdf-flow)
6. [Ads flow](#ads-flow)
7. [Login and CMS flow](#login-and-cms-flow)
8. [Remote control behavior](#remote-control-behavior)
9. [What is saved and where](#what-is-saved-and-where)
10. [Android permissions and startup](#android-permissions-and-startup)
11. [How to run and build](#how-to-run-and-build)
12. [How to make common changes](#how-to-make-common-changes)
13. [Troubleshooting](#troubleshooting)
14. [Current limits and useful notes](#current-limits-and-useful-notes)
15. [Live TV preview in CMS](#live-tv-preview-in-cms)

## What the app does

NV PDF Viewer is an Android TV / Google TV app. It can:

- Show a playlist of PDF documents and navigate their pages with a TV remote.
- Rotate PDF pages and run them as a timed presentation.
- Play image, video, and PDF ads from a USB drive or TV storage.
- Rotate the whole Ads picture, including videos, from the remote or CMS.
- Serve a browser CMS from the TV so a phone or computer on the local network can upload files and control playback.
- Restore the PDF library, playback settings, and rotation settings after an app or TV restart.

The React Native app owns the visible playback state. Android Java modules provide platform features such as PDF rendering, file access, native video playback, hardware-key events, and the local web server.

## Architecture at a glance

```mermaid
flowchart LR
  Remote[TV remote] --> Activity[Android MainActivity]
  Activity --> Keys[HardwareKeyModule]
  Keys --> App[React Native App.js]
  TV[TV screen] <--> App
  App --> PDF[PDFRendererModule]
  App --> Files[FilePickerModule]
  App --> Video[AdsVideoView]
  App --> Bridge[CmsServerModule]
  Bridge --> Store[(App storage / SharedPreferences)]
  Bridge <--> HTTP[CmsHttpServer :8081]
  Bridge <--> HTTPS[CmsHttpServer TLS :18443]
  Browser[Phone or computer browser] <--> HTTP
  Browser <--> HTTPS
  HTTP --> Asset[cms.html bundled in APK]
  HTTPS --> Asset
  Browser <-->|WebRTC video / HTTPS signaling| HTTPS
  Browser -->|direct encrypted video| TVWebView[Android WebView receiver]
```

The browser CMS does not render PDFs or directly change React state. It asks the local HTTP server to issue commands. The server queues each command, `App.js` applies it, then the app acknowledges it. The same React actions are used by the TV controls and CMS controls where they represent the same operation.

## Project map

| File or folder | Responsibility |
| --- | --- |
| `index.js` | Registers the React Native component named in `app.json`. |
| `App.js` | Main TV app: login screen, home screen, PDF viewer, Ads player, timers, remote events, and CMS command handling. |
| `android/app/src/main/java/com/nextview/pdfviewer/MainApplication.java` | Creates React Native and registers the custom Android packages. |
| `MainActivity.java` | Main Android activity; keeps the TV awake and forwards remote key-down events. |
| `HardwareKeyModule.java` | Converts Android D-pad keys into React Native `onHWKeyEvent` events. |
| `FilePickerModule.java` | Opens the PDF picker, requests storage access, scans USB/TV Ads folders, and manages Ads file access. |
| `PDFRendererModule.java` | Opens PDFs with Android `PdfRenderer` and returns rendered pages as PNG data URLs. |
| `AdsVideoView.java` / `AdsVideoViewManager.java` | Native video view used for video ads; exposes playback completion and seek commands to React Native. |
| `CmsWebPlaybackView.java` / `CmsWebPlaybackViewManager.java` | Full-screen Android WebView for authenticated CMS website and YouTube playback commands. |
| `CmsServerModule.java` | React Native bridge for the CMS server, login, saved settings, playlist storage, state, and command delivery. |
| `CmsHttpServer.java` | NanoHTTPD server on port `8081`; serves the CMS and handles its HTTP API. |
| `DeviceDiscoveryManager.java` | Advertises each TV's CMS with Android NSD and keeps the local discovered-device list. |
| `android/app/src/main/assets/cms.html` | Browser CMS page embedded in the APK. The phone/computer downloads this page from the TV. |
| `BootReceiver.java` | Attempts to launch the app on Android boot and package replacement. TV firmware may restrict this. |
| `UsbMountReceiver.java` | Listens for USB media mount events and notifies the app. |
| `android/app/src/main/AndroidManifest.xml` | Declares app permissions, TV launcher support, boot receiver, USB receiver, and activity. |
| `android/app/build.gradle` | Android application ID, version, dependencies, and APK build configuration. |
| `src/screens/`, `src/navigation/` | Additional screen/navigation files exist, but the current registered entry path is `index.js` → `App.js`. |

## How to use the TV app

### First launch

1. Install and open NV PDF Viewer on the TV.
2. Android 12+ begins with a brief animated NVPDF vector wordmark inside a blue system icon circle; the React Native startup splash then uses a dark starfield, a letter-by-letter NVPDF wordmark, and orbiting PDF, image, video, and live-screen cards while the app restores its saved playlist and settings. The React splash displays for at least 6.8 seconds (with an 8-second initialization failsafe).
3. On first use, enter the TV's IP-derived password, formatted as `NV` + the sum of its four IPv4 octets + `0`. The login validation is performed by the Android native module. After a successful first login, the accepted password is stored on that TV.
4. After authentication, the app checks whether Ads storage access is enabled. If it is off, Android opens the app-specific **All files access** settings page directly, without an in-app prompt. The owner must switch on access there; apps cannot silently grant this special permission. When you return, the app checks again and starts an Ads scan automatically if permission was granted. If access stays off, the app does not reopen settings repeatedly during that session; choosing **Ads** opens the settings page again.
5. The home screen shows a QR code and the TV's local CMS address.
6. Use **Open library** to start the saved PDF/image/video playlist. If the library is empty, the app opens the PDF picker. Use **Ads** for the separate USB Ads player.

The TV and browser CMS accept the same `NV`-prefixed password. Older saved numeric passwords are migrated by adding `NV`; saved passwords survive normal app restarts and app updates. Android Clear Data or uninstall clears the saved password.

### Home screen

- **Open library** starts saved PDFs, images and videos in sequence. If no saved library exists, it opens Android's multi-select PDF picker. In the CMS, upload PDFs with **Upload PDFs**, upload images/videos with **Upload images / videos**, then choose **Open playlist**.
- **Ads** asks the native scanner to find supported Ads media, requesting access if needed.
- The QR code opens the browser CMS address. Keep the browser device and TV reachable on the same local network; a phone hotspot can serve as that network if both devices join it.

### PDF controls

The PDF viewer shows the current filename, document position, page position, and controls:

- **Previous / Next** navigate pages. At document boundaries they move between PDFs in the playlist.
- **Rotate** turns the current PDF page clockwise by 90 degrees per press.
- **Timer ON/OFF** starts or stops timed page advance.
- **Timer N seconds** cycles through 5, 10, 15, 30, and 60 seconds on the TV. The CMS can set a value from 1 to 3600 seconds.
- **Full screen** hides the controls. Press/select the screen to return to the controls.
- **Clear library** removes app-imported library files and the saved playlist. Media selected from Android document providers is removed from the playlist; the original USB/provider files are not deleted.
- **Close** exits the current PDF viewer.

When timed playback reaches the final page of the final PDF, it returns to the first page and continues. A manual Previous/Next/Rotate action stops the timer.

### Ads controls

The Ads player automatically advances images and PDF pages after its configured duration. A video runs until it completes, then the next ad starts. The Ads duration is controlled from the CMS and is clamped to 1–3600 seconds.

In Ads mode, Down rotates the entire media stage by 90 degrees. The rotation applies to images, PDF pages, and videos. Left/Right seek a playing video by ten seconds.

## PDF flow

1. `App.js` calls `FilePickerModule.pickPDFs()`.
2. Android opens `ACTION_OPEN_DOCUMENT`, allowing multiple PDF selections and requesting persistent read access where supported.
3. The app passes each selected URI to `CmsServerModule.importPdf()`.
4. The native module copies the PDF into the app-private `cms-uploads` directory and returns a stable file URI and display name.
5. `App.js` calls `PDFRendererModule.openDocument()`, gets the page count, and calls `renderPage()` for the page to show.
6. `PDFRendererModule` uses Android `PdfRenderer`, scales to the requested TV canvas, paints a white background, applies the requested angle, encodes PNG, and returns it to JavaScript.
7. JavaScript displays the PNG with a React Native `Image` and saves the playlist through `CmsServerModule.savePlaylist()`.

Page indexes in JavaScript/native calls are zero-based. The labels on screen are one-based for people. Saved playlist entries are filtered on load if their local file no longer exists.

## Ads flow

### Where Ads can come from

`FilePickerModule.scanAdsFolder()` tries sources in this order and uses the first source that contains supported files:

1. A mounted removable USB volume's `Ads` folder.
2. The TV's public internal-storage `Ads` folder.
3. CMS-uploaded Ads in app-managed TV storage.
4. MediaStore results for Ads media.
5. A previously selected Android document-tree folder, if available.

This priority means a pendrive Ads folder takes precedence over TV storage while it contains playable files. Files inside the selected Ads folder can be in subfolders; the scanner searches recursively and sorts filenames.

Supported extensions are PDF; JPG/JPEG, PNG, WEBP, GIF, BMP, HEIC; and MP4, M4V, WEBM, 3GP, MKV, AVI, MOV, MPEG, TS. Whether a video codec plays also depends on Android TV's media decoder.

### Automatic and manual start

- After app authentication, the foreground app scans every three seconds while Ads are not playing or manually suppressed.
- USB mount/unmount signals request a rescan after a short settle period. The periodic scan is a fallback for TV launchers that omit mount broadcasts.
- The **Ads** home button scans on demand. **Scan USB** / **Start loop** in the CMS also scan and start the Ads playlist.
- If no files are found, the app shows an instruction screen. Choosing Return to Home suppresses automatic retry until the user starts Ads again or the app is relaunched.

### Playback details

- Images render through React Native `Image`.
- PDF ads render through `PDFRendererModule`; the ad page counter advances through pages before moving to the next item.
- Video ads play through the native `AdsVideoView`. The next item starts on completion or playback error.
- A cycle ID is added to the video view key so a one-item playlist can replay the same URI after completion.
- The previous image/frame can remain visible while a video prepares to avoid a black transition.
- The Ads rotation is a transform on the entire stage. For 90/270 degrees the stage swaps its width and height before the transform so quarter-turned content fits the TV screen.

## Login and CMS flow

### TV and CMS authentication

1. The React app asks `CmsServerModule.getSavedLoginPassword()` whether a password was accepted earlier. If so, the TV interface unlocks on launch.
2. If no saved password exists, the user enters the IP-derived `NV`-prefixed password in the TV app or browser CMS.
3. Both login entry points call the same native `isLoginPasswordValid()` logic. The first accepted password is saved in app-private `SharedPreferences` and reused for future logins.
4. A successful browser login creates a random CMS session token. The TV stores that token in app-private `SharedPreferences`; the browser stores it in per-TV `localStorage` and sends it as `X-CMS-TOKEN` with protected requests.
5. A saved session survives TV app restarts and normal updates, so the same browser profile does not need the TV password again. Clearing browser site data loses the browser token; clearing the TV app's data or uninstalling it removes the TV-side token. The Disconnect action revokes that TV's token.

### Connecting from a browser

1. Connect the TV and phone/computer to a network that allows local devices to reach each other.
2. Scan the QR code on the TV or open the displayed local address with port `8081`.
3. Enter the password on the CMS login page.
4. The page polls playback state once per second. Viewer buttons send commands; upload controls transfer files to the TV.

The server is plain HTTP on the local network. Do not forward its port to the public internet. The CMS is meant for a trusted local network.

## Multi-TV discovery and control

Each updated TV advertises a DNS-SD/mDNS service on the local network. The TV whose CMS page is open returns its discovered list to that page; there is no permanent coordinator server. Device records contain a stable app-generated ID, display name, CMS port, app version, and protocol version. They do not contain login passwords or session tokens.

The CMS probes discovered TV addresses and shows reachable, offline, and incompatible protocol versions separately. Connect to each TV by entering that TV's own password into its login endpoint. The browser keeps a separate session token per TV; a token from one TV is never used on another TV. Tokens are persisted by their matching TVs, so app restarts do not require reconnecting. Browser storage is scoped to the CMS page's origin; opening the CMS at a different IP/host creates a separate browser origin and may require connecting again there.

Select one or more connected TVs and use the PDF, timer, Ads, or upload controls. Commands and PDF/Ads uploads go directly from the browser to each selected TV in parallel. Results are shown per TV because a group action can succeed on some devices and fail on others. The Storage Manager shows a separate browser for each selected TV. If every connected TV is selected, it shows only the TV serving the current CMS page. Each browser operates on that TV's own physical storage.

Automatic discovery requires multicast to pass between TVs. Guest Wi-Fi, access-point client isolation, VLANs, VPN routing, and some hotspot implementations can prevent discovery or direct connections. This app currently targets Android 16 / SDK 36; Android permits local-network access at this target without a runtime permission. If the project later targets Android 17 / SDK 37, add and request `ACCESS_LOCAL_NETWORK` before peer discovery/control. Refresh the device list after a network change. IPv4 and unscoped IPv6 peer addresses are supported; link-local IPv6 is omitted because browser clients cannot reliably route it without an interface scope.

Discovery is not authentication. Public discovery records and `/api/device-info` expose only device identity/version information. Each TV still checks its own password and session before accepting commands or uploads. Browser-to-TV CMS traffic uses the project's local HTTP setup, so use a trusted network.

### CMS API map

Every protected request includes the session token header.

| Endpoint | Purpose |
| --- | --- |
| `GET /` or `/index.html` | Serve the bundled `cms.html` page. |
| `GET /api/qr.png` | Return a QR code for the server address. |
| `POST /api/login` | Validate a password and create a CMS session. |
| `POST /api/logout` | Revoke this browser's session on this TV. |
| `GET /api/status` | Return the current app state for the CMS dashboard. |
| `GET /api/devices` | Return the authenticated TV's discovered-device list. |
| `GET /api/device-info` | Return public identity/version metadata for discovery reachability checks. |
| `POST /api/command` | Submit viewer or Ads controls to the app command queue. |
| `POST /api/upload` | Upload PDF files to the PDF library. |
| `POST /api/media-upload` and `POST /api/media-upload-chunk` | Upload library images/videos; large files are sent as bounded chunks and then appended to that TV's library playlist. |
| `POST /api/ads-upload` | Upload an Ads file. |
| `POST /api/ads-upload-chunk` | Receive a chunk of a large Ads upload. The browser uses chunks for files over 100 MiB. |
| `/api/storage/*` | List, create, upload, move, and remove CMS-managed storage items. |
| `POST /api/reload` | Request a TV app restart. |

The CMS accepts a fixed set of command names in `CmsHttpServer.java`. `App.js` applies those commands and calls `completeCommand()`; duplicate delivery is guarded by command IDs and a native outbox.

### CMS controls

The current CMS page supports multi-TV discovery and selection, connected-TV labels, PDF plus image/video library upload and playlist controls, Ads scan/start/stop/navigation, Ads rotation, Ads upload/clear, video seek, timer controls, website/YouTube playback, playback status, health/error cards, and reload. The **PDF & media library** is one per-TV ordered playlist: PDFs are imported into the app library, while images/videos can be selected in the CMS and uploaded in chunks. Select **Open playlist** to play it; it opens fullscreen by default. Tap/select the screen or press TV Back to reveal playlist controls. TV remote and CMS Previous/Next move through PDF pages and media items. PDFs/images use the configured page timer; videos play until completion before advancing. Library uploads do not enter USB Ads or CMS Ads playback; those remain separate. Use **Rename** on a connected TV card to assign a CMS-only label; it is saved in that browser and follows the discovered device ID across refreshes. The TV's Android/network name is unchanged. Below **TV storage**, the health card follows the current selection and reports app version, shared-storage free/total capacity, last successful CMS contact, and recent playback errors from those selected TVs. The `/api/health` endpoint is authenticated; playback errors expire after 15 seconds and are pruned from the TV's app-private preferences. TV Storage follows the current selection and shows a separate manager for each selected TV, except Select All, which shows only the current CMS host's storage.

### HTTPS CMS and PC screen share

The regular CMS remains available over HTTP on port `8081`. PC browser capture requires a secure origin, so each TV also starts an HTTPS CMS on port `18443`. On the HTTP login page, download that TV's public certificate and install it in the PC user's **Trusted Root Certification Authorities** store. Then open the secure CMS link and sign in there. HTTP and HTTPS use separate browser origins, so the HTTPS page needs its own first login. Current Chrome may ask permission before an HTTPS page can make HTTP requests to local TVs; allow that prompt for multi-TV control.

The HTTPS identity is per TV install. The private CA key stays in app-private storage; only the public certificate is offered for import. Android Clear Data or uninstall creates a new identity, requiring a new certificate import. A new local IP causes the TV to issue a server certificate for the current IP. The HTTP CMS remains available if HTTPS startup fails. Use this only on a trusted local network; do not forward either port to the public internet.

On Android phones, the CMS offers **Share phone screen** instead of the PC browser capture button. The updated NVPDF APK must also be installed on the phone. The CMS stores selected-TV addresses and short-lived peer tokens behind a random, single-use setup code on the TV hosting that CMS. Tapping **Open NVPDF phone sharing** opens the APK's dedicated Android activity; the user approves the system screen-capture prompt, then a foreground service captures the phone display and sends it directly to each TV over native WebRTC. The persistent Android notification has a **Stop** action; the CMS **Stop sharing** button also stops all selected receivers. Cancelling permission removes the pending TV sessions. The one-time setup code expires after two minutes and is deleted when fetched or cancelled. The phone must stay on the same reachable network as the TVs. Android secure apps may appear black by system design; Android audio, taps, and keyboard input are not shared. iPhone/iPad browser capture is not supported by this Android implementation.

To share, open the secure CMS, connect/select TVs, click **Share PC screen**, and choose a screen, app window, or browser tab in the browser picker. The browser requires this user gesture and capture permission each session. Every selected TV, including the TV serving the current CMS page, receives the live video; **Select all connected** targets every connected TV. The PC browser sends captured video directly to each selected TV over WebRTC; the TV's Android WebView receives and decodes it continuously. The receiver stretches the complete captured image to fill each TV screen without cropping or letterboxing; portrait and landscape aspect ratios can therefore look distorted. The sender prefers motion at up to 30 fps and 4 Mbps per TV connection. HTTPS API calls exchange the WebRTC offer/answer and keep the session alive. Audio and keyboard/mouse input are not sent. The TV shows the video over its current playback, then restores playback after **Stop sharing**, capture ending, or a short network timeout. Each selected TV uses its own direct peer connection, so PC upload bandwidth increases with the number of TVs. Browser local-network permission, network isolation, WebRTC support in Android System WebView, or device connectivity can prevent multi-TV delivery. The TV does not need Android screen-capture permission because capture occurs on the PC.

### CMS website and YouTube playback

In the CMS **Web / YouTube** panel, select one or more TVs, enter a website URL or YouTube video URL, and choose its matching Play button. The authenticated `/api/command` endpoint validates the URL type and sends the command independently to each selected TV. Website URLs must use HTTP or HTTPS. YouTube watch, short, Shorts, live, and embed URLs are reduced to a video ID and opened through YouTube's privacy-enhanced embedded player.

Each TV opens the content in its own native Android WebView with Android system bars hidden for immersive full-screen playback. The player stage uses the saved Web playback rotation; quarter-turn rotations swap the stage dimensions before rotation so the content still covers the display. YouTube's 16:9 player uses a slightly overscanned cover-sized iframe on portrait stages, filling the display height and cropping a small amount from the sides to avoid edge gaps. Single YouTube videos loop using the video ID as the playlist parameter. The last playback intent is saved locally, including Web/YouTube URL and rotation, PDF playlist index/page/rotation, or Ads item/page/rotation. The app restores it after process restart; for TV reboot, the existing boot receiver must be allowed to launch the app (some TV firmware may require vendor auto-start permission). TV Down rotates Web playback, and CMS Rotate updates its stored angle. Use the TV Back key or **Close web playback** in CMS to remove the page and clear the saved intent. HTTPS errors are not bypassed, local file/content URLs and non-web navigation schemes are blocked, and JavaScript/file access from local storage is not exposed to the page. Websites and YouTube require network access from each TV; DRM, age/privacy restrictions, sites that reject WebViews, regional restrictions, or YouTube playback policy can prevent playback. Audio/video autoplay depends on the website's player and TV WebView build.

The screen-share API includes `GET /api/cms-ca.crt`, `POST /api/screen-share/start`, `POST /api/screen-share/offer`, `GET /api/screen-share/answer`, `POST /api/screen-share/heartbeat`, and `POST /api/screen-share/stop`. Android phone handoff adds authenticated `POST`/`DELETE /api/screen-share/mobile-config` and a short-lived one-time `GET /api/screen-share/mobile-config?code=…` claim. Video travels peer-to-peer and is not saved on the TV.

## Remote control behavior

`MainActivity.onKeyDown()` passes Android key codes to `HardwareKeyModule`. The module emits `onHWKeyEvent` with a key type (`left`, `right`, `up`, `down`, `center`, or `back`) and Android key action. JavaScript handles key-down events (`eventKeyAction === 0`).

| App state | Remote behavior |
| --- | --- |
| Login | Android TV focus/keyboard handles the password and Login button. |
| Home | Left/Up focus PDFs; Right/Down focus Ads; center selects the focused action. |
| PDF viewer controls | Left/Right move focus through the controls; center activates the focused button. |
| Clean PDF view | Select/tap the page to leave full screen and show controls. |
| Ads playback | Down rotates Ads; Left/Right seek the active video by 10 seconds. |

React Native focus callbacks are the primary focus source; the left/right event listener provides a fallback on TV launchers that fail to update JS focus consistently.

## What is saved and where

| Data | Storage | Notes |
| --- | --- | --- |
| Accepted app/CMS login password | `SharedPreferences` file `cms_library` | Survives normal restarts and app upgrades; removed by Android Clear Data/uninstall. |
| Library playlist | `SharedPreferences` key `playlist` | Ordered PDF, image and video entries store URI, display name and media type. CMS uploads live in app-private `cms-uploads`; locally selected image/video `content://` URIs rely on Android's persisted document permission. Missing file entries are skipped on load. |
| App-imported library media | App-private `cms-uploads` directory | Includes CMS-uploaded PDFs/images/videos; cleared with the library. Local document-provider media is referenced through persisted `content://` permission and is not copied into this directory. |
| Timer enabled and duration | `SharedPreferences` file `cms_library` | Timer duration is clamped to 1–3600 seconds. |
| PDF rotation | `SharedPreferences` key `viewer_rotation` | Normalized to a quarter-turn angle and restored at launch. Closing/clearing the viewer resets the active PDF angle. |
| Ads rotation | `SharedPreferences` key `ads_rotation` | Stored separately; Ads start/stop does not clear it. Restored before Ads playback. |
| Last playback intent | `SharedPreferences` key `last_playback_intent` | Persists the active Web/YouTube URL and rotation, PDF index/page/rotation, or Ads item/page/rotation; explicit close/stop returns the intent to Home. |
| Playback errors | `SharedPreferences` key `playback_error_log` | Keeps up to 25 recent Web, PDF, Ads-video, and CMS command errors; the health API and CMS card automatically expire them after 15 seconds. |
| CMS device labels and last seen | Browser `localStorage` | Custom TV labels and each TV's last successful CMS contact are scoped to the browser that uses that CMS. |
| CMS last action | Browser `localStorage` key `nvCmsLastAction` | Keeps the most recently reported CMS action label visible after the CMS page reloads. |
| CMS uploaded Ads | TV Ads storage / app-managed Ads directory | Scanner priority applies; clearing CMS Ads removes CMS-managed items and keeps manually copied items. |
| Selected document-tree URI | `SharedPreferences` file `usb_ads`, key `ads_tree_uri` | Used as a fallback when direct USB scanning is unavailable. Android's persisted permission can still be revoked by the system/user. |
| CMS session token | Browser `localStorage` and app-private `SharedPreferences` on that TV | One random token per browser/TV pair; survives normal app restarts and is revoked by Disconnect. Clearing browser site data, Android Clear Data, or uninstall removes the saved authorization on the corresponding side. |

Settings are written with Android `SharedPreferences.apply()`. “Persisted” means the app writes them to local app storage; it does not mean they sync to another TV.

## Android permissions and startup

The manifest declares network, Wi-Fi state, external storage/media, boot, and USB-host capabilities. On authenticated launch, JavaScript checks the native access state. Android 11+ opens the app-specific All files access page; TV builds that omit that page fall back to the generic All files page and then the app's system settings page. Android 6–10 use the normal storage permission prompt because those versions do not have the All files access screen. On return to the app, `AppState` triggers a fresh permission check and Ads scan. If access remains off, the app does not loop the settings page during that session. The TV owner must enable/grant access; Android does not let a normal app grant it itself.

Actual USB access depends on Android version and TV vendor:

- On Android 11/API 30 and later, direct filesystem scanning may require the owner to enable **All files access** for the app in system settings.
- Android 13/API 33 and later also requests image/video media permissions for MediaStore fallback scanning.
- If direct mount scanning cannot read a vendor's USB volume, the app can use MediaStore or a previously selected document-tree folder.
- USB file access can be removed or restricted by the TV after a system update or storage remount. Reconnect the drive and re-grant/reselect access if scanning fails.

`BootReceiver` listens for Android boot, vendor quick-boot, unlock, and app-replaced broadcasts and attempts to relaunch the app. Some TV firmware blocks third-party background launches; enabling the vendor's auto-start permission or choosing the app as the Home app may be required. The manifest includes an optional Home/launcher intent filter.

`MainActivity` sets `FLAG_KEEP_SCREEN_ON` on creation and reasserts it whenever the activity resumes, including after returning from Android settings. This prevents the normal idle screen timeout from putting the display to sleep while the app is visible. Android/TV firmware can still honor a physical power-off/standby command or enforce its own power policy.

## How to run and build

### Requirements

- Node.js 22.11 or newer (see `package.json`).
- JDK 17.
- Android SDK / Android Studio with API 36 and Build Tools 36.
- ADB and a TV/device with developer options enabled for direct install/debug.

### Install JavaScript dependencies

From the project root:

```powershell
npm install
```

### Run a debug app

Start Metro in one terminal:

```powershell
npm run start
```

Connect the TV by ADB, then in another terminal:

```powershell
npm run android
```

If Metro is not available on the TV, keep the Metro terminal running and verify the TV can reach the development machine. For a standalone APK, use a release build instead.

### Build APKs

From `android/`:

```powershell
.\gradlew.bat assembleDebug
.\gradlew.bat assembleRelease
```

Outputs:

- Debug: `android/app/build/outputs/apk/debug/app-debug.apk`
- Release: `android/app/build/outputs/apk/release/app-release.apk`

The CMS HTML lives in Android assets and is packaged in the APK; it is not a separately deployed web site. The current Android build targets API 36, supports ARM 32-bit and 64-bit, enables Hermes and the React Native new architecture, and uses app version `1.0.9` / version code `10` in `android/app/build.gradle`.

Before distributing an update over an installed APK, increase `versionCode` in `android/app/build.gradle`. Keep the signing key consistent with the installed build; a debug-signed APK is suitable for internal development but not a production signing strategy.

## How to make common changes

### Add or change a TV control

1. Add/update the action in `App.js` and keep it as the source of truth for the TV button.
2. If it must be available from the CMS, add its button in `cms.html` and send a command name.
3. Allow that command in the whitelist in `CmsHttpServer.java`.
4. Handle it in `cmsCommandRef.current` in `App.js`.
5. If the action needs status feedback, include that value in the `updateState()` object in `App.js` and display it in `cms.html`.
6. If it needs Android-only capability, expose a `@ReactMethod` or native view command and ensure the module/package is registered in `MainApplication.java`.

### Add a new setting that should survive restarts

1. Add a key and read/write it in `CmsServerModule.java` using the existing `cms_library` preferences.
2. Include it in the map returned by `getViewerSettings()`.
3. Restore it before marking `settingsReady` in `App.js`.
4. Include it in the `saveViewerSettings()` call and its React effect dependencies.
5. If the setting affects first render, set a ref/state before opening the saved document or starting automatic playback to avoid flashing a default value.
6. Update this document's persistence table.

### Change supported Ads formats

Update `adType()` in `FilePickerModule.java`. Confirm the relevant content is handled by `showAd()` in `App.js`, then update the extension list in this guide and README. Video decoding depends on the TV's Android codecs.

### Change a PDF rendering detail

`PDFRendererModule.renderPage()` controls native raster size, background, scaling, and rotation. `App.js` chooses when pages are opened/rendered and displays the resulting image. Keep page index, rotation, and output sizing consistent at both ends.

## Troubleshooting

| Symptom | Checks |
| --- | --- |
| TV stays on the login screen | Confirm the entered value is numeric; confirm TV has an active network address. The native validator is shared with CMS login. Existing saved credentials remain until Android Clear Data/uninstall. |
| CMS QR opens but page does not load from phone | Confirm both devices are on a network that allows local device-to-device traffic; try the displayed address with port `8081`; check TV firewall/router isolation. |
| CMS asks to connect again | Check whether the browser site data was cleared or the CMS address changed. Browser tokens are scoped to the CMS origin; use the same CMS address/profile to reuse them. |
| PDF picker opens but PDF will not render | Re-select the file; check that it is a readable PDF and that Android returned a valid URI. For CMS uploads, verify app storage has space. |
| USB Ads are not found | Confirm the folder is named `Ads`; use a supported extension; allow All files access on Android 11+; reconnect USB and try **Ads** or CMS **Scan USB**. A selected document-tree permission may need to be granted again. |
| TV Ads play instead of pendrive files | The scanner uses the first source with supported files. Remove/rename files from higher-priority sources if you want a lower-priority source to be selected. |
| Video is unsupported or stops quickly | Try a common MP4/H.264 file. Container/codec support depends on the TV's native Android decoder; the app advances on a native playback error. |
| Ads angle resets unexpectedly | Check that the installed APK contains the current settings code and that app data was not cleared. The Ads angle uses its own setting key. |
| APK build waits or fails before compilation | Check JDK/SDK installation, network access for Gradle dependencies, and the Gradle wrapper cache lock under the configured Gradle user home. Do not delete a cache lock while another Gradle process is running. |
| App does not reopen after TV reboot | TV firmware may block boot receivers. Enable the manufacturer's auto-start/background launch setting or configure the app as the TV Home app if intended. |

## Current limits and useful notes

- This is an Android TV APK. The React Native package lists iOS scripts, but the custom native modules in this project are Android Java implementations; do not assume the iOS app has equivalent functionality.
- The CMS and app share one native password validator. The CMS uses HTTP on the local network, not HTTPS.
- A TV can change IP address after changing Wi-Fi/hotspot or reconnecting. The QR code is regenerated from the address available to the app when it requests the CMS URL.
- A normal app APK does not silently install other APKs; managed-device or manufacturer support is needed for that.
- TV launchers, storage permissions, USB mount paths, codecs, and boot behavior vary by manufacturer. Test on the actual target models before distributing an update.
- Keep this document in sync when changing command names, native bridge method signatures, persisted settings, file formats, permission requirements, or build versions.

## Live TV preview in CMS

Each connected TV card has two separate controls. The eye opens the low-rate PixelCopy snapshot preview. The **LIVE** button starts a WebRTC video stream: the CMS creates a receive-only peer, the TV asks Android for MediaProjection approval, then the TV foreground service streams the TV display back to the browser. **Hide preview** and Escape hide the CMS dialog while keeping the current capture session alive; the CMS sends a pause state so the TV disables its outgoing video track. Reopening LIVE on the same TV reuses that session without another Android prompt. **Stop live session**, logout, choosing another TV, the TV notification's Stop action, or expiry after the CMS heartbeat disappears ends capture. A new capture session requires Android approval again.

Snapshot preview is intentionally limited to one TV at a time and roughly 1–2 frames per second at up to 800 pixels wide. WebRTC live preview is also one TV at a time and streams audio-free display video while its session is active. Android requires the TV user to approve screen capture; Android 14+ requires approval for each new capture session. Keeping the same session active avoids repeat prompts until it ends, but leaves the Android capture indicator and ongoing service notification visible. If the CMS heartbeat disappears, the app stops capture as a privacy safeguard; starting again then requires approval. Android secure/DRM surfaces retain the platform's capture protection and can appear black. WebRTC captures the device display, so notifications or other visible system UI may appear in the preview.

The command is handled through the regular authenticated CMS command queue. The frame endpoint also requires that TV's CMS session token and disables caching. When changing this flow, keep the command whitelist in `CmsHttpServer.java`, command handler in `App.js`, native module method, capture lifecycle, authenticated frame endpoint, and CMS eye button/polling in sync.
