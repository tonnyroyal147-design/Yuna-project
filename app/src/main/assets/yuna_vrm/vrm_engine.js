import * as THREE from 'three';
import { GLTFLoader } from 'three/addons/loaders/GLTFLoader.js';
import { FBXLoader } from 'three/addons/loaders/FBXLoader.js';
import { VRMLoaderPlugin, VRMUtils } from '@pixiv/three-vrm';
import {
  VRMAnimationLoaderPlugin,
  createVRMAnimationClip,
} from '@pixiv/three-vrm-animation';

const MOTION_NAMES = ['idle', 'walk', 'wave', 'happy', 'thinking'];
const CROSSFADE_SECONDS = 0.3;
const ANIM_BASE_URL = './public/animations/';
const MODEL_URL = './public/yuna.vrm';

// Standard Mixamo rig bone name -> VRM humanoid bone name mapping
const MIXAMO_TO_VRM = {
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
  mixamorigRightShoulder: 'rightShoulder',
  mixamorigRightArm: 'rightUpperArm',
  mixamorigRightForeArm: 'rightLowerArm',
  mixamorigRightHand: 'rightHand',
  mixamorigLeftUpLeg: 'leftUpperLeg',
  mixamorigLeftLeg: 'leftLowerLeg',
  mixamorigLeftFoot: 'leftFoot',
  mixamorigLeftToeBase: 'leftToes',
  mixamorigRightUpLeg: 'rightUpperLeg',
  mixamorigRightLeg: 'rightLowerLeg',
  mixamorigRightFoot: 'rightFoot',
  mixamorigRightToeBase: 'rightToes',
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
};

const canvas = document.getElementById('stage');
const renderer = new THREE.WebGLRenderer({ canvas, alpha: true, antialias: true });
renderer.setPixelRatio(Math.min(window.devicePixelRatio || 1, 2));
renderer.outputColorSpace = THREE.SRGBColorSpace;
renderer.setSize(window.innerWidth, window.innerHeight);

const scene = new THREE.Scene();
const camera = new THREE.PerspectiveCamera(30, window.innerWidth / window.innerHeight, 0.1, 20);
camera.position.set(0, 1.18, 3.1);
camera.lookAt(0, 0.96, 0);

const hemiLight = new THREE.HemisphereLight(0xf3ebff, 0x3b2d59, 1.25);
scene.add(hemiLight);
const keyLight = new THREE.DirectionalLight(0xffffff, 1.6);
keyLight.position.set(1.8, 3.2, 2.4);
scene.add(keyLight);
const rimLight = new THREE.DirectionalLight(0x9ef5dc, 0.95);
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

const lookAtTarget = new THREE.Object3D();
lookAtTarget.position.set(0, 1.25, 1.8);
scene.add(lookAtTarget);

const actions = {};
const vrmaAssets = {};
const missingFiles = new Set(MOTION_NAMES.map((m) => `${m}.vrma`));
const loadedFiles = {};

// Natural blink state (random every 2–6 seconds)
let nextBlinkAt = performance.now() + randMs(2000, 6000);
let blinkTimer = -1;

// Smooth cursor/touch head & eye tracking with clamped angles
const lookTarget = new THREE.Vector2(0, 0);
const lookCurrent = new THREE.Vector2(0, 0);
let mouthVolume = 0;
let mouthSmooth = 0;
let elapsedSec = 0;

// Walk travel state (only used when real walk.vrma or uploaded Mixamo walk FBX is loaded)
let walkTargetX = 0;
let walkCurrentSpeed = 0;
let walkActive = false;
let yawCurrent = 0;
const WALK_MAX_SPEED = 0.85; // calibrated to standard walk cycle stride

function randMs(min, max) {
  return min + Math.random() * (max - min);
}

function reportStatus(extraMessage = '') {
  const payload = {
    modelLoaded,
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

function applyCalmStandingPose(vrm) {
  // Neutral relaxed arm posture close to sides when idle.vrma is missing.
  // No procedural walking or swinging rotations are invented.
  const leftUpper = vrm.humanoid?.getNormalizedBoneNode('leftUpperArm');
  const rightUpper = vrm.humanoid?.getNormalizedBoneNode('rightUpperArm');
  const leftLower = vrm.humanoid?.getNormalizedBoneNode('leftLowerArm');
  const rightLower = vrm.humanoid?.getNormalizedBoneNode('rightLowerArm');
  if (leftUpper) leftUpper.rotation.set(0, 0, -1.28);
  if (rightUpper) rightUpper.rotation.set(0, 0, 1.28);
  if (leftLower) leftLower.rotation.set(0, 0, -0.10);
  if (rightLower) rightLower.rotation.set(0, 0, 0.10);
  vrm.update(0);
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

  // If the requested motion file is missing, keep calm standing pose and NEVER invent a walk.
  if (!next) {
    walkActive = false;
    walkCurrentSpeed = 0;
    if (activeAction) {
      activeAction.fadeOut(CROSSFADE_SECONDS);
      activeAction = null;
    }
    if (currentVrm) {
      applyCalmStandingPose(currentVrm);
    }
    reportStatus(`Missing ${motionName}.vrma — holding calm standing pose.`);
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

  if (motionName === 'walk') {
    walkTargetX = walkTargetX >= 0 ? -0.75 : 0.75;
    walkActive = true;
  } else {
    walkActive = false;
  }

  reportStatus(`Playing ${motionName}`);
}

async function tryLoadBundledVrm() {
  try {
    const res = await fetch(MODEL_URL, { method: 'GET' });
    if (!res.ok) {
      modelLoaded = false;
      reportStatus('Missing yuna.vrm — upload a VRM model in the Test Panel.');
      return;
    }
    const buffer = await res.arrayBuffer();
    await loadVrmFromArrayBuffer(buffer, 'yuna.vrm');
  } catch (_) {
    modelLoaded = false;
    reportStatus('Missing yuna.vrm — upload a VRM model in the Test Panel.');
  }
}

async function loadVrmFromArrayBuffer(arrayBuffer, fileName) {
  const blobUrl = URL.createObjectURL(new Blob([arrayBuffer]));
  try {
    const gltf = await gltfLoader.loadAsync(blobUrl);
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

    // Face the camera cleanly and connect lookAt target for eye tracking
    if (typeof VRMUtils.rotateVRM0 === 'function') {
      VRMUtils.rotateVRM0(vrm);
    }
    if (vrm.lookAt) {
      vrm.lookAt.target = lookAtTarget;
    }
    scene.add(vrm.scene);
    currentVrm = vrm;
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

    // Load any bundled .vrma files from /public/animations/
    await loadAllBundledAnimations();
    // Apply any previously uploaded .vrma assets
    Object.entries(vrmaAssets).forEach(([motion, vrma]) => {
      const clip = createVRMAnimationClip(vrma, vrm);
      registerClip(motion, clip, loadedFiles[motion] || `${motion}.vrma`);
    });

    if (actions.idle) {
      crossfadeTo('idle');
    } else {
      reportStatus(`Loaded ${fileName}. Missing animation files shown below.`);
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

// Retargets a Mixamo FBX AnimationClip onto VRM humanoid normalized bones
function retargetMixamoClip(fbxGroup, vrm) {
  const sourceClip = THREE.AnimationClip.findByName(fbxGroup.animations, 'mixamo.com')
    || fbxGroup.animations[0];
  if (!sourceClip) throw new Error('No animation track found inside FBX.');

  const tracks = [];
  const restRotationInverse = new THREE.Quaternion();
  const parentRestWorldRotation = new THREE.Quaternion();
  const quat = new THREE.Quaternion();
  const vec = new THREE.Vector3();

  // Compute hips scale ratio between Mixamo skeleton and VRM rig
  const mixamoHips = fbxGroup.getObjectByName('mixamorigHips')
    || fbxGroup.getObjectByName('mixamorig:Hips');
  const vrmHips = vrm.humanoid?.getNormalizedBoneNode('hips');
  const mixamoHipsHeight = mixamoHips ? Math.max(Math.abs(mixamoHips.position.y), 1) : 100;
  const vrmHipsHeight = vrmHips ? Math.max(Math.abs(vrmHips.position.y), 0.2) : 1;
  const hipsScale = vrmHipsHeight / mixamoHipsHeight;

  sourceClip.tracks.forEach((track) => {
    const dotIdx = track.name.indexOf('.');
    if (dotIdx === -1) return;
    const rawBone = track.name.slice(0, dotIdx);
    const property = track.name.slice(dotIdx + 1);
    const normalizedBone = rawBone.replace(/^mixamorig\d*:/, 'mixamorig');
    const vrmBoneName = MIXAMO_TO_VRM[normalizedBone];
    if (!vrmBoneName) return;

    const vrmNode = vrm.humanoid?.getNormalizedBoneNode(vrmBoneName);
    const mixamoNode = fbxGroup.getObjectByName(rawBone);
    if (!vrmNode || !mixamoNode) return;

    if (track instanceof THREE.QuaternionKeyframeTrack && property === 'quaternion') {
      mixamoNode.getWorldQuaternion(restRotationInverse).invert();
      if (mixamoNode.parent) {
        mixamoNode.parent.getWorldQuaternion(parentRestWorldRotation);
      } else {
        parentRestWorldRotation.identity();
      }

      const values = new Float32Array(track.values.length);
      for (let i = 0; i < track.values.length; i += 4) {
        quat.fromArray(track.values, i);
        quat.premultiply(parentRestWorldRotation).multiply(restRotationInverse);
        if (vrm.meta?.metaVersion === '0') {
          quat.x = -quat.x;
          quat.z = -quat.z;
        }
        quat.toArray(values, i);
      }
      tracks.push(new THREE.QuaternionKeyframeTrack(`${vrmNode.name}.quaternion`, track.times, values));
    } else if (track instanceof THREE.VectorKeyframeTrack && property === 'position' && vrmBoneName === 'hips') {
      const values = new Float32Array(track.values.length);
      for (let i = 0; i < track.values.length; i += 3) {
        vec.fromArray(track.values, i).multiplyScalar(hipsScale);
        if (vrm.meta?.metaVersion === '0') {
          vec.x = -vec.x;
          vec.z = -vec.z;
        }
        vec.toArray(values, i);
      }
      tracks.push(new THREE.VectorKeyframeTrack(`${vrmNode.name}.position`, track.times, values));
    }
  });

  return new THREE.AnimationClip(sourceClip.name, sourceClip.duration, tracks);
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

// Public bridge invoked from Android Jetpack Compose
window.YunaStage = {
  playMotion(name) {
    if (!MOTION_NAMES.includes(name)) return;
    crossfadeTo(name);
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
        const group = fbxLoader.parse(buffer, '');
        const clip = retargetMixamoClip(group, currentVrm);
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
  getStatus() {
    reportStatus();
  },
};

// Pointer gaze tracking directly inside the WebView
window.addEventListener('pointermove', (e) => {
  const nx = (e.clientX / window.innerWidth) * 2 - 1;
  const ny = -((e.clientY / window.innerHeight) * 2 - 1);
  window.YunaStage.setLookTarget(nx, ny);
});

window.addEventListener('resize', () => {
  camera.aspect = window.innerWidth / window.innerHeight;
  camera.updateProjectionMatrix();
  renderer.setSize(window.innerWidth, window.innerHeight);
});

const clock = new THREE.Clock();

function animate() {
  requestAnimationFrame(animate);
  const delta = Math.min(clock.getDelta(), 0.05);
  elapsedSec += delta;
  const now = performance.now();

  if (mixer) {
    // 1. Always update mixer FIRST
    mixer.update(delta);
  }

  if (currentVrm) {
    // Walk travel: turn smoothly toward direction, ease in/out, match speed to steps, face forward on stop
    if (walkActive && actions.walk) {
      const dx = walkTargetX - currentVrm.scene.position.x;
      const dist = Math.abs(dx);
      if (dist > 0.03) {
        const dir = dx > 0 ? 1 : -1;
        const desiredYaw = dir > 0 ? Math.PI * 0.42 : -Math.PI * 0.42;
        yawCurrent = THREE.MathUtils.lerp(yawCurrent, desiredYaw, 1 - Math.exp(-5 * delta));
        const targetSpeed = Math.min(WALK_MAX_SPEED, dist * 1.6);
        walkCurrentSpeed = THREE.MathUtils.lerp(walkCurrentSpeed, targetSpeed, 1 - Math.exp(-6 * delta));
        currentVrm.scene.position.x += dir * walkCurrentSpeed * delta;
        actions.walk.setEffectiveTimeScale(THREE.MathUtils.clamp(walkCurrentSpeed / WALK_MAX_SPEED, 0.4, 1.15));
      } else {
        walkActive = false;
        walkCurrentSpeed = THREE.MathUtils.lerp(walkCurrentSpeed, 0, 1 - Math.exp(-8 * delta));
        if (actions.idle) crossfadeTo('idle');
      }
    } else {
      walkCurrentSpeed = THREE.MathUtils.lerp(walkCurrentSpeed, 0, 1 - Math.exp(-8 * delta));
      // Turn smoothly back to face the user when stopped
      yawCurrent = THREE.MathUtils.lerp(yawCurrent, 0, 1 - Math.exp(-4.5 * delta));
    }
    currentVrm.scene.rotation.y = yawCurrent;

    // Soft breathing & subtle weight shift when holding calm standing pose (no arm/leg swing)
    if (!activeAction && !walkActive) {
      const spine = currentVrm.humanoid?.getNormalizedBoneNode('spine');
      const chest = currentVrm.humanoid?.getNormalizedBoneNode('chest');
      const hips = currentVrm.humanoid?.getNormalizedBoneNode('hips');
      if (spine) spine.rotation.x = Math.sin(elapsedSec * 1.8) * 0.018;
      if (chest) chest.rotation.x = Math.sin(elapsedSec * 1.8 - 0.3) * 0.014;
      if (hips) hips.rotation.z = Math.sin(elapsedSec * 0.85) * 0.012;
    }

    // Smooth limited head & eye tracking toward cursor/touch
    lookCurrent.x = THREE.MathUtils.lerp(lookCurrent.x, lookTarget.x, 1 - Math.exp(-6 * delta));
    lookCurrent.y = THREE.MathUtils.lerp(lookCurrent.y, lookTarget.y, 1 - Math.exp(-6 * delta));
    const head = currentVrm.humanoid?.getNormalizedBoneNode('head');
    if (head) {
      const maxYaw = THREE.MathUtils.degToRad(26);
      const maxPitch = THREE.MathUtils.degToRad(14);
      const gazeYaw = THREE.MathUtils.clamp(lookCurrent.x * maxYaw, -maxYaw, maxYaw);
      const gazePitch = THREE.MathUtils.clamp(-lookCurrent.y * maxPitch, -maxPitch, maxPitch);
      head.rotation.y = THREE.MathUtils.clamp(head.rotation.y + gazeYaw * 0.65, -maxYaw, maxYaw);
      head.rotation.x = THREE.MathUtils.clamp(head.rotation.x + gazePitch * 0.65, -maxPitch, maxPitch);
    }
    lookAtTarget.position.set(
      currentVrm.scene.position.x + lookCurrent.x * 0.65,
      1.25 + lookCurrent.y * 0.35,
      1.8
    );

    // Random blinking every 2 to 6 seconds
    if (now >= nextBlinkAt) {
      blinkTimer = 0;
      nextBlinkAt = now + randMs(2000, 6000);
    }
    let blinkWeight = 0;
    if (blinkTimer >= 0) {
      blinkTimer += delta;
      if (blinkTimer < 0.08) blinkWeight = blinkTimer / 0.08;
      else if (blinkTimer < 0.14) blinkWeight = 1;
      else if (blinkTimer < 0.24) blinkWeight = 1 - (blinkTimer - 0.14) / 0.1;
      else blinkTimer = -1;
    }
    currentVrm.expressionManager?.setValue('blink', blinkWeight);

    // Voice-volume lip-sync
    mouthSmooth = THREE.MathUtils.lerp(mouthSmooth, mouthVolume, 1 - Math.exp(-16 * delta));
    currentVrm.expressionManager?.setValue('aa', mouthSmooth);

    // 2. Always call vrm.update(delta) AFTER mixer.update(delta) for hair & skirt springBone physics
    currentVrm.update(delta);
  }

  renderer.render(scene, camera);
}

tryLoadBundledVrm();
animate();
