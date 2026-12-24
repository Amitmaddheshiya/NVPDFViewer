import * as THREE from 'three';
import { OrbitControls } from 'three/addons/controls/OrbitControls.js';

const canvas = document.getElementById('avatar-canvas');
const status = document.getElementById('avatar-status');

function useCompatibleFallback(error) {
  if (error) console.warn('Using the compatible local avatar view.', error);
  window.nextViewShowAvatarFallback?.();
  if (status) status.hidden = true;
}

function tube(parent, points, radius, material, segments = 24) {
  const curve = new THREE.CatmullRomCurve3(points.map((point) => new THREE.Vector3(...point)));
  const mesh = new THREE.Mesh(new THREE.TubeGeometry(curve, segments, radius, 10, false), material);
  mesh.castShadow = true;
  parent.add(mesh);
  return mesh;
}

function mesh(parent, geometry, material, position, scale) {
  const result = new THREE.Mesh(geometry, material);
  result.position.set(...position);
  if (scale) result.scale.set(...scale);
  result.castShadow = true;
  result.receiveShadow = true;
  parent.add(result);
  return result;
}

function startAvatar() {
  let renderer;
  let controls;
  try {
    renderer = new THREE.WebGLRenderer({
      canvas,
      alpha: true,
      antialias: false,
      powerPreference: 'low-power',
    });
    renderer.setPixelRatio(Math.min(window.devicePixelRatio || 1, 1.5));
    renderer.setClearColor(0x000000, 0);
    renderer.outputColorSpace = THREE.SRGBColorSpace;
    renderer.toneMapping = THREE.ACESFilmicToneMapping;
    renderer.toneMappingExposure = 1.12;

    const scene = new THREE.Scene();
    const camera = new THREE.PerspectiveCamera(34, 1, 0.1, 40);
    camera.position.set(0, 1.58, 5.15);

    scene.add(new THREE.HemisphereLight(0xfff3e8, 0x27354b, 2.05));
    const keyLight = new THREE.DirectionalLight(0xffead7, 2.1);
    keyLight.position.set(2.7, 4.4, 3.5);
    scene.add(keyLight);
    const fillLight = new THREE.DirectionalLight(0xb7dcff, 1.05);
    fillLight.position.set(-3.2, 2.4, 2.2);
    scene.add(fillLight);
    const rimLight = new THREE.DirectionalLight(0xffc58e, 1.25);
    rimLight.position.set(-1.5, 3, -3.2);
    scene.add(rimLight);

    const colors = {
      skin: new THREE.MeshStandardMaterial({ color: 0xd99a78, roughness: 0.72 }),
      skinLight: new THREE.MeshStandardMaterial({ color: 0xf1bd99, roughness: 0.68 }),
      hair: new THREE.MeshStandardMaterial({ color: 0x211b28, roughness: 0.76 }),
      kurta: new THREE.MeshStandardMaterial({ color: 0x126b72, roughness: 0.68 }),
      kurtaLight: new THREE.MeshStandardMaterial({ color: 0x23838a, roughness: 0.66 }),
      dupatta: new THREE.MeshStandardMaterial({ color: 0xa94668, roughness: 0.72 }),
      gold: new THREE.MeshStandardMaterial({ color: 0xd7ad5f, metalness: 0.48, roughness: 0.34 }),
      pants: new THREE.MeshStandardMaterial({ color: 0xe8e3dc, roughness: 0.82 }),
      shoes: new THREE.MeshStandardMaterial({ color: 0x27384a, roughness: 0.62 }),
      eyeWhite: new THREE.MeshStandardMaterial({ color: 0xfffbf5, roughness: 0.48 }),
      eyeDark: new THREE.MeshStandardMaterial({ color: 0x28232b, roughness: 0.46 }),
      lip: new THREE.MeshStandardMaterial({ color: 0x873d4c, roughness: 0.54 }),
    };

    const ground = new THREE.Mesh(
      new THREE.CircleGeometry(0.56, 40),
      new THREE.MeshBasicMaterial({ color: 0x07101c, transparent: true, opacity: 0.3, depthWrite: false }),
    );
    ground.rotation.x = -Math.PI / 2;
    ground.position.y = 0.012;
    scene.add(ground);

    const avatar = new THREE.Group();
    scene.add(avatar);
    const upperBody = new THREE.Group();
    upperBody.position.y = 0.98;
    avatar.add(upperBody);

    // Soft trousers, knees, and shoes keep the full-body silhouette readable.
    mesh(avatar, new THREE.CylinderGeometry(0.105, 0.09, 0.5, 18), colors.pants, [-0.145, 0.69, 0], [1, 1, 0.88]);
    mesh(avatar, new THREE.CylinderGeometry(0.09, 0.075, 0.43, 18), colors.pants, [-0.145, 0.25, 0.015], [1, 1, 0.9]);
    mesh(avatar, new THREE.CylinderGeometry(0.105, 0.09, 0.5, 18), colors.pants, [0.145, 0.69, 0], [1, 1, 0.88]);
    mesh(avatar, new THREE.CylinderGeometry(0.09, 0.075, 0.43, 18), colors.pants, [0.145, 0.25, 0.015], [1, 1, 0.9]);
    mesh(avatar, new THREE.SphereGeometry(0.102, 20, 14), colors.pants, [-0.145, 0.445, 0.015]);
    mesh(avatar, new THREE.SphereGeometry(0.102, 20, 14), colors.pants, [0.145, 0.445, 0.015]);
    mesh(avatar, new THREE.BoxGeometry(0.18, 0.085, 0.3), colors.shoes, [-0.145, 0.065, 0.08]);
    mesh(avatar, new THREE.BoxGeometry(0.18, 0.085, 0.3), colors.shoes, [0.145, 0.065, 0.08]);
    mesh(avatar, new THREE.BoxGeometry(0.19, 0.028, 0.31), colors.gold, [-0.145, 0.018, 0.08]);
    mesh(avatar, new THREE.BoxGeometry(0.19, 0.028, 0.31), colors.gold, [0.145, 0.018, 0.08]);

    // The long kurta, embroidered front, waist trim, and draped dupatta.
    mesh(upperBody, new THREE.CylinderGeometry(0.285, 0.405, 0.98, 32), colors.kurta, [0, 0.48, 0]);
    const hem = mesh(upperBody, new THREE.TorusGeometry(0.394, 0.018, 9, 48), colors.gold, [0, 0.0, 0]);
    hem.rotation.x = Math.PI / 2;
    mesh(upperBody, new THREE.CylinderGeometry(0.29, 0.32, 0.075, 32), colors.gold, [0, 0.08, 0]);
    mesh(upperBody, new THREE.BoxGeometry(0.046, 0.59, 0.018), colors.gold, [0, 0.47, 0.293]);
    for (let index = 0; index < 4; index += 1) {
      mesh(upperBody, new THREE.SphereGeometry(0.022, 12, 10), colors.gold, [0, 0.69 - index * 0.135, 0.309]);
    }
    tube(upperBody, [[-0.31, 0.84, 0.06], [-0.39, 0.65, 0.14], [-0.34, 0.37, 0.16], [-0.24, 0.03, 0.14]], 0.047, colors.dupatta, 30);
    tube(upperBody, [[-0.337, 0.79, 0.083], [-0.414, 0.61, 0.15], [-0.364, 0.35, 0.17], [-0.26, 0.045, 0.15]], 0.012, colors.gold, 30);

    // Sleeves and joined hands are separate 3D forms so the Namaste reads clearly.
    tube(upperBody, [[-0.28, 0.82, 0], [-0.42, 0.66, 0.06], [-0.36, 0.52, 0.16]], 0.112, colors.kurtaLight, 20);
    tube(upperBody, [[-0.36, 0.52, 0.16], [-0.23, 0.43, 0.27], [-0.055, 0.43, 0.35]], 0.073, colors.skinLight, 20);
    tube(upperBody, [[0.28, 0.82, 0], [0.42, 0.66, 0.06], [0.36, 0.52, 0.16]], 0.112, colors.kurtaLight, 20);
    tube(upperBody, [[0.36, 0.52, 0.16], [0.23, 0.43, 0.27], [0.055, 0.43, 0.35]], 0.073, colors.skinLight, 20);
    mesh(upperBody, new THREE.SphereGeometry(0.074, 20, 16), colors.gold, [-0.255, 0.425, 0.28], [1, 0.48, 0.65]);
    mesh(upperBody, new THREE.SphereGeometry(0.074, 20, 16), colors.gold, [0.255, 0.425, 0.28], [1, 0.48, 0.65]);
    mesh(upperBody, new THREE.SphereGeometry(0.093, 22, 18), colors.skinLight, [-0.028, 0.425, 0.365], [0.72, 1.18, 0.52]);
    mesh(upperBody, new THREE.SphereGeometry(0.093, 22, 18), colors.skinLight, [0.028, 0.425, 0.365], [0.72, 1.18, 0.52]);
    for (let finger = 0; finger < 4; finger += 1) {
      const y = 0.49 + finger * 0.037;
      mesh(upperBody, new THREE.CylinderGeometry(0.012, 0.014, 0.12, 8), colors.skinLight, [-0.026, y, 0.392], [1, 1, 0.65]);
      mesh(upperBody, new THREE.CylinderGeometry(0.012, 0.014, 0.12, 8), colors.skinLight, [0.026, y, 0.392], [1, 1, 0.65]);
    }
    mesh(upperBody, new THREE.CylinderGeometry(0.085, 0.102, 0.17, 18), colors.skin, [0, 1.035, 0]);

    const headPivot = new THREE.Group();
    headPivot.position.set(0, 1.11, 0);
    upperBody.add(headPivot);
    mesh(headPivot, new THREE.SphereGeometry(0.31, 32, 24), colors.hair, [0, 0.03, -0.11], [0.99, 1.18, 0.65]);
    mesh(headPivot, new THREE.SphereGeometry(0.255, 32, 24), colors.skin, [0, 0.22, 0.015], [0.92, 1.08, 0.88]);
    mesh(headPivot, new THREE.SphereGeometry(0.29, 32, 20, 0, Math.PI * 2, 0, Math.PI * 0.43), colors.hair, [0, 0.28, 0.005]);
    mesh(headPivot, new THREE.SphereGeometry(0.105, 20, 16), colors.hair, [-0.235, 0.03, 0], [0.72, 1.65, 0.9]);
    mesh(headPivot, new THREE.SphereGeometry(0.105, 20, 16), colors.hair, [0.235, 0.03, 0], [0.72, 1.65, 0.9]);

    const eyeGroups = [];
    for (const side of [-1, 1]) {
      const eye = new THREE.Group();
      eye.position.set(side * 0.09, 0.245, 0.252);
      headPivot.add(eye);
      mesh(eye, new THREE.SphereGeometry(0.052, 18, 14), colors.eyeWhite, [0, 0, 0], [0.9, 1.1, 0.48]);
      mesh(eye, new THREE.SphereGeometry(0.026, 16, 12), colors.eyeDark, [0, -0.002, 0.022], [0.88, 1.08, 0.55]);
      mesh(eye, new THREE.SphereGeometry(0.009, 10, 8), colors.eyeWhite, [0.008, 0.012, 0.034]);
      tube(eye, [[-0.055, 0.065, 0.004], [0, 0.078, 0.006], [0.055, 0.062, 0.004]], 0.009, colors.hair, 10);
      eyeGroups.push(eye);

      const earring = mesh(headPivot, new THREE.SphereGeometry(0.035, 14, 10), colors.gold, [side * 0.245, 0.035, 0.085]);
      earring.scale.set(0.72, 1.2, 0.58);
    }
    mesh(headPivot, new THREE.SphereGeometry(0.036, 16, 12), colors.skinLight, [0, 0.18, 0.247], [0.8, 1.25, 0.8]);
    const mouth = mesh(headPivot, new THREE.SphereGeometry(0.046, 18, 12), colors.lip, [0, 0.115, 0.239], [1.18, 0.18, 0.4]);
    const smile = tube(headPivot, [[-0.07, 0.09, 0.236], [0, 0.074, 0.251], [0.07, 0.09, 0.236]], 0.008, colors.lip, 12);
    smile.visible = false;

    const necklace = mesh(upperBody, new THREE.TorusGeometry(0.17, 0.012, 8, 36), colors.gold, [0, 0.9, 0.015]);
    necklace.rotation.x = Math.PI / 2;
    mesh(upperBody, new THREE.SphereGeometry(0.033, 14, 12), colors.gold, [0, 0.72, 0.21]);

    controls = new OrbitControls(camera, renderer.domElement);
    controls.target.set(0, 1.3, 0);
    controls.enableDamping = true;
    controls.dampingFactor = 0.065;
    controls.enablePan = false;
    controls.enableZoom = true;
    controls.rotateSpeed = 0.62;
    controls.zoomSpeed = 0.8;
    controls.minDistance = 3.45;
    controls.maxDistance = 7.3;
    controls.minPolarAngle = 0.18;
    controls.maxPolarAngle = Math.PI - 0.18;
    controls.touches.ONE = THREE.TOUCH.ROTATE;
    controls.touches.TWO = THREE.TOUCH.DOLLY_ROTATE;
    controls.update();

    const resize = () => {
      const width = Math.max(1, canvas.clientWidth || window.innerWidth);
      const height = Math.max(1, canvas.clientHeight || window.innerHeight);
      camera.aspect = width / height;
      camera.updateProjectionMatrix();
      renderer.setSize(width, height, false);
    };
    window.addEventListener('resize', resize);
    resize();

    const clock = new THREE.Clock();
    const state = { mode: 'welcome', speaking: false, bowStart: -10 };
    const body = document.body;
    window.nextViewSetAvatarMode = (mode) => {
      state.mode = mode === 'qna' ? 'qna' : 'welcome';
      body.classList.toggle('qna', state.mode === 'qna');
      body.classList.toggle('welcome', state.mode !== 'qna');
    };
    window.nextViewSetAvatarSpeaking = (speaking) => {
      state.speaking = !!speaking;
      body.classList.toggle('speaking', state.speaking);
    };
    window.nextViewPlayAvatarGesture = () => {
      state.bowStart = clock.elapsedTime;
      body.classList.remove('bowing');
      void body.offsetWidth;
      body.classList.add('bowing');
      window.setTimeout(() => body.classList.remove('bowing'), 1250);
    };

    let stopped = false;
    canvas.addEventListener('webglcontextlost', (event) => {
      event.preventDefault();
      stopped = true;
      controls.dispose();
      renderer.dispose();
        useCompatibleFallback();
    }, { once: true });

    const render = () => {
      if (stopped) return;
      const elapsed = clock.getElapsedTime();
      const breath = Math.sin(elapsed * 1.65);
      avatar.position.y = Math.sin(elapsed * 1.25) * 0.012;
      upperBody.rotation.y = Math.sin(elapsed * 0.43) * 0.035;
      upperBody.rotation.z = Math.sin(elapsed * 0.82) * 0.012;
      upperBody.rotation.x = 0.018 + breath * 0.012;
      headPivot.rotation.y = Math.sin(elapsed * 0.56) * 0.035;
      headPivot.rotation.x = state.speaking ? Math.sin(elapsed * 4.2) * 0.035 : Math.sin(elapsed * 0.9) * 0.012;

      const blinkPhase = elapsed % 4.8;
      const blink = blinkPhase > 4.63 ? 0.14 : 1;
      eyeGroups.forEach((eye) => { eye.scale.y = blink; });
      mouth.scale.y = state.speaking ? 0.28 + (Math.sin(elapsed * 18) + 1) * 0.42 : 0.18;

      const bowElapsed = elapsed - state.bowStart;
      if (bowElapsed >= 0 && bowElapsed < 1.25) {
        const progress = bowElapsed / 1.25;
        const bow = Math.sin(progress * Math.PI);
        upperBody.rotation.x += bow * 0.34;
        headPivot.rotation.x += bow * 0.13;
      }
      ground.scale.x = 1 + Math.sin(elapsed * 1.25) * 0.025;
      controls.update();
      try {
        renderer.render(scene, camera);
      } catch (error) {
        stopped = true;
        console.error('3D avatar rendering stopped.', error);
        controls.dispose();
        renderer.dispose();
        useCompatibleFallback(error);
        return;
      }
      body.classList.add('three-ready');
      requestAnimationFrame(render);
    };
    render();
    window.addEventListener('pagehide', () => {
      window.removeEventListener('resize', resize);
      controls.dispose();
      renderer.dispose();
    }, { once: true });
  } catch (error) {
    console.error('Could not start the local visitor avatar.', error);
    controls?.dispose();
    renderer?.dispose();
    useCompatibleFallback(error);
  }
}

startAvatar();
