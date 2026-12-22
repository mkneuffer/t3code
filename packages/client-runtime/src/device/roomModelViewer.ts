/// <reference types="webxr" />
import {
  AmbientLight,
  Box3,
  BufferGeometry,
  CanvasTexture,
  DirectionalLight,
  Group,
  Line,
  LineBasicMaterial,
  Matrix4,
  Mesh,
  MeshBasicMaterial,
  PerspectiveCamera,
  PlaneGeometry,
  PMREMGenerator,
  Raycaster,
  Scene,
  SRGBColorSpace,
  Vector3,
  WebGLRenderer,
} from "three";
import { RoomEnvironment } from "three/addons/environments/RoomEnvironment.js";
import { loadDeviceModel } from "./modelScene.ts";
import { createRenderScheduler } from "./renderScheduler.ts";

const ROOM_MODEL_SIZE_M = 0.4;
const ROOM_MODEL_POSITION = new Vector3(0, -0.15, -0.8);
const MIN_PITCH = -Math.PI / 2;
const MAX_PITCH = Math.PI / 2;

export interface RoomModelViewer {
  readonly resize: (width: number, height: number, pixelRatio: number) => void;
  /** Turns the model by a pointer drag, in pixels. */
  readonly orbit: (x: number, y: number) => void;
  readonly zoom: (factor: number) => void;
  /**
   * Places the model in the room over passthrough. Call from a click, since the browser
   * only starts an immersive session on a user gesture. Resolves when the session ends.
   */
  readonly viewInRoom: (exitLabel: string) => Promise<void>;
  readonly dispose: () => void;
}

function exitButton(label: string): Mesh {
  const canvas = document.createElement("canvas");
  canvas.width = 256;
  canvas.height = 96;
  const context = canvas.getContext("2d");
  if (context !== null) {
    context.fillStyle = "rgba(10, 10, 10, 0.92)";
    context.beginPath();
    context.roundRect(2, 2, 252, 92, 24);
    context.fill();
    context.fillStyle = "#fafafa";
    context.font = "500 44px system-ui, sans-serif";
    context.textAlign = "center";
    context.textBaseline = "middle";
    context.fillText(label, 128, 50, 220);
  }
  const texture = new CanvasTexture(canvas);
  texture.colorSpace = SRGBColorSpace;
  return new Mesh(
    new PlaneGeometry(0.16, 0.06),
    new MeshBasicMaterial({ map: texture, transparent: true }),
  );
}

/** Shows a glTF model that can be turned in the page and placed in the room on a headset. */
export async function createRoomModelViewer(options: {
  readonly canvas: HTMLCanvasElement;
  readonly url: string;
  readonly signal: AbortSignal;
}): Promise<RoomModelViewer> {
  const model = await loadDeviceModel({ url: options.url }, options.signal);
  const renderer = new WebGLRenderer({
    canvas: options.canvas,
    alpha: true,
    antialias: true,
    powerPreference: "low-power",
  });
  renderer.outputColorSpace = SRGBColorSpace;
  const scene = new Scene();
  const generator = new PMREMGenerator(renderer);
  const room = new RoomEnvironment();
  const environment = generator.fromScene(room, 0.04);
  room.dispose();
  generator.dispose();
  scene.environment = environment.texture;
  const key = new DirectionalLight(0xffffff, 3);
  key.position.set(2, 4, 3);
  scene.add(new AmbientLight(0xffffff, 1.2), key);

  // The model is centred and scaled to one unit, so framing does not depend on its own units.
  const bounds = new Box3().setFromObject(model.asset);
  const size = bounds.getSize(new Vector3());
  const scale = 1 / (Math.max(size.x, size.y, size.z) || 1);
  model.asset.position.copy(bounds.getCenter(new Vector3())).multiplyScalar(-scale);
  model.asset.scale.setScalar(scale);
  const pivot = new Group();
  pivot.add(model.asset);
  scene.add(pivot);

  const camera = new PerspectiveCamera(35, 1, 0.05, 50);
  let zoom = 1;
  // Far enough that the model's bounding sphere fits the narrower side of the view.
  const frame = () => {
    const halfFov = (camera.fov * Math.PI) / 360;
    camera.position.set(0, 0, (zoom * 0.75) / Math.sin(halfFov) / Math.min(1, camera.aspect));
  };
  frame();
  const scheduler = createRenderScheduler(() => {
    if (!renderer.xr.isPresenting) renderer.render(scene, camera);
  });

  const viewInRoom = async (exitLabel: string) => {
    const xr = navigator.xr;
    if (xr === undefined) throw new Error("WebXR is not available.");
    const session = await xr.requestSession("immersive-ar", {
      optionalFeatures: ["hand-tracking"],
    });
    const pageTransform = pivot.matrix.clone();
    renderer.xr.enabled = true;
    renderer.xr.setReferenceSpaceType("local");
    await renderer.xr.setSession(session);

    pivot.position.copy(ROOM_MODEL_POSITION);
    pivot.rotation.set(0, 0, 0);
    pivot.scale.setScalar(ROOM_MODEL_SIZE_M);
    const exit = exitButton(exitLabel);
    exit.position.set(0, ROOM_MODEL_POSITION.y - ROOM_MODEL_SIZE_M / 2 - 0.08, -0.8);
    scene.add(exit);

    const raycaster = new Raycaster();
    const rayMatrix = new Matrix4();
    const grabbing = new Set<Group>();
    let pinchStart: { readonly distance: number; readonly scale: number } | null = null;
    const hands = [0, 1].map((index) => {
      const hand = renderer.xr.getController(index);
      const ray = new Line(
        new BufferGeometry().setFromPoints([new Vector3(0, 0, 0), new Vector3(0, 0, -1)]),
        new LineBasicMaterial({ color: 0xffffff, transparent: true, opacity: 0.35 }),
      );
      hand.add(ray);
      scene.add(hand);
      return hand;
    });
    const handDistance = () =>
      hands[0]!
        .getWorldPosition(new Vector3())
        .distanceTo(hands[1]!.getWorldPosition(new Vector3()));
    for (const hand of hands) {
      hand.addEventListener("selectstart", () => {
        rayMatrix.identity().extractRotation(hand.matrixWorld);
        raycaster.ray.origin.setFromMatrixPosition(hand.matrixWorld);
        raycaster.ray.direction.set(0, 0, -1).applyMatrix4(rayMatrix);
        if (raycaster.intersectObject(exit).length > 0) {
          void session.end();
          return;
        }
        grabbing.add(hand);
        // The first hand carries the model; a second one scales it by how far apart they move.
        if (grabbing.size === 1) hand.attach(pivot);
        else pinchStart = { distance: handDistance(), scale: pivot.scale.x };
      });
      hand.addEventListener("selectend", () => {
        grabbing.delete(hand);
        pinchStart = null;
        const [holder] = grabbing;
        if (holder === undefined) scene.attach(pivot);
        else holder.attach(pivot);
      });
    }

    renderer.setAnimationLoop(() => {
      if (pinchStart !== null && pinchStart.distance > 0) {
        pivot.scale.setScalar((pinchStart.scale * handDistance()) / pinchStart.distance);
      }
      renderer.render(scene, camera);
    });

    await new Promise<void>((resolve) => {
      session.addEventListener("end", () => resolve(), { once: true });
    });
    renderer.setAnimationLoop(null);
    renderer.xr.enabled = false;
    scene.attach(pivot);
    for (const hand of hands) scene.remove(hand);
    scene.remove(exit);
    exit.geometry.dispose();
    const exitMaterial = exit.material as MeshBasicMaterial;
    exitMaterial.map?.dispose();
    exitMaterial.dispose();
    pageTransform.decompose(pivot.position, pivot.quaternion, pivot.scale);
    scheduler.invalidate();
  };

  scheduler.invalidate();
  return {
    resize: (width, height, pixelRatio) => {
      if (renderer.xr.isPresenting) return;
      renderer.setPixelRatio(pixelRatio);
      renderer.setSize(width, height, false);
      camera.aspect = width / Math.max(1, height);
      camera.updateProjectionMatrix();
      frame();
      scheduler.invalidate();
    },
    orbit: (x, y) => {
      pivot.rotation.y += x * 0.01;
      pivot.rotation.x = Math.min(MAX_PITCH, Math.max(MIN_PITCH, pivot.rotation.x + y * 0.01));
      scheduler.invalidate();
    },
    zoom: (factor) => {
      zoom = Math.min(3, Math.max(0.4, zoom * factor));
      frame();
      scheduler.invalidate();
    },
    viewInRoom,
    dispose: () => {
      scheduler.dispose();
      void renderer.xr.getSession()?.end();
      model.dispose();
      environment.dispose();
      renderer.dispose();
      renderer.forceContextLoss();
    },
  };
}
