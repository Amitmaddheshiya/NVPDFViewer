/**
 * NV PDF Viewer - Android TV
 */

import React, { useCallback, useEffect, useRef, useState } from 'react';
import {
  Animated,
  AppState,
  Alert,
  BackHandler,
  DeviceEventEmitter,
  Easing,
  Image,
  Linking,
  NativeModules,
  PermissionsAndroid,
  ScrollView,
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

const { FilePickerModule, PDFRendererModule, CmsServerModule, VisitorDiagnosticsModule } = NativeModules;
const AdsVideoView = requireNativeComponent('AdsVideoView');
const ScreenShareReceiver = requireNativeComponent('ScreenShareReceiver');
const CmsWebPlayback = requireNativeComponent('CmsWebPlayback');
const VisitorCameraPreview = requireNativeComponent('VisitorCameraPreview');
const fileNameFromUri = (uri) => decodeURIComponent(uri.split('/').pop() || 'PDF document');
const STARTUP_STARS = Array.from({ length: 58 }, (_, index) => ({
  left: `${(index * 37 + 11) % 100}%`,
  top: `${(index * 61 + 7) % 100}%`,
  size: index % 11 === 0 ? 3 : index % 4 === 0 ? 2 : 1,
  glow: index % 9 === 0,
}));
const WELCOME_SPARKLES = Array.from({ length: 56 }, (_, index) => {
  const burst = Math.floor(index / 14);
  const ray = index % 14;
  const angle = (Math.PI * 2 * ray) / 14;
  const distance = 60 + ((ray * 23 + burst * 13) % 68);
  const origins = [{ x: 16, y: 42 }, { x: 38, y: 25 }, { x: 63, y: 40 }, { x: 84, y: 27 }];
  return {
    left: `${origins[burst].x}%`, top: `${origins[burst].y}%`,
    dx: Math.cos(angle) * distance, dy: Math.sin(angle) * distance + 24,
    burst, ray,
    glyph: ray % 4 === 0 ? '✦' : '•',
    size: ray % 4 === 0 ? 24 : 13,
    color: ['#73F7E1', '#FFD36A', '#C4A7FF', '#FF82B4', '#FFFFFF'][ray % 5],
  };
});
const DEFAULT_WELCOME_WALL = {
  wallTitle: 'NEXTVIEW · WELCOME WALL',
  wallSubtitle: 'Capture this moment · #NextViewWelcome',
  wallTextColor: '#FFFFFF',
  cornerFrameStyle: 'neon',
  cornerFrameColor: '#73F7E1',
  wallLogoUri: null,
};
const HOME_STARS = Array.from({ length: 68 }, (_, index) => ({
  left: `${(index * 43 + 13) % 100}%`,
  top: `${(index * 67 + 5) % 100}%`,
  size: index % 11 === 0 ? 5 : index % 3 === 0 ? 3 : 2,
  glow: index % 9 === 0,
}));

function HomeStarfield({ width, height }) {
  return (
    <View pointerEvents="none" style={styles.homeBackground}>
      <View style={[styles.homeGlow, { width: width * 0.8, height: height * 0.7, left: width * 0.1, top: height * 0.15 }]} />
      {HOME_STARS.map((star, index) => <HomeTwinklingStar key={`home-star-${index}`} star={star} index={index} />)}
    </View>
  );
}

function HomeTwinklingStar({ star, index }) {
  const pulse = useRef(new Animated.Value(0)).current;
  useEffect(() => {
    const animation = Animated.loop(Animated.sequence([
      Animated.timing(pulse, { toValue: 1, duration: 850 + (index % 5) * 190, useNativeDriver: true }),
      Animated.timing(pulse, { toValue: 0, duration: 950 + (index % 4) * 210, useNativeDriver: true }),
    ]));
    animation.start();
    return () => animation.stop();
  }, [index, pulse]);
  const opacity = pulse.interpolate({ inputRange: [0, 1], outputRange: [star.glow ? 0.62 : 0.28, 1] });
  const scale = pulse.interpolate({ inputRange: [0, 1], outputRange: [0.8, star.glow ? 1.42 : 1.2] });
  return <Animated.View style={[styles.homeStar, { left: star.left, top: star.top, width: star.size, height: star.size, opacity, transform: [{ scale }], backgroundColor: star.glow ? '#B9E6FF' : '#FFFFFF', shadowOpacity: star.glow ? 0.95 : 0.42, shadowRadius: star.glow ? 10 : 4 }]} />;
}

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
                {card.tag === 'VIDEO' ? <View style={[styles.splashPlayButton, { borderColor: card.accent }]}><Text style={[styles.splashPlayGlyph, { color: card.accent }]}>â–¶</Text></View> : null}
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
      <View style={styles.splashFooter}><View style={styles.splashFooterLine} /><Text style={styles.splashFooterText}>PDF  Â·  IMAGE  Â·  VIDEO  Â·  LIVE</Text><View style={styles.splashFooterLine} /></View>
    </View>
  );
}

function ScreenTicker({ ticker, width }) {
  const travel = useRef(new Animated.Value(0)).current;
  const [measuredTextWidth, setMeasuredTextWidth] = useState(0);
  const text = String(ticker?.text || '');
  const size = Math.max(12, Math.min(72, Number(ticker?.fontSize) || 28));
  const estimatedTextWidth = Math.max(40, text.length * size * 0.65);
  const textWidth = measuredTextWidth || estimatedTextWidth;
  const gap = Math.max(32, size * 1.5);
  const cycleWidth = textWidth + gap;
  const copyCount = Math.ceil(width / cycleWidth) + 2;
  useEffect(() => {
    travel.stopAnimation();
    travel.setValue(0);
    if (!ticker?.enabled || !ticker?.text || ticker.animate === false) return undefined;
    const crossingDuration = Math.max(6000, Math.min(60000, Number(ticker.speedMs) || 18000));
    const distancePerCycle = cycleWidth;
    const totalDistance = Math.max(1, width + textWidth);
    const duration = Math.max(1000, crossingDuration * distancePerCycle / totalDistance);
    const loop = Animated.loop(Animated.timing(travel, {
      toValue: 1,
      duration,
      easing: Easing.linear,
      useNativeDriver: true,
      isInteraction: false,
    }));
    loop.start();
    return () => loop.stop();
  }, [ticker?.enabled, ticker?.text, ticker?.speedMs, ticker?.animate, width, textWidth, cycleWidth, travel]);
  if (!ticker?.enabled || !String(ticker?.text || '').trim()) return null;
  const animate = ticker.animate !== false;
  const height = Math.max(40, Math.ceil(size * 1.5));
  const x = travel.interpolate({ inputRange: [0, 1], outputRange: [0, -cycleWidth] });
  const textStyle = { flexShrink: 0, color: ticker.color || '#FFFFFF', fontSize: size, lineHeight: Math.ceil(size * 1.2), fontWeight: ticker.bold ? 'bold' : 'normal' };
  return (
    <View pointerEvents="none" style={[styles.screenTicker, ticker.position === 'top' ? { top: 0 } : { bottom: 0 }, { height, backgroundColor: ticker.background || '#000000CC' }]}>
      {animate ? (
        <Animated.View renderToHardwareTextureAndroid style={{ position: 'absolute', left: 0, top: 0, bottom: 0, width: cycleWidth * copyCount, flexDirection: 'row', alignItems: 'center', transform: [{ translateX: x }] }}>
          {Array.from({ length: copyCount }, (_, index) => (
            <Text key={`ticker-copy-${index}`} onLayout={index === 0 ? (event) => { const nextWidth = event.nativeEvent.layout.width; if (Math.abs(nextWidth - gap - measuredTextWidth) > 1) setMeasuredTextWidth(Math.max(1, nextWidth - gap)); } : undefined} numberOfLines={1} style={[textStyle, { paddingRight: gap }]}>{text}</Text>
          ))}
        </Animated.View>
      ) : (
        <Text numberOfLines={1} style={[textStyle, { width: '100%', flexShrink: 1, textAlign: 'center' }]}>{text}</Text>
      )}
    </View>
  );
}

function DiagnosticRow({ title, value, detail, status = 'idle' }) {
  const color = status === 'ok' ? '#55E0B0' : status === 'bad' ? '#FF8A8A' : status === 'running' ? '#FFD36A' : '#A9B8CC';
  return <View style={styles.diagRow}><View style={styles.diagRowTop}><Text style={styles.diagRowTitle}>{title}</Text><Text style={[styles.diagStatus, { color }]}>{status === 'ok' ? 'READY' : status === 'bad' ? 'CHECK' : status === 'running' ? 'TESTING' : 'NOT TESTED'}</Text></View><Text style={styles.diagValue}>{value}</Text>{detail ? <Text style={styles.diagDetail}>{detail}</Text> : null}</View>;
}

function PermissionSetupRow({ title, description, allowed, result, onAllow, onSettings, disabled }) {
  const state = allowed ? 'Allowed' : result === 'blocked' ? 'Settings required' : result === 'denied' ? 'Not allowed' : 'Not requested';
  return (
    <View style={styles.permissionSetupRow}>
      <View style={styles.permissionSetupCopy}>
        <View style={styles.diagRowTop}><Text style={styles.diagValue}>{title}</Text><Text style={[styles.diagStatus, { color: allowed ? '#55E0B0' : '#FFD36A' }]}>{state.toUpperCase()}</Text></View>
        <Text style={styles.diagDetail}>{description}</Text>
        {!allowed && result === 'denied' ? <Text style={styles.permissionHelp}>Android did not grant this permission. You can try again or allow it in app settings.</Text> : null}
        {!allowed && result === 'blocked' ? <Text style={styles.permissionHelp}>Android has stopped showing the permission prompt. Enable it in app settings, then return here.</Text> : null}
      </View>
      {!allowed ? <View style={styles.diagButtonRow}>
        <TouchableOpacity focusable style={styles.diagButton} onPress={onAllow} disabled={disabled}><Text style={styles.diagButtonText}>{disabled ? 'Please wait…' : result === 'denied' ? 'Try again' : 'Allow'}</Text></TouchableOpacity>
        {result ? <TouchableOpacity focusable style={styles.diagSmallButton} onPress={onSettings} disabled={disabled}><Text style={styles.diagButtonText}>Open Settings</Text></TouchableOpacity> : null}
      </View> : null}
    </View>
  );
}

function VisitorDiagnosticsScreen({ onClose, width, height, autoStart = true }) {
  const [device, setDevice] = useState(null);
  const [cameras, setCameras] = useState([]);
  const [selectedCamera, setSelectedCamera] = useState(null);
  const selectedCameraRef = useRef(null);
  selectedCameraRef.current = selectedCamera;
  const [cameraResult, setCameraResult] = useState(null);
  const [micResult, setMicResult] = useState(null);
  const [voices, setVoices] = useState(null);
  const [busy, setBusy] = useState('');
  const [error, setError] = useState('');
  const [lastChecked, setLastChecked] = useState(null);
  const [permissionResults, setPermissionResults] = useState({ camera: null, microphone: null });
  const settingsOpened = useRef(false);
  const detectionRequested = useRef(false);
  const detectionActiveRef = useRef(false);
  const [detectionActive, setDetectionActive] = useState(false);
  const [detectionStatus, setDetectionStatus] = useState({ state: 'idle', message: 'Face detection is stopped.' });
  const [visitorState, setVisitorState] = useState('unknown');
  const [visitorArrivalAt, setVisitorArrivalAt] = useState(0);
  const [welcomeConfig, setWelcomeConfig] = useState({ message: 'Welcome to NextView, sir.', language: 'en-IN' });
  const [welcomeDraft, setWelcomeDraft] = useState('Welcome to NextView, sir.');
  const [welcomeLanguageDraft, setWelcomeLanguageDraft] = useState('en-IN');
  const welcomeConfigRef = useRef(welcomeConfig);
  welcomeConfigRef.current = welcomeConfig;
  const [welcomeSpeechStatus, setWelcomeSpeechStatus] = useState({ state: 'idle', message: 'Greeting will play when a visitor is detected.' });
  const [welcomeText, setWelcomeText] = useState('');
  const isTv = !!device?.television;
  const call = useCallback(async (method, ...args) => {
    if (!VisitorDiagnosticsModule?.[method]) throw new Error('Diagnostics module is unavailable. Reinstall the updated APK.');
    return VisitorDiagnosticsModule[method](...args);
  }, []);
  const refreshDevice = useCallback(async () => {
    setBusy('refresh'); setError('');
    try {
      const info = await call('getDeviceInfo'); setDevice(info);
      const cameraPermission = await PermissionsAndroid.check(PermissionsAndroid.PERMISSIONS.CAMERA);
      const micPermission = await PermissionsAndroid.check(PermissionsAndroid.PERMISSIONS.RECORD_AUDIO);
      let found = [];
      if (cameraPermission) found = await call('listCameras');
      setCameras(found); setSelectedCamera(found[0] || null);
      if (!cameraPermission) { setCameraResult(null); setCameras([]); setSelectedCamera(null); }
      if (!micPermission) setMicResult(null);
      setLastChecked(new Date());
    } catch (e) { setError(e?.message || 'Could not inspect this device.'); }
    finally { setBusy(''); }
  }, [call]);
  useEffect(() => { refreshDevice(); }, [refreshDevice]);
  useEffect(() => {
    const statusSubscription = DeviceEventEmitter.addListener('visitorDetectionStatus', (event) => {
      setDetectionStatus(event || { state: 'error', message: 'Unknown detection status.' });
      const active = ['starting', 'running', 'reconnecting', 'busy'].includes(event?.state);
      detectionActiveRef.current = active;
      setDetectionActive(active);
      if (event?.state === 'permission_required' || event?.state === 'unavailable' || event?.state === 'error') detectionRequested.current = false;
      if (['permission_required', 'unavailable', 'error', 'reconnecting'].includes(event?.state)) setVisitorState('unknown');
    });
    const presenceSubscription = DeviceEventEmitter.addListener('visitorPresence', (event) => {
      if (event?.state === 'present') {
        setVisitorState('present');
        setVisitorArrivalAt(Number(event.timestampMs) || Date.now());
      } else if (event?.state === 'left' || event?.state === 'unknown') {
        setVisitorState(event.state);
        setWelcomeText('');
        setWelcomeSpeechStatus({ state: 'idle', message: event.state === 'left' ? 'Waiting for the next visitor.' : 'Greeting is waiting for camera detection.' });
      }
    });
    const welcomeConfigSubscription = DeviceEventEmitter.addListener('visitorWelcomeConfigChanged', (config) => {
      if (config?.message && ['hi-IN', 'en-IN'].includes(config.language)) {
        const next = { message: config.message, language: config.language };
        setWelcomeConfig(next); setWelcomeDraft(next.message); setWelcomeLanguageDraft(next.language);
      }
    });
    const speechSubscription = DeviceEventEmitter.addListener('visitorSpeechStatus', (event) => {
      if (event?.utteranceId?.startsWith('visitor-welcome-') && event?.state) setWelcomeSpeechStatus({ state: event.state, message: event.message || '' });
    });
    call('getWelcomeConfig').then((config) => {
      if (config?.message && ['hi-IN', 'en-IN'].includes(config.language)) {
        const next = { message: config.message, language: config.language };
        setWelcomeConfig(next); setWelcomeDraft(next.message); setWelcomeLanguageDraft(next.language);
      }
    }).catch(() => {});
    const subscription = AppState.addEventListener('change', (nextState) => {
      if (nextState === 'active' && settingsOpened.current) {
        settingsOpened.current = false;
        refreshDevice();
      }
      if (nextState !== 'active' && detectionActiveRef.current) {
        detectionActiveRef.current = false;
        setDetectionActive(false);
        setDetectionStatus({ state: 'paused', message: 'Paused while Android is in the background.' });
        VisitorDiagnosticsModule?.stopFaceDetection?.().catch(() => {});
      } else if (nextState === 'active' && detectionRequested.current) {
        call('getDeviceInfo').then((info) => {
          setDevice(info);
          if (!info.cameraPermission) {
            detectionRequested.current = false;
            setDetectionStatus({ state: 'permission_required', message: 'Camera permission is off. Grant it again in Android Settings.' });
            return;
          }
          const camera = selectedCameraRef.current;
          if (camera?.id) call('startFaceDetection', camera.id, { arrivalDebounceMs: 1100, visitorGoneMs: 4500, cooldownMs: 15000 }).catch((e) => setDetectionStatus({ state: 'error', message: e?.message || 'Could not resume face detection.' }));
        }).catch(() => {});
      }
    });
    return () => {
      subscription.remove(); statusSubscription.remove(); presenceSubscription.remove(); welcomeConfigSubscription.remove(); speechSubscription.remove();
      detectionRequested.current = false; detectionActiveRef.current = false;
      VisitorDiagnosticsModule?.stopFaceDetection?.().catch(() => {});
    };
  }, [call, refreshDevice]);
  const requestPermission = async (kind) => {
    const isCamera = kind === 'camera';
    const permission = isCamera ? PermissionsAndroid.PERMISSIONS.CAMERA : PermissionsAndroid.PERMISSIONS.RECORD_AUDIO;
    const title = isCamera ? 'Allow camera access' : 'Allow microphone access';
    const message = isCamera
      ? 'Visitor Assistant uses the camera to check for a person in front of this screen. The compatibility camera test does not save images.'
      : 'Visitor Assistant uses the microphone to test audio input and, when enabled, hear a visitor question. The compatibility test does not save audio.';
    try {
      setBusy(`permission-${kind}`); setError('');
      const result = await PermissionsAndroid.request(permission, {
        title,
        message,
        buttonPositive: 'Allow',
        buttonNegative: 'Deny',
        buttonNeutral: 'Not now',
      });
      const granted = result === PermissionsAndroid.RESULTS.GRANTED;
      setPermissionResults((current) => ({ ...current, [kind]: granted ? null : result === PermissionsAndroid.RESULTS.NEVER_ASK_AGAIN ? 'blocked' : 'denied' }));
      await refreshDevice();
    } catch (e) { setError(e?.message || `Could not request ${kind} permission.`); }
    finally { setBusy(''); }
  };
  const openPermissionSettings = async () => {
    try {
      settingsOpened.current = true;
      await Linking.openSettings();
    } catch (e) {
      settingsOpened.current = false;
      setError(e?.message || 'Android settings could not be opened. Open this app’s permissions from Android Settings.');
    }
  };
  const testCamera = async (camera) => {
    if (!camera) return;
    setBusy('camera'); setCameraResult(null); setError(''); setSelectedCamera(camera);
    try { setCameraResult(await call('testCamera', camera.id)); }
    catch (e) { setCameraResult({ opened: false, message: e?.message || 'Camera access failed.' }); }
    finally { setBusy(''); }
  };
  const startDetection = useCallback(async () => {
    if (!device?.cameraPermission) { setDetectionStatus({ state: 'permission_required', message: 'Allow camera permission above before starting face detection.' }); return; }
    if (!selectedCamera?.id) { setDetectionStatus({ state: 'unavailable', message: 'No Android camera is available. Connect or enable a camera, then refresh checks.' }); return; }
    setBusy('detection'); setVisitorState('unknown');
    try {
      detectionRequested.current = true;
      detectionActiveRef.current = true; setDetectionActive(true);
      setDetectionStatus({ state: 'starting', message: 'Starting native camera and bundled offline face detector…' });
      await call('startFaceDetection', selectedCamera.id, { arrivalDebounceMs: 1100, visitorGoneMs: 4500, cooldownMs: 15000 });
    } catch (e) {
      detectionRequested.current = false; detectionActiveRef.current = false; setDetectionActive(false);
      setDetectionStatus({ state: 'error', message: e?.message || 'Face detection could not start.' });
    } finally { setBusy(''); }
  }, [call, device?.cameraPermission, selectedCamera]);
  const stopDetection = async () => {
    detectionRequested.current = false; detectionActiveRef.current = false; setDetectionActive(false);
    try { await call('stopFaceDetection'); }
    catch (e) { setDetectionStatus({ state: 'error', message: e?.message || 'Face detection could not stop cleanly.' }); }
  };
  useEffect(() => {
    if (autoStart && device?.cameraPermission && selectedCamera?.id && !detectionRequested.current) startDetection();
  }, [autoStart, device?.cameraPermission, selectedCamera?.id, startDetection]);
  useEffect(() => {
    if (!visitorArrivalAt) return;
    const greeting = welcomeConfigRef.current;
    setWelcomeText(greeting.message);
    setWelcomeSpeechStatus({ state: 'starting', message: 'Preparing the configured offline welcome voice…' });
    call('speakOfflineWelcome', greeting.message, greeting.language)
      .then(() => setWelcomeSpeechStatus((current) => current.state === 'speaking' || current.state === 'done' ? current : { state: 'queued', message: 'Welcome message queued.' }))
      .catch((e) => setWelcomeSpeechStatus({ state: 'fallback', message: e?.message || 'Offline voice unavailable. Showing the welcome message on screen.' }));
  }, [call, visitorArrivalAt]);
  const testMic = async () => {
    setBusy('mic'); setMicResult(null); setError('');
    try { setMicResult(await call('testMicrophone')); }
    catch (e) { setMicResult({ captured: false, message: e?.message || 'Microphone test failed.' }); }
    finally { setBusy(''); }
  };
  const checkVoices = async () => {
    setBusy('tts'); setVoices(null); setError('');
    try { setVoices(await call('checkOfflineVoices')); }
    catch (e) { setError(e?.message || 'Could not inspect offline TTS voices.'); setVoices([]); }
    finally { setBusy(''); }
  };
  const speakSample = async (language) => {
    setBusy(`speak-${language}`); setError('');
    try { await call('speakOfflineSample', language); }
    catch (e) { setError(e?.message || 'Offline voice playback failed.'); }
    finally { setBusy(''); }
  };
  const saveWelcomeConfig = async () => {
    const message = welcomeDraft.trim();
    if (!message || message.length > 180) { setError('Welcome message must contain 1 to 180 characters.'); return; }
    if (!['hi-IN', 'en-IN'].includes(welcomeLanguageDraft)) { setError('Select Hindi or English for the welcome voice.'); return; }
    setBusy('welcome-save'); setError('');
    try { await call('saveWelcomeConfig', message, welcomeLanguageDraft); }
    catch (e) { setError(e?.message || 'Could not save the welcome greeting.'); }
    finally { setBusy(''); }
  };
  const cameraStatus = cameraResult?.opened ? 'ok' : cameraResult ? 'bad' : 'idle';
  const micStatus = micResult?.captured && micResult?.rms >= 18 ? 'ok' : micResult ? (micResult.captured ? 'running' : 'bad') : 'idle';
  const offlineHi = (voices || []).some((voice) => voice.language === 'Hindi');
  const offlineEn = (voices || []).some((voice) => voice.language === 'English');
  const wide = width > 850;
  return (
    <View style={styles.diagScreen}>
      <View style={styles.diagHeader}><View style={{ flex: 1 }}><Text style={styles.diagEyebrow}>VISITOR ASSISTANT · DEVICE SETUP</Text><Text style={[styles.diagTitle, { fontSize: Math.max(25, Math.min(38, width * 0.045)) }]}>Visitor Assistant Setup</Text><Text style={styles.diagSubtitle}>Grant permissions, then check camera, microphone and offline voice</Text></View><TouchableOpacity focusable onPress={onClose} style={styles.diagClose}><Text style={styles.diagCloseText}>Back</Text></TouchableOpacity></View>
      <ScrollView contentContainerStyle={[styles.diagBody, { flexDirection: wide ? 'row' : 'column' }]}>
        <View style={[styles.diagColumn, wide && { flex: 1 }]}>
          <View style={styles.diagCard}><Text style={styles.diagSectionTitle}>Device</Text><DiagnosticRow title="Android device" value={device ? `${device.manufacturer} ${device.model}` : 'Reading device…'} detail={device ? `${isTv ? 'Android TV' : 'Android mobile / tablet'} · Android API ${device.androidApi} · ${device.device}` : null} status={device ? 'ok' : 'running'} /><View style={styles.diagButtonRow}><TouchableOpacity focusable style={styles.diagButton} onPress={refreshDevice} disabled={!!busy}><Text style={styles.diagButtonText}>{busy === 'refresh' ? 'Checking…' : 'Refresh checks'}</Text></TouchableOpacity></View>{lastChecked ? <Text style={styles.diagFootnote}>Last checked {lastChecked.toLocaleTimeString()}</Text> : null}</View>
          <View style={styles.diagCard}>
            <Text style={styles.diagSectionTitle}>Permissions</Text>
            <Text style={styles.diagHint}>Camera permission is used to detect a visitor in front of the display. Microphone permission is used to test audio input and, when voice questions are enabled, hear a question. Android shows its own permission prompts; you stay in control.</Text>
            <PermissionSetupRow title="Camera" description="Needed to list and open the built-in or USB camera for compatibility checks and visitor detection." allowed={!!device?.cameraPermission} result={permissionResults.camera} onAllow={() => requestPermission('camera')} onSettings={openPermissionSettings} disabled={!!busy} />
            <PermissionSetupRow title="Microphone" description="Needed for a short live input test and future spoken visitor questions. The compatibility test does not save audio." allowed={!!device?.microphonePermission} result={permissionResults.microphone} onAllow={() => requestPermission('microphone')} onSettings={openPermissionSettings} disabled={!!busy} />
          </View>
          <View style={styles.diagCard}><Text style={styles.diagSectionTitle}>Camera access</Text><Text style={styles.diagHint}>{isTv ? 'Connect the USB camera before checking. Only cameras exposed by Android Camera2 will appear.' : 'The built-in camera should appear here if Android exposes it to apps.'}</Text>{cameras.length ? cameras.map((camera) => <View key={camera.id} style={styles.diagCamera}><View style={{ flex: 1 }}><Text style={styles.diagValue}>{camera.external ? 'USB / external camera' : `${camera.facing} camera`} · ID {camera.id}</Text><Text style={styles.diagDetail}>{camera.previewSizes?.length ? `Android preview sizes: ${camera.previewSizes.map((s) => `${s.width}×${s.height}`).join(', ')}` : 'Android did not report preview sizes.'}</Text></View><TouchableOpacity focusable style={styles.diagSmallButton} onPress={() => testCamera(camera)} disabled={!device?.cameraPermission || !!busy}><Text style={styles.diagButtonText}>{busy === 'camera' && selectedCamera?.id === camera.id ? 'Opening…' : 'Test'}</Text></TouchableOpacity></View>) : <DiagnosticRow title="Android camera list" value={device?.cameraPermission ? 'No camera exposed' : 'Camera permission needed'} detail={device?.cameraPermission ? (isTv ? 'Connect/reconnect the USB camera and refresh. If no camera appears, the TV firmware may not expose it through Android Camera2.' : 'Android does not currently expose a camera to this app. Check device privacy controls and camera availability.') : 'Allow camera access above, then refresh the checks.'} status={device?.cameraPermission ? 'bad' : 'idle'} />}{cameraResult ? <DiagnosticRow title="Open test" value={cameraResult.opened ? 'Camera opened successfully' : 'Camera could not be opened'} detail={cameraResult.message} status={cameraStatus} /> : null}</View>
        </View>
        <View style={[styles.diagColumn, wide && { flex: 1 }]}>
          <View style={styles.diagCard}>
            <Text style={styles.diagSectionTitle}>Native visitor detection</Text>
            <Text style={styles.diagHint}>The bundled face model runs offline. Camera frames stay in Android native code; only visitor-present/visitor-left events cross to the app UI. No face identity or image is stored.</Text>
            <DiagnosticRow title="Detection status" value={detectionStatus.state === 'running' ? 'Watching for a visitor' : detectionStatus.state === 'reconnecting' ? 'Reconnecting camera' : detectionStatus.state === 'paused' ? 'Paused in background' : detectionStatus.state === 'permission_required' ? 'Camera permission required' : detectionStatus.state === 'unavailable' ? 'Camera unavailable' : detectionStatus.state === 'error' ? 'Detection error' : detectionStatus.state === 'starting' ? 'Starting…' : 'Stopped'} detail={detectionStatus.message} status={detectionStatus.state === 'running' ? 'ok' : ['error', 'permission_required', 'unavailable'].includes(detectionStatus.state) ? 'bad' : ['starting', 'reconnecting', 'busy'].includes(detectionStatus.state) ? 'running' : 'idle'} />
            <DiagnosticRow title="Visitor event" value={visitorState === 'present' ? 'Visitor present' : visitorState === 'left' ? 'Visitor left' : 'Waiting for detection'} detail="Arrival debounce: 1.1 s · visitor-left timeout: 4.5 s · next arrival cooldown: 15 s" status={visitorState === 'present' ? 'ok' : 'idle'} />
            <View style={styles.diagButtonRow}><TouchableOpacity focusable style={detectionActive ? styles.diagStopButton : styles.diagButton} onPress={detectionActive ? stopDetection : startDetection} disabled={!!busy || !device?.cameraPermission || (!detectionActive && !selectedCamera)}><Text style={styles.diagButtonText}>{busy === 'detection' ? 'Please wait…' : detectionActive ? 'Stop detection' : 'Start detection test'}</Text></TouchableOpacity><TouchableOpacity focusable style={styles.diagSmallButton} onPress={refreshDevice} disabled={!!busy}><Text style={styles.diagButtonText}>Refresh camera</Text></TouchableOpacity></View>
          </View>
          <View style={styles.diagCard}>
            <Text style={styles.diagSectionTitle}>Welcome greeting</Text>
            <Text style={styles.diagHint}>This exact message is spoken when a new visitor is detected. Pick its language; only an installed offline voice in that language is used.</Text>
            <TextInput value={welcomeDraft} onChangeText={setWelcomeDraft} maxLength={180} multiline numberOfLines={2} placeholder="Welcome to NextView, sir." placeholderTextColor="#8194AE" style={styles.welcomeInput} accessibilityLabel="Visitor welcome message" />
            <Text style={styles.diagFootnote}>{welcomeDraft.length}/180 characters</Text>
            <View style={styles.diagButtonRow}>
              <TouchableOpacity focusable style={[styles.diagSmallButton, welcomeLanguageDraft === 'en-IN' && styles.welcomeLanguageSelected]} onPress={() => setWelcomeLanguageDraft('en-IN')}><Text style={styles.diagButtonText}>English (India)</Text></TouchableOpacity>
              <TouchableOpacity focusable style={[styles.diagSmallButton, welcomeLanguageDraft === 'hi-IN' && styles.welcomeLanguageSelected]} onPress={() => setWelcomeLanguageDraft('hi-IN')}><Text style={styles.diagButtonText}>Hindi (India)</Text></TouchableOpacity>
              <TouchableOpacity focusable style={styles.diagButton} onPress={saveWelcomeConfig} disabled={!!busy}><Text style={styles.diagButtonText}>{busy === 'welcome-save' ? 'Saving…' : 'Save greeting'}</Text></TouchableOpacity>
            </View>
            <DiagnosticRow title="Configured greeting" value={`${welcomeConfig.language === 'hi-IN' ? 'Hindi' : 'English'} · ${welcomeConfig.message}`} detail={welcomeSpeechStatus.message} status={welcomeSpeechStatus.state === 'speaking' || welcomeSpeechStatus.state === 'done' ? 'ok' : welcomeSpeechStatus.state === 'fallback' || welcomeSpeechStatus.state === 'error' ? 'bad' : welcomeSpeechStatus.state === 'starting' || welcomeSpeechStatus.state === 'queued' ? 'running' : 'idle'} />
            {welcomeText ? <Text accessibilityLiveRegion="polite" style={styles.welcomeFallback}>{welcomeText}</Text> : null}
          </View>
          <View style={styles.diagCard}><Text style={styles.diagSectionTitle}>Microphone input</Text><Text style={styles.diagHint}>Press test and speak for about one second. The app checks for live samples and keeps no recording.</Text><DiagnosticRow title="Capture result" value={micResult ? (micResult.captured ? `Audio received · level ${Math.round(micResult.rms)}` : 'No audio samples') : 'Not tested yet'} detail={micResult?.message || (!device?.microphonePermission ? 'Allow microphone access above before running this test.' : 'On TV, check USB mic support and audio routing. On mobile, check microphone permission.')} status={micStatus} /><TouchableOpacity focusable style={styles.diagButton} onPress={testMic} disabled={!device?.microphonePermission || !!busy}><Text style={styles.diagButtonText}>{busy === 'mic' ? 'Listening…' : 'Test microphone'}</Text></TouchableOpacity></View>
          <View style={styles.diagCard}><Text style={styles.diagSectionTitle}>Offline speech voice</Text><Text style={styles.diagHint}>Checks local Android TTS voices only. Network-required voices are excluded.</Text>{voices === null ? <Text style={styles.diagValue}>Not checked</Text> : <><DiagnosticRow title="Hindi offline voice" value={offlineHi ? 'Available on this device' : 'Not installed'} detail={offlineHi ? 'Use the sample button to verify audible output.' : 'Install Hindi voice data in Android TTS settings, if this device supports it.'} status={offlineHi ? 'ok' : 'bad'} /><DiagnosticRow title="English offline voice" value={offlineEn ? 'Available on this device' : 'Not installed'} detail={offlineEn ? 'Use the sample button to verify audible output.' : 'Install English voice data in Android TTS settings, if available.'} status={offlineEn ? 'ok' : 'bad'} />{voices.filter((voice) => voice.language !== 'Hindi' && voice.language !== 'English').map((voice) => <Text key={voice.name} style={styles.diagDetail}>{voice.language} ({voice.locale}) · local</Text>)}</>}
            <View style={styles.diagButtonRow}><TouchableOpacity focusable style={styles.diagButton} onPress={checkVoices} disabled={!!busy}><Text style={styles.diagButtonText}>{busy === 'tts' ? 'Checking…' : 'Check offline voices'}</Text></TouchableOpacity>{voices?.length ? <><TouchableOpacity focusable style={styles.diagSmallButton} onPress={() => speakSample('hi')} disabled={!offlineHi || !!busy}><Text style={styles.diagButtonText}>Speak Hindi</Text></TouchableOpacity><TouchableOpacity focusable style={styles.diagSmallButton} onPress={() => speakSample('en')} disabled={!offlineEn || !!busy}><Text style={styles.diagButtonText}>Speak English</Text></TouchableOpacity></> : null}</View></View>
          <View style={styles.diagNotice}><Text style={styles.diagNoticeTitle}>What this check proves</Text><Text style={styles.diagHint}>It confirms Android can list and open a camera, reports preview resolutions advertised by the driver, captures microphone samples, and finds a local TTS voice. It does not render a live preview yet. Unplug/replug recovery and real room audio still need checking on each target TV and phone.</Text></View>
        </View>
      </ScrollView>{error ? <Text style={styles.diagError}>{error}</Text> : null}
    </View>
  );
}

function VisitorWelcomeScreen() {
  const [message, setMessage] = useState('Welcome to NextView, sir.');
  const messageRef = useRef('Welcome to NextView, sir.');
  const languageRef = useRef('en-IN');
  const cameraFacingRef = useRef('back');
  const [wallConfig, setWallConfig] = useState(DEFAULT_WELCOME_WALL);
  const [showWelcome, setShowWelcome] = useState(false);
  const [error, setError] = useState('');
  const welcomeOpacity = useRef(new Animated.Value(0)).current;
  const welcomeScale = useRef(new Animated.Value(0.9)).current;
  const sparkleMotion = useRef(WELCOME_SPARKLES.map(() => new Animated.Value(0))).current;
  const sparkleOpacity = useRef(WELCOME_SPARKLES.map(() => new Animated.Value(0))).current;
  useEffect(() => {
    if (!showWelcome) {
      welcomeOpacity.setValue(0);
      return undefined;
    }
    welcomeOpacity.setValue(0);
    welcomeScale.setValue(0.9);
    const entrance = Animated.parallel([
      Animated.timing(welcomeOpacity, { toValue: 1, duration: 420, useNativeDriver: true }),
      Animated.spring(welcomeScale, { toValue: 1, friction: 6, tension: 75, useNativeDriver: true }),
    ]);
    entrance.start();
    sparkleMotion.forEach((motion) => motion.setValue(0));
    sparkleOpacity.forEach((opacity) => opacity.setValue(0));
    const sparkleAnimations = sparkleMotion.map((motion, index) => Animated.loop(Animated.sequence([
      Animated.delay(WELCOME_SPARKLES[index].burst * 420 + WELCOME_SPARKLES[index].ray * 14),
      Animated.parallel([
        Animated.timing(motion, { toValue: 1, duration: 760, useNativeDriver: true }),
        Animated.sequence([
          Animated.timing(sparkleOpacity[index], { toValue: 1, duration: 55, useNativeDriver: true }),
          Animated.delay(90),
          Animated.timing(sparkleOpacity[index], { toValue: 0, duration: 610, useNativeDriver: true }),
        ]),
      ]),
      Animated.delay(620),
      Animated.parallel([
        Animated.timing(motion, { toValue: 0, duration: 1, useNativeDriver: true }),
        Animated.timing(sparkleOpacity[index], { toValue: 0, duration: 1, useNativeDriver: true }),
      ]),
    ])));
    sparkleAnimations.forEach((animation) => animation.start());
    return () => {
      entrance.stop();
      sparkleAnimations.forEach((animation) => animation.stop());
    };
  }, [showWelcome, sparkleMotion, sparkleOpacity, welcomeOpacity, welcomeScale]);
  useEffect(() => {
    let cancelled = false;
    let welcomeTimer = null;
    const presence = DeviceEventEmitter.addListener('visitorPresence', (event) => {
      const arrived = event?.state === 'present';
      if (welcomeTimer) clearTimeout(welcomeTimer);
      if (arrived) {
        setShowWelcome(true);
        welcomeTimer = setTimeout(() => setShowWelcome(false), 6500);
        VisitorDiagnosticsModule?.speakOfflineWelcome?.(messageRef.current, languageRef.current).catch(() => {});
      } else setShowWelcome(false);
    });
    const status = DeviceEventEmitter.addListener('visitorDetectionStatus', (event) => {
      if (['error', 'unavailable', 'permission_required'].includes(event?.state)) setError(event.message || 'Camera unavailable');
      else if (event?.state === 'running' || event?.state === 'starting') setError('');
    });
    const config = DeviceEventEmitter.addListener('visitorWelcomeConfigChanged', (value) => {
      if (value?.message) { messageRef.current = value.message; setMessage(value.message); }
      if (value?.language) languageRef.current = value.language;
      if (value?.cameraFacing === 'front' || value?.cameraFacing === 'back') cameraFacingRef.current = value.cameraFacing;
      setWallConfig((current) => ({ ...current, ...Object.fromEntries(Object.keys(DEFAULT_WELCOME_WALL).filter((key) => typeof value?.[key] === 'string').map((key) => [key, value[key]])) }));
    });
    const begin = async () => {
      try {
        const saved = await VisitorDiagnosticsModule.getWelcomeConfig();
        if (saved?.message && !cancelled) { messageRef.current = saved.message; setMessage(saved.message); }
        if (saved?.language) languageRef.current = saved.language;
        if (saved?.cameraFacing === 'front' || saved?.cameraFacing === 'back') cameraFacingRef.current = saved.cameraFacing;
        if (!cancelled) setWallConfig({ ...DEFAULT_WELCOME_WALL, ...Object.fromEntries(Object.keys(DEFAULT_WELCOME_WALL).filter((key) => typeof saved?.[key] === 'string').map((key) => [key, saved[key]])) });
        let allowed = await PermissionsAndroid.check(PermissionsAndroid.PERMISSIONS.CAMERA);
        if (!allowed) {
          const result = await PermissionsAndroid.request(PermissionsAndroid.PERMISSIONS.CAMERA, {
            title: 'Allow camera access',
            message: 'The camera detects visitors and displays the welcome message.',
            buttonPositive: 'Allow', buttonNegative: 'Deny', buttonNeutral: 'Not now',
          });
          allowed = result === PermissionsAndroid.RESULTS.GRANTED;
        }
        if (!allowed) { if (!cancelled) setError('Camera permission is required. Allow Camera in Android app permissions.'); return; }
        const cameras = await VisitorDiagnosticsModule.listCameras();
        const camera = cameras?.find((item) => item.facing === cameraFacingRef.current)
          || cameras?.find((item) => item.external);
        if (!camera?.id) throw new Error(`The saved ${cameraFacingRef.current} camera is unavailable. Connect a compatible camera or save the other camera choice in CMS.`);
        if (!cancelled) await VisitorDiagnosticsModule.startFaceDetection(camera.id, { arrivalDebounceMs: 700, visitorGoneMs: 1600, cooldownMs: 0 });
      } catch (e) { if (!cancelled) setError(e?.message || 'Could not start visitor camera.'); }
    };
    begin();
    return () => {
      cancelled = true; presence.remove(); status.remove(); config.remove();
      if (welcomeTimer) clearTimeout(welcomeTimer);
      VisitorDiagnosticsModule?.stopFaceDetection?.().catch(() => {});
    };
  }, []);
  const cornerColor = wallConfig.cornerFrameColor;
  const cornerTreatment = wallConfig.cornerFrameStyle === 'dashed'
    ? { borderStyle: 'dashed' }
    : wallConfig.cornerFrameStyle === 'neon'
      ? { shadowColor: cornerColor, shadowOpacity: 0.85, shadowRadius: 12, elevation: 8 }
      : {};
  return <View style={styles.visitorStage}>
    <VisitorCameraPreview style={StyleSheet.absoluteFill} />
    <View pointerEvents="none" style={styles.visitorBrandRow}>
      {wallConfig.wallLogoUri ? <View style={[styles.visitorLogoCircle, { borderColor: cornerColor }]}><Image source={{ uri: wallConfig.wallLogoUri }} resizeMode="contain" style={styles.visitorLogoImage} /></View> : null}
      <Text numberOfLines={1} style={[styles.visitorBrandText, { color: wallConfig.wallTextColor }]}>{wallConfig.wallTitle}</Text>
    </View>
    {wallConfig.cornerFrameStyle === 'full' ? <View pointerEvents="none" style={[styles.visitorFullFrame, { borderColor: cornerColor }]} /> : <>
      <View pointerEvents="none" style={[styles.visitorCornerTopLeft, cornerTreatment, { borderColor: cornerColor }]} />
      <View pointerEvents="none" style={[styles.visitorCornerTopRight, cornerTreatment, { borderColor: cornerColor }]} />
      <View pointerEvents="none" style={[styles.visitorCornerBottomLeft, cornerTreatment, { borderColor: cornerColor }]} />
      <View pointerEvents="none" style={[styles.visitorCornerBottomRight, cornerTreatment, { borderColor: cornerColor }]} />
      {wallConfig.cornerFrameStyle === 'double' ? <>
        <View pointerEvents="none" style={[styles.visitorCornerInnerTopLeft, { borderColor: cornerColor }]} />
        <View pointerEvents="none" style={[styles.visitorCornerInnerTopRight, { borderColor: cornerColor }]} />
        <View pointerEvents="none" style={[styles.visitorCornerInnerBottomLeft, { borderColor: cornerColor }]} />
        <View pointerEvents="none" style={[styles.visitorCornerInnerBottomRight, { borderColor: cornerColor }]} />
      </> : null}
    </>}
    {showWelcome ? <>
      {WELCOME_SPARKLES.map((sparkle, index) => <Animated.Text key={`welcome-sparkle-${index}`} pointerEvents="none" style={[styles.visitorSparkle, { left: sparkle.left, top: sparkle.top, color: sparkle.color, fontSize: sparkle.size, opacity: sparkleOpacity[index], transform: [{ translateX: sparkleMotion[index].interpolate({ inputRange: [0, 1], outputRange: [0, sparkle.dx] }) }, { translateY: sparkleMotion[index].interpolate({ inputRange: [0, 1], outputRange: [0, sparkle.dy] }) }, { scale: sparkleMotion[index].interpolate({ inputRange: [0, 1], outputRange: [0.15, 1.35] }) }] }]}>{sparkle.glyph}</Animated.Text>)}
      <Animated.View pointerEvents="none" style={[styles.visitorWelcomePanel, { opacity: welcomeOpacity, transform: [{ scale: welcomeScale }] }]}>
        <Text style={[styles.visitorWelcomeEyebrow, { color: cornerColor }]}>✦  YOU’RE IN THE MOMENT  ✦</Text>
        <Text adjustsFontSizeToFit numberOfLines={3} style={[styles.visitorWelcomeText, { color: wallConfig.wallTextColor }]}>{message}</Text>
        <Text style={[styles.visitorWelcomeHashtag, { color: wallConfig.wallTextColor }]}>{wallConfig.wallSubtitle}</Text>
      </Animated.View>
    </> : null}
    {error ? <View pointerEvents="none" style={styles.visitorErrorPanel}><Text style={styles.visitorErrorText}>{error}</Text></View> : null}
  </View>;
}

function rotateSectionFrame(section, rotation) {
  const angle = ((Number(rotation) || 0) % 360 + 360) % 360;
  const x = Number(section.x) || 0;
  const y = Number(section.y) || 0;
  const width = Number(section.width) || 100;
  const height = Number(section.height) || 100;
  if (angle === 90) return { x: 100 - y - height, y: x, width: height, height: width };
  if (angle === 180) return { x: 100 - x - width, y: 100 - y - height, width, height };
  if (angle === 270) return { x: y, y: 100 - x - width, width: height, height: width };
  return { x, y, width, height };
}

function App() {
  const { width: screenWidth, height: screenHeight } = useWindowDimensions();
  useEffect(() => {
    PermissionsAndroid.request(PermissionsAndroid.PERMISSIONS.CAMERA, {
      title: 'Allow camera access',
      message: 'Camera access is used for the TV visitor welcome feature.',
      buttonPositive: 'Allow', buttonNegative: 'Deny', buttonNeutral: 'Not now',
    }).catch(() => {});
  }, []);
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
  const [displayDeviceId, setDisplayDeviceId] = useState('');
  const [appPassword, setAppPassword] = useState('');
  const [appAuthenticated, setAppAuthenticated] = useState(false);
  const [loginError, setLoginError] = useState('');
  const [loginButtonFocused, setLoginButtonFocused] = useState(false);
  const [homeFocused, setHomeFocused] = useState('ads');
  const [showVisitorDiagnostics, setShowVisitorDiagnostics] = useState(false);
  const [visitorRunKey, setVisitorRunKey] = useState(0);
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
  const [publishedScreen, setPublishedScreen] = useState(null);
  const [sectionMediaIndexes, setSectionMediaIndexes] = useState({});
  const [sectionVideoCycles, setSectionVideoCycles] = useState({});
  const sectionVideoViewsRef = useRef(new Map());
  // Incremented for every item transition, including a one-item playlist
  // wrapping from its end back to itself. Native VideoView otherwise ignores
  // an identical source URI and would stop after the first playback.
  const [adsCycle, setAdsCycle] = useState(0);
  // Keep the previous still visible until Android's VideoView has decoded the
  // first frame of the next video. This prevents the usual black flash between
  // an image/PDF and a video.
  const [adsVideoReady, setAdsVideoReady] = useState(false);
  useEffect(() => {
      if (!publishedScreen || showVisitorDiagnostics) return undefined;
    const timers = [];
    for (const section of publishedScreen.sections || []) {
      const items = Array.isArray(section.items) && section.items.length
        ? section.items
        : ['image', 'video'].includes(section.type) && section.url
          ? [{ type: section.type, url: section.url }]
          : [];
      if (items.length < 2) continue;
      const index = ((Number(sectionMediaIndexes[section.id]) || 0) % items.length + items.length) % items.length;
      if (items[index]?.type === 'video') continue;
      const seconds = Math.max(1, Math.min(3600, Number(section.durationSeconds) || 10));
      timers.push(setTimeout(() => {
        setSectionMediaIndexes((current) => ({ ...current, [section.id]: (index + 1) % items.length }));
      }, seconds * 1000));
    }
    return () => timers.forEach(clearTimeout);
  }, [publishedScreen, sectionMediaIndexes, showVisitorDiagnostics]);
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
  const savePlaybackIntent = useCallback((intent) => {
    lastPlaybackIntentRef.current = intent;
    CmsServerModule?.saveLastPlaybackIntent?.(JSON.stringify(intent));
  }, []);
  const markHomePlayback = useCallback(() => {
    savePlaybackIntent({ type: 'home' });
    CmsServerModule?.clearSavedWebPlayback?.();
  }, [savePlaybackIntent]);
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

  const closeViewer = useCallback(() => {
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
  }, [markHomePlayback]);

  const stopAds = useCallback(async (manual = true) => {
    if (manual) { setAdsAutoSuppressed(true); markHomePlayback(); }
    setAdsActive(false);
    setAdsImage(null);
    setAdsVideoReady(false);
    setAdsPdfPage(0);
    setAdsPdfPageCount(0);
    await PDFRendererModule?.closeDocument?.().catch(() => {});
  }, [markHomePlayback]);

  useEffect(() => {
    const backHandler = BackHandler.addEventListener('hardwareBackPress', () => {
      if (showVisitorDiagnostics) {
        setShowVisitorDiagnostics(false);
        return true;
      }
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
    }, [adsActive, cleanMode, pdfUri, showVisitorDiagnostics, webPlayback, closeViewer, markHomePlayback, stopAds]);

  // Every library item points to app-private storage, so it survives source
  // picker permissions, app restarts, and TV reboots.
  useEffect(() => {
    let active = true;
    const loadSavedPlaylist = Promise.resolve([]);
    const loadSettings = CmsServerModule?.getViewerSettings
      ? CmsServerModule.getViewerSettings()
      : Promise.resolve({ timerEnabled: false, timerSeconds: 5, rotation: 0, adsRotation: 0 });
    const loadWebPlayback = CmsServerModule?.getSavedWebPlayback
      ? CmsServerModule.getSavedWebPlayback()
      : Promise.resolve(null);
    const loadPlaybackIntent = CmsServerModule?.getLastPlaybackIntent
      ? CmsServerModule.getLastPlaybackIntent()
      : Promise.resolve(null);
    const loadPublishedScreen = CmsServerModule?.getPublishedScreen
      ? CmsServerModule.getPublishedScreen()
      : Promise.resolve(null);
    Promise.all([loadSavedPlaylist, loadSettings, loadWebPlayback, loadPlaybackIntent, loadPublishedScreen])
      .then(async ([items, settings, savedWebPlayback, rawIntent, rawScreen]) => {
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
        let screen = null;
        try { screen = rawScreen ? JSON.parse(rawScreen) : null; } catch (_) { screen = null; }
        if (screen?.version === 1 && Array.isArray(screen.sections) && screen.sections.length > 0) {
          setPublishedScreen(screen);
          setSectionMediaIndexes(screen.sectionMediaIndexes || {});
          setAdsAutoSuppressed(true);
        }
        if (!intent && savedWebPlayback && ['web', 'youtube'].includes(savedWebPlayback.kind) && savedWebPlayback.url) {
          intent = { type: 'web', ...savedWebPlayback };
        }
        if (intent?.type === 'pdf') {
          intent = { type: 'home' };
          savePlaybackIntent(intent);
        }
        if (intent && ['web', 'ads', 'home'].includes(intent.type)) {
          lastPlaybackIntentRef.current = intent;
        } else intent = null;
        if (intent?.type === 'web' && ['web', 'youtube'].includes(intent.kind) && intent.url) {
          const webRotation = ((Number(intent.rotation ?? savedWebPlayback?.rotation) || 0) % 360 + 360) % 360;
          setWebPlayback({ kind: intent.kind, url: intent.url, videoId: intent.videoId || '', rotation: webRotation });
          setAdsAutoSuppressed(true);
        } else if (intent?.type === 'ads') {
          restoreAdsStateRef.current = intent;
          if (Number.isFinite(Number(intent.rotation))) setAdsRotation(((Number(intent.rotation) % 360) + 360) % 360);
        } else if (intent?.type === 'home') {
          setAdsAutoSuppressed(true);
        }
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
  }, [savePlaybackIntent]);

  useEffect(() => {
    if (libraryReady) CmsServerModule?.savePlaylist?.(playlist);
  }, [libraryReady, playlist]);

  useEffect(() => {
    if (settingsReady) CmsServerModule?.saveViewerSettings?.(timerEnabled, timerSeconds, rotation, adsRotation);
  }, [settingsReady, timerEnabled, timerSeconds, rotation, adsRotation]);

  useEffect(() => {
    CmsServerModule?.getCmsQrCode?.().then((result) => setCmsQr(result)).catch(() => {});
    CmsServerModule?.getDisplayDeviceId?.().then((result) => setDisplayDeviceId(result)).catch(() => {});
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
  }, [adsActive, adsAutoSuppressed, appAuthenticated, playbackIntentReady, stopAds]);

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
  }, [adsActive, adsAutoSuppressed, appAuthenticated, playbackIntentReady, stopAds]);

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

  const rotateAds = useCallback(() => {
    const nextRotation = (adsRotation + 90) % 360;
    setAdsRotation(nextRotation);
    const currentAd = adsPlaylist[adsIndex];
    if (adsActive && currentAd) savePlaybackIntent({ type: 'ads', index: adsIndex, name: currentAd.name || '', uri: currentAd.uri || '', page: adsPdfPage, rotation: nextRotation });
  }, [adsRotation, adsPlaylist, adsIndex, adsActive, adsPdfPage, savePlaybackIntent]);

  const rotateWebPlayback = useCallback(() => {
    if (!webPlayback) return;
    const currentRotation = Number.isFinite(Number(webPlayback.rotation)) ? Number(webPlayback.rotation) : 0;
    const nextRotation = (currentRotation + 90) % 360;
    const updated = { ...webPlayback, rotation: nextRotation };
    setWebPlayback(updated);
    CmsServerModule?.saveWebPlayback?.(updated.kind, updated.url, updated.videoId || '', nextRotation);
    savePlaybackIntent({ type: 'web', ...updated });
  }, [webPlayback, savePlaybackIntent]);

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
      if (type === 'screenStop') {
        setShowVisitorDiagnostics(false);
        setPublishedScreen(null);
        await CmsServerModule?.clearPublishedScreen?.();
        setAdsAutoSuppressed(false);
        savePlaybackIntent({ type: 'home' });
      } else if (type === 'screenClearAndAds') {
        setShowVisitorDiagnostics(false);
        setPublishedScreen(null);
        await CmsServerModule?.clearPublishedScreen?.();
        setWebPlayback(null);
        CmsServerModule?.clearSavedWebPlayback?.();
        await stopAds(false);
        setAdsAutoSuppressed(false);
        savePlaybackIntent({ type: 'home' });
        await scanUsbAds();
      } else if (type === 'publishScreen') {
        setShowVisitorDiagnostics(false);
        const config = data.config;
        if (!config || config.version !== 1 || !Array.isArray(config.sections) || config.sections.length < 1 || config.sections.length > 4) throw new Error('Screen layout must have 1 to 4 sections.');
        if (![0, 90, 180, 270].includes(Number(config.screenRotation) || 0)) throw new Error('Screen rotation must be 0°, 90°, 180°, or 270°.');
        config.sections.forEach((section) => {
          if (!section || !['web', 'youtube', 'image', 'video', 'media', 'share', 'empty'].includes(section.type)) throw new Error('A section has an unsupported content type.');
          ['x', 'y', 'width', 'height'].forEach((key) => { if (!Number.isFinite(Number(section[key])) || Number(section[key]) < 0 || Number(section[key]) > 100) throw new Error('Section positions and sizes must be between 0 and 100 percent.'); });
          if (Number(section.width) < 1 || Number(section.height) < 1) throw new Error('Every section must be at least 1% wide and high.');
          if (['web', 'youtube'].includes(section.type) && !/^https?:\/\//i.test(section.url || '')) throw new Error('Web and YouTube sections need a valid HTTP or HTTPS URL.');
          if (section.type === 'media' && (!Array.isArray(section.items) || !section.items.length || section.items.length > 100 || section.items.some((item) => !item || !['image', 'video'].includes(item.type) || !/^file:\/\/\/storage\/emulated\/0\//i.test(item.url || '')))) throw new Error('Upload one to 100 image or video files for each media section.');
        });
        const nextScreen = { ...config, revision: String(config.revision || Date.now()) };
        if (!CmsServerModule?.savePublishedScreen) throw new Error('TV screen storage is unavailable in this app version.');
        await CmsServerModule.savePublishedScreen(JSON.stringify(nextScreen));
        setPublishedScreen(nextScreen);
        setSectionMediaIndexes({});
        setSectionVideoCycles({});
        setWebPlayback(null);
        await stopAds(false);
        await PDFRendererModule?.closeDocument?.().catch(() => {});
        setPdfUri(null); setPageImage(null); setCleanMode(false);
        savePlaybackIntent({ type: 'home' });
      } else if (type === 'screenRotate') {
        if (!publishedScreen) throw new Error('Publish a screen layout before rotating its sections.');
        const requestedRotation = Number(data.rotation);
        if (![0, 90, 180, 270].includes(requestedRotation)) throw new Error('Rotation must be 0°, 90°, 180°, or 270°.');
        const nextRotation = requestedRotation;
        const nextScreen = { ...publishedScreen, screenRotation: nextRotation };
        if (!CmsServerModule?.savePublishedScreen) throw new Error('TV screen storage is unavailable in this app version.');
        await CmsServerModule.savePublishedScreen(JSON.stringify(nextScreen));
        setPublishedScreen(nextScreen);
      } else if (type === 'screenSectionPrevious' || type === 'screenSectionNext') {
        const sectionId = String(data.sectionId || '');
        const section = publishedScreen?.sections?.find((item) => item.id === sectionId);
        const items = Array.isArray(section?.items) && section.items.length
          ? section.items
          : ['image', 'video'].includes(section?.type) && section?.url
            ? [{ type: section.type, url: section.url }]
            : [];
        if (!items.length) throw new Error('This section has no image or video playlist.');
        const currentIndex = ((Number(sectionMediaIndexes[sectionId]) || 0) % items.length + items.length) % items.length;
        const direction = type === 'screenSectionNext' ? 1 : -1;
        const nextIndex = (currentIndex + direction + items.length) % items.length;
        const nextIndexes = { ...sectionMediaIndexes, [sectionId]: nextIndex };
        if (!CmsServerModule?.savePublishedScreen) throw new Error('TV screen storage is unavailable in this app version.');
        await CmsServerModule.savePublishedScreen(JSON.stringify({ ...publishedScreen, sectionMediaIndexes: nextIndexes }));
        setPublishedScreen((current) => current ? { ...current, sectionMediaIndexes: nextIndexes } : current);
        setSectionMediaIndexes(nextIndexes);
        if (items.length === 1 && items[0]?.type === 'video') {
          setSectionVideoCycles((current) => ({ ...current, [sectionId]: (current[sectionId] || 0) + 1 }));
        }
      } else if (type === 'screenSectionDuration') {
        const sectionId = String(data.sectionId || '');
        const durationSeconds = Math.max(1, Math.min(3600, Math.floor(Number(data.seconds)) || 10));
        if (!publishedScreen?.sections?.some((item) => item.id === sectionId)) throw new Error('That published section was not found. Publish the layout again.');
        const nextScreen = { ...publishedScreen, sections: publishedScreen.sections.map((item) => item.id === sectionId ? { ...item, durationSeconds } : item) };
        if (!CmsServerModule?.savePublishedScreen) throw new Error('TV screen storage is unavailable in this app version.');
        await CmsServerModule.savePublishedScreen(JSON.stringify(nextScreen));
        setPublishedScreen(nextScreen);
      } else if (type === 'screenSectionSeek') {
        const sectionId = String(data.sectionId || '');
        const section = publishedScreen?.sections?.find((item) => item.id === sectionId);
        const items = Array.isArray(section?.items) && section.items.length
          ? section.items
          : ['image', 'video'].includes(section?.type) && section?.url ? [{ type: section.type, url: section.url }] : [];
        const index = ((Number(sectionMediaIndexes[sectionId]) || 0) % Math.max(items.length, 1) + Math.max(items.length, 1)) % Math.max(items.length, 1);
        if (items[index]?.type !== 'video') throw new Error('Seek is available only while this section is playing a video.');
        const videoView = sectionVideoViewsRef.current.get(sectionId);
        const reactTag = videoView ? findNodeHandle(videoView) : null;
        if (!reactTag) throw new Error('Section video player is not ready yet.');
        const seekMs = Math.max(1000, Math.min(60000, Math.floor(Number(data.seconds) || 10) * 1000));
        const commands = UIManager.getViewManagerConfig('AdsVideoView').Commands;
        UIManager.dispatchViewManagerCommand(reactTag, data.direction === 'backward' ? commands.seekBackward : commands.seekForward, [seekMs]);
      } else if (type === 'screenShareStart') {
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
        setShowVisitorDiagnostics(false);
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
      } else if (type === 'uploadAds' && data.uri) {
        setShowVisitorDiagnostics(false);
        // Rescan after every CMS upload. The scanner maintains the intended
        // source priority: pendrive Ads, public TV Ads, then CMS-saved Ads.
        setWebPlayback(null); CmsServerModule?.clearSavedWebPlayback?.();
        await scanUsbAds();
      } else if (type === 'close') {
        setShowVisitorDiagnostics(false);
        closeViewer();
      } else if (type === 'faceWelcomeConfig') {
        if (!VisitorDiagnosticsModule?.saveWelcomeConfig) throw new Error('Welcome greeting configuration is unavailable in this app version.');
        await VisitorDiagnosticsModule.saveWelcomeConfig(
          String(data.message || ''), String(data.language || ''), String(data.cameraFacing || 'back'),
          String(data.wallTitle || DEFAULT_WELCOME_WALL.wallTitle), String(data.wallSubtitle || DEFAULT_WELCOME_WALL.wallSubtitle),
          String(data.wallTextColor || DEFAULT_WELCOME_WALL.wallTextColor), String(data.cornerFrameStyle || DEFAULT_WELCOME_WALL.cornerFrameStyle),
          String(data.cornerFrameColor || DEFAULT_WELCOME_WALL.cornerFrameColor), String(data.logoBase64 || '')
        );
      } else if (type === 'faceDetectionStart') {
        setVisitorRunKey((current) => current + 1);
        setPublishedScreen(null);
        await CmsServerModule?.clearPublishedScreen?.();
        setWebPlayback(null);
        CmsServerModule?.clearSavedWebPlayback?.();
        if (adsActive) await stopAds(true);
        else { setAdsAutoSuppressed(true); markHomePlayback(); }
        closeViewer();
        setShowVisitorDiagnostics(true);
      } else if (type === 'adsMode') {
        setShowVisitorDiagnostics(false);
      } else if (type === 'adsScan') {
        setShowVisitorDiagnostics(false);
        setWebPlayback(null); CmsServerModule?.clearSavedWebPlayback?.();
        await scanUsbAds();
      } else if (type === 'adsStart') {
        setShowVisitorDiagnostics(false);
        setWebPlayback(null); CmsServerModule?.clearSavedWebPlayback?.();
        await scanUsbAds();
      } else if (type === 'adsStop') {
        setShowVisitorDiagnostics(false);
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
        CmsServerModule?.reloadApp?.();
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
      screenLayoutActive: Boolean(publishedScreen),
      visitorAssistantMode: showVisitorDiagnostics,
    });
  }, [adsActive, adsIndex, adsPdfPage, adsPdfPageCount, adsPlaylist, adsRotation, adsSeconds, cleanMode, documentIndex, loading, page, pageCount, pdfUri, playlist, publishedScreen, rotation, showVisitorDiagnostics, timerEnabled, timerSeconds, webPlayback]);

  // One timeout per displayed page gives every page its configured duration.
  useEffect(() => {
    const currentItem = playlist[documentIndex];
    if (showVisitorDiagnostics || !timerEnabled || !pdfUri || currentItem?.type === 'video' || loading) return undefined;
    const timer = setTimeout(() => {
      nextSlideRef.current?.();
    }, timerSeconds * 1000);
    return () => clearTimeout(timer);
  }, [showVisitorDiagnostics, timerEnabled, timerSeconds, pdfUri, cleanMode, loading, page, documentIndex, pageCount, playlist]);

  // Images and each PDF page use the ad duration; native videos advance only
  // after their completion callback, so they are never cut off mid-playback.
  useEffect(() => {
    const item = adsPlaylist[adsIndex];
    if (showVisitorDiagnostics || !adsActive || !item || item.type === 'video' || loading) return undefined;
    const timeout = setTimeout(() => adsNextRef.current?.(), adsSeconds * 1000);
    return () => clearTimeout(timeout);
  }, [showVisitorDiagnostics, adsActive, adsCycle, adsImage, adsIndex, adsPdfPage, adsPlaylist, adsSeconds, loading]);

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
    if (!appAuthenticated || pdfUri || adsActive || showVisitorDiagnostics) return undefined;
    const subscription = DeviceEventEmitter.addListener('onHWKeyEvent', (event) => {
      if (Number(event?.eventKeyAction) !== 0 || !['left', 'right', 'up', 'down'].includes(event?.eventType)) return;
      setHomeFocused((current) => ['left', 'up'].includes(event.eventType) ? 'ads' : 'visitor-check');
    });
    return () => subscription.remove();
  }, [adsActive, appAuthenticated, pdfUri, showVisitorDiagnostics]);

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
  }, [adsActive, adsIndex, adsPdfPage, adsPlaylist, adsRotation, rotateAds]);

  useEffect(() => {
    if (!webPlayback) return undefined;
    const subscription = DeviceEventEmitter.addListener('onHWKeyEvent', (event) => {
      if (Number(event?.eventKeyAction) === 0 && event?.eventType === 'down') rotateWebPlayback();
    });
    return () => subscription.remove();
  }, [webPlayback, rotateWebPlayback]);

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
            onChangeText={(value) => { setAppPassword(value.toUpperCase().replace(/[^A-Z0-9]/g, '')); setLoginError(''); }}
            keyboardType="default"
            autoCapitalize="characters"
            autoCorrect={false}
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

  if (showVisitorDiagnostics) {
    return <VisitorWelcomeScreen key={visitorRunKey} />;
  }

  if (publishedScreen) {
    const ticker = publishedScreen.ticker || {};
    const tickerSize = Math.max(12, Math.min(72, Number(ticker.fontSize) || 28));
    const tickerVisible = Boolean(ticker.enabled && String(ticker.text || '').trim());
    const tickerHeight = tickerVisible ? Math.max(40, Math.ceil(tickerSize * 1.5)) : 0;
    const contentHeight = Math.max(0, screenHeight - tickerHeight);
    return (
      <View style={styles.publishedStage}>
        {publishedScreen.sections.map((section) => {
          const sectionFrame = rotateSectionFrame(section, publishedScreen.screenRotation);
          const box = {
            position: 'absolute',
            left: screenWidth * sectionFrame.x / 100,
            top: (tickerVisible && ticker.position === 'top' ? tickerHeight : 0) + contentHeight * sectionFrame.y / 100,
            width: screenWidth * sectionFrame.width / 100,
            height: contentHeight * sectionFrame.height / 100,
            overflow: 'hidden',
            backgroundColor: section.background || '#000',
          };
          const items = Array.isArray(section.items) && section.items.length
            ? section.items
            : ['image', 'video'].includes(section.type) && section.url
              ? [{ type: section.type, url: section.url }]
              : [];
          const mediaIndex = items.length ? ((Number(sectionMediaIndexes[section.id]) || 0) % items.length + items.length) % items.length : 0;
          const currentMedia = items[mediaIndex];
          const hasMedia = ['image', 'video'].includes(section.type) || (section.type === 'media' && currentMedia);
          const sectionRotation = hasMedia ? ((Number(publishedScreen.screenRotation) || 0) % 360) : 0;
          // The visible section frame has already been rotated above. For a
          // quarter turn, give the media its pre-rotation (swapped) dimensions
          // and center it in that frame. Rotating a same-sized child clips its
          // corners on Android; 0/180 keep the frame's normal dimensions.
          const quarterTurn = sectionRotation === 90 || sectionRotation === 270;
          const frameWidth = screenWidth * sectionFrame.width / 100;
          const frameHeight = contentHeight * sectionFrame.height / 100;
          const sectionContentStyle = quarterTurn
            ? {
              position: 'absolute',
              width: frameHeight,
              height: frameWidth,
              left: (frameWidth - frameHeight) / 2,
              top: (frameHeight - frameWidth) / 2,
            }
            : styles.publishedMedia;
          let content = null;
          if (section.type === 'web' || section.type === 'youtube') content = <CmsWebPlayback key={`${publishedScreen.revision}-${section.id}`} playback={{ kind: section.type, url: section.url, videoId: section.videoId || '', rotation: 0 }} style={styles.publishedMedia} />;
          else if (section.type === 'image' || (section.type === 'media' && currentMedia?.type === 'image')) content = <Image source={{ uri: currentMedia?.url || section.url }} style={styles.publishedMedia} resizeMode={section.fit || 'stretch'} />;
          else if (section.type === 'video' || (section.type === 'media' && currentMedia?.type === 'video')) content = <AdsVideoView ref={(view) => { if (view) sectionVideoViewsRef.current.set(section.id, view); else sectionVideoViewsRef.current.delete(section.id); }} key={`${publishedScreen.revision}-${section.id}-${mediaIndex}-${sectionVideoCycles[section.id] || 0}`} style={styles.publishedMedia} source={currentMedia?.url || section.url} muted={section.muted !== false} onAdComplete={() => { if (items.length > 1) setSectionMediaIndexes((current) => ({ ...current, [section.id]: (mediaIndex + 1) % items.length })); setSectionVideoCycles((current) => ({ ...current, [section.id]: (current[section.id] || 0) + 1 })); }} onAdError={(event) => { recordPlaybackError(`Screen section ${section.id}`, event?.nativeEvent?.message || 'Video playback failed.'); if (section.type === 'media' && items.length > 1) setSectionMediaIndexes((current) => ({ ...current, [section.id]: (mediaIndex + 1) % items.length })); else setSectionVideoCycles((current) => ({ ...current, [section.id]: (current[section.id] || 0) + 1 })); }} />;
          else if (section.type === 'share' && cmsScreenSessionId) content = <ScreenShareReceiver sessionId={cmsScreenSessionId} style={styles.publishedMedia} />;
          return <View key={section.id || section.index} style={box}><View style={[sectionContentStyle, sectionRotation ? { transform: [{ rotate: `${sectionRotation}deg` }] } : null]}>{content}</View></View>;
        })}
        <ScreenTicker ticker={ticker} width={screenWidth} />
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
            <Text style={styles.emptyAdsBullet}>â€¢ Connect a USB drive to your TV</Text>
            <Text style={styles.emptyAdsBullet}>â€¢ Create a folder named "Ads" on the USB drive</Text>
            <Text style={styles.emptyAdsBullet}>â€¢ Add images, videos, or PDF files to the Ads folder</Text>
            <Text style={styles.emptyAdsBullet}>â€¢ The app will automatically detect and play the ads</Text>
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

  const isLandscape = screenWidth > screenHeight;
  const homeQrSize = Math.max(72, Math.min(screenWidth * 0.2, screenHeight * 0.28, 190));

  return (
    <View style={styles.container}>
      <HomeStarfield width={screenWidth} height={screenHeight} />
      <View style={[styles.content, styles.homeContent, isLandscape && styles.contentLandscape]}>
        <View style={[styles.homeMainSection, isLandscape && styles.homeMainSectionLandscape]}>
          <Text adjustsFontSizeToFit numberOfLines={2} style={[styles.subtitle, isLandscape && styles.subtitleLandscape]}>Choose Ads playback or Face Detection mode</Text>
          {displayDeviceId ? <Text style={styles.homeDeviceId}>DEVICE ID  <Text style={styles.homeDeviceIdValue}>{displayDeviceId}</Text></Text> : null}
          {cmsQr ? (
            <View style={[styles.homeQrBlock, { marginBottom: Math.max(12, screenHeight * 0.035) }, isLandscape && styles.homeQrBlockLandscape]}>
              <Image source={{ uri: cmsQr.base64 }} style={[styles.homeQr, { width: homeQrSize, height: homeQrSize }]} />
              <Text adjustsFontSizeToFit numberOfLines={1} style={[styles.homeTvIp, { fontSize: Math.max(12, Math.min(18, screenWidth * 0.018)) }]}>{cmsQr.url}</Text>
            </View>
          ) : null}
        </View>
        <View style={[styles.homeButtonSection, isLandscape && styles.homeButtonSectionLandscape]}>
          <TouchableOpacity
            accessible={true}
            accessibilityLabel="Start Ads scan"
            hasTVPreferredFocus={homeFocused === 'ads'}
            focusable={true}
            style={[styles.button, styles.adsStartButton, homeFocused === 'ads' && styles.buttonFocused, { paddingVertical: Math.max(12, Math.min(screenHeight * 0.026, 22)), paddingHorizontal: Math.max(30, Math.min(screenWidth * 0.055, 52)) }, isLandscape && styles.buttonLandscape]}
            onFocus={() => setHomeFocused('ads')}
            onPress={() => { setShowVisitorDiagnostics(false); chooseUsbAdsFolder().catch((error) => Alert.alert('USB Ads', error.message || 'Could not read USB Ads folder.')); }}>
            <Text style={styles.buttonText}>Ads</Text>
          </TouchableOpacity>
          <TouchableOpacity
            accessible
            accessibilityLabel="Start Face Detection mode"
            hasTVPreferredFocus={homeFocused === 'visitor-check'}
            focusable
            style={[styles.diagHomeButton, homeFocused === 'visitor-check' && styles.buttonFocused]}
            onFocus={() => setHomeFocused('visitor-check')}
            onPress={() => setShowVisitorDiagnostics(true)}>
            <Text style={styles.diagHomeButtonText}>Face Detection</Text>
          </TouchableOpacity>
        </View>
      </View>
    </View>
  );
}

const styles = StyleSheet.create({
  publishedStage: { flex: 1, backgroundColor: '#000', overflow: 'hidden' },
  publishedMedia: { width: '100%', height: '100%' },
  screenTicker: { position: 'absolute', left: 0, right: 0, justifyContent: 'center', paddingHorizontal: 16, overflow: 'hidden' },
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
  homeBackground: { ...StyleSheet.absoluteFillObject, overflow: 'hidden', backgroundColor: '#071024' },
  homeGlow: { position: 'absolute', borderRadius: 999, backgroundColor: '#10264A', opacity: 0.7, transform: [{ scaleX: 1.3 }] },
  homeStar: { position: 'absolute', borderRadius: 3, shadowColor: '#75BFFF', shadowOffset: { width: 0, height: 0 } },
  homeContent: { zIndex: 1, paddingHorizontal: '5%', paddingVertical: '3%' },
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
  homeQr: { backgroundColor: '#fff', borderRadius: 10, marginBottom: 7, padding: 5, borderWidth: 1, borderColor: 'rgba(186,220,255,0.35)', elevation: 10 },
  homeTvIp: { color: '#FFD84D', fontSize: 18, fontWeight: '700', letterSpacing: 1, marginTop: 2, textShadowColor: 'rgba(0,0,0,0.7)', textShadowOffset: { width: 0, height: 2 }, textShadowRadius: 7 },
  homeDeviceId: { color: '#9BB0CD', fontSize: 14, letterSpacing: 1.1, marginBottom: 15, fontWeight: '600' },
  homeDeviceIdValue: { color: '#E4F1FF', fontWeight: '700', letterSpacing: 1.5 },
  content: { flex: 1, justifyContent: 'center', alignItems: 'center' },
  contentLandscape: { flexDirection: 'row', alignItems: 'center', justifyContent: 'center', paddingHorizontal: '5%' },
  homeMainSection: { alignItems: 'center', maxWidth: '100%' },
  homeMainSectionLandscape: { flex: 1, alignItems: 'center', justifyContent: 'center', paddingHorizontal: '2%' },
  homeButtonSection: { alignItems: 'center', justifyContent: 'center' },
  homeButtonSectionLandscape: { minWidth: '25%', alignItems: 'center', justifyContent: 'center' },
  title: { fontSize: 48, color: '#fff', fontWeight: 'bold', marginBottom: 20 },
  titleLandscape: { fontSize: 56, marginBottom: 25 },
  subtitle: { fontSize: 24, color: '#E0E8F5', marginBottom: 16, textAlign: 'center', fontWeight: '500' },
  subtitleLandscape: { fontSize: 28, marginBottom: 14 },
  homeQrBlockLandscape: { marginBottom: 0 },
  button: { backgroundColor: '#2196F3', paddingVertical: 20, paddingHorizontal: 40, borderRadius: 12, borderWidth: 3, borderColor: 'transparent' },
  buttonLandscape: { paddingVertical: 25, paddingHorizontal: 50, minWidth: 200 },
  buttonFocused: { borderColor: '#FFD600', backgroundColor: '#0D6EFD', elevation: 12, transform: [{ scale: 1.08 }] },
  buttonText: { color: '#fff', fontSize: 24, fontWeight: 'bold' },
  adsStartButton: { marginTop: 18, backgroundColor: '#087B70', borderRadius: 13, borderColor: 'rgba(125,255,226,0.35)', elevation: 8 },
  diagHomeButton: { marginTop: 13, borderRadius: 11, borderWidth: 2, borderColor: 'rgba(132,177,230,0.36)', backgroundColor: 'rgba(18,36,61,0.94)', paddingVertical: 12, paddingHorizontal: 18 },
  diagHomeButtonText: { color: '#D9E8FA', fontSize: 15, fontWeight: '700', textAlign: 'center' },
  visitorStage: { flex: 1, backgroundColor: '#000', overflow: 'hidden' },
  visitorBrandRow: { position: 'absolute', top: '4%', alignSelf: 'center', maxWidth: '82%', flexDirection: 'row', alignItems: 'center', justifyContent: 'center', gap: 12 },
  visitorLogoCircle: { width: 56, height: 56, borderRadius: 28, borderWidth: 2, overflow: 'hidden', backgroundColor: 'transparent', alignItems: 'center', justifyContent: 'center' },
  visitorLogoImage: { width: '100%', height: '100%' },
  visitorBrandText: { color: '#D9FFF9', fontSize: 20, letterSpacing: 2.1, fontWeight: '800', textAlign: 'center' },
  visitorCornerTopLeft: { position: 'absolute', left: '3%', top: '3%', width: 48, height: 48, borderLeftWidth: 3, borderTopWidth: 3, borderColor: '#73F7E1', borderTopLeftRadius: 14 },
  visitorCornerTopRight: { position: 'absolute', right: '3%', top: '3%', width: 48, height: 48, borderRightWidth: 3, borderTopWidth: 3, borderColor: '#C4A7FF', borderTopRightRadius: 14 },
  visitorCornerBottomLeft: { position: 'absolute', left: '3%', bottom: '3%', width: 48, height: 48, borderLeftWidth: 3, borderBottomWidth: 3, borderColor: '#FFD36A', borderBottomLeftRadius: 14 },
  visitorCornerBottomRight: { position: 'absolute', right: '3%', bottom: '3%', width: 48, height: 48, borderRightWidth: 3, borderBottomWidth: 3, borderColor: '#73F7E1', borderBottomRightRadius: 14 },
  visitorFullFrame: { position: 'absolute', left: '3%', right: '3%', top: '3%', bottom: '3%', borderWidth: 3, borderRadius: 30 },
  visitorCornerInnerTopLeft: { position: 'absolute', left: '5.5%', top: '5.5%', width: 28, height: 28, borderLeftWidth: 1, borderTopWidth: 1, borderTopLeftRadius: 8 },
  visitorCornerInnerTopRight: { position: 'absolute', right: '5.5%', top: '5.5%', width: 28, height: 28, borderRightWidth: 1, borderTopWidth: 1, borderTopRightRadius: 8 },
  visitorCornerInnerBottomLeft: { position: 'absolute', left: '5.5%', bottom: '5.5%', width: 28, height: 28, borderLeftWidth: 1, borderBottomWidth: 1, borderBottomLeftRadius: 8 },
  visitorCornerInnerBottomRight: { position: 'absolute', right: '5.5%', bottom: '5.5%', width: 28, height: 28, borderRightWidth: 1, borderBottomWidth: 1, borderBottomRightRadius: 8 },
  visitorSparkle: { position: 'absolute', fontWeight: '900' },
  visitorWelcomePanel: { position: 'absolute', left: '6%', right: '6%', bottom: '7%', minHeight: 135, paddingHorizontal: 12, paddingVertical: 12, backgroundColor: 'transparent', justifyContent: 'center', alignItems: 'center' },
  visitorWelcomeEyebrow: { color: '#73F7E1', fontSize: 17, letterSpacing: 3, fontWeight: '800', textAlign: 'center', marginBottom: 7 },
  visitorWelcomeText: { color: '#fff', fontSize: 58, lineHeight: 68, fontWeight: '900', textAlign: 'center' },
  visitorWelcomeHashtag: { color: '#D7D9EE', fontSize: 18, fontWeight: '600', letterSpacing: 1, textAlign: 'center', marginTop: 8 },
  visitorErrorPanel: { position: 'absolute', left: '8%', right: '8%', bottom: '5%', padding: 14, borderRadius: 10, backgroundColor: 'rgba(0,0,0,0.72)' },
  visitorErrorText: { color: '#fff', fontSize: 20, textAlign: 'center' },
  diagScreen: { flex: 1, backgroundColor: '#071024', paddingHorizontal: '5%', paddingTop: '3%', paddingBottom: 14 },
  diagHeader: { flexDirection: 'row', alignItems: 'center', gap: 18, maxWidth: 1400, width: '100%', alignSelf: 'center', marginBottom: 12 },
  diagEyebrow: { color: '#61BFFF', fontSize: 11, fontWeight: '800', letterSpacing: 1.7 },
  diagTitle: { color: '#F4F8FF', fontWeight: '800', marginTop: 4 },
  diagSubtitle: { color: '#9DB0CA', fontSize: 14, marginTop: 3 },
  diagClose: { backgroundColor: '#152844', borderWidth: 2, borderColor: '#385477', borderRadius: 10, paddingHorizontal: 21, paddingVertical: 12 },
  diagCloseText: { color: '#F2F7FF', fontWeight: '700', fontSize: 16 },
  diagBody: { alignSelf: 'center', width: '100%', maxWidth: 1400, gap: 14, paddingBottom: 18 },
  diagColumn: { gap: 14 },
  diagCard: { backgroundColor: 'rgba(14,28,49,0.96)', borderColor: 'rgba(95,145,205,0.25)', borderWidth: 1, borderRadius: 14, padding: 16, gap: 11 },
  permissionSetupRow: { flexDirection: 'row', flexWrap: 'wrap', alignItems: 'center', justifyContent: 'space-between', gap: 10, borderTopWidth: 1, borderTopColor: 'rgba(140,174,213,0.13)', paddingTop: 11 },
  permissionSetupCopy: { flex: 1, minWidth: 220, gap: 5 },
  permissionHelp: { color: '#FFD879', fontSize: 12, lineHeight: 17, marginTop: 2 },
  diagSectionTitle: { color: '#F2F7FF', fontSize: 19, fontWeight: '800' },
  diagHint: { color: '#AEBED2', fontSize: 13, lineHeight: 19 },
  diagRow: { borderTopWidth: 1, borderTopColor: 'rgba(140,174,213,0.13)', paddingTop: 10, gap: 4 },
  diagRowTop: { flexDirection: 'row', alignItems: 'center', justifyContent: 'space-between', gap: 8 },
  diagRowTitle: { color: '#AFC2DC', fontSize: 12, fontWeight: '700', flex: 1 },
  diagStatus: { fontSize: 10, fontWeight: '900', letterSpacing: 1 },
  diagValue: { color: '#EFF5FF', fontSize: 14, fontWeight: '700' },
  diagDetail: { color: '#9DB0CA', fontSize: 12, lineHeight: 17 },
  diagCamera: { flexDirection: 'row', alignItems: 'center', gap: 10, paddingVertical: 8, borderTopWidth: 1, borderTopColor: 'rgba(140,174,213,0.13)' },
  diagButtonRow: { flexDirection: 'row', flexWrap: 'wrap', gap: 8, alignItems: 'center' },
  diagButton: { backgroundColor: '#087B70', borderColor: '#37C5AD', borderWidth: 1, borderRadius: 9, paddingHorizontal: 14, paddingVertical: 10, alignSelf: 'flex-start' },
  diagStopButton: { backgroundColor: '#7E3342', borderColor: '#D66B7A', borderWidth: 1, borderRadius: 9, paddingHorizontal: 14, paddingVertical: 10, alignSelf: 'flex-start' },
  diagSmallButton: { backgroundColor: '#1D4168', borderColor: '#4779AD', borderWidth: 1, borderRadius: 8, paddingHorizontal: 12, paddingVertical: 9 },
  diagButtonText: { color: '#F5FAFF', fontSize: 12, fontWeight: '800' },
  diagFootnote: { color: '#778CA8', fontSize: 11 },
  diagNotice: { borderRadius: 12, borderWidth: 1, borderColor: 'rgba(255,198,82,0.35)', backgroundColor: 'rgba(53,43,20,0.45)', padding: 14, gap: 7 },
  welcomeInput: { minHeight: 54, maxHeight: 110, backgroundColor: '#0A1424', color: '#F3F7FF', borderWidth: 1, borderColor: '#385477', borderRadius: 8, paddingHorizontal: 12, paddingVertical: 10, fontSize: 15, textAlignVertical: 'top' },
  welcomeLanguageSelected: { borderColor: '#55E0B0', backgroundColor: '#15524B' },
  welcomeFallback: { color: '#FFFFFF', backgroundColor: '#17375B', borderRadius: 10, paddingHorizontal: 14, paddingVertical: 12, fontSize: 19, fontWeight: '700', textAlign: 'center' },
  diagNoticeTitle: { color: '#FFD879', fontWeight: '800', fontSize: 14 },
  diagError: { color: '#FF9696', fontSize: 13, alignSelf: 'center', marginTop: 4, textAlign: 'center' },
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
