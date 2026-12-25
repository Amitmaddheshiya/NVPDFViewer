# NV PDF Viewer / NV TV Control — Project Guide

This guide describes the code and operating flows currently in this repository. Use it as the first map before changing the app, CMS, authentication, playback, certificates, or screen sharing. Keep it updated when behavior or file ownership changes.

## Contents

1. [Project at a glance](#project-at-a-glance)
2. [How the app is built](#how-the-app-is-built)
3. [Architecture and request flow](#architecture-and-request-flow)
4. [Features](#features)
5. [Password and login](#password-and-login)
6. [Network addresses and ports](#network-addresses-and-ports)
7. [PC screen sharing and certificate setup](#pc-screen-sharing-and-certificate-setup)
8. [Android phone screen sharing](#android-phone-screen-sharing)
9. [TV media folders and persistence](#tv-media-folders-and-persistence)
10. [Startup, power cycling, and offline behavior](#startup-power-cycling-and-offline-behavior)
11. [Important files and where to make changes](#important-files-and-where-to-make-changes)
12. [Build and run](#build-and-run)
13. [Troubleshooting](#troubleshooting)
14. [Known limits and maintenance checklist](#known-limits-and-maintenance-checklist)

## Project at a glance

The project is an Android TV / Google TV player with a browser-based local network CMS. The TV runs the Android app and also hosts the CMS web page. A PC or phone on the same local network opens the CMS to control one or more discovered TVs.

The main technologies are:

- React Native 0.86 and React 19 for the TV player and settings UI.
- Java Android modules for the local web server, storage access, PDF rendering, device discovery, certificates, and phone screen capture.
- `NanoHTTPD` for the CMS HTTP/HTTPS servers.
- Android `PdfRenderer` for PDFs, ExoPlayer for video playback, ZXing for QR codes, Bouncy Castle for the local certificate authority, and WebRTC for live screen sharing.
- The CMS itself is a static HTML/CSS/JavaScript asset, not a separate web service or Node server.

Current Android application version is declared in `android/app/build.gradle` (`versionName` and `versionCode`). Update the version code when creating an installable update that must replace an older APK.

## How the app is built

### Runtime pieces

```text
PC browser ── HTTPS CMS (18443) ─┐
                                ├── TV's CmsHttpServer ── authenticated command ── React Native App.js
Phone browser/app ─ HTTP/HTTPS ──┘                                      │
                                                                         ├── native PDF / storage modules
                                                                         ├── TV media and Ads player
                                                                         └── screen-share receiver / web playback
```

1. Android launches `MainActivity`, which loads the React Native app.
2. `CmsServerModule` starts the TV-local HTTP server on port `8081`, the secure HTTPS server on `18443`, and local device discovery.
3. `CmsHttpServer` serves `cms.html`, authenticates requests, handles uploads and screen-share signaling, and sends commands to `CmsServerModule`.
4. `CmsServerModule` keeps commands in an acknowledgement-based outbox and forwards them to React Native.
5. `App.js` owns playback state and applies the command. Native Android modules do the OS-specific work.
6. The CMS polls status and device discovery, then updates its status cards and operation messages.

The HTTP server does not directly change the React playback UI. Keep commands flowing through the server-to-module-to-React path so the app remains the owner of playback state.

### CMS command path

Most CMS actions use an authenticated command request. The TV server creates a command with an ID and waits for the React side to acknowledge completion. The command stays in the native outbox until acknowledged, so a brief React bridge reload should not silently discard an action. Multi-TV actions are sent to each selected device independently; they are not a transaction across all TVs.

### Screen layout publish path

The CMS editor stores a browser-side draft in `localStorage` while editing. `Publish screen` validates the layout and sends it to each selected TV. `App.js` validates the command and writes the final JSON synchronously to Android `SharedPreferences` through `CmsServerModule.savePublishedScreen`. The TV then renders the saved sections and ticker. `Start screen` and `Stop screen` control whether the published layout is currently shown. `Clear publish + play Ads` clears the published layout and returns playback to Ads. The Visitor Welcome Wall FAQ editor reads saved FAQ JSON from every selected connected TV through the authenticated `/api/visitor-faqs` endpoint; it displays the first selected TV's list and warns if lists differ or a TV cannot be read. Legacy TVs merge any missing default FAQ pairs up to 30 once while preserving existing custom pairs. Edits remain in the browser until **Save Welcome Wall** successfully applies them to all selected TVs.

The current editor supports one to four sections. A section can be empty, media (uploaded image/video playlist), web, YouTube, live screen share, Face Scan, or Avatar Welcome. Face Scan and Avatar Welcome use the TV's saved camera and Visitor Welcome Wall configuration; they do not store camera frames or visitor face images. The published section owns the camera and speech session and releases them when the section unmounts. Only one visitor section is allowed in a layout because the native TV app has one Camera2 face detection session. CMS, the React command handler, and the TV CMS HTTP server all enforce this limit. The embedded visitor screen measures its section bounds and scales the title, avatar, greeting, and Ask button to that area. Section position and size are percentages of the usable content area. When a non-empty ticker is enabled, its height is reserved at the selected top/bottom edge and section geometry is mapped into the remaining area. With no visible ticker, sections use the full screen. Rotation is global to the layout and is applied inside that usable area. `Equalize sections` changes the editor draft into equal-sized boxes; publish the layout to send those new sizes to TVs. Existing published layouts are also interpreted within the ticker-free area whenever their saved ticker is visible.

The ticker supports enabled/disabled, top/bottom placement, message, text size, scroll speed, text/background colors, bold, and static mode. Static mode centers the ticker text rather than scrolling it. Its height is based on font size with a minimum height; the CMS preview scales that height against a logical 960×540 TV canvas. CMS drag/resize and equalize operate within the reserved content viewport, not behind the ticker.

## Features

### TV player

- The APK home screen keeps the CMS QR code/URL and Ads button, adds a responsive animated starfield, and displays a locally generated dummy ID in `NVTV-` + 12 digits + 2 uppercase letters format. The ID is saved in app-private preferences and stays stable for that install; it is display-only and is separate from LAN discovery identity and login credentials. Clearing app data or reinstalling creates another ID.
- Displays imported PDFs and saved PDF playlists with page controls and timer options.
- Plays image, video, and PDF content from Ads playlists. Video advances at the end; image/PDF pages use the configured duration.
- Searches USB volumes for an `Ads` folder, and can also use the TV's internal `/storage/emulated/0/Ads` folder. CMS-uploaded Ads are copied to the TV's Ads storage. The Ads player is separate from the published screen editor.
- Supports website and YouTube playback when the TV can reach the requested service.
- Provides remote control key handling for playback actions (including the Ads and web playback actions implemented in `App.js`).
- Can render a published multi-section screen, including per-section image/video playlists, web/YouTube, a live-share receiver, a live Face Scan visitor panel, or the Avatar Welcome greeter. Face Scan and Avatar Welcome use the TV's saved greeting, voice, camera, wall title, logo, colors, and FAQs. Only one visitor panel can run in one published layout; unmounting it stops face detection, speech recognition, and its timers.
- Restores the last active display mode after an app/TV restart: the last USB Ads item when available, the saved published screen, Face Scan, or Avatar Welcome. Mode changes are synchronously committed to app-private preferences before the new mode starts; Ads mode is saved before USB permission checks or scans, and delayed Ads scans are discarded if a newer mode is selected. Published layouts are committed before their playback intent. Visitor camera mode starts again only when Android camera permission and the saved camera are available. Face detection stops while Android is backgrounded and restarts when the app becomes active again.
- Visitor Welcome Wall mode opens the selected front, back, or exposed external camera and runs the bundled face detector locally. A face present for about 700 ms triggers one spoken CMS greeting; a gap of about 1.6 seconds marks that visitor as gone and allows the next arrival to trigger another greeting. Detection checks frames about every 300 ms while a visitor mode is open. Face Scan hides its CMS welcome panel until a face is detected, then hides it after the visitor-gone delay; Avatar Welcome keeps the panel visible at all times. A new detected visitor triggers the spoken greeting and celebratory sparks.
- **Face Scan** opens the live camera preview. **Avatar Welcome** shows a locally bundled Three.js full-body cartoon greeter over its saved background while the camera detects visitors. The avatar has dimensional lighting, detailed hair and clothing, a gentle idle motion, a speaking mouth animation, and a joined-hands Namaste bow when a visitor arrives. Each new visitor also triggers a transparent canvas fireworks, balloon, and flower burst behind the navbar and welcome text. It has no controls, audio, network calls, or repeating timer; particle counts and pending timers are capped/cleared. A one-finger swipe that starts moving before the hold timer rotates the avatar; two-finger pinch or mouse wheel zooms it. Holding one finger still for the long-press timeout arms avatar movement; dragging afterward moves the avatar. Pinch sequences stay with the WebView, and the navbar, welcome card, and Ask button claim touch only inside their visible bounds; release saves its normalized offset in the TV's private `nv_visitor_assistant` preferences. The welcome panel and navbar can each be long-press dragged and two-finger pinched to resize; release saves each normalized center and scale through `VisitorDiagnosticsModule`. The **Ask** button can be held and dragged to a new normalized position; its size cannot be changed. The navbar starts full width and attached to the top; after shrinking it, it can move horizontally too. Layout is clamped to screen bounds and adapts to orientation and published-section sizes. The saved-camera-unavailable notice uses tiny text at the bottom; other camera errors keep their responsive readable size. Three.js 0.162.0 is pinned because it can use WebGL 1 on compatible older TVs; newer Three.js releases require WebGL 2. If the TV cannot start WebGL or loses its graphics context, an inline SVG version keeps the greeter visible and supports basic drag/pinch/wheel interaction. A swipe rotates, a still long-press followed by a drag moves the avatar, and multi-touch remains available for pinch zoom. The renderer and OrbitControls are bundled locally, so the TV does not fetch avatar code from the internet. Avatar Welcome keeps its CMS greeting visible at all times; Face Scan shows the greeting panel only while a visitor is present. Both screens keep the small circular **Ask** button with a speech-bubble question icon. Pressing it opens the full-screen saved-question list; selecting a question shows its answer and speaks it with Android TextToSpeech. Selecting a saved FAQ never requests microphone permission. **Ask by voice** requests microphone permission only when used. The panel closes after 12 seconds without a question tap or voice activity; answer speech time does not count as idle time. If voice input has no close match, it speaks the fixed ask-staff response. CMS saves up to 30 separate question/answer pairs (140 characters per question, 320 per answer).
- The TV's Ads, Face Detection, setup, and Ask controls are touch targets as well as remote-focusable controls. Ask uses a deduplicated touch-end/remote-press action, stays enabled with an empty FAQ list, and shows microphone or speech-service errors on screen.
- `tools/visitor-avatar-renderer.js` is the Three.js character and OrbitControls source. Bundle it with `npm run build:visitor-avatar` into `android/app/src/main/assets/visitor_avatar_runtime.js`. `visitor_avatar.html` includes the SVG compatibility fallback and loads the local runtime, while `VisitorAvatarView.java` and `VisitorAvatarViewManager.java` host the WebView and forward speaking and greeting-gesture state. Keep Three.js at 0.162.0 for its WebGL 1 path and retain the bundled MIT notice at `android/app/src/main/assets/THREE_LICENSE.txt`.
- The Welcome Wall displays the title in an edge-to-edge navbar strip attached to the top of the screen or published visitor section, with no outer gutter or rounded card corners and extra top/bottom padding. CMS saves navbar background/text colors and font size, plus welcome text color and font size (18–100 px for both). The circle logo scales in proportion to the navbar font size. Full-screen and full-canvas published visitor sections use the saved sizes directly; smaller embedded sections scale the fonts and boxes with their viewport. The navbar title uses the full width left after the logo, wraps to up to three lines, then auto-fits only if needed. CMS can upload a PNG/JPG/WebP logo; the browser resizes it to 256×256 PNG and the TV stores one copy in app-private files, then shows it in a circle beside the title. Replacing the logo overwrites that file. CMS can also upload one welcome-card image and select Birthday, Success, or Simple decoration. The TV resizes the image to at most 1280×960, saves it in app-private files, atomically switches the saved path, and deletes the previous copy; users can remove the saved image from CMS. On TV, it is cropped into a larger circle with two differently colored dotted rings rotating in opposite directions, and the greeting has tighter image and line spacing. The greeting text remains visible with the image. The old decorative screen corner frame is removed. JSON CMS commands declare UTF-8 so titles, greetings, and emoji pass through the TV bridge intact.
- Camera frames, face presence, recognized question text, and answers are held in memory for the active session; the app does not save face photos, visitor identity, visit history, microphone audio, or question transcripts. The configured FAQs, camera choice, and greeting are saved in app-private preferences.
- Reports player state, storage/device information, and recent playback errors to the CMS. The CMS **TV health & playback errors** list measures cards after each refresh and fits its viewport to the tallest card's content, capped responsively when details are long. Multiple selected TVs remain one card per vertical scroll-snap page; long details can scroll inside the current card.

The old separate CMS PDF & media library panel is not part of the current CMS feature set. PDFs can still be used by the Ads player and the Android viewer's own PDF flow.

### CMS

- Finds compatible TVs on the local network and shows selectable device cards.
- Keeps Refresh list, Select all connected, and Clear selection together in one row at desktop, tablet, and mobile widths; button labels wrap within their columns on narrow screens.
- Has status summaries and per-TV health/storage details.
- Controls Ads scan/loop/previous/next/rotation/seek/duration/clear and uploads Ads.
- Starts web and YouTube playback on selected TVs.
- Edits and publishes section layouts, global rotation, equal section sizing, ticker settings, and media playlists.
- Starts and stops PC or Android phone screen sharing.
- Browses and manages selected TV storage using the storage controls. The TV storage panel starts collapsed and opens from its heading; its open/closed preference is saved in the current browser profile.
- Shows **Welcome Wall** as a collapsed dropdown directly above TV storage in one responsive vertical stack. Opening it expands to the full natural height of its settings, without an inner scrollbar, and moves TV storage below it without leaving a gap based on the Ads card height. Its open/closed choice is saved in the browser profile and its first visit starts collapsed. On open, Visitor Assistant settings use five numbered cards: greeting/camera, screen launch buttons, separate Question and Answer FAQ entries, wall title/caption/greeting image and card style, and colors/navbar. The greeting card can use Birthday, Success, or Simple decoration and an uploaded image beside the saved greeting. FAQ editor starts with 30 editable common corporate office Q&A pairs, allows up to 30 pairs, and limits each question to 140 and answer to 320 characters. On a TV with fewer than 30 saved FAQs and no FAQ defaults version 2 marker, the 30 office defaults are merged once into app-private preferences; saved custom pairs remain first and matching defaults are not duplicated. Saving an edited list marks that version so a deliberate shorter list is preserved. **Save Welcome Wall** persists greeting image/style and FAQ settings to selected TVs. FAQ entries display one at a time in a scrollable editor list. **Face Scan** opens the live camera preview, while **Avatar Welcome** opens the full-screen greeting avatar. Both screens have a compact bottom-right **Click & Ask Q** button. Tapping it opens a full-screen chat-style Q&A view with the saved questions; tapping a question shows its question and amber answer, then speaks the answer without microphone permission. When speech ends, the full question list returns. Voice input is separate and requests microphone permission only when used. The Q&A panel closes after 12 seconds without a question tap or voice activity; answer speech does not count as idle time. CMS places the screen designer, Ads, and the Welcome Wall/TV storage stack in responsive columns so the cards do not overlap from tablet through desktop sizes; mobile stacks them in that order. The avatar sits below the Wall title and scales with the TV viewport.
- Uses authenticated sessions and provides the TV's CA certificate download from the login page.

### Screen layout geometry

The CMS preview and TV renderer both use the global screen rotation to transform section frames. Keep `rotateSectionFrame` in `App.js` and the equivalent CMS rotation/drag mapping in `cms.html` aligned. A mismatch can make the CMS preview look correct while TV sections are shifted, clipped, or sized incorrectly. At 90°/270°, media needs swapped pre-rotation width and height and must be centered within its rotated frame; rotating a same-sized Android child can clip it. The equalize action must retain fractional percentages (for example, thirds) so it does not create seams. Rotation choices are 0°, 90°, 180°, and 270°.

## Password and login

There is no separate “create password” screen in the current flow. On a fresh app install or after Android app data is cleared, the first valid code is derived from the TV's current local IPv4 address:

```text
code = NV + (sum of the four IPv4 octets) + 0
```

Example only: for `192.168.1.17`, `192 + 168 + 1 + 17 = 378`, so the first-login code is `NV3780`.

On the first successful login, the code is saved in app-private Android preferences. The same saved value is then used for the TV app login and browser CMS login. This means the first-login code is not recalculated on every later launch. Keep the TV connected to its local network while doing a first login so the app can determine its address.

To set it up:

1. Open the TV app while the TV is connected to the intended Wi-Fi/Ethernet network.
2. Read the TV's local IPv4 address from its network settings or the CMS address shown by the app.
3. Add the four octets, prepend `NV`, and append `0` as shown above.
4. Enter the result on the TV login screen or the CMS login page. The prefix is accepted in either case, but the generated code uses uppercase `NV`.
5. After it succeeds once, use that same code on both surfaces.

To reset the first-login credential, Android **Clear storage / Clear data** for this app or uninstall/reinstall it. This also resets other app-private state, including the saved published layout and the app's private TLS identity. It does not mean USB files are erased. Do not clear app data solely to change a password unless you are prepared to restore the app's saved configuration. There is no in-product password rotation page in the current code.

Older saved numeric first-login codes are migrated by adding the `NV` prefix when the TV app reads or validates them. The browser CMS keeps a session token in that browser's local storage after login. Log out on shared PCs and avoid saving the code in a shared browser profile. The code is tied to the TV installation; treat it as a credential.

## Network addresses and ports

| Purpose | Address / port | Notes |
| --- | --- | --- |
| CMS over HTTP | `http://TV-IP:8081/` | Local-network CMS and phone screen-share signaling. HTTP is not encrypted. |
| CMS over HTTPS | `https://TV-IP:18443/` | Secure CMS origin. The PC browser must trust the TV's local CA certificate to avoid a certificate warning and enable PC capture APIs. |
| TV discovery | UDP multicast / local-network discovery | Implemented by `DeviceDiscoveryManager`; discovery and firewall behavior can vary by Wi-Fi isolation and router settings. |
| Screen video | WebRTC peer connection | Signaling runs through the TV's HTTP API; video is not a file upload. Devices must have a network path to each other. |

Use the actual TV IP shown by the app or router; do not hard-code an address from an example. Keep TVs, PC, and phone on the same routable LAN. Guest Wi-Fi, client isolation, VPN routing, and firewall rules can block discovery or peer traffic even when the internet works.

## PC screen sharing and certificate setup

PC screen sharing uses the browser's `getDisplayMedia` API. Browsers require a secure context. For this local CMS, install the TV's CA certificate on the PC, then use the TV's HTTPS CMS address. The certificate is specific to that TV app installation and is served by `/api/cms-ca.crt`.

### Windows PC / Chrome setup

1. On the PC, open the TV CMS login page over HTTP, for example `http://TV-IP:8081/`.
2. In the login card's secure setup area, click **Download certificate**. The download is a public CA certificate (`nv-pdf-viewer-local-ca.crt`); it does not contain the CA private key.
3. Open the downloaded `.crt` file. In the Certificate Import Wizard choose **Current User**.
4. Select **Place all certificates in the following store**, choose **Trusted Root Certification Authorities**, and complete the wizard. Confirm the Windows trust prompt only after verifying that the download came directly from the TV you intend to manage.
5. Close every Chrome window and restart Chrome so it reloads the trusted certificate store.
6. Reopen the CMS HTTP login page and select **Open secure CMS**, or navigate directly to `https://TV-IP:18443/`.
7. Confirm that the secure page opens without a privacy/certificate warning. Do not bypass a warning. If it still warns, verify the TV IP, certificate source, installation store, and whether Chrome was fully restarted.
8. Sign in with the TV's saved `NV`-prefixed login code, select one or more online TVs, and click **Share PC screen**.
9. In Chrome's chooser, select a screen, window, or tab and click **Share**. Leave the CMS tab open while sharing.
10. Use **Stop sharing** in the CMS or stop the browser capture from its sharing indicator.

### Firefox or another browser

Browser trust stores differ. Import the same downloaded CA certificate into the browser/OS trust store used by that browser, restart the browser, and confirm the HTTPS CMS opens without a warning. The built-in setup instructions are written for Windows and Chrome; do not assume every browser reads Windows' trust store the same way.

### Android certificate installation (for opening the CMS in Android Chrome)

PC screen capture setup is not needed on an Android phone because the phone uses the native screen capture flow below. If you want to browse the CMS at its HTTPS URL from Android Chrome, install the CA certificate on the phone:

1. Download the certificate from the TV's CMS login page to the phone.
2. Open Android **Settings → Security & privacy** (wording varies by manufacturer) → **More security settings / Encryption & credentials** → **Install a certificate** → **CA certificate**.
3. Choose the downloaded `.crt` and follow the Android confirmation flow. Android may require a screen lock and show a warning because installing a CA changes trust on that phone.
4. Open `https://TV-IP:18443/` and confirm the browser accepts the certificate.

Android menu names vary. User-installed CA trust behavior also varies by Android version and browser. If only using **Share phone screen**, the native sender does not depend on the browser's `getDisplayMedia` API and does not require this PC certificate installation path.

### Certificate lifecycle and security

- `CmsTlsIdentity` creates and persists a per-install local CA and a server certificate containing the current TV IP as an IP subject alternative name.
- The CA certificate can be downloaded from the HTTP or HTTPS CMS. The private CA key remains in TV app-private storage and is not downloaded.
- If the TV's network address changes, the HTTPS server creates an IP-bound server certificate for its current IP. Reopen the matching HTTPS URL and, if trust still fails, download/reinstall the current CA from that same TV installation.
- Clearing app data or reinstalling can create a new CA. Remove the old trusted CA from client devices if it is no longer used.
- Installing a CA trusts certificates signed by that CA. Only install a certificate obtained directly from the TV you control. Do not continue through browser certificate warnings.

## Android phone screen sharing

Phone sharing uses the native Android app's `MobileScreenShareActivity` and foreground `MobileScreenShareService`; it does not capture the phone through the browser. The CMS creates a random one-time setup code, stores a short-lived bootstrap configuration on a selected TV, and creates an `nvpdf://mobile-screen-share` deep link. The app asks Android's MediaProjection permission dialog for screen capture, then sends the live video to the selected TVs over WebRTC. The setup code expires quickly (two minutes in the CMS flow) and should not be reused.

Steps:

1. Install and open the NVPDF Viewer app on the Android phone that will share its screen. The phone and selected TVs must be on the same reachable local network.
2. Open the CMS in the phone browser and sign in. On Android, the CMS shows **Share phone screen** instead of the PC capture button.
3. Select the online TVs that should receive the phone screen.
4. Tap **Share phone screen**. The CMS prepares a one-time setup and shows an **Open NVPDF phone sharing** link.
5. Tap that link. Android should open the installed NVPDF app. If asked which app to use, choose NVPDF Viewer.
6. Read the requested capture scope and approve Android's **Start now / Start recording or casting** permission. Android's capture notification remains while the service is active.
7. The CMS reports when the stream becomes live. Use **Stop sharing** in CMS or stop it from the phone's persistent notification.

Keep the app installed and updated; the custom `nvpdf://mobile-screen-share` deep link is handled by the Android app manifest. If the link does not open, update/reinstall the app, check Android's “open supported links” behavior, and start a fresh setup because old one-time codes expire. Screen sharing is a live session: it is not saved as a video and it does not automatically resume after a TV or phone reboot.

The CMS can publish a `Live screen share` section. That section's layout can be saved even when no sender is active; it displays a share only while a matching live session exists. When sharing ends, the section remains configured but has no live frames.

## TV media folders and persistence

| Data | Current location / storage | Survives app restart? |
| --- | --- | --- |
| Published screen JSON, saved viewer settings, playlist metadata, login credential, playback intent | App-private Android `SharedPreferences` | Yes, unless app data is cleared or the app is removed. |
| CMS HTTPS CA and private key store | TV app-private files (`cms-tls-ca.p12`) | Yes, unless app data is cleared/reinstalled or storage is damaged. |
| CMS uploaded Ads | TV shared storage under `/storage/emulated/0/Ads` with CMS filenames | Yes; clearing CMS Ads removes CMS-marked files, not manually copied Ads. |
| Section image/video uploads | TV shared storage under `/storage/emulated/0/NVScreenMedia/<section-id>/` | Yes while the file remains there. The published layout points to these file paths. |
| USB Ads | A connected volume's `Ads` folder | Yes on the USB device; the device must be connected and readable. |
| CMS editor draft and browser session | Browser `localStorage` | Persists in that browser profile; it is not the published TV configuration. |

When publishing uploaded section media, upload to the selected TVs before publishing. The CMS shows per-file/per-TV upload progress and disables **Publish screen** while any section media upload is running. After upload, publish the draft to apply it. A file URL in a layout must exist on every target TV; otherwise a target can reject or fail to render the layout. If one TV fails while others succeed, inspect the CMS result per device and retry the failed target. Face Scan and Avatar Welcome sections do not use `NVScreenMedia` folders or run storage checks. Switching a section to either visitor type clears its draft media references so a stale upload path cannot block visitor-only publishing. Removing a section or clearing its editor playlist does not necessarily delete already uploaded files from TV storage; use TV storage management to remove unused files.

Upload cleanup runs when the TV CMS server starts and when the saved library/playback/published configuration changes. App-private CMS uploads older than 24 hours are removed only when no saved playlist, current playback intent, or published screen references them. Interrupted `library-media-*` and `upload-chunks-*` staging folders are removed after 24 hours without activity, both at server startup and before another chunk is accepted. Completed CMS Ads in the shared `Ads` folder remain until **Clear CMS Ads** is used, and `NVScreenMedia` files are left for TV storage management so unpublished browser drafts are not deleted unexpectedly.

USB Ads have priority when the scanner finds USB content; TV internal Ads and CMS uploads are available as fallbacks according to the player scan flow. Keep the `Ads` folder spelling and supported extensions in mind. Android 11+ may require the app's **All files access** special permission for USB/internal-storage scanning; grant it in Android settings when requested.

## Startup, power cycling, and offline behavior

### What is saved

- Published screen configuration is synchronously written to TV app-private preferences before publish is acknowledged. Normal process restart should therefore reload the last saved configuration.
- Section media is stored as files on the TV; the layout stores local file URIs.
- The optional welcome-card image is compressed to at most 1280×960 and stored in TV app-private files. Replacing/removing it updates the saved path and deletes the old image; only one welcome-card image is retained per TV. It appears as a responsive larger circle with two differently colored rotating dotted rings and tighter spacing around the greeting.
- Viewer settings, Ads rotation, web playback, playlist information, and the last playback intent have separate saved values. The last display intent also records whether to restore Ads, a published screen, Face Scan, or Avatar Welcome.
- Visitor Assistant mode, greeting, and Q&A FAQs are stored in app-private preferences. Its optional 256×256 logo is one app-private image file; replacing it overwrites the previous logo. Camera frames, visitor events, questions, and answers are not persisted.
- Boot and USB mount receivers try to launch the app. Boot launch waits for `BOOT_COMPLETED` or `USER_UNLOCKED`, not `LOCKED_BOOT_COMPLETED`, because the saved playback mode lives in credential-protected app preferences. The boot receiver uses Android's explicit background-activity-start PendingIntent opt-in on Android 14+ and retains a direct activity fallback. On the TV home screen, **Allow TV boot launch** opens overlay-access settings and **Set as TV Home app** opens the Android Home role chooser. Configure both where the TV supports them; NVPDF does not draw floating overlay windows. Some TV firmware can still block automatic launches and requires its vendor Auto-start setting. Android and manufacturer policy can limit boot-time Activity launches, so this is a best-effort compatibility path rather than an OS-level guarantee.

### What is not durable / requires connectivity

- Live PC/phone screen share is a session, not a persistent media source. It must be started again after a sender, TV, or network restart.
- Web/YouTube content needs the TV to reach the URL/service. A saved URL can remain configured while the page itself fails offline.
- USB Ads require the USB drive to remain connected. Internal storage content remains on the TV.
- A CMS command sent while a TV is offline cannot make the offline TV apply that update immediately. Bring it online and send the command again.
- Device discovery depends on the LAN and multicast/router policy. A TV can be reachable by a known IP while automatic discovery is unavailable.

### Power-on verification checklist

After installing a new APK or changing persistence code, test on the actual target TV:

1. Publish a screen with at least one local image/video and ticker; confirm the publish result for each selected TV.
2. Power-cycle the TV (not just reload the CMS) and confirm it restores the last selected mode: Ads, a published screen, Face Scan, or Avatar Welcome.
3. For Face Scan and Avatar Welcome, confirm the saved camera choice and Android camera permission allow detection to restart. Repeat Ads and published-screen restoration with the corresponding media available.
4. Disconnect the network and confirm local files still render; separately confirm that web/YouTube and discovery show sensible failure states.
5. Reconnect the network and verify that the TV returns to the expected mode and appears in CMS status.
6. Use both TV home-screen actions: grant **Display over other apps** from **Allow TV boot launch**, then choose NVPDF from **Set as TV Home app**. Enable the TV's vendor Auto-start permission if offered, then repeat the full power-cycle check on each TV model. Android receiver registration cannot override every manufacturer's background-start restrictions.

## Important files and where to make changes

| File | Responsibility | Change here when… |
| --- | --- | --- |
| `App.js` | React Native TV UI, responsive home screen/starfield, playback state, ticker, published layout renderer, CMS command handling, boot-time state restoration, player error reporting | Changing TV home UI, playback, layout rendering, playback actions, control behavior, or the JS side of a CMS command. |
| `android/app/src/main/assets/cms.html` | Entire CMS interface, responsive layout, browser-side validation, draft editor, command requests, device polling, PC/mobile share startup | Changing CMS controls, labels, forms, responsive layout, client validation, or share start UX. |
| `CmsHttpServer.java` | HTTP/HTTPS routes, auth-protected APIs, uploads, screen-share signaling/bootstrap, command request/ack, status and storage endpoints | Adding or changing CMS API routes or server-side validation. Keep the secure and HTTP behavior intentional. |
| `CmsServerModule.java` | Server startup, auth handler, device discovery integration, command outbox, preference storage, display-only dummy device ID, React Native bridge methods | Changing native-to-JS bridge, persistent state, server setup, displayed dummy ID, or password validation. |
| `CmsTlsIdentity.java` | Local CA, per-IP TLS certificate, persisted key store | Changing TLS issuance or certificate lifecycle. Never expose the private key. |
| `DeviceDiscoveryManager.java` | LAN discovery, identity, device status and heartbeat | Changing discovery, online/offline tracking, device identity, or host metadata. |
| `FilePickerModule.java` | PDF/file picking and Ads scan/storage | Changing supported local media, USB scan, folder paths, or Ads cleanup. |
| `PDFRendererModule.java` | Native PDF page rendering | Changing PDF page bitmap/render behavior. |
| `VisitorDiagnosticsModule.java` | Visitor camera permission/listing, Welcome Wall and FAQ persistence, logo file, local overlay layout positions, offline TTS, and speech recognition bridge | Changing visitor modes, saved FAQs, logo handling, local TV overlay positions, or voice input/output. |
| `VisitorFaceDetectionEngine.java` | Camera2 frame stream and bundled ML Kit face-presence detection | Changing visitor arrival/gone timing, camera selection, or frame processing. Keep camera frames in memory. |
| `VisitorCameraPreviewView.java` / manager | Live camera surface used by the Visitor Assistant | Changing the TV camera preview surface. |
| `tools/visitor-avatar-renderer.js`, `android/app/src/main/assets/visitor_avatar_runtime.js`, `android/app/src/main/assets/visitor_avatar.html`, `VisitorAvatarView.java`, and `VisitorAvatarViewManager.java` | Procedural Three.js avatar, bundled renderer, local WebView shell, and Android state bridge | Changing the character geometry, lighting, touch rotation/zoom, greeting gesture, or speaking animation. |
| `android/app/src/main/assets/visitor_celebration.html`, `VisitorCelebrationView.java`, `VisitorCelebrationViewManager.java`, and `HardwareKeyPackage.java` | Transparent local canvas party burst triggered by visitor detection | Changing the fireworks, balloons, flowers, lifecycle, or native view registration. |
| `App.js` | Visitor Welcome Wall overlay, face arrival response, microphone permission prompt, FAQ matching, and answer UI | Changing visitor assistant screen behavior or CMS command handling. |
| `CmsWebPlaybackView.java` / manager | Android WebView playback for website and YouTube | Changing in-TV web rendering. Validate URL handling and playback failures. |
| `ScreenShareReceiverView.java` / manager | TV-side WebRTC screen receiver embedded in React Native | Changing PC/phone live stream rendering or signaling callback. |
| `MobileScreenShareActivity.java` | Handles the `nvpdf://mobile-screen-share` deep link and Android capture permission flow | Changing phone share launch/permission UX. |
| `MobileScreenShareService.java` | Foreground Android MediaProjection and phone WebRTC sender | Changing phone capture lifecycle, signaling, or notification controls. |
| `BootReceiver.java` / `UsbMountReceiver.java` | Background-launch opt-in and best-effort launch after user unlock; USB insertion launch | Changing TV auto-start behavior. Check the manifest filters and Home role chooser too. |
| `android/app/src/main/AndroidManifest.xml` | Permissions, components, app links, launch filters | Adding Android permission/component/deep-link behavior. |
| `android/app/build.gradle` | Android version, dependencies, SDK build configuration | Updating app version, Java libraries, or release build settings. |

### Safe change sequence

1. Trace a feature end to end: CMS element/event → API or command name → server route → native bridge → `App.js` handler → native module/player.
2. Keep command names, payload fields, and expected acknowledgements consistent across all layers.
3. If data is persisted, define its schema/version and migration/clear behavior. Do not assume browser draft storage is the same as TV-published storage.
4. For screen geometry, update CMS preview and TV rendering together, including rotation, drag, and resize calculations.
5. For uploads, check every selected target has the file and report per-TV failures. Consider cleanup when section IDs or files are removed.
6. Update this guide and `README.md` when setup, ports, permissions, or behavior change.
7. Run focused checks (CMS JavaScript parse, lint, Gradle build, and real-TV smoke tests as appropriate). A successful compile does not prove media playback, certificate trust, or TV boot behavior.

## Build and run

### Requirements

- Node.js 22.11 or later (declared in `package.json`).
- JDK 17 and Android SDK / platform tools compatible with the Gradle configuration.
- Android TV or Google TV for full playback/storage behavior; an Android phone is needed to verify phone screen sharing.
- USB debugging / ADB access for development installation.

### Development

From the repository root in PowerShell:

```powershell
npm install
npm run start
```

In a second terminal with the target Android device connected:

```powershell
npm run android
```

### APK build

**Build workflow preference:** The user builds APKs manually. Do not run Gradle APK build tasks or create APKs as part of future work; finish code and documentation changes and report them for the user to build.

```powershell
Set-Location android
.\gradlew.bat assembleDebug
```

The debug APK is normally at `android/app/build/outputs/apk/debug/app-debug.apk`.

For a release variant:

```powershell
Set-Location android
.\gradlew.bat assembleRelease
```

The current Gradle file uses the debug signing configuration for release builds. That is suitable for local/test builds, not a production distribution signing process. Configure a protected release keystore outside source control before distributing a production APK. Never commit signing passwords or private keystores.

Useful checks:

```powershell
npm run lint
git diff --check
```

The project also has a `test` script, but add/run tests when the change requires them and keep device-only behavior covered by a real TV/phone smoke test.

## Troubleshooting

| Symptom | Checks |
| --- | --- |
| CMS page does not open | Confirm app is running, read the current TV IP, check port `8081` or `18443`, and verify PC/TV share a reachable LAN. |
| Login rejects code | Use the saved `NV`-prefixed code from the first successful login. If app data was cleared, recompute `NV` + the sum of the TV's current IPv4 octets + `0`. Avoid changing networks during first login. |
| CMS does not discover TV | Try the TV's known IP, disable guest/client-isolated Wi-Fi, check multicast/firewall, and press Refresh list. |
| HTTPS certificate warning persists | Confirm certificate came from the intended TV, import into Windows Current User → Trusted Root Certification Authorities, close all Chrome processes, restart, and use that TV's current IP on `18443`. Never bypass the warning. |
| PC share button reports insecure context | Open the HTTPS CMS after installing/trusting the certificate. The HTTP page is not a secure context for `getDisplayMedia`. |
| Phone deep link does nothing | Ensure NVPDF is installed and up to date, restart setup to get a fresh code, and allow supported links to open the app. |
| Android capture starts but TV is blank | Confirm TV selection, both devices' LAN reachability, CMS share status, and that the published section is `Live screen share` or the receiver overlay is active. Stop and start a new session after network changes. |
| Uploaded section media says missing | Upload to all intended TVs first, wait for upload completion, then publish. Verify files exist in the target TV's `NVScreenMedia` folder. |
| USB Ads do not appear | Confirm the drive is mounted, folder is named `Ads`, file format is supported, and Android's All files access is granted. Test internal `/storage/emulated/0/Ads` as a fallback. |
| App does not open after TV restart | Open it once manually; check Android/TV vendor auto-start restrictions, set it as Home if appropriate, and retest on that TV model. |

## Known limits and maintenance checklist

- Screen sharing is live only; it is not a restart-persistent stream.
- Remote website and YouTube content depends on TV network access, provider availability, and the Android WebView's playback support.
- Discovery and screen-share peer connectivity can be restricted by router isolation or firewall policy.
- A multi-TV operation can partially succeed. Read each device result and retry failed TVs; there is no distributed rollback.
- Uploaded section files can remain on TV storage after a CMS draft playlist is cleared or a section is removed. Periodically inspect TV storage and clean unused files.
- Boot receivers request app launch, but TV firmware can block background launches. Verify on the exact hardware and enable OEM auto-start/Home settings if needed.
- First-login password is a local IP-derived bootstrap code with an `NV` prefix; the project currently has no password-change UI. Changing it safely needs a designed credential rotation flow, not just clearing app data.
- `App.js` and `cms.html` include large feature surfaces. Avoid broad unrelated edits. Keep command schemas, state persistence, media path validation, and rotation mapping synchronized.
- Keep private data out of docs and commits: passwords, session tokens, TLS private keys, release keystores, and real-device credentials.

Before closing a feature change, verify: affected CMS control, native endpoint/bridge, TV state update, status feedback, persisted state after app restart, behavior after full TV power cycle, offline failure behavior, and at least one real-device test when hardware behavior is involved.
