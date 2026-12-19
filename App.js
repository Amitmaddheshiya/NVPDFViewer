/**
 * NV PDF Viewer - Android TV
 */

import React, { useEffect, useRef, useState } from 'react';
import {
  ActivityIndicator,
  Animated,
  AppState,
  Alert,
  BackHandler,
  DeviceEventEmitter,
  Image,
  NativeModules,
  StyleSheet,
  Text,
  TextInput,
  TouchableOpacity,
  UIManager,
  findNodeHandle,
  useWindowDimensions,
  View,
  requireNativeComponent,
} from 'react-native';

const { FilePickerModule, PDFRendererModule, CmsServerModule } = NativeModules;
const TIMER_VALUES = [5, 10, 15, 30, 60];
const AdsVideoView = requireNativeComponent('AdsVideoView');
const ScreenShareReceiver = requireNativeComponent('ScreenShareReceiver');
const CmsWebPlayback = requireNativeComponent('CmsWebPlayback');
const fileNameFromUri = (uri) => decodeURIComponent(uri.split('/').pop() || 'PDF document');
const STARTUP_STARS = Array.from({ length: 58 }, (_, index) => ({
  left: `${(index * 37 + 11) % 100}%`,
  top: `${(index * 61 + 7) % 100}%`,
  size: index % 11 === 0 ? 3 : index % 4 === 0 ? 2 : 1,
  glow: index % 9 === 0,
}));

const STARTUP_CARDS = [
  { tag: 'PDF', title: 'Documents', accent: '#49B8FF', mark: 'PDF' },
  { tag: 'IMAGE', title: 'Visuals', accent: '#9A83FF', mark: 'IMG' },
  { tag: 'VIDEO', title: 'Motion', accent: '#FF5A72', mark: 'PLAY' },
  { tag: 'LIVE', title: 'Screen share', accent: '#45E0B2', mark: 'LIVE' },
];

function StartupSplash({ width, height }) {
  const orbit = useRef(new Animated.Value(0)).current;
  const reveal = useRef(new Animated.Value(0)).current;
  const pulse = useRef(new Animated.Value(0)).current;

  useEffect(() => {
    const orbitAnimation = Animated.loop(Animated.timing(orbit, {
      toValue: 1, duration: 7000, useNativeDriver: true,
    }));
    const revealAnimation = Animated.timing(reveal, {
      toValue: 1, duration: 1450, useNativeDriver: true,
    });
    const pulseAnimation = Animated.loop(Animated.sequence([
      Animated.timing(pulse, { toValue: 1, duration: 1000, useNativeDriver: true }),
      Animated.timing(pulse, { toValue: 0, duration: 1000, useNativeDriver: true }),
    ]));
    orbitAnimation.start();
    revealAnimation.start();
    pulseAnimation.start();
    return () => {
      orbitAnimation.stop();
      revealAnimation.stop();
      pulseAnimation.stop();
    };
  }, [orbit, pulse, reveal]);

  const cardWidth = Math.min(222, Math.max(148, width * 0.16));
  const cardHeight = cardWidth * 0.66;
  const radiusX = Math.min(width * 0.23, 265);
  const radiusY = Math.min(height * 0.11, 112);
  const xPath = [0, radiusX, 0, -radiusX, 0];
  const yPath = [-radiusY, 0, radiusY, 0, -radiusY];
  const opacityPath = [0.82, 1, 0.78, 0.5, 0.82];
  const scalePath = [0.82, 1, 0.82, 0.66, 0.82];
  const logoLetters = 'NVPDF'.split('');

  return (
    <View style={styles.splashRoot}>
      {STARTUP_STARS.map((star, index) => (
        <View
          key={`star-${index}`}
          pointerEvents="none"
          style={[
            styles.splashStar,
            {
              left: star.left,
              top: star.top,
              width: star.size,
              height: star.size,
              opacity: star.glow ? 0.9 : 0.42,
              backgroundColor: star.glow ? '#A8DFFF' : '#FFFFFF',
              shadowColor: '#65BFFF',
              shadowOpacity: star.glow ? 0.95 : 0.15,
              shadowRadius: star.glow ? 8 : 1,
            },
          ]}
        />
      ))}
      <View pointerEvents="none" style={[styles.splashCardStage, { top: height * 0.405, height: cardHeight, width }]}>
        {STARTUP_CARDS.map((card, index) => {
          const offset = index;
          const shifted = (path) => [0, 1, 2, 3, 4].map((point) => path[(point + offset) % 4]);
          const x = shifted(xPath);
          const y = shifted(yPath);
          const opacity = shifted(opacityPath);
          const scale = shifted(scalePath);
          const tilt = shifted([-12, 0, 12, 0]);
          return (
            <Animated.View
              key={card.tag}
              style={[
                styles.splashMediaCard,
                {
                  width: cardWidth,
                  height: cardHeight,
                  left: (width - cardWidth) / 2,
                  transform: [
                    { perspective: 900 },
                    { translateX: orbit.interpolate({ inputRange: [0, 0.25, 0.5, 0.75, 1], outputRange: x }) },
                    { translateY: orbit.interpolate({ inputRange: [0, 0.25, 0.5, 0.75, 1], outputRange: y }) },
                    { rotateY: orbit.interpolate({ inputRange: [0, 0.25, 0.5, 0.75, 1], outputRange: tilt.map((value) => `${value}deg`) }) },
                    { scale: orbit.interpolate({ inputRange: [0, 0.25, 0.5, 0.75, 1], outputRange: scale }) },
                  ],
                  opacity: orbit.interpolate({ inputRange: [0, 0.25, 0.5, 0.75, 1], outputRange: opacity }),
                  borderColor: `${card.accent}88`,
                  zIndex: index,
                },
              ]}>
              <View style={styles.splashCardTop}>
                <View style={[styles.splashCardDot, { backgroundColor: card.accent, shadowColor: card.accent }]} />
                <Text style={[styles.splashCardTag, { color: card.accent }]}>{card.tag}</Text>
              </View>
              <View style={[styles.splashCardArtwork, { borderColor: `${card.accent}55` }]}>
                <Text style={[styles.splashCardMark, { color: card.accent }]}>{card.mark}</Text>
                {card.tag === 'VIDEO' ? <View style={[styles.splashPlayButton, { borderColor: card.accent }]}><Text style={[styles.splashPlayGlyph, { color: card.accent }]}>▶</Text></View> : null}
                {card.tag === 'IMAGE' ? <><View style={[styles.splashImageSun, { backgroundColor: card.accent }]} /><View style={[styles.splashImageMountain, { borderBottomColor: `${card.accent}BB` }]} /></> : null}
                {card.tag === 'LIVE' ? <View style={styles.splashLiveBars}>{[16, 27, 20, 34, 23, 13].map((bar, barIndex) => <View key={barIndex} style={[styles.splashLiveBar, { height: bar, backgroundColor: card.accent }]} />)}</View> : null}
              </View>
              <Text style={styles.splashCardTitle}>{card.title}</Text>
            </Animated.View>
          );
        })}
      </View>
      <View style={[styles.splashBrandBlock, { top: height * 0.675 }]}>
        <View style={styles.splashLogoRow}>
          {logoLetters.map((letter, index) => (
            <Animated.Text
              key={`${letter}-${index}`}
              style={[
                styles.splashLogoLetter,
                index > 1 && styles.splashLogoBlue,
                {
                  opacity: reveal.interpolate({ inputRange: [index / 5, (index + 1) / 5], outputRange: [0, 1], extrapolate: 'clamp' }),
                  transform: [{ translateY: reveal.interpolate({ inputRange: [index / 5, (index + 1) / 5], outputRange: [18, 0], extrapolate: 'clamp' }) }],
                },
              ]}>{letter}</Animated.Text>
          ))}
        </View>
        <Text style={styles.splashBrandCaption}>SMART DISPLAY EXPERIENCE</Text>
        <Animated.Text style={[styles.splashLoadingText, { opacity: pulse.interpolate({ inputRange: [0, 1], outputRange: [0.48, 1] }) }]}>
          Preparing your display
        </Animated.Text>
      </View>
      <View style={styles.splashFooter}><View style={styles.splashFooterLine} /><Text style={styles.splashFooterText}>PDF  ·  IMAGE  ·  VIDEO  ·  LIVE</Text><View style={styles.splashFooterLine} /></View>
    </View>
  );
}

function App() {
  const { width: screenWidth, height: screenHeight } = useWindowDimensions();
  const [playlist, setPlaylist] = useState([]);
  const [documentIndex, setDocumentIndex] = useState(0);
  const [pdfUri, setPdfUri] = useState(null);
  const [pageImage, setPageImage] = useState(null);
  const [page, setPage] = useState(0);
  const [pageCount, setPageCount] = useState(0);
  const [loading, setLoading] = useState(false);
  const [rotation, setRotation] = useState(0);
  const rotationRef = useRef(0);
  const [cleanMode, setCleanMode] = useState(false);
  const [focusedControl, setFocusedControl] = useState(null);
  const [timerEnabled, setTimerEnabled] = useState(false);
  const [timerSeconds, setTimerSeconds] = useState(5);
  const [libraryReady, setLibraryReady] = useState(false);
  const [settingsReady, setSettingsReady] = useState(false);
  const [playbackIntentReady, setPlaybackIntentReady] = useState(false);
  const [loginCheckReady, setLoginCheckReady] = useState(false);
  const [splashDelayDone, setSplashDelayDone] = useState(false);
  const [splashFailsafe, setSplashFailsafe] = useState(false);
  const [cmsQr, setCmsQr] = useState(null);
  const [appPassword, setAppPassword] = useState('');
  const [appAuthenticated, setAppAuthenticated] = useState(false);
  const [loginError, setLoginError] = useState('');
  const [loginButtonFocused, setLoginButtonFocused] = useState(false);
  const [homeFocused, setHomeFocused] = useState('pdf');
  const [adsPlaylist, setAdsPlaylist] = useState([]);
  const [adsActive, setAdsActive] = useState(false);
  const [adsIndex, setAdsIndex] = useState(0);
  const [adsImage, setAdsImage] = useState(null);
  const [adsPdfPage, setAdsPdfPage] = useState(0);
  const [adsPdfPageCount, setAdsPdfPageCount] = useState(0);
  const [adsSeconds, setAdsSeconds] = useState(10);
  const [adsRotation, setAdsRotation] = useState(0);
  const [adsAutoSuppressed, setAdsAutoSuppressed] = useState(false);
  const [cmsScreenSessionId, setCmsScreenSessionId] = useState('');
  const [webPlayback, setWebPlayback] = useState(null);
  // Incremented for every item transition, including a one-item playlist
  // wrapping from its end back to itself. Native VideoView otherwise ignores
  // an identical source URI and would stop after the first playback.
  const [adsCycle, setAdsCycle] = useState(0);
  // Keep the previous still visible until Android's VideoView has decoded the
  // first frame of the next video. This prevents the usual black flash between
  // an image/PDF and a video.
  const [adsVideoReady, setAdsVideoReady] = useState(false);
  const nextSlideRef = useRef(null);
  const loadDocumentRef = useRef(null);
  const cmsCommandRef = useRef(null);
  const cmsPollBusyRef = useRef(false);
  const screenShareStatePollBusyRef = useRef(false);
  const adsNextRef = useRef(null);
  const adsVideoViewRef = useRef(null);
  const startAdsRef = useRef(null);
  const adsAccessSettingsOpenedRef = useRef(false);
  const waitingForAdsAccessRef = useRef(false);
  const scanAdsAfterAccessRef = useRef(null);
  const adsScanBusyRef = useRef(false);
  // A CMS command is sent through the native event channel immediately and is
  // also left in the native queue as a delivery fallback. Remember its id so
  // the fallback cannot execute the same action a second time.
  const processedCmsCommandIdsRef = useRef(new Set());
  const playlistRef = useRef([]);
  const lastPlaybackIntentRef = useRef(null);
  const restoreAdsStateRef = useRef(null);
  playlistRef.current = playlist;
  const savePlaybackIntent = (intent) => {
    lastPlaybackIntentRef.current = intent;
    CmsServerModule?.saveLastPlaybackIntent?.(JSON.stringify(intent));
  };
  const markHomePlayback = () => {
    savePlaybackIntent({ type: 'home' });
    CmsServerModule?.clearSavedWebPlayback?.();
  };
  const recordPlaybackError = (source, error) => {
    const message = typeof error === 'string' ? error : error?.message || 'Playback failed.';
    CmsServerModule?.recordPlaybackError?.(source, message);
  };

  useEffect(() => {
    const timer = setTimeout(() => setSplashDelayDone(true), 6800);
    const failsafe = setTimeout(() => setSplashFailsafe(true), 8000);
    return () => { clearTimeout(timer); clearTimeout(failsafe); };
  }, []);

  const openAdsAccessSettings = async () => {
    if (adsAccessSettingsOpenedRef.current) return;
    adsAccessSettingsOpenedRef.current = true;
    try {
      if (await FilePickerModule?.hasUsbAdsAccess?.()) {
        adsAccessSettingsOpenedRef.current = false;
        scanAdsAfterAccessRef.current?.();
        return;
      }
      waitingForAdsAccessRef.current = true;
      const alreadyAllowed = await FilePickerModule?.requestUsbAdsAccess?.();
      if (alreadyAllowed) {
        waitingForAdsAccessRef.current = false;
        adsAccessSettingsOpenedRef.current = false;
        scanAdsAfterAccessRef.current?.();
      }
    } catch (_) {
      waitingForAdsAccessRef.current = false;
      adsAccessSettingsOpenedRef.current = false;
    }
  };

  const closeViewer = () => {
    markHomePlayback();
    setTimerEnabled(false);
    PDFRendererModule?.closeDocument?.().catch(() => {});
    setDocumentIndex(0);
    setPdfUri(null);
    setPageImage(null);
    setPage(0);
    setPageCount(0);
    rotationRef.current = 0;
    setRotation(0);
    setCleanMode(false);
    setFocusedControl(null);
  };

  const stopAds = async (manual = true) => {
    if (manual) { setAdsAutoSuppressed(true); markHomePlayback(); }
    setAdsActive(false);
    setAdsImage(null);
    setAdsVideoReady(false);
    setAdsPdfPage(0);
    setAdsPdfPageCount(0);
    await PDFRendererModule?.closeDocument?.().catch(() => {});
  };

  useEffect(() => {
    const backHandler = BackHandler.addEventListener('hardwareBackPress', () => {
      if (webPlayback) {
        setWebPlayback(null);
        CmsServerModule?.clearSavedWebPlayback?.();
        markHomePlayback();
        return true;
      }
      if (cleanMode) {
        setCleanMode(false);
        return true;
      }
      if (adsActive) {
        stopAds();
        return true;
      }
      if (pdfUri) {
        closeViewer();
        return true;
      }
      BackHandler.exitApp();
      return true;
    });
    return () => backHandler.remove();
    }, [adsActive, cleanMode, pdfUri, webPlayback]);

  // Every library item points to app-private storage, so it survives source
  // picker permissions, app restarts, and TV reboots.
  useEffect(() => {
    let active = true;
    const loadSavedPlaylist = CmsServerModule?.getSavedPlaylist
      ? CmsServerModule.getSavedPlaylist()
      : Promise.resolve([]);
    const loadSettings = CmsServerModule?.getViewerSettings
      ? CmsServerModule.getViewerSettings()
      : Promise.resolve({ timerEnabled: false, timerSeconds: 5, rotation: 0, adsRotation: 0 });
    const loadWebPlayback = CmsServerModule?.getSavedWebPlayback
      ? CmsServerModule.getSavedWebPlayback()
      : Promise.resolve(null);
    const loadPlaybackIntent = CmsServerModule?.getLastPlaybackIntent
      ? CmsServerModule.getLastPlaybackIntent()
      : Promise.resolve(null);
    Promise.all([loadSavedPlaylist, loadSettings, loadWebPlayback, loadPlaybackIntent])
      .then(async ([items, settings, savedWebPlayback, rawIntent]) => {
        if (!active) return;
        const saved = Array.from(items || []);
        playlistRef.current = saved;
        setPlaylist(saved);
        setTimerEnabled(Boolean(settings?.timerEnabled));
        setTimerSeconds(Math.max(1, Number(settings?.timerSeconds) || 5));
        const savedRotation = ((Number(settings?.rotation) || 0) % 360 + 360) % 360;
        rotationRef.current = savedRotation;
        setRotation(savedRotation);
        const savedAdsRotation = ((Number(settings?.adsRotation) || 0) % 360 + 360) % 360;
        setAdsRotation(savedAdsRotation);
        let intent = null;
        try { intent = rawIntent ? JSON.parse(rawIntent) : null; } catch (_) { intent = null; }
        if (!intent && savedWebPlayback && ['web', 'youtube'].includes(savedWebPlayback.kind) && savedWebPlayback.url) {
          intent = { type: 'web', ...savedWebPlayback };
        }
        if (intent && ['web', 'pdf', 'ads', 'home'].includes(intent.type)) {
          lastPlaybackIntentRef.current = intent;
        } else intent = null;
        if (intent?.type === 'web' && ['web', 'youtube'].includes(intent.kind) && intent.url) {
          const webRotation = ((Number(intent.rotation ?? savedWebPlayback?.rotation) || 0) % 360 + 360) % 360;
          setWebPlayback({ kind: intent.kind, url: intent.url, videoId: intent.videoId || '', rotation: webRotation });
          setAdsAutoSuppressed(true);
      } else if (intent?.type === 'pdf' && saved.length > 0) {
          const pdfRotation = ((Number(intent.rotation) || 0) % 360 + 360) % 360;
          rotationRef.current = pdfRotation;
          setRotation(pdfRotation);
          setAdsAutoSuppressed(true);
          await loadDocumentRef.current?.(Math.max(0, Math.min(saved.length - 1, Number(intent.index) || 0)), Math.max(0, Number(intent.page) || 0), saved);
        } else if (intent?.type === 'ads') {
          restoreAdsStateRef.current = intent;
          if (Number.isFinite(Number(intent.rotation))) setAdsRotation(((Number(intent.rotation) % 360) + 360) % 360);
        } else if (intent?.type === 'home') {
          setAdsAutoSuppressed(true);
        }
        if (!intent && saved.length > 0) await loadDocumentRef.current?.(0, 0, saved);
      })
      .catch(() => {})
      .finally(() => {
        if (active) {
          setLibraryReady(true);
          setSettingsReady(true);
          setPlaybackIntentReady(true);
        }
      });
    return () => { active = false; };
  }, []);

  useEffect(() => {
    if (libraryReady) CmsServerModule?.savePlaylist?.(playlist);
  }, [libraryReady, playlist]);

  useEffect(() => {
    if (settingsReady) CmsServerModule?.saveViewerSettings?.(timerEnabled, timerSeconds, rotation, adsRotation);
  }, [settingsReady, timerEnabled, timerSeconds, rotation, adsRotation]);

  useEffect(() => {
    CmsServerModule?.getCmsQrCode?.().then((result) => setCmsQr(result)).catch(() => {});
  }, []);

  useEffect(() => {
    const subscription = DeviceEventEmitter.addListener('cmsPlaybackError', (event) => {
      recordPlaybackError(event?.source || 'Playback', event?.message || 'Playback failed.');
    });
    return () => subscription.remove();
  }, []);

  // First login saves the accepted password in app-private storage. On
  // every later launch this saved credential unlocks the viewer immediately;
  // Android Clear Data or uninstall removes it and restores first-login flow.
  useEffect(() => {
    let active = true;
    Promise.resolve(CmsServerModule?.getSavedLoginPassword?.())
      .then((savedPassword) => {
        if (!active) return;
        if (typeof savedPassword === 'string' && savedPassword.length) {
          setAppPassword(savedPassword);
          setAppAuthenticated(true);
        }
      })
      .catch(() => {})
      .finally(() => { if (active) setLoginCheckReady(true); });
    return () => { active = false; };
  }, []);

  // Offer the app-specific Android permission page on first authenticated
  // launch. Android requires the owner to enable special All files access.
  useEffect(() => {
    if (!appAuthenticated || !FilePickerModule?.hasUsbAdsAccess) return;
    FilePickerModule.hasUsbAdsAccess()
      .then((allowed) => {
        if (!allowed) openAdsAccessSettings();
      })
      .catch(() => {});
  }, [appAuthenticated]);

  // The Android settings screen returns to the app after the owner changes
  // the special permission. Recheck and scan immediately on resume.
  useEffect(() => {
    const subscription = AppState.addEventListener('change', async (state) => {
      if (state !== 'active' || !waitingForAdsAccessRef.current) return;
      waitingForAdsAccessRef.current = false;
      try {
        const allowed = await FilePickerModule?.hasUsbAdsAccess?.();
        adsAccessSettingsOpenedRef.current = false;
        if (allowed) {
          scanAdsAfterAccessRef.current?.();
        }
      } catch (_) {
        adsAccessSettingsOpenedRef.current = false;
      }
    });
    return () => subscription.remove();
  }, []);

  // USB insertion is not delivered reliably by every Android TV launcher.
  // A short foreground rescan is the portable fallback: a newly inserted
  // pendrive begins playback without the owner opening a picker.
  useEffect(() => {
    if (!appAuthenticated || !playbackIntentReady || adsActive || adsAutoSuppressed || !FilePickerModule?.scanAdsFolder) return undefined;
    let cancelled = false;
    const scan = async () => {
      try {
        const files = await FilePickerModule.scanAdsFolder();
        if (!cancelled && files?.length) await startAdsRef.current?.(files);
      } catch (_) { /* Pendrive/Ads folder not present yet. */ }
    };
    scan();
    const interval = setInterval(scan, 3000);
    return () => { cancelled = true; clearInterval(interval); };
  }, [adsActive, adsAutoSuppressed, appAuthenticated, playbackIntentReady]);

  // Immediate USB mount/unmount signal from Android. The 2-second settle time
  // lets slower TV firmware finish mounting before we ask for the Ads files;
  // the interval above remains the recovery path if a launcher suppresses the
  // broadcast.
  useEffect(() => {
    const subscription = DeviceEventEmitter.addListener('usbAdsStorageChanged', () => {
      if (!appAuthenticated || !playbackIntentReady || adsAutoSuppressed) return;
      setTimeout(async () => {
        try {
          const files = await FilePickerModule?.scanAdsFolder?.();
          if (files?.length) await startAdsRef.current?.(files);
          else if (adsActive) await stopAds(false);
        } catch (_) {
          if (adsActive) stopAds(false);
        }
      }, 2000);
    });
    return () => subscription.remove();
  }, [adsActive, adsAutoSuppressed, appAuthenticated, playbackIntentReady]);

  const renderPage = async (pageIndex, pageRotation = rotation) => {
    setLoading(true);
    try {
      const result = await PDFRendererModule.renderPage(pageIndex, 1600, 900, pageRotation);
      setPageImage(result.base64);
      setPage(pageIndex);
      if (pdfUri) savePlaybackIntent({ type: 'pdf', index: documentIndex, page: pageIndex, rotation: pageRotation });
    } catch (error) {
      recordPlaybackError('PDF', error);
      Alert.alert('PDF error', error.message || 'Unable to render this PDF.');
    } finally {
      setLoading(false);
    }
  };

  const loadDocument = async (index, startPage = 0, sourcePlaylist = playlist) => {
    const item = sourcePlaylist[index];
    if (!item) return;
    setLoading(true);
    try {
      await PDFRendererModule?.closeDocument?.().catch(() => {});
      const type = item.type || (/\.pdf$/i.test(item.name || item.uri || '') ? 'pdf' : /\.(mp4|m4v|webm|3gp|mkv|avi|mov|mpeg|ts)$/i.test(item.name || item.uri || '') ? 'video' : 'image');
      let targetPage = 0; let documentPageCount = 1; let resultImage = null;
      if (type === 'pdf') {
        if (!PDFRendererModule) throw new Error('PDF renderer is unavailable.');
        const document = await PDFRendererModule.openDocument(item.uri);
        const requestedPage = startPage === 'last' ? document.pageCount - 1 : Math.floor(Number(startPage) || 0);
        targetPage = Math.max(0, Math.min(document.pageCount - 1, requestedPage));
        documentPageCount = document.pageCount;
        resultImage = (await PDFRendererModule.renderPage(targetPage, 1600, 900, rotationRef.current)).base64;
      }
      setDocumentIndex(index);
      setPdfUri(item.uri);
      setPageCount(documentPageCount);
      setPage(targetPage);
      setPageImage(type === 'image' ? item.uri : resultImage);
      setLoading(false);
      setCleanMode(true);
      setFocusedControl(targetPage > 0 ? 'previous' : 'next');
      savePlaybackIntent({ type: 'pdf', index, page: targetPage, rotation: rotationRef.current });
    } catch (error) {
      recordPlaybackError('PDF', error);
      Alert.alert('Unable to open PDF', error.message || 'This file could not be opened.');
    } finally {
      setLoading(false);
    }
  };

  loadDocumentRef.current = loadDocument;

  const openPdfs = async () => {
    if (!FilePickerModule?.pickPDFs || !PDFRendererModule || !CmsServerModule?.importPdf) {
      Alert.alert('Setup error', 'The multi-PDF picker is not available in this build.');
      return;
    }
    setLoading(true);
    try {
      const selectedUris = await FilePickerModule.pickPDFs();
      const documents = [];
      for (const uri of Array.from(selectedUris || [])) {
        const imported = await CmsServerModule.importPdf(uri, fileNameFromUri(uri));
        documents.push({ uri: imported.uri, name: imported.name, type: 'pdf' });
      }
      if (documents.length === 0) {
        return;
      }
      playlistRef.current = documents;
      setPlaylist(documents);
      setCleanMode(true);
      await loadDocument(0, 0, documents);
    } catch (error) {
      if (error.code !== 'CANCELLED') {
        Alert.alert('Unable to select PDFs', error.message || 'Please select one or more PDF files.');
      }
    } finally {
      setLoading(false);
    }
  };

  const openLibraryMedia = async () => {
    if (!FilePickerModule?.pickLibraryMedia) {
      Alert.alert('Setup error', 'The image/video picker is not available in this build.');
      return;
    }
    try {
      const selected = await FilePickerModule.pickLibraryMedia();
      const additions = Array.from(selected || []).filter((item) => item?.uri && ['image', 'video'].includes(item.type));
      if (!additions.length) return;
      const merged = [...playlistRef.current, ...additions];
      playlistRef.current = merged; setPlaylist(merged); setTimerEnabled(false);
      setWebPlayback(null); CmsServerModule?.clearSavedWebPlayback?.();
      if (adsActive) await stopAds(false);
      setAdsAutoSuppressed(true); setCleanMode(true);
      await loadDocument(merged.length - additions.length, 0, merged);
    } catch (error) {
      if (error.code !== 'CANCELLED') Alert.alert('Unable to select media', error.message || 'Choose image or video files.');
    }
  };

  const nextSlide = async () => {
    if (loading) return;
    const currentItem = playlist[documentIndex];
    if (currentItem?.type === 'video') {
      if (documentIndex < playlist.length - 1) await loadDocument(documentIndex + 1);
      else if (timerEnabled && playlist.length) await loadDocument(0);
      return;
    }
    if ((currentItem?.type || 'pdf') === 'pdf' && page < pageCount - 1) {
      await renderPage(page + 1);
    } else if (documentIndex < playlist.length - 1) {
      await loadDocument(documentIndex + 1);
    } else if (timerEnabled && playlist.length > 0) {
      // Timer mode is a continuous presentation: after the last page of the
      // last PDF, return to the first page of the first PDF and keep running.
      await loadDocument(0, 0);
    } else {
      setTimerEnabled(false);
    }
  };

  nextSlideRef.current = nextSlide;

  const previousSlide = async () => {
    if (loading) return;
    const currentItem = playlist[documentIndex];
    if (currentItem?.type === 'video' || currentItem?.type === 'image') {
      if (documentIndex > 0) await loadDocument(documentIndex - 1, 'last');
    } else if (page > 0) {
      await renderPage(page - 1);
    } else if (documentIndex > 0) {
      await loadDocument(documentIndex - 1, 'last');
    }
  };

  // These are the single source of truth for both TV buttons and CMS actions.
  // Keeping both entry points on the same functions prevents CMS behavior from
  // drifting from the on-screen remote controls.
  const previousAction = () => stopTimerForManualAction(previousSlide);
  const nextAction = () => stopTimerForManualAction(nextSlide);
  const rotateAction = () => stopTimerForManualAction(() => {
    const nextRotation = (rotation + 90) % 360;
    rotationRef.current = nextRotation;
    setRotation(nextRotation);
    const item = playlist[documentIndex];
    if (item?.type === 'image' || item?.type === 'video') {
      savePlaybackIntent({ type: 'pdf', index: documentIndex, page, rotation: nextRotation });
      return Promise.resolve();
    }
    return renderPage(page, nextRotation);
  });
  const fullscreenAction = () => setCleanMode((value) => !value);
  const timerAction = () => setTimerEnabled((enabled) => !enabled);
  const timerSecondsAction = (seconds) => {
    setTimerEnabled(false);
    setTimerSeconds(Math.max(1, Math.min(3600, Math.floor(Number(seconds)) || 5)));
  };

  const appendCmsPdf = async (item) => {
    item.type = item.type || 'pdf';
    const updatedPlaylist = [...playlistRef.current, item];
    playlistRef.current = updatedPlaylist;
    setPlaylist(updatedPlaylist);
    CmsServerModule?.savePlaylist?.(updatedPlaylist);
    if (!pdfUri) {
      await loadDocument(0, 0, updatedPlaylist);
    }
  };

  const clearLibrary = async () => {
    if (lastPlaybackIntentRef.current?.type === 'pdf') markHomePlayback();
    setTimerEnabled(false);
    await PDFRendererModule?.closeDocument?.().catch(() => {});
    await CmsServerModule?.clearLibrary?.();
    playlistRef.current = [];
    setPlaylist([]);
    setDocumentIndex(0);
    setPdfUri(null);
    setPageImage(null);
    setPage(0);
    setPageCount(0);
    rotationRef.current = 0;
    setRotation(0);
    setCleanMode(false);
    setFocusedControl(null);
  };

  const showAd = async (index, source = adsPlaylist, rotationOverride = adsRotation, pageOverride = 0) => {
    if (!source.length) throw new Error('No supported files were found in the USB Ads folder.');
    const safeIndex = ((index % source.length) + source.length) % source.length;
    const item = source[safeIndex];
    savePlaybackIntent({ type: 'ads', index: safeIndex, name: item.name || '', uri: item.uri || '', page: pageOverride, rotation: rotationOverride });
    setAdsCycle((value) => value + 1);
    setAdsIndex(safeIndex);
    setAdsVideoReady(false);
    // Do not clear adsImage here. While a PDF is being rendered (or the next
    // video is buffering), it acts as a stable previous-frame backdrop instead
    // of exposing a loader/black screen.
    setAdsPdfPage(0);
    setAdsPdfPageCount(0);
    if (item.type === 'pdf') {
      setLoading(true);
      try {
        await PDFRendererModule?.closeDocument?.().catch(() => {});
        const document = await PDFRendererModule.openDocument(item.uri);
        const targetPage = Math.max(0, Math.min(document.pageCount - 1, Number(pageOverride) || 0));
        const pageResult = await PDFRendererModule.renderPage(targetPage, 1600, 900, 0);
        setAdsImage(pageResult.base64);
        setAdsPdfPage(targetPage);
        setAdsPdfPageCount(document.pageCount);
      } finally { setLoading(false); }
    } else if (item.type === 'image') {
      setAdsImage(item.uri);
    }
  };

  const startAds = async (items) => {
    const source = Array.from(items || []);
    if (!source.length) throw new Error('No image, video, or PDF files found in Ads folder.');
    const restore = restoreAdsStateRef.current;
    let matchedIndex = restore?.uri ? source.findIndex((item) => item.uri === restore.uri) : -1;
    if (matchedIndex < 0 && restore?.name) matchedIndex = source.findIndex((item) => item.name === restore.name);
    const initialIndex = matchedIndex >= 0 ? matchedIndex : restore ? Math.max(0, Math.min(source.length - 1, Number(restore.index) || 0)) : 0;
    const initialRotation = restore && Number.isFinite(Number(restore.rotation))
      ? ((Number(restore.rotation) % 360) + 360) % 360 : adsRotation;
    restoreAdsStateRef.current = null;
    setTimerEnabled(false);
    setAdsAutoSuppressed(false);
    setCleanMode(false);
    // Ads owns the renderer while playing. Clear the regular viewer state so
    // a stopped USB loop never exposes a stale PDF render underneath it.
    setPdfUri(null);
    setPageImage(null);
    setPage(0);
    setPageCount(0);
    rotationRef.current = 0;
    setRotation(0);
    setAdsPlaylist(source);
    setAdsActive(true);
    setAdsRotation(initialRotation);
    await showAd(initialIndex, source, initialRotation, restore?.page || 0);
  };
  startAdsRef.current = startAds;

  const scanUsbAds = async () => {
    if (!FilePickerModule?.scanAdsFolder) throw new Error('USB Ads scanner is unavailable in this build.');
    if (adsScanBusyRef.current) return;
    adsScanBusyRef.current = true;
    try {
      const files = await FilePickerModule.scanAdsFolder();
      await startAds(files);
    } finally {
      adsScanBusyRef.current = false;
    }
  };

  const showEmptyAdsScreen = () => {
    setAdsAutoSuppressed(true);
    setCleanMode(false);
    setPdfUri(null);
    setPageImage(null);
    setPage(0);
    setPageCount(0);
    rotationRef.current = 0;
    setRotation(0);
    setAdsPlaylist([]);
    setAdsActive(true);
  };

  const scanAdsWithFallback = async () => {
    try {
      await scanUsbAds();
    } catch (_) {
      // Show the in-app instructions after a granted scan finds no usable Ads.
      showEmptyAdsScreen();
    }
  };
  scanAdsAfterAccessRef.current = scanAdsWithFallback;

  const openSavedPdfViewer = async () => {
    const saved = playlistRef.current;
    if (!saved.length) throw new Error('The library is empty. Upload PDFs, images or videos first.');
    // Choosing the PDF viewer explicitly must not be immediately overridden
    // by the USB auto-play policy.
    setAdsAutoSuppressed(true);
    await stopAds(false);
    setCleanMode(true);
    await loadDocument(0, 0, saved);
  };

  const chooseUsbAdsFolder = async () => {
    if (!FilePickerModule?.hasUsbAdsAccess) throw new Error('USB Ads storage access is unavailable in this build.');
    const allowed = await FilePickerModule.hasUsbAdsAccess();
    if (!allowed) {
      await openAdsAccessSettings();
      return;
    }
    await scanAdsWithFallback();
  };

  const nextAd = async () => {
    const item = adsPlaylist[adsIndex];
    if (!item || loading) return;
    if (item.type === 'pdf' && adsPdfPage + 1 < adsPdfPageCount) {
      setLoading(true);
      try {
        const pageResult = await PDFRendererModule.renderPage(adsPdfPage + 1, 1600, 900, 0);
        setAdsImage(pageResult.base64);
        const nextPage = adsPdfPage + 1;
        setAdsPdfPage(nextPage);
        savePlaybackIntent({ type: 'ads', index: adsIndex, name: item.name || '', uri: item.uri || '', page: nextPage, rotation: adsRotation });
      } finally { setLoading(false); }
      return;
    }
    await showAd(adsIndex + 1);
  };
  adsNextRef.current = nextAd;

  const previousAd = async () => {
    if (!adsPlaylist.length || loading) return;
    await showAd(adsIndex - 1);
  };

  const rotateAds = () => {
    const nextRotation = (adsRotation + 90) % 360;
    setAdsRotation(nextRotation);
    const currentAd = adsPlaylist[adsIndex];
    if (adsActive && currentAd) savePlaybackIntent({ type: 'ads', index: adsIndex, name: currentAd.name || '', uri: currentAd.uri || '', page: adsPdfPage, rotation: nextRotation });
  };

  const rotateWebPlayback = () => {
    if (!webPlayback) return;
    const currentRotation = Number.isFinite(Number(webPlayback.rotation)) ? Number(webPlayback.rotation) : 0;
    const nextRotation = (currentRotation + 90) % 360;
    const updated = { ...webPlayback, rotation: nextRotation };
    setWebPlayback(updated);
    CmsServerModule?.saveWebPlayback?.(updated.kind, updated.url, updated.videoId || '', nextRotation);
    savePlaybackIntent({ type: 'web', ...updated });
  };

  cmsCommandRef.current = async ({ id, type, payload }) => {
    if (!id) return;
    if (processedCmsCommandIdsRef.current.has(id)) return;
    processedCmsCommandIdsRef.current.add(id);
    // Keep the dedupe set bounded during long-running TV sessions.
    if (processedCmsCommandIdsRef.current.size > 200) {
      const oldestId = processedCmsCommandIdsRef.current.values().next().value;
      processedCmsCommandIdsRef.current.delete(oldestId);
    }
    try {
      const data = JSON.parse(payload || '{}');
      // A browser that is authenticated in the CMS is allowed to operate the
      // TV viewer. Unlock the TV UI before applying its command so a PDF loaded
      // from CMS is immediately visible instead of remaining behind login.
      setAppAuthenticated(true);
      if (type === 'screenShareStart') {
        // The CMS browser owns capture permission. Unlock the TV viewer so it
        // can display incoming live video while retaining playback state below.
      } else if (type === 'previewStart') {
        if (!CmsServerModule?.startScreenPreview) throw new Error('Live TV preview is unavailable in this app version.');
        await CmsServerModule.startScreenPreview(data.sessionId);
      } else if (type === 'previewStop') {
        await CmsServerModule?.stopScreenPreview?.(data.sessionId);
      } else if (type === 'livePreviewStart') {
        if (!CmsServerModule?.startTvLivePreview) throw new Error('Live WebRTC preview is unavailable in this app version.');
        await CmsServerModule.startTvLivePreview(data.sessionId);
      } else if (type === 'livePreviewStop') {
        await CmsServerModule?.stopTvLivePreview?.(data.sessionId);
      } else if (type === 'webPlay') {
        if (cmsScreenSessionId) throw new Error('Stop PC screen sharing before starting web playback.');
        if (!['web', 'youtube'].includes(data.kind) || !data.url) throw new Error('The CMS sent an invalid web playback link.');
        const webRotation = adsActive || !pdfUri ? adsRotation : rotation;
        if (adsActive) await stopAds(false);
        await PDFRendererModule?.closeDocument?.().catch(() => {});
        setPdfUri(null); setPageImage(null); setPage(0); setPageCount(0); setCleanMode(false);
        setAdsAutoSuppressed(true);
        const playback = { kind: data.kind, url: data.url, videoId: data.videoId || '', rotation: webRotation };
        CmsServerModule?.saveWebPlayback?.(playback.kind, playback.url, playback.videoId, playback.rotation);
        savePlaybackIntent({ type: 'web', ...playback });
        setWebPlayback(playback);
      } else if (type === 'webClose') {
        setWebPlayback(null);
        CmsServerModule?.clearSavedWebPlayback?.();
        markHomePlayback();
      } else if (type === 'uploadPdf' && data.uri) {
        setWebPlayback(null); CmsServerModule?.clearSavedWebPlayback?.();
        if (adsActive) await stopAds(false);
        await appendCmsPdf({ uri: data.uri, name: data.name || fileNameFromUri(data.uri), type: 'pdf' });
      } else if (type === 'uploadMedia' && data.uri && ['image', 'video'].includes(data.type)) {
        setWebPlayback(null); CmsServerModule?.clearSavedWebPlayback?.();
        if (adsActive) await stopAds(false);
        const item = { uri: data.uri, name: data.name || fileNameFromUri(data.uri), type: data.type };
        const updated = [...playlistRef.current, item];
        playlistRef.current = updated; setPlaylist(updated); setAdsAutoSuppressed(true);
        if (!pdfUri) await loadDocument(updated.length - 1, 0, updated);
      } else if (type === 'uploadAds' && data.uri) {
        // Rescan after every CMS upload. The scanner maintains the intended
        // source priority: pendrive Ads, public TV Ads, then CMS-saved Ads.
        setWebPlayback(null); CmsServerModule?.clearSavedWebPlayback?.();
        await scanUsbAds();
      } else if (type === 'previous') {
        if (!pdfUri) throw new Error('Open the library playlist before using Previous.');
        await previousAction();
      } else if (type === 'next') {
        if (!pdfUri) throw new Error('Open the library playlist before using Next.');
        await nextAction();
      } else if (type === 'rotate' && webPlayback) {
        rotateWebPlayback();
      } else if (type === 'rotate' && pdfUri) {
        await rotateAction();
      } else if (type === 'fullscreen' && pdfUri) {
        fullscreenAction();
      } else if (type === 'timer') {
        if (!pdfUri) throw new Error('Open the library playlist before turning on the timer.');
        timerAction();
      } else if (type === 'timerSeconds') {
        timerSecondsAction(data.seconds);
      } else if (type === 'close') {
        closeViewer();
      } else if (type === 'clearLibrary') {
        await clearLibrary();
      } else if (type === 'openPdf') {
        setWebPlayback(null); CmsServerModule?.clearSavedWebPlayback?.();
        if (adsActive) await stopAds(false);
        await openSavedPdfViewer();
      } else if (type === 'adsScan') {
        setWebPlayback(null); CmsServerModule?.clearSavedWebPlayback?.();
        await scanUsbAds();
      } else if (type === 'adsStart') {
        setWebPlayback(null); CmsServerModule?.clearSavedWebPlayback?.();
        await scanUsbAds();
      } else if (type === 'adsStop') {
        await stopAds();
      } else if (type === 'adsNext') {
        if (!adsActive) throw new Error('USB Ads mode is not playing.');
        await nextAd();
      } else if (type === 'adsPrevious') {
        if (!adsActive) throw new Error('USB Ads mode is not playing.');
        await previousAd();
      } else if (type === 'adsRotate') {
        if (!adsActive) throw new Error('USB Ads mode is not playing.');
        rotateAds();
      } else if (type === 'adsSeconds') {
        setAdsSeconds(Math.max(1, Math.min(3600, Math.floor(Number(data.seconds)) || 10)));
      } else if (type === 'clearAds') {
        if (!FilePickerModule?.clearCmsAds) throw new Error('TV Ads storage is unavailable in this build.');
        await FilePickerModule.clearCmsAds();
        await stopAds(false);
        if (lastPlaybackIntentRef.current?.type === 'ads') markHomePlayback();
      } else if (type === 'reloadApp') {
        // Reload the app by restarting the activity
        if (CmsServerModule?.reloadApp) {
          CmsServerModule.reloadApp();
        } else {
          // Fallback: reload the bundle
          if (typeof __DEV__ !== 'undefined' && __DEV__) {
            location.reload();
          }
        }
      } else if (type === 'adsForward') {
        if (!adsActive) throw new Error('USB Ads mode is not playing.');
        if (adsPlaylist[adsIndex]?.type !== 'video') throw new Error('Seek is only available for videos.');
        if (!adsVideoReady || !adsVideoViewRef.current) throw new Error('Video player not ready. Wait for video to start playing.');
        const seekMs = Math.max(1000, Math.min(60000, Math.floor(Number(data.seconds) || 10) * 1000));
        const reactTag = findNodeHandle(adsVideoViewRef.current);
        if (!reactTag) throw new Error('Video player not ready. Try again.');
        UIManager.dispatchViewManagerCommand(
          reactTag,
          UIManager.getViewManagerConfig('AdsVideoView').Commands.seekForward,
          [seekMs]
        );
      } else if (type === 'adsBackward') {
        if (!adsActive) throw new Error('USB Ads mode is not playing.');
        if (adsPlaylist[adsIndex]?.type !== 'video') throw new Error('Seek is only available for videos.');
        if (!adsVideoReady || !adsVideoViewRef.current) throw new Error('Video player not ready. Wait for video to start playing.');
        const seekMs = Math.max(1000, Math.min(60000, Math.floor(Number(data.seconds) || 10) * 1000));
        const reactTag = findNodeHandle(adsVideoViewRef.current);
        if (!reactTag) throw new Error('Video player not ready. Try again.');
        UIManager.dispatchViewManagerCommand(
          reactTag,
          UIManager.getViewManagerConfig('AdsVideoView').Commands.seekBackward,
          [seekMs]
        );
      } else {
        throw new Error('This command is unavailable because no library item is open.');
      }
      CmsServerModule?.completeCommand?.(id, true, '');
    } catch (error) {
      recordPlaybackError('CMS ' + type, error);
      CmsServerModule?.completeCommand?.(id, false, error.message || 'TV command failed');
    }
  };

  useEffect(() => {
    let active = true;
    const pollScreenShareState = async () => {
      if (screenShareStatePollBusyRef.current) return;
      screenShareStatePollBusyRef.current = true;
      try {
        const state = await CmsServerModule?.getCmsScreenShareState?.();
        if (!active || !state) return;
        const sessionId = state.active ? state.sessionId || '' : '';
        setCmsScreenSessionId((current) => current === sessionId ? current : sessionId);
      } catch (_) {
        // Screen sharing is optional; the TV's normal playback remains usable.
      } finally {
        screenShareStatePollBusyRef.current = false;
      }
    };
    const timer = setInterval(pollScreenShareState, 250);
    pollScreenShareState();
    return () => { active = false; clearInterval(timer); };
  }, []);

  useEffect(() => {
    CmsServerModule?.getStatus?.().catch(() => {});
    // Native pushes the command as soon as the HTTP request arrives. Polling
    // below remains as a recovery path if Android temporarily cannot emit an
    // event (for example while the React bridge is resuming).
    const commandSubscription = DeviceEventEmitter.addListener('cmsCommand', (command) => {
      cmsCommandRef.current?.(command);
    });
    const pollCommands = async () => {
      if (cmsPollBusyRef.current || !CmsServerModule?.getNextCommand) return;
      cmsPollBusyRef.current = true;
      try {
        const command = await CmsServerModule.getNextCommand();
        if (command) await cmsCommandRef.current?.(command);
      } catch (_) {
        // The next poll retries automatically if the bridge is briefly busy.
      } finally {
        cmsPollBusyRef.current = false;
      }
    };
    pollCommands();
    const interval = setInterval(pollCommands, 150);
    return () => {
      clearInterval(interval);
      commandSubscription.remove();
    };
  }, []);

  useEffect(() => {
    CmsServerModule?.updateState?.({
      viewerOpen: Boolean(pdfUri) || adsActive || Boolean(webPlayback),
      filename: webPlayback
        ? (webPlayback.kind === 'youtube' ? 'YouTube video' : `Website: ${String(webPlayback.url).split('/').slice(0, 3).join('/')}`)
        : (adsActive ? (adsPlaylist[adsIndex]?.name || 'USB Ad') : (pdfUri ? (playlist[documentIndex]?.name || fileNameFromUri(pdfUri)) : '')),
      webPlayback: webPlayback?.kind || '',
      documentIndex: adsActive ? adsIndex + 1 : (pdfUri ? documentIndex + 1 : 0),
      documentCount: adsActive ? adsPlaylist.length : playlist.length,
      page: adsActive && adsPlaylist[adsIndex]?.type === 'pdf' ? adsPdfPage + 1 : (pdfUri ? page + 1 : 0),
      pageCount: adsActive && adsPlaylist[adsIndex]?.type === 'pdf' ? adsPdfPageCount : pageCount,
      rotation,
      fullscreen: cleanMode,
      timerEnabled,
      timerSeconds,
      timerLoop: true,
      loading,
      adsActive,
      adsCount: adsPlaylist.length,
      adsIndex: adsIndex + 1,
      adsSeconds,
      adsRotation,
    });
  }, [adsActive, adsIndex, adsPdfPage, adsPdfPageCount, adsPlaylist, adsRotation, adsSeconds, cleanMode, documentIndex, loading, page, pageCount, pdfUri, playlist, rotation, timerEnabled, timerSeconds, webPlayback]);

  // One timeout per displayed page gives every page its configured duration.
  useEffect(() => {
    const currentItem = playlist[documentIndex];
    if (!timerEnabled || !pdfUri || currentItem?.type === 'video' || loading) return undefined;
    const timer = setTimeout(() => {
      nextSlideRef.current?.();
    }, timerSeconds * 1000);
    return () => clearTimeout(timer);
  }, [timerEnabled, timerSeconds, pdfUri, cleanMode, loading, page, documentIndex, pageCount, playlist]);

  // Images and each PDF page use the ad duration; native videos advance only
  // after their completion callback, so they are never cut off mid-playback.
  useEffect(() => {
    const item = adsPlaylist[adsIndex];
    if (!adsActive || !item || item.type === 'video' || loading) return undefined;
    const timeout = setTimeout(() => adsNextRef.current?.(), adsSeconds * 1000);
    return () => clearTimeout(timeout);
  }, [adsActive, adsCycle, adsImage, adsIndex, adsPdfPage, adsPlaylist, adsSeconds, loading]);

  // Fallback for TV launchers that do not send every native onFocus event to JS.
  useEffect(() => {
    if (!pdfUri || cleanMode) return undefined;
    const controls = [
      ...(page > 0 || documentIndex > 0 ? ['previous'] : []),
      ...(page < pageCount - 1 || documentIndex < playlist.length - 1 ? ['next'] : []),
      'rotate', 'timer', 'timerSet', 'fullscreen', 'clear', 'exit',
    ];
    if (!controls.includes(focusedControl)) setFocusedControl(controls[0] || null);
    const subscription = DeviceEventEmitter.addListener('onHWKeyEvent', (event) => {
      if (Number(event?.eventKeyAction) !== 0 || !['left', 'right'].includes(event?.eventType)) return;
      setFocusedControl((current) => {
        const currentIndex = Math.max(0, controls.indexOf(current));
        const nextIndex = event.eventType === 'left'
          ? Math.max(0, currentIndex - 1)
          : Math.min(controls.length - 1, currentIndex + 1);
        return controls[nextIndex] || current;
      });
    });
    return () => subscription.remove();
  }, [cleanMode, documentIndex, focusedControl, page, pageCount, pdfUri, playlist.length]);

  // Some TV launchers do not forward visual focus updates to TouchableOpacity
  // on the home screen. Keep a matching JS focus state from the remote's
  // left/right events, so the yellow/blue active choice is always visible.
  useEffect(() => {
    if (!appAuthenticated || pdfUri || adsActive) return undefined;
    const subscription = DeviceEventEmitter.addListener('onHWKeyEvent', (event) => {
      if (Number(event?.eventKeyAction) !== 0 || !['left', 'right', 'up', 'down'].includes(event?.eventType)) return;
      setHomeFocused((current) => ['left', 'up'].includes(event.eventType) ? 'pdf' : 'ads');
    });
    return () => subscription.remove();
  }, [adsActive, appAuthenticated, pdfUri]);

  // Remote control for Ads mode: DOWN button rotates, LEFT/RIGHT seek video
  useEffect(() => {
    if (!adsActive) return undefined;
    const subscription = DeviceEventEmitter.addListener('onHWKeyEvent', (event) => {
      if (Number(event?.eventKeyAction) !== 0) return;
      const eventType = event?.eventType;

      if (eventType === 'down') {
        rotateAds();
      } else if (eventType === 'left') {
        const reactTag = findNodeHandle(adsVideoViewRef.current);
        if (reactTag) {
          UIManager.dispatchViewManagerCommand(
            reactTag,
            2, // COMMAND_SEEK_BACKWARD from AdsVideoViewManager
            [10000]
          );
        }
      } else if (eventType === 'right') {
        const reactTag = findNodeHandle(adsVideoViewRef.current);
        if (reactTag) {
          UIManager.dispatchViewManagerCommand(
            reactTag,
            1, // COMMAND_SEEK_FORWARD from AdsVideoViewManager
            [10000]
          );
        }
      }
    });
    return () => subscription.remove();
  }, [adsActive, adsIndex, adsPdfPage, adsPlaylist, adsRotation]);

  useEffect(() => {
    if (!webPlayback) return undefined;
    const subscription = DeviceEventEmitter.addListener('onHWKeyEvent', (event) => {
      if (Number(event?.eventKeyAction) === 0 && event?.eventType === 'down') rotateWebPlayback();
    });
    return () => subscription.remove();
  }, [webPlayback]);

  const stopTimerForManualAction = (action) => {
    setTimerEnabled(false);
    return action();
  };

  const loginToApp = async () => {
    try {
      const valid = await CmsServerModule?.validateLogin?.(appPassword.trim());
      if (!valid) {
        setLoginError('Incorrect password.');
        return;
      }
      setLoginError('');
      setAppPassword('');
      setAppAuthenticated(true);
    } catch (_) {
      setLoginError('Unable to verify password. Confirm the TV is connected to a network.');
    }
  };

  if ((!loginCheckReady || !libraryReady || !settingsReady || !splashDelayDone) && !splashFailsafe) {
    return <StartupSplash width={screenWidth} height={screenHeight} />;
  }

  if (!appAuthenticated) {
    return (
      <View style={styles.loginScreen}>
        <View style={styles.loginCard}>
          <Text style={styles.loginTitle}>NV PDF Viewer</Text>
          {cmsQr ? (
            <View style={styles.loginQrBlock}>
              <Image source={{ uri: cmsQr.base64 }} style={styles.loginQr} />
              <Text style={styles.loginTvIp}>{cmsQr.url}</Text>
            </View>
          ) : null}
          <TextInput
            value={appPassword}
            onChangeText={(value) => { setAppPassword(value.replace(/[^0-9]/g, '')); setLoginError(''); }}
            keyboardType="numeric"
            secureTextEntry={true}
            placeholder="Enter Password"
            placeholderTextColor="#98A6B9"
            style={styles.loginInput}
            autoFocus={true}
            onSubmitEditing={loginToApp}
          />
          <TouchableOpacity
            style={[styles.loginButton, loginButtonFocused && styles.loginButtonFocused]}
            onFocus={() => setLoginButtonFocused(true)}
            onBlur={() => setLoginButtonFocused(false)}
            onPress={loginToApp}>
            <Text style={styles.buttonText}>Login</Text>
          </TouchableOpacity>
          {loginError ? <Text style={styles.loginError}>{loginError}</Text> : null}
          <Text style={styles.licenseContact}>For license contact:{'\n'}+918574700615, 9227896944</Text>
        </View>
      </View>
    );
  }

  if (cmsScreenSessionId) {
    return (
      <View style={styles.adsScreen}>
        <ScreenShareReceiver sessionId={cmsScreenSessionId} style={styles.adsMedia} />
      </View>
    );
  }

  if (webPlayback) {
    const webRotation = Number.isFinite(Number(webPlayback.rotation)) ? Number(webPlayback.rotation) : 0;
    const quarterTurn = webRotation === 90 || webRotation === 270;
    const stageWidth = quarterTurn ? screenHeight : screenWidth;
    const stageHeight = quarterTurn ? screenWidth : screenHeight;
    const webStageRotation = {
      width: stageWidth,
      height: stageHeight,
      position: 'absolute',
      top: (screenHeight - stageHeight) / 2,
      left: (screenWidth - stageWidth) / 2,
      transform: webRotation ? [{ rotate: `${webRotation}deg` }] : [],
    };
    return (
      <View style={styles.adsScreen}>
        <View style={[styles.adsStage, webStageRotation]}>
          <CmsWebPlayback playback={webPlayback} style={styles.adsMedia} />
        </View>
      </View>
    );
  }

  if (adsActive) {
    if (!adsPlaylist.length) {
      return (
        <View style={styles.adsScreen}>
          <View style={styles.emptyAdsContainer}>
            <Text style={styles.emptyAdsTitle}>No Ads Found</Text>
            <Text style={styles.emptyAdsText}>To display ads, please follow these steps:</Text>
            <Text style={styles.emptyAdsBullet}>• Connect a USB drive to your TV</Text>
            <Text style={styles.emptyAdsBullet}>• Create a folder named "Ads" on the USB drive</Text>
            <Text style={styles.emptyAdsBullet}>• Add images, videos, or PDF files to the Ads folder</Text>
            <Text style={styles.emptyAdsBullet}>• The app will automatically detect and play the ads</Text>
            <TouchableOpacity
              style={styles.emptyAdsButton}
              onPress={() => stopAds()}>
              <Text style={styles.emptyAdsButtonText}>Return to Home</Text>
            </TouchableOpacity>
          </View>
        </View>
      );
    }
    const currentAd = adsPlaylist[adsIndex];
    // Match the NVA Player's rotation strategy: for 90/270 degrees the
    // entire media stage swaps its dimensions before rotation. Rotating only
    // a VideoView leaves a landscape surface clipped inside its old bounds.
    const isQuarterTurn = adsRotation === 90 || adsRotation === 270;
    const stageWidth = isQuarterTurn ? screenHeight : screenWidth;
    const stageHeight = isQuarterTurn ? screenWidth : screenHeight;
    const adsStageRotation = {
      width: stageWidth,
      height: stageHeight,
      position: 'absolute',
      top: (screenHeight - stageHeight) / 2,
      left: (screenWidth - stageWidth) / 2,
      transform: adsRotation ? [{ rotate: `${adsRotation}deg` }] : [],
    };
    return (
      <View style={styles.adsScreen}>
        <View style={[styles.adsStage, adsStageRotation]}>
          {currentAd?.type === 'video' ? (
            <>
              {adsImage ? <Image source={{ uri: adsImage }} style={[styles.adsMedia, styles.adsBackdrop]} resizeMode="stretch" /> : null}
              <AdsVideoView
                ref={adsVideoViewRef}
                key={`${currentAd.uri}-${adsCycle}`}
                style={[styles.adsMedia, styles.adsVideoLayer, !adsVideoReady && styles.adsVideoHidden]}
                source={currentAd.uri}
                muted={false}
                onAdReady={() => setAdsVideoReady(true)}
                onAdComplete={() => adsNextRef.current?.()}
                onAdError={(event) => { recordPlaybackError('Ads video', event?.nativeEvent?.message || currentAd.name || 'Video playback failed.'); adsNextRef.current?.(); }}
              />
            </>
          ) : adsImage ? <Image source={{ uri: adsImage }} style={styles.adsMedia} resizeMode="stretch" /> : null}
          {cmsQr ? <Text style={styles.ipOverlay}>{cmsQr.url}</Text> : null}
        </View>
      </View>
    );
  }

  if (pdfUri) {
    const libraryItem = playlist[documentIndex];
    const libraryType = libraryItem?.type || 'pdf';
    const canGoPrevious = page > 0 || documentIndex > 0;
    const canGoNext = page < pageCount - 1 || documentIndex < playlist.length - 1;
    const quarterTurn = rotation === 90 || rotation === 270;
    const mediaStage = {
      width: quarterTurn ? screenHeight : screenWidth,
      height: quarterTurn ? screenWidth : screenHeight,
      position: 'absolute', top: (screenHeight - (quarterTurn ? screenWidth : screenHeight)) / 2,
      left: (screenWidth - (quarterTurn ? screenHeight : screenWidth)) / 2,
      transform: rotation ? [{ rotate: `${rotation}deg` }] : [],
    };
    const renderLibraryItem = () => {
      if (libraryType === 'video') return <AdsVideoView
        key={`library-video-${libraryItem.uri}-${documentIndex}`}
        style={styles.pdfImage}
        source={libraryItem.uri}
        muted={false}
        onAdComplete={() => nextSlideRef.current?.()}
        onAdError={(event) => { recordPlaybackError('Library video', event?.nativeEvent?.message || libraryItem.name || 'Video playback failed.'); nextSlideRef.current?.(); }}
      />;
      if (libraryType === 'image') return pageImage ? <Image source={{ uri: pageImage }} style={styles.pdfImage} resizeMode="stretch" /> : null;
      return pageImage && !loading ? <Image source={{ uri: pageImage }} style={styles.pdfImage} resizeMode="stretch" /> : null;
    };
    const viewerButton = (id, label, onPress, disabled = false) => (
      <TouchableOpacity
        key={id}
        hasTVPreferredFocus={id === focusedControl}
        accessible={true}
        accessibilityLabel={label}
        focusable={!disabled}
        disabled={disabled}
        style={[styles.control, focusedControl === id && styles.controlFocused, disabled && styles.controlDisabled]}
        onFocus={() => setFocusedControl(id)}
        onPress={onPress}>
        <Text style={styles.controlText}>{label}</Text>
      </TouchableOpacity>
    );

    if (cleanMode) {
      return (
        <TouchableOpacity
          hasTVPreferredFocus={true}
          activeOpacity={1}
          style={styles.cleanViewer}
          onPress={() => {
            setCleanMode(false);
          }}
          accessibilityLabel="Show playlist controls">
          {libraryType === 'pdf' ? renderLibraryItem() : <View style={[styles.libraryMediaStage, mediaStage]}>{renderLibraryItem()}</View>}
          {loading ? <ActivityIndicator size="large" color="#fff" style={styles.loader} /> : null}
          {cmsQr ? <Text style={styles.ipOverlay}>{cmsQr.url}</Text> : null}
        </TouchableOpacity>
      );
    }

    return (
      <View style={styles.container}>
        <View style={styles.viewerHeader}>
          <View style={styles.headerText}>
            <Text style={styles.filename} numberOfLines={1}>{playlist[documentIndex]?.name || fileNameFromUri(pdfUri)}</Text>
            <Text style={styles.playlistInfo}>{libraryType.toUpperCase()} {documentIndex + 1} of {playlist.length}</Text>
          </View>
          {libraryType === 'pdf' ? <Text style={styles.pageInfo}>Page {page + 1} / {pageCount}</Text> : null}
          {cmsQr ? <Image source={{ uri: cmsQr.base64 }} style={styles.cmsQr} accessibilityLabel={`CMS QR code: ${cmsQr.url}`} /> : null}
        </View>
        <View style={styles.viewer}>
          {libraryType === 'pdf' ? renderLibraryItem() : <View style={[styles.libraryMediaStage, mediaStage]}>{renderLibraryItem()}</View>}
          {loading ? <ActivityIndicator size="large" color="#fff" style={styles.loader} /> : null}
          {cmsQr ? <Text style={styles.ipOverlay}>{cmsQr.url}</Text> : null}
        </View>
        <View style={styles.controlPanel}>
          <Text style={styles.focusHint}>Remote focus: {focusedControl ? focusedControl.toUpperCase() : 'CONTROLS'}</Text>
          <View style={styles.controls}>
            {viewerButton('previous', 'Previous', previousAction, !canGoPrevious)}
            {viewerButton('next', 'Next', nextAction, !canGoNext)}
            {viewerButton('rotate', `Rotate ${rotation} deg`, rotateAction)}
            {viewerButton('timer', timerEnabled ? 'Timer ON (Loop)' : 'Timer OFF', timerAction)}
            {viewerButton('timerSet', `Timer ${timerSeconds}s`, () => timerSecondsAction(TIMER_VALUES[(TIMER_VALUES.indexOf(timerSeconds) + 1) % TIMER_VALUES.length]))}
            {viewerButton('fullscreen', 'Full screen', fullscreenAction)}
            {viewerButton('clear', 'Clear library', clearLibrary)}
            {viewerButton('exit', 'Close', closeViewer)}
          </View>
        </View>
      </View>
    );
  }

  const isLandscape = screenWidth > screenHeight;

  return (
    <View style={styles.container}>
      <View style={[styles.content, isLandscape && styles.contentLandscape]}>
        <View style={[styles.homeMainSection, isLandscape && styles.homeMainSectionLandscape]}>
          {/* <Text style={[styles.title, isLandscape && styles.titleLandscape]}>NV PDF Viewer</Text> */}
          <Text style={[styles.subtitle, isLandscape && styles.subtitleLandscape]}>Select one or more PDF files</Text>
          {cmsQr ? (
            <View style={[styles.homeQrBlock, isLandscape && styles.homeQrBlockLandscape]}>
              <Image source={{ uri: cmsQr.base64 }} style={[styles.homeQr, isLandscape && styles.homeQrLandscape]} />
              <Text style={styles.homeTvIp}>{cmsQr.url}</Text>
            </View>
          ) : null}
        </View>
        <View style={[styles.homeButtonSection, isLandscape && styles.homeButtonSectionLandscape]}>
          <TouchableOpacity
            accessible={true}
            accessibilityLabel="Open library playlist"
            hasTVPreferredFocus={homeFocused === 'pdf'}
            focusable={true}
            style={[styles.button, homeFocused === 'pdf' && styles.buttonFocused, isLandscape && styles.buttonLandscape]}
            onFocus={() => setHomeFocused('pdf')}
            onPress={() => (playlistRef.current.length ? openSavedPdfViewer() : openPdfs())}>
            <Text style={styles.buttonText}>Open library</Text>
          </TouchableOpacity>
          <TouchableOpacity
            accessible={true}
            accessibilityLabel="Start Ads scan"
            hasTVPreferredFocus={homeFocused === 'ads'}
            focusable={true}
            style={[styles.button, styles.adsStartButton, homeFocused === 'ads' && styles.buttonFocused, isLandscape && styles.buttonLandscape]}
            onFocus={() => setHomeFocused('ads')}
            onPress={() => chooseUsbAdsFolder().catch((error) => Alert.alert('USB Ads', error.message || 'Could not read USB Ads folder.'))}>
            <Text style={styles.buttonText}>Ads</Text>
          </TouchableOpacity>
        </View>
      </View>
    </View>
  );
}

const styles = StyleSheet.create({
  splashRoot: { flex: 1, overflow: 'hidden', backgroundColor: '#040916', alignItems: 'center' },
  splashStar: { position: 'absolute', borderRadius: 4, shadowOffset: { width: 0, height: 0 } },
  splashCardStage: { position: 'absolute', left: 0, alignSelf: 'center' },
  splashMediaCard: { position: 'absolute', top: 0, borderWidth: 1, borderRadius: 16, padding: 12, backgroundColor: 'rgba(10,20,39,0.96)', shadowColor: '#49B8FF', shadowOpacity: 0.22, shadowRadius: 20, shadowOffset: { width: 0, height: 8 }, elevation: 12 },
  splashCardTop: { flexDirection: 'row', alignItems: 'center', gap: 7, height: 18 },
  splashCardDot: { width: 6, height: 6, borderRadius: 3, shadowOpacity: 0.8, shadowRadius: 6 },
  splashCardTag: { fontSize: 9, fontWeight: '800', letterSpacing: 1.5 },
  splashCardArtwork: { flex: 1, marginTop: 7, marginBottom: 5, borderRadius: 9, borderWidth: 1, backgroundColor: 'rgba(255,255,255,0.025)', justifyContent: 'center', alignItems: 'center', overflow: 'hidden' },
  splashCardMark: { fontSize: 22, fontWeight: '900', letterSpacing: 2, opacity: 0.85 },
  splashPlayButton: { position: 'absolute', width: 35, height: 35, borderRadius: 18, borderWidth: 1, backgroundColor: 'rgba(3,9,22,0.72)', alignItems: 'center', justifyContent: 'center' },
  splashPlayGlyph: { fontSize: 13, marginLeft: 2 },
  splashImageSun: { position: 'absolute', top: 12, right: 22, width: 13, height: 13, borderRadius: 7, opacity: 0.8 },
  splashImageMountain: { position: 'absolute', bottom: 0, left: 13, width: 0, height: 0, borderLeftWidth: 40, borderRightWidth: 40, borderBottomWidth: 35, borderLeftColor: 'transparent', borderRightColor: 'transparent', borderBottomColor: 'rgba(154,131,255,0.72)' },
  splashLiveBars: { position: 'absolute', flexDirection: 'row', alignItems: 'center', justifyContent: 'center', gap: 5, opacity: 0.75 },
  splashLiveBar: { width: 4, borderRadius: 3 },
  splashCardTitle: { color: '#E6F0FF', fontSize: 11, fontWeight: '700', letterSpacing: 0.3 },
  splashBrandBlock: { position: 'absolute', alignItems: 'center' },
  splashLogoRow: { flexDirection: 'row', alignItems: 'center', justifyContent: 'center' },
  splashLogoLetter: { color: '#F4F8FF', fontSize: 48, lineHeight: 56, fontWeight: '900', letterSpacing: 2, textShadowColor: 'rgba(70,174,255,0.7)', textShadowOffset: { width: 0, height: 0 }, textShadowRadius: 18 },
  splashLogoBlue: { color: '#56BFFF' },
  splashBrandCaption: { marginTop: 3, color: '#89A2C5', fontSize: 10, letterSpacing: 4, fontWeight: '700' },
  splashLoadingText: { marginTop: 22, color: '#D8E6F8', fontSize: 14, letterSpacing: 1.1, fontWeight: '500' },
  splashFooter: { position: 'absolute', bottom: 30, flexDirection: 'row', alignItems: 'center', gap: 13 },
  splashFooterLine: { width: 38, height: 1, backgroundColor: 'rgba(101,162,230,0.3)' },
  splashFooterText: { color: '#6F86A8', fontSize: 9, letterSpacing: 2, fontWeight: '700' },
  container: { flex: 1, backgroundColor: '#000' },
  loginScreen: { flex: 1, backgroundColor: '#0E1522', alignItems: 'center', justifyContent: 'center', padding: 30 },
  loginCard: { width: '74%', maxWidth: 650, backgroundColor: '#1C2738', borderRadius: 16, padding: 30, borderWidth: 2, borderColor: '#3D506D' },
  loginTitle: { color: '#fff', textAlign: 'center', fontSize: 36, fontWeight: '800', marginBottom: 14 },
  loginSubtitle: { color: '#C4D0E2', fontSize: 19, textAlign: 'center', marginBottom: 24 },
  loginInput: { backgroundColor: '#0C111A', color: '#fff', fontSize: 24, borderRadius: 10, borderWidth: 2, borderColor: '#566B89', paddingHorizontal: 18, paddingVertical: 14, textAlign: 'center' },
  loginButton: { backgroundColor: '#0D6EFD', borderRadius: 10, borderWidth: 3, borderColor: '#31527B', paddingVertical: 15, alignItems: 'center', marginTop: 18 },
  loginButtonFocused: { borderColor: '#FFFFFF', elevation: 12 },
  loginQrBlock: { alignItems: 'center', marginBottom: 18 },
  loginQr: { width: 132, height: 132, backgroundColor: '#fff', borderRadius: 5, marginBottom: 7 },
  loginTvIp: { color: '#FFD600', fontSize: 16, fontWeight: '700' },
  loginError: { color: '#FF9696', textAlign: 'center', fontSize: 16, marginTop: 14 },
  licenseContact: { color: '#FFD600', textAlign: 'center', fontSize: 17, fontWeight: '700', marginTop: 26, lineHeight: 25 },
  homeQrBlock: { alignItems: 'center', marginBottom: 30 },
  homeQr: { width: 150, height: 150, backgroundColor: '#fff', borderRadius: 8, marginBottom: 5 },
  homeTvIp: { color: '#FFD600', fontSize: 18, fontWeight: '700', letterSpacing: 1, marginTop: 2 },
  content: { flex: 1, justifyContent: 'center', alignItems: 'center' },
  contentLandscape: { flexDirection: 'row', alignItems: 'center', justifyContent: 'space-around', paddingHorizontal: 60 },
  homeMainSection: { alignItems: 'center' },
  homeMainSectionLandscape: { flex: 1, alignItems: 'center', justifyContent: 'center' },
  homeButtonSection: { alignItems: 'center' },
  homeButtonSectionLandscape: { flex: 1, alignItems: 'center', justifyContent: 'center' },
  title: { fontSize: 48, color: '#fff', fontWeight: 'bold', marginBottom: 20 },
  titleLandscape: { fontSize: 56, marginBottom: 25 },
  subtitle: { fontSize: 24, color: '#ccc', marginBottom: 60 },
  subtitleLandscape: { fontSize: 28, marginBottom: 40 },
  homeQrBlockLandscape: { marginBottom: 40 },
  homeQrLandscape: { width: 180, height: 180 },
  button: { backgroundColor: '#2196F3', paddingVertical: 20, paddingHorizontal: 40, borderRadius: 12, borderWidth: 3, borderColor: 'transparent' },
  buttonLandscape: { paddingVertical: 25, paddingHorizontal: 50, minWidth: 200 },
  buttonFocused: { borderColor: '#FFD600', backgroundColor: '#0D6EFD', elevation: 12, transform: [{ scale: 1.08 }] },
  buttonText: { color: '#fff', fontSize: 24, fontWeight: 'bold' },
  adsStartButton: { marginTop: 18, backgroundColor: '#00796B' },
  adsStartButtonLandscape: { marginTop: 0 },
  adsScreen: { flex: 1, backgroundColor: '#000', alignItems: 'center', justifyContent: 'center' },
  ipOverlay: { position: 'absolute', bottom: 10, right: 10, color: 'rgba(255,255,255,0.3)', fontSize: 12, fontWeight: '400' },
  emptyAdsContainer: { alignItems: 'center', justifyContent: 'center', padding: 40, maxWidth: 700 },
  emptyAdsTitle: { color: '#fff', fontSize: 42, fontWeight: 'bold', marginBottom: 20, textAlign: 'center' },
  emptyAdsText: { color: '#ccc', fontSize: 22, marginBottom: 25, textAlign: 'center' },
  emptyAdsBullet: { color: '#ddd', fontSize: 20, marginBottom: 12, lineHeight: 28 },
  emptyAdsButton: { backgroundColor: '#0D6EFD', paddingVertical: 18, paddingHorizontal: 40, borderRadius: 12, borderWidth: 3, borderColor: '#FFD600', marginTop: 30 },
  emptyAdsButtonText: { color: '#fff', fontSize: 22, fontWeight: 'bold' },
  adsStage: { position: 'absolute', top: 0, left: 0, width: '100%', height: '100%' },
  adsMedia: { width: '100%', height: '100%' },
  adsBackdrop: { position: 'absolute', top: 0, left: 0 },
  adsVideoLayer: { position: 'absolute', top: 0, left: 0 },
  adsVideoHidden: { opacity: 0 },
  viewerHeader: { flexDirection: 'row', padding: 20, backgroundColor: '#202020', alignItems: 'center' },
  headerText: { flex: 1 },
  filename: { color: '#fff', fontSize: 24, fontWeight: 'bold' },
  playlistInfo: { color: '#FFD600', fontSize: 16, marginTop: 4, fontWeight: '700' },
  pageInfo: { color: '#ddd', fontSize: 20, marginLeft: 24 },
  cmsQr: { width: 94, height: 94, marginLeft: 18, backgroundColor: '#fff', borderRadius: 4 },
  viewer: { flex: 1, alignItems: 'center', justifyContent: 'center', overflow: 'hidden' },
  pdfImage: { width: '100%', height: '100%' },
  libraryMediaStage: { position: 'absolute', overflow: 'hidden', backgroundColor: '#000' },
  controlPanel: { paddingTop: 8, paddingBottom: 16, backgroundColor: '#202020' },
  focusHint: { color: '#FFD600', fontSize: 16, fontWeight: '800', textAlign: 'center', marginBottom: 8, letterSpacing: 1 },
  controls: { flexDirection: 'row', justifyContent: 'center', gap: 10, flexWrap: 'wrap' },
  control: { minWidth: 126, alignItems: 'center', backgroundColor: '#303030', borderRadius: 8, paddingVertical: 14, paddingHorizontal: 14, borderWidth: 4, borderColor: '#575757' },
  controlFocused: { backgroundColor: '#0D6EFD', borderColor: '#FFD600', shadowColor: '#FFD600', shadowOpacity: 1, shadowRadius: 10, elevation: 12, transform: [{ scale: 1.06 }] },
  controlDisabled: { opacity: 0.35 },
  controlText: { color: '#FFFFFF', fontSize: 18, fontWeight: '700' },
  cleanViewer: { flex: 1, backgroundColor: '#FFFFFF', alignItems: 'center', justifyContent: 'center', overflow: 'hidden' },
  loader: { position: 'absolute' },
});

export default App;
