import * as THREE from 'three';
import { GLTFLoader } from 'three/addons/loaders/GLTFLoader.js';
import { FBXLoader } from 'three/addons/loaders/FBXLoader.js';
import { VRMLoaderPlugin, VRMUtils } from '@pixiv/three-vrm';
import {
  VRMAnimationLoaderPlugin,
  createVRMAnimationClip,
} from '@pixiv/three-vrm-animation';

const MOTION_NAMES = ['idle', 'walk', 'wave', 'happy', 'thinking'];
const CROSSFADE_SECONDS = 0.28;
const ANIM_BASE_URL = './public/animations/';
const BUNDLED_MODEL_URL = './public/yuna.vrm';
const SAVED_MODEL_URL = 'https://appassets.androidplatform.net/yuna-model/active_yuna.vrm';

// Performance caps (30 FPS max, max texture size 1024px)
const TARGET_FPS = 30;
const FRAME_INTERVAL_MS = 1000 / TARGET_FPS;
const MAX_TEXTURE_DIM = 1024;

// Official three-vrm mixamoVRMRigMap
const mixamoVRMRigMap = {
  mixamorigHips: 'hips',
  mixamorigSpine: 'spine',
  mixamorigSpine1: 'chest',
  mixamorigSpine2: 'upperChest',
  mixamorigNeck: 'neck',
  mixamorigHead: 'head',
  mixamorigLeftShoulder: 'leftShoulder',
  mixamorigLeftArm: 'leftUpperArm',
  mixamorigLeftForeArm: 'leftLowerArm',
  mixamorigLeftHand: 'leftHand',
  mixamorigLeftHandThumb1: 'leftThumbMetacarpal',
  mixamorigLeftHandThumb2: 'leftThumbProximal',
  mixamorigLeftHandThumb3: 'leftThumbDistal',
  mixamorigLeftHandIndex1: 'leftIndexProximal',
  mixamorigLeftHandIndex2: 'leftIndexIntermediate',
  mixamorigLeftHandIndex3: 'leftIndexDistal',
  mixamorigLeftHandMiddle1: 'leftMiddleProximal',
  mixamorigLeftHandMiddle2: 'leftMiddleIntermediate',
  mixamorigLeftHandMiddle3: 'leftMiddleDistal',
  mixamorigLeftHandRing1: 'leftRingProximal',
  mixamorigLeftHandRing2: 'leftRingIntermediate',
  mixamorigLeftHandRing3: 'leftRingDistal',
  mixamorigLeftHandPinky1: 'leftLittleProximal',
  mixamorigLeftHandPinky2: 'leftLittleIntermediate',
  mixamorigLeftHandPinky3: 'leftLittleDistal',
  mixamorigRightShoulder: 'rightShoulder',
  mixamorigRightArm: 'rightUpperArm',
  mixamorigRightForeArm: 'rightLowerArm',
  mixamorigRightHand: 'rightHand',
  mixamorigRightHandThumb1: 'rightThumbMetacarpal',
  mixamorigRightHandThumb2: 'rightThumbProximal',
  mixamorigRightHandThumb3: 'rightThumbDistal',
  mixamorigRightHandIndex1: 'rightIndexProximal',
  mixamorigRightHandIndex2: 'rightIndexIntermediate',
  mixamorigRightHandIndex3: 'rightIndexDistal',
  mixamorigRightHandMiddle1: 'rightMiddleProximal',
  mixamorigRightHandMiddle2: 'rightMiddleIntermediate',
  mixamorigRightHandMiddle3: 'rightMiddleDistal',
  mixamorigRightHandRing1: 'rightRingProximal',
  mixamorigRightHandRing2: 'rightRingIntermediate',
  mixamorigRightHandRing3: 'rightRingDistal',
  mixamorigRightHandPinky1: 'rightLittleProximal',
  mixamorigRightHandPinky2: 'rightLittleIntermediate',
  mixamorigRightHandPinky3: 'rightLittleDistal',
  mixamorigLeftUpLeg: 'leftUpperLeg',
  mixamorigLeftLeg: 'leftLowerLeg',
  mixamorigLeftFoot: 'leftFoot',
  mixamorigLeftToeBase: 'leftToes',
  mixamorigRightUpLeg: 'rightUpperLeg',
  mixamorigRightLeg: 'rightLowerLeg',
  mixamorigRightFoot: 'rightFoot',
  mixamorigRightToeBase: 'rightToes',
};

const canvas = document.getElementById('stage');
const renderer = new THREE.WebGLRenderer({
  canvas,
  alpha: true,
  antialias: true,
  powerPreference: 'low-power',
});
renderer.setPixelRatio(Math.min(window.devicePixelRatio || 1, 1.5));
renderer.outputColorSpace = THREE.SRGBColorSpace;
renderer.setSize(window.innerWidth, window.innerHeight);

const scene = new THREE.Scene();
const camera = new THREE.PerspectiveCamera(28, window.innerWidth / Math.max(window.innerHeight, 1), 0.1, 30);

const hemiLight = new THREE.HemisphereLight(0xf6eeff, 0x3b2d59, 1.3);
scene.add(hemiLight);
const keyLight = new THREE.DirectionalLight(0xffffff, 1.55);
keyLight.position.set(1.8, 3.2, 2.6);
scene.add(keyLight);
const rimLight = new THREE.DirectionalLight(0x9ef5dc, 0.9);
rimLight.position.set(-2.0, 2.0, -1.8);
scene.add(rimLight);

const gltfLoader = new GLTFLoader();
gltfLoader.register((parser) => new VRMLoaderPlugin(parser));
gltfLoader.register((parser) => new VRMAnimationLoaderPlugin(parser));
const fbxLoader = new FBXLoader();

let currentVrm = null;
let mixer = null;
let activeAction = null;
let activeMotion = 'idle';
let modelLoaded = false;
let currentModelName = '';

// Framing & user orbit/zoom controls
let modelBounds = new THREE.Box3();
let baseCameraDistance = 3.2;
let baseLookAtY = 0.85;
let bottomInsetFraction = 0.0; // fraction reserved at bottom for chat panel
let userYaw = 0;
let targetUserYaw = 0;
let userZoom = 1.0;
let targetUserZoom = 1.0;

// Render loop throttling & pause state
let isPaused = false;
let rafId = null;
let lastFrameMs = 0;
let elapsedSec = 0;

// Mood & expression state
let currentMood = 'idle';
let mouthVolume = 0;
let mouthSmooth = 0;
const lookTarget = new THREE.Vector2(0, 0);
const lookCurrent = new THREE.Vector2(0, 0);
const lookAtTarget = new THREE.Object3D();
lookAtTarget.position.set(0, 1.25, 2.0);
scene.add(lookAtTarget);

// Natural blink state (2–6 seconds)
let nextBlinkAt = performance.now() + randMs(2000, 6000);
let blinkTimer = -1;

// Loaded clips registry
const actions = {};
const vrmaAssets = {};
const missingFiles = new Set(MOTION_NAMES.map((m) => `${m}.vrma`));
const loadedFiles = {};

function randMs(min, max) {
  return min + Math.random() * (max - min);
}

function reportStatus(extraMessage = '') {
  const payload = {
    modelLoaded,
    modelName: currentModelName,
    activeMotion,
    loadedMotions: Object.keys(actions),
    missingFiles: Array.from(missingFiles),
    loadedFiles,
    message: extraMessage,
  };
  if (window.YunaAndroid && typeof window.YunaAndroid.onVrmStatus === 'function') {
    window.YunaAndroid.onVrmStatus(JSON.stringify(payload));
  }
}

/**
 * Downscales oversized embedded textures in-place to save GPU RAM & battery on phones.
 */
function shrinkLargeTextures(root, maxDim = MAX_TEXTURE_DIM) {
  const seen = new Set();
  root.traverse((obj) => {
    const mat = obj.material;
    if (!mat) return;
    const materials = Array.isArray(mat) ? mat : [mat];
    for (const m of materials) {
      for (const value of Object.values(m)) {
        if (!value || !value.isTexture || seen.has(value.uuid)) continue;
        seen.add(value.uuid);
        const img = value.image;
        if (!img) continue;
        const w = img.width || img.naturalWidth || 0;
        const h = img.height || img.naturalHeight || 0;
        if (w <= maxDim && h <= maxDim) continue;
        try {
          const scale = maxDim / Math.max(w, h);
          const tw = Math.max(1, Math.round(w * scale));
          const th = Math.max(1, Math.round(h * scale));
          const off = document.createElement('canvas');
          off.width = tw;
          off.height = th;
          const ctx = off.getContext('2d');
          if (ctx) {
            ctx.drawImage(img, 0, 0, tw, th);
            value.image = off;
            value.needsUpdate = true;
          }
        } catch (_) {
          // Ignore non-drawable image sources safely
        }
      }
    }
  });
}

/**
 * Relaxed natural standing pose with arms down when no idle.vrma/fbx is loaded.
 */
// VRM 0.x bones are mirrored compared with VRM 1.0, so X and Z turns must be flipped.
function sideSign(vrm) {
  return vrm.meta?.metaVersion === '0' ? -1 : 1;
}

const CALM_POSE = {
  leftHand: [0, 0, 0],
  rightHand: [0, 0, 0],
  leftShoulder: [0, 0, -0.04],
  rightShoulder: [0, 0, 0.04],
  // Slightly wider arm angle and gentle forward elbow bend so hands stay clearly outside coat sleeves
  leftUpperArm: [0.08, 0.06, -1.16],
  rightUpperArm: [0.08, -0.06, 1.16],
  leftLowerArm: [0.06, 0.14, -0.22],
  rightLowerArm: [0.06, -0.14, 0.22],
};

function setBone(vrm, name, x, y, z) {
  const node = vrm.humanoid?.getNormalizedBoneNode(name);
  const s = sideSign(vrm);
  if (node) node.rotation.set(x * s, y, z * s);
}

function applyCalmStandingPose(vrm) {
  for (const [name, r] of Object.entries(CALM_POSE)) setBone(vrm, name, ...r);
  vrm.update(0);
}

// Gestures made in code, used when no animation file is loaded for them.
const GESTURE_SECONDS = { wave: 2.6, happy: 2.2, thinking: 3.0, dance: 4.0, jump: 1.2 };
let gesture = null;
let gestureTime = 0;

function startGesture(name) {
  if (!GESTURE_SECONDS[name] || !currentVrm) return false;
  if (activeAction) {
    activeAction.fadeOut(CROSSFADE_SECONDS);
    activeAction = null;
    activeMotion = 'idle';
  }
  gesture = name;
  gestureTime = 0;
  return true;
}

function applyGesture(vrm, delta) {
  const pose = {};
  for (const [name, r] of Object.entries(CALM_POSE)) pose[name] = [...r];
  pose.head = [0, 0, 0];
  let lift = 0;

  if (gesture) {
    gestureTime += delta;
    const total = GESTURE_SECONDS[gesture];
    const t = gestureTime;
    const w = THREE.MathUtils.clamp(Math.min(t / 0.28, (total - t) / 0.35), 0, 1);
    const mix = (name, target) => {
      pose[name] = pose[name].map((v, i) => THREE.MathUtils.lerp(v, target[i], w));
    };
    if (gesture === 'wave') {
      // Elbow stays low, forearm up, palm to the front, hand swinging side to side
      mix('rightUpperArm', [0, 0, 0.9]);
      mix('rightLowerArm', [0, 0, -2.3 + Math.sin(t * 8) * 0.3]);
      mix('rightHand', [-1.57, 0, Math.sin(t * 8 - 0.5) * 0.2]);
      mix('head', [0, 0, -0.08]);
    } else if (gesture === 'happy') {
      mix('leftUpperArm', [0.12, 0, -0.62 - Math.sin(t * 10) * 0.12]);
      mix('rightUpperArm', [0.12, 0, 0.62 + Math.sin(t * 10) * 0.12]);
      mix('leftLowerArm', [0.12, 0.2, -0.45]);
      mix('rightLowerArm', [0.12, -0.2, 0.45]);
      lift = Math.abs(Math.sin(t * 7)) * 0.05 * w;
    } else if (gesture === 'thinking') {
      mix('rightUpperArm', [0.28, 0.32, 0.92]);
      mix('rightLowerArm', [0.12, 1.95, 0.25]);
      mix('head', [0.08, 0.04, 0.14]);
    } else if (gesture === 'dance') {
      const beat = Math.sin(t * 6);
      mix('leftUpperArm', [0.1, 0, -0.68 + beat * 0.48]);
      mix('rightUpperArm', [0.1, 0, 0.68 + beat * 0.48]);
      mix('leftLowerArm', [0.1, -0.65, -0.35]);
      mix('rightLowerArm', [0.1, 0.65, 0.35]);
      mix('head', [0, 0, beat * 0.14]);
      lift = Math.abs(Math.sin(t * 6)) * 0.035 * w;
    } else if (gesture === 'jump') {
      lift = Math.sin(Math.PI * Math.min(t / total, 1)) * 0.13;
      mix('leftUpperArm', [0.1, 0, -0.58]);
      mix('rightUpperArm', [0.1, 0, 0.58]);
    }
    if (t >= total) gesture = null;
  }

  for (const [name, r] of Object.entries(pose)) setBone(vrm, name, ...r);
  if (baseSceneY == null) baseSceneY = vrm.scene.position.y;
  vrm.scene.position.y = baseSceneY + lift;
}

let baseYaw = 0;
let baseSceneY = null;

/**
 * Auto-frames the entire VRM body from its bounding box, centered horizontally and
 * lifted cleanly above any bottom chat panel overlap on any screen size.
 */
function autoFrameVrm(resetUserView = false) {
  if (!currentVrm) return;
  if (resetUserView) {
    targetUserYaw = 0;
    userYaw = 0;
    targetUserZoom = 1.0;
    userZoom = 1.0;
  }
  currentVrm.scene.updateMatrixWorld(true);
  modelBounds = new THREE.Box3().setFromObject(currentVrm.scene);
  if (modelBounds.isEmpty()) return;

  const size = new THREE.Vector3();
  const center = new THREE.Vector3();
  modelBounds.getSize(size);
  modelBounds.getCenter(center);

  // Align feet to Y=0 and center X/Z so rotation orbits cleanly in place.
  const offsetX = center.x;
  const offsetY = modelBounds.min.y;
  const offsetZ = center.z;
  currentVrm.scene.position.set(
    currentVrm.scene.position.x - offsetX,
    currentVrm.scene.position.y - offsetY,
    currentVrm.scene.position.z - offsetZ
  );
  baseSceneY = null;
  currentVrm.scene.updateMatrixWorld(true);
  modelBounds.setFromObject(currentVrm.scene);
  modelBounds.getSize(size);
  modelBounds.getCenter(center);

  const w = Math.max(window.innerWidth, 1);
  const h = Math.max(window.innerHeight, 1);
  const aspect = w / h;
  camera.aspect = aspect;
  camera.updateProjectionMatrix();

  const usableHeightFrac = THREE.MathUtils.clamp(1.0 - bottomInsetFraction, 0.42, 1.0);
  const vFov = THREE.MathUtils.degToRad(camera.fov);
  const tanHalfV = Math.tan(vFov / 2);
  const fitHeight = (size.y * 1.14) / (2 * tanHalfV * usableHeightFrac);
  const fitWidth = (size.x * 1.35) / (2 * tanHalfV * aspect);
  baseCameraDistance = THREE.MathUtils.clamp(Math.max(fitHeight, fitWidth), 1.4, 8.5);
  // Shift camera target slightly downward so her full body floats cleanly above the chat panel
  const worldShiftDown = size.y * (1.0 - usableHeightFrac) * 0.52;
  baseLookAtY = center.y - worldShiftDown;
  applyCameraTransform();
}

function applyCameraTransform() {
  const dist = THREE.MathUtils.clamp(baseCameraDistance / userZoom, 0.9, 11.0);
  camera.position.set(0, baseLookAtY + 0.08, dist);
  camera.lookAt(0, baseLookAtY, 0);
}

function registerClip(motionName, clip, sourceLabel) {
  if (!mixer || !clip) return;
  const action = mixer.clipAction(clip);
  action.clampWhenFinished = false;
  action.loop = motionName === 'idle' || motionName === 'walk'
    ? THREE.LoopRepeat
    : THREE.LoopOnce;
  actions[motionName] = action;
  missingFiles.delete(`${motionName}.vrma`);
  loadedFiles[motionName] = sourceLabel;

  if (motionName === activeMotion || (motionName === 'idle' && !activeAction)) {
    crossfadeTo(motionName);
  } else {
    reportStatus(`Loaded ${sourceLabel} for ${motionName}.`);
  }
}

function crossfadeTo(motionName) {
  activeMotion = motionName;
  const next = actions[motionName];

  if (!next) {
    if (activeAction) {
      activeAction.fadeOut(CROSSFADE_SECONDS);
      activeAction = null;
    }
    if (currentVrm) {
      applyCalmStandingPose(currentVrm);
    }
    reportStatus(`Ready (${motionName} clip not loaded — holding calm pose).`);
    return;
  }

  if (next === activeAction) {
    reportStatus();
    return;
  }

  next.reset();
  next.enabled = true;
  next.setEffectiveTimeScale(1);
  next.setEffectiveWeight(1);

  if (activeAction) {
    activeAction.crossFadeTo(next, CROSSFADE_SECONDS, false);
    next.play();
  } else {
    next.fadeIn(CROSSFADE_SECONDS).play();
  }
  activeAction = next;
  reportStatus(`Playing ${motionName}`);
}

let vrmLoadSeq = 0;
let initialLoadPromise = null;

/**
 * Loads the persisted user .vrm from internal app storage first, falling back to bundled yuna.vrm.
 */
async function tryLoadInitialVrm(forceReload = false) {
  if (!forceReload && initialLoadPromise) {
    return initialLoadPromise;
  }
  const run = (async () => {
    try {
      const url = forceReload ? `${SAVED_MODEL_URL}?t=${Date.now()}` : SAVED_MODEL_URL;
      const savedRes = await fetch(url, { method: 'GET', cache: 'no-store' });
      if (savedRes.ok) {
        const buffer = await savedRes.arrayBuffer();
        if (buffer.byteLength > 0) {
          await loadVrmFromArrayBuffer(buffer, 'active_yuna.vrm');
          return;
        }
      }
    } catch (_) {
      // No saved model yet — try bundled fallback
    }

    try {
      const res = await fetch(BUNDLED_MODEL_URL, { method: 'GET' });
      if (res.ok) {
        const buffer = await res.arrayBuffer();
        await loadVrmFromArrayBuffer(buffer, 'yuna.vrm');
        return;
      }
    } catch (_) {
      // No bundled model either
    }

    modelLoaded = false;
    reportStatus('No .vrm loaded yet — upload a .vrm model to make it your main Yuna.');
  })();

  if (!forceReload) {
    initialLoadPromise = run;
    try {
      await run;
    } finally {
      if (initialLoadPromise === run) initialLoadPromise = null;
    }
  } else {
    await run;
  }
}

async function loadVrmFromArrayBuffer(arrayBuffer, fileName) {
  const mySeq = ++vrmLoadSeq;
  const blobUrl = URL.createObjectURL(new Blob([arrayBuffer]));
  try {
    const gltf = await gltfLoader.loadAsync(blobUrl);
    if (mySeq !== vrmLoadSeq) return;
    const vrm = gltf.userData.vrm;
    if (!vrm) {
      throw new Error('Selected file is not a valid VRM model.');
    }

    if (currentVrm) {
      scene.remove(currentVrm.scene);
      VRMUtils.deepDispose(currentVrm.scene);
    }

    if (typeof VRMUtils.removeUnnecessaryVertices === 'function') {
      VRMUtils.removeUnnecessaryVertices(gltf.scene);
    }
    if (typeof VRMUtils.combineSkeletons === 'function') {
      VRMUtils.combineSkeletons(gltf.scene);
    } else if (typeof VRMUtils.removeUnnecessaryJoints === 'function') {
      VRMUtils.removeUnnecessaryJoints(gltf.scene);
    }
    vrm.scene.traverse((obj) => {
      obj.frustumCulled = false;
    });

    // 1. Always rotate VRM 0.x models so she faces the user cleanly.
    if (typeof VRMUtils.rotateVRM0 === 'function') {
      VRMUtils.rotateVRM0(vrm);
    }
    baseYaw = vrm.scene.rotation.y;
    baseSceneY = null;
    gesture = null;

    // 8. Shrink oversized textures for mobile GPU & battery efficiency.
    shrinkLargeTextures(vrm.scene, MAX_TEXTURE_DIM);

    if (vrm.lookAt) {
      vrm.lookAt.target = lookAtTarget;
    }

    scene.add(vrm.scene);
    currentVrm = vrm;
    currentModelName = fileName;
    modelLoaded = true;

    mixer = new THREE.AnimationMixer(vrm.scene);
    mixer.addEventListener('finished', () => {
      if (activeMotion !== 'idle' && activeMotion !== 'walk' && actions.idle) {
        crossfadeTo('idle');
      }
    });

    Object.keys(actions).forEach((k) => delete actions[k]);
    activeAction = null;

    applyCalmStandingPose(vrm);
    autoFrameVrm(true);

    await loadAllBundledAnimations();
    Object.entries(vrmaAssets).forEach(([motion, vrma]) => {
      const clip = createVRMAnimationClip(vrma, vrm);
      registerClip(motion, clip, loadedFiles[motion] || `${motion}.vrma`);
    });

    if (actions.idle) {
      crossfadeTo('idle');
    } else {
      reportStatus(`Loaded ${fileName} (relaxed standing pose active).`);
    }
  } catch (err) {
    reportStatus(`Could not load ${fileName}: ${err?.message || err}`);
  } finally {
    URL.revokeObjectURL(blobUrl);
  }
}

async function loadAllBundledAnimations() {
  if (!currentVrm) return;
  for (const motion of MOTION_NAMES) {
    const fileName = `${motion}.vrma`;
    const url = `${ANIM_BASE_URL}${fileName}`;
    try {
      const res = await fetch(url, { method: 'GET' });
      if (!res.ok) {
        missingFiles.add(fileName);
        continue;
      }
      const buffer = await res.arrayBuffer();
      const gltf = await loadGltfFromBuffer(buffer);
      const vrma = gltf.userData.vrmAnimations?.[0];
      if (vrma) {
        vrmaAssets[motion] = vrma;
        const clip = createVRMAnimationClip(vrma, currentVrm);
        registerClip(motion, clip, fileName);
      } else {
        missingFiles.add(fileName);
      }
    } catch (_) {
      missingFiles.add(fileName);
    }
  }
}

function loadGltfFromBuffer(arrayBuffer) {
  return new Promise((resolve, reject) => {
    const blobUrl = URL.createObjectURL(new Blob([arrayBuffer]));
    gltfLoader.load(
      blobUrl,
      (gltf) => {
        URL.revokeObjectURL(blobUrl);
        resolve(gltf);
      },
      undefined,
      (err) => {
        URL.revokeObjectURL(blobUrl);
        reject(err);
      }
    );
  });
}

/**
 * 2 & 3. Official three-vrm loadMixamoAnimation retargeting with:
 * - VRM 0.x quaternion & position axis correction
 * - World-space hips height scaling
 * - Hips X and Z locked to 0 so walking stays in place.
 */
function loadMixamoAnimationFromBuffer(arrayBuffer, vrm) {
  const asset = fbxLoader.parse(arrayBuffer, '');
  const clip = THREE.AnimationClip.findByName(asset.animations, 'mixamo.com')
    || asset.animations[0];
  if (!clip) throw new Error('No animation clip found inside Mixamo FBX.');

  const tracks = [];
  const restRotationInverse = new THREE.Quaternion();
  const parentRestWorldRotation = new THREE.Quaternion();
  const _quatA = new THREE.Quaternion();
  const _vec3 = new THREE.Vector3();

  // Official hips height ratio calculation
  const motionHips = asset.getObjectByName('mixamorigHips')
    || asset.getObjectByName('mixamorig:Hips');
  const motionHipsHeight = motionHips ? Math.max(Math.abs(motionHips.position.y), 1e-4) : 100;
  const vrmHipsNode = vrm.humanoid?.getNormalizedBoneNode('hips');
  const vrmHipsY = vrmHipsNode ? vrmHipsNode.getWorldPosition(_vec3).y : 0.9;
  const vrmRootY = vrm.scene.getWorldPosition(_vec3).y;
  const vrmHipsHeight = Math.max(Math.abs(vrmHipsY - vrmRootY), 0.1);
  const hipsPositionScale = vrmHipsHeight / motionHipsHeight;

  const isVrm0 = vrm.meta?.metaVersion === '0';

  clip.tracks.forEach((track) => {
    const trackSplitted = track.name.split('.');
    const mixamoRigName = trackSplitted[0];
    const normalizedRigName = mixamoRigName.replace(/^mixamorig\d*:/, 'mixamorig');
    const vrmBoneName = mixamoVRMRigMap[normalizedRigName];
    const vrmNodeName = vrm.humanoid?.getNormalizedBoneNode(vrmBoneName)?.name;
    const mixamoRigNode = asset.getObjectByName(mixamoRigName);

    if (vrmNodeName != null && mixamoRigNode != null) {
      const propertyName = trackSplitted[1];

      mixamoRigNode.getWorldQuaternion(restRotationInverse).invert();
      if (mixamoRigNode.parent) {
        mixamoRigNode.parent.getWorldQuaternion(parentRestWorldRotation);
      } else {
        parentRestWorldRotation.identity();
      }

      if (track instanceof THREE.QuaternionKeyframeTrack && propertyName === 'quaternion') {
        const values = track.values.slice();
        for (let i = 0; i < values.length; i += 4) {
          const flatQuaternion = values.slice(i, i + 4);
          _quatA.fromArray(flatQuaternion);
          _quatA.premultiply(parentRestWorldRotation).multiply(restRotationInverse);
          _quatA.toArray(flatQuaternion);
          flatQuaternion.forEach((v, index) => {
            values[index + i] = v;
          });
        }
        tracks.push(
          new THREE.QuaternionKeyframeTrack(
            `${vrmNodeName}.${propertyName}`,
            track.times,
            values.map((v, i) => (isVrm0 && i % 2 === 0 ? -v : v))
          )
        );
      } else if (
        track instanceof THREE.VectorKeyframeTrack &&
        propertyName === 'position' &&
        vrmBoneName === 'hips'
      ) {
        const scaled = track.values.map((v, i) => {
          const axis = i % 3;
          // 3. Lock hips X (0) and Z (2) so walking/motions stay in place.
          if (axis === 0 || axis === 2) return 0;
          return v * hipsPositionScale;
        });
        tracks.push(
          new THREE.VectorKeyframeTrack(`${vrmNodeName}.${propertyName}`, track.times, scaled)
        );
      }
    }
  });

  return new THREE.AnimationClip('vrmAnimation', clip.duration, tracks);
}

function base64ToArrayBuffer(base64) {
  const binary = atob(base64);
  const len = binary.length;
  const bytes = new Uint8Array(len);
  for (let i = 0; i < len; i++) {
    bytes[i] = binary.charCodeAt(i);
  }
  return bytes.buffer;
}

function applyMoodExpressions(vrm, delta) {
  const em = vrm.expressionManager;
  if (!em) return;
  const targets = {
    happy: 0,
    angry: 0,
    sad: 0,
    relaxed: 0,
    surprised: 0,
  };
  switch (currentMood) {
    case 'happy':
    case 'cheering':
      targets.happy = 0.85;
      break;
    case 'thinking':
      targets.relaxed = 0.45;
      break;
    case 'surprised':
      targets.surprised = 0.8;
      break;
    case 'sleepy':
      targets.relaxed = 0.9;
      break;
    default:
      break;
  }
  const lerpK = 1 - Math.exp(-8 * delta);
  for (const [name, targetVal] of Object.entries(targets)) {
    const prev = em.getValue(name) || 0;
    em.setValue(name, THREE.MathUtils.lerp(prev, targetVal, lerpK));
  }
}

// Public bridge invoked from Android Jetpack Compose
window.YunaStage = {
  playMotion(name) {
    if (!actions[name] && startGesture(name)) return;
    if (!MOTION_NAMES.includes(name)) return;
    gesture = null;
    crossfadeTo(name);
  },
  setMood(moodName) {
    currentMood = (moodName || 'idle').toLowerCase();
  },
  setLookTarget(nx, ny) {
    lookTarget.set(
      THREE.MathUtils.clamp(nx, -1, 1),
      THREE.MathUtils.clamp(ny, -1, 1)
    );
  },
  setVoiceVolume(level) {
    mouthVolume = THREE.MathUtils.clamp(level, 0, 1);
  },
  setBottomInsetFraction(frac) {
    const clamped = THREE.MathUtils.clamp(frac || 0, 0, 0.55);
    if (Math.abs(clamped - bottomInsetFraction) > 0.005) {
      bottomInsetFraction = clamped;
      autoFrameVrm(false);
    }
  },
  resetView() {
    autoFrameVrm(true);
  },
  loadSavedVrm() {
    if (initialLoadPromise) {
      return initialLoadPromise;
    }
    return tryLoadInitialVrm(true);
  },
  loadVrmBase64(fileName, base64) {
    loadVrmFromArrayBuffer(base64ToArrayBuffer(base64), fileName);
  },
  async loadAnimationBase64(motionName, fileName, base64) {
    if (!currentVrm) {
      reportStatus('Load a .vrm model first before loading animations.');
      return;
    }
    try {
      const buffer = base64ToArrayBuffer(base64);
      const lower = fileName.toLowerCase();
      if (lower.endsWith('.fbx')) {
        const clip = loadMixamoAnimationFromBuffer(buffer, currentVrm);
        registerClip(motionName, clip, fileName);
      } else {
        const gltf = await loadGltfFromBuffer(buffer);
        const vrma = gltf.userData.vrmAnimations?.[0];
        if (!vrma) throw new Error('No VRMAnimation found in file.');
        vrmaAssets[motionName] = vrma;
        const clip = createVRMAnimationClip(vrma, currentVrm);
        registerClip(motionName, clip, fileName);
      }
      crossfadeTo(motionName);
    } catch (err) {
      reportStatus(`Failed to load ${fileName}: ${err?.message || err}`);
    }
  },
  pause() {
    isPaused = true;
    if (rafId != null) {
      cancelAnimationFrame(rafId);
      rafId = null;
    }
  },
  resume() {
    if (!isPaused) return;
    isPaused = false;
    lastFrameMs = performance.now();
    scheduleNextFrame();
  },
  getStatus() {
    reportStatus();
  },
};

// 5. Touch controls: one-finger drag rotates, pinch zooms, double-tap resets to front.
const activePointers = new Map();
let lastDragX = null;
let lastPinchDist = null;
let lastTapAtMs = 0;
let pointerDownPos = null;
let pointerMoved = false;

function pointerDistance() {
  const pts = Array.from(activePointers.values());
  if (pts.length < 2) return 0;
  return Math.hypot(pts[0].x - pts[1].x, pts[0].y - pts[1].y);
}

canvas.addEventListener('pointerdown', (e) => {
  activePointers.set(e.pointerId, { x: e.clientX, y: e.clientY });
  if (activePointers.size === 1) {
    lastDragX = e.clientX;
    pointerDownPos = { x: e.clientX, y: e.clientY };
    pointerMoved = false;
    lastPinchDist = null;
  } else if (activePointers.size === 2) {
    lastDragX = null;
    lastPinchDist = pointerDistance();
    pointerMoved = true;
  }
  const nx = (e.clientX / Math.max(window.innerWidth, 1)) * 2 - 1;
  const ny = -((e.clientY / Math.max(window.innerHeight, 1)) * 2 - 1);
  window.YunaStage.setLookTarget(nx, ny);
});

canvas.addEventListener('pointermove', (e) => {
  if (activePointers.has(e.pointerId)) {
    activePointers.set(e.pointerId, { x: e.clientX, y: e.clientY });
  }
  const nx = (e.clientX / Math.max(window.innerWidth, 1)) * 2 - 1;
  const ny = -((e.clientY / Math.max(window.innerHeight, 1)) * 2 - 1);
  window.YunaStage.setLookTarget(nx, ny);

  if (activePointers.size === 1 && lastDragX != null) {
    const dx = e.clientX - lastDragX;
    lastDragX = e.clientX;
    if (pointerDownPos && Math.hypot(e.clientX - pointerDownPos.x, e.clientY - pointerDownPos.y) > 8) {
      pointerMoved = true;
    }
    targetUserYaw += dx * 0.011;
  } else if (activePointers.size >= 2) {
    const dist = pointerDistance();
    if (lastPinchDist != null && lastPinchDist > 10) {
      const ratio = dist / lastPinchDist;
      targetUserZoom = THREE.MathUtils.clamp(targetUserZoom * ratio, 0.65, 2.35);
    }
    lastPinchDist = dist;
  }
});

function handlePointerEnd(e) {
  activePointers.delete(e.pointerId);
  if (activePointers.size === 0) {
    if (!pointerMoved) {
      const now = performance.now();
      if (now - lastTapAtMs < 320) {
        autoFrameVrm(true);
        lastTapAtMs = 0;
      } else {
        lastTapAtMs = now;
        // Head: she is pleased. Body: she waves. Legs: she jumps.
        const height = (e.target?.clientHeight || window.innerHeight) || 1;
        const y = (e.offsetY ?? height / 2) / height;
        window.YunaStage.playMotion(y < 0.33 ? 'happy' : y < 0.66 ? 'wave' : 'jump');
      }
    }
    lastDragX = null;
    lastPinchDist = null;
    pointerDownPos = null;
  } else if (activePointers.size === 1) {
    const remaining = Array.from(activePointers.values())[0];
    lastDragX = remaining.x;
    lastPinchDist = null;
  }
}

canvas.addEventListener('pointerup', handlePointerEnd);
canvas.addEventListener('pointercancel', handlePointerEnd);

document.addEventListener('visibilitychange', () => {
  if (document.hidden) {
    window.YunaStage.pause();
  } else {
    window.YunaStage.resume();
  }
});

window.addEventListener('resize', () => {
  renderer.setSize(window.innerWidth, window.innerHeight);
  autoFrameVrm(false);
});

function scheduleNextFrame() {
  if (isPaused || rafId != null) return;
  rafId = requestAnimationFrame(animate);
}

function animate(nowMs) {
  rafId = null;
  if (isPaused) return;
  scheduleNextFrame();

  // 8. Cap frame rate to 30 FPS for battery & thermal efficiency
  if (nowMs - lastFrameMs < FRAME_INTERVAL_MS) return;
  const delta = Math.min((nowMs - lastFrameMs) / 1000, 0.08);
  lastFrameMs = nowMs;
  elapsedSec += Math.max(delta, 0);

  if (mixer) {
    mixer.update(delta);
  }

  if (currentVrm) {
    // Keep hips X/Z firmly centered even on clips without explicit position tracks
    const hipsNode = currentVrm.humanoid?.getNormalizedBoneNode('hips');
    if (hipsNode && activeMotion === 'walk') {
      hipsNode.position.x = 0;
      hipsNode.position.z = 0;
    }

    // Smooth one-finger rotation & pinch zoom
    const viewLerp = 1 - Math.exp(-10 * delta);
    userYaw = THREE.MathUtils.lerp(userYaw, targetUserYaw, viewLerp);
    userZoom = THREE.MathUtils.lerp(userZoom, targetUserZoom, viewLerp);
    currentVrm.scene.rotation.y = baseYaw + userYaw;
    applyCameraTransform();

    // 6. Subtle breathing & weight sway when no idle clip is playing
    if (!activeAction) {
      applyGesture(currentVrm, delta);
      const spine = currentVrm.humanoid?.getNormalizedBoneNode('spine');
      const chest = currentVrm.humanoid?.getNormalizedBoneNode('chest');
      const hips = currentVrm.humanoid?.getNormalizedBoneNode('hips');
      if (spine) spine.rotation.x = Math.sin(elapsedSec * 1.6) * 0.016;
      if (chest) chest.rotation.x = Math.sin(elapsedSec * 1.6 - 0.3) * 0.012;
      if (hips) hips.rotation.z = Math.sin(elapsedSec * 0.75) * 0.01;
    }

    // Smooth eye & head tracking toward finger/touch
    lookCurrent.x = THREE.MathUtils.lerp(lookCurrent.x, lookTarget.x, 1 - Math.exp(-6 * delta));
    lookCurrent.y = THREE.MathUtils.lerp(lookCurrent.y, lookTarget.y, 1 - Math.exp(-6 * delta));
    const head = currentVrm.humanoid?.getNormalizedBoneNode('head');
    if (head) {
      const maxYaw = THREE.MathUtils.degToRad(24);
      const maxPitch = THREE.MathUtils.degToRad(12);
      const gazeYaw = THREE.MathUtils.clamp(lookCurrent.x * maxYaw, -maxYaw, maxYaw);
      const gazePitch = THREE.MathUtils.clamp(-lookCurrent.y * maxPitch, -maxPitch, maxPitch);
      head.rotation.y = THREE.MathUtils.clamp(head.rotation.y + gazeYaw * 0.55, -maxYaw, maxYaw);
      head.rotation.x = THREE.MathUtils.clamp(head.rotation.x + gazePitch * 0.55 * sideSign(currentVrm), -maxPitch, maxPitch);
    }
    lookAtTarget.position.set(
      lookCurrent.x * 0.65,
      baseLookAtY + 0.35 + lookCurrent.y * 0.35,
      2.0
    );

    // Random natural blinking every 2–6s
    if (nowMs >= nextBlinkAt) {
      blinkTimer = 0;
      nextBlinkAt = nowMs + randMs(2000, 6000);
    }
    let blinkWeight = 0;
    if (currentMood === 'sleepy') {
      blinkWeight = 0.85;
    } else if (blinkTimer >= 0) {
      blinkTimer += delta;
      if (blinkTimer < 0.08) blinkWeight = blinkTimer / 0.08;
      else if (blinkTimer < 0.14) blinkWeight = 1;
      else if (blinkTimer < 0.24) blinkWeight = 1 - (blinkTimer - 0.14) / 0.1;
      else blinkTimer = -1;
    }
    currentVrm.expressionManager?.setValue('blink', blinkWeight);

    // App-driven mood expressions & voice lip-sync
    applyMoodExpressions(currentVrm, delta);
    mouthSmooth = THREE.MathUtils.lerp(mouthSmooth, mouthVolume, 1 - Math.exp(-16 * delta));
    currentVrm.expressionManager?.setValue('aa', mouthSmooth);

    // Always update VRM after mixer for hair/skirt springBone physics
    currentVrm.update(delta);
  }

  renderer.render(scene, camera);
}

if (window.YunaAndroid && typeof window.YunaAndroid.onStageReady === 'function') {
  window.YunaAndroid.onStageReady();
}
tryLoadInitialVrm(false);
lastFrameMs = performance.now();
scheduleNextFrame();
