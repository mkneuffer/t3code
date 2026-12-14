/// <reference types="webxr" />
import {
  HUD_PANEL_HEIGHT_PX,
  HUD_PANEL_WIDTH_PX,
  hitHudRegion,
  type HudAction,
  type HudHitRegion,
} from "./hudPanel";

type Vec3 = readonly [number, number, number];

const PANEL_WIDTH_M = 0.32;
const PANEL_HEIGHT_M = (PANEL_WIDTH_M * HUD_PANEL_HEIGHT_PX) / HUD_PANEL_WIDTH_PX;
// Up and to the right of straight ahead, so the middle of the view stays clear.
const PANEL_OFFSET: Vec3 = [0.24, 0.08, -0.8];
const FOLLOW_RATE = 4;
const CURSOR_SIZE_M = 0.008;

const VERTEX_SHADER = `#version 300 es
in vec2 aPosition;
uniform mat4 uMvp;
out vec2 vUv;
void main() {
  vUv = aPosition + 0.5;
  gl_Position = uMvp * vec4(aPosition, 0.0, 1.0);
}`;

const FRAGMENT_SHADER = `#version 300 es
precision mediump float;
in vec2 vUv;
uniform sampler2D uTexture;
uniform float uSolid;
out vec4 outColor;
void main() {
  if (uSolid > 0.5 && distance(vUv, vec2(0.5)) > 0.5) discard;
  outColor = mix(texture(uTexture, vUv), vec4(1.0), uSolid);
}`;

const sub = (a: Vec3, b: Vec3): Vec3 => [a[0] - b[0], a[1] - b[1], a[2] - b[2]];
const dot = (a: Vec3, b: Vec3) => a[0] * b[0] + a[1] * b[1] + a[2] * b[2];
const cross = (a: Vec3, b: Vec3): Vec3 => [
  a[1] * b[2] - a[2] * b[1],
  a[2] * b[0] - a[0] * b[2],
  a[0] * b[1] - a[1] * b[0],
];
const addScaled = (a: Vec3, b: Vec3, scale: number): Vec3 => [
  a[0] + b[0] * scale,
  a[1] + b[1] * scale,
  a[2] + b[2] * scale,
];
function normalize(a: Vec3): Vec3 {
  const length = Math.hypot(a[0], a[1], a[2]) || 1;
  return [a[0] / length, a[1] / length, a[2] / length];
}

function transformPoint(matrix: Float32Array, point: Vec3): Vec3 {
  return [
    matrix[0]! * point[0] + matrix[4]! * point[1] + matrix[8]! * point[2] + matrix[12]!,
    matrix[1]! * point[0] + matrix[5]! * point[1] + matrix[9]! * point[2] + matrix[13]!,
    matrix[2]! * point[0] + matrix[6]! * point[1] + matrix[10]! * point[2] + matrix[14]!,
  ];
}

function multiply(a: Float32Array, b: Float32Array): Float32Array {
  const out = new Float32Array(16);
  for (let column = 0; column < 4; column += 1) {
    for (let row = 0; row < 4; row += 1) {
      let sum = 0;
      for (let k = 0; k < 4; k += 1) sum += a[k * 4 + row]! * b[column * 4 + k]!;
      out[column * 4 + row] = sum;
    }
  }
  return out;
}

interface Quad {
  readonly center: Vec3;
  readonly right: Vec3;
  readonly up: Vec3;
  readonly normal: Vec3;
}

function quadMatrix(quad: Quad, width: number, height: number): Float32Array {
  const { center, right, up, normal } = quad;
  return new Float32Array([
    right[0] * width,
    right[1] * width,
    right[2] * width,
    0,
    up[0] * height,
    up[1] * height,
    up[2] * height,
    0,
    normal[0],
    normal[1],
    normal[2],
    0,
    center[0],
    center[1],
    center[2],
    1,
  ]);
}

/** A panel that faces the head from where it currently floats. */
function facingQuad(center: Vec3, head: Vec3): Quad {
  const normal = normalize(sub(head, center));
  const right = normalize(cross([0, 1, 0], normal));
  return { center, right, up: cross(normal, right), normal };
}

function compileProgram(gl: WebGL2RenderingContext): WebGLProgram {
  const program = gl.createProgram();
  for (const [type, source] of [
    [gl.VERTEX_SHADER, VERTEX_SHADER],
    [gl.FRAGMENT_SHADER, FRAGMENT_SHADER],
  ] as const) {
    const shader = gl.createShader(type);
    if (shader === null) throw new Error("Could not create a WebGL shader.");
    gl.shaderSource(shader, source);
    gl.compileShader(shader);
    gl.attachShader(program, shader);
  }
  gl.linkProgram(program);
  if (!gl.getProgramParameter(program, gl.LINK_STATUS)) {
    throw new Error(gl.getProgramInfoLog(program) ?? "Could not link the HUD shader.");
  }
  return program;
}

export interface HudSession {
  /** Redraws the cards. `paint` draws on the panel canvas and returns its hit regions. */
  readonly repaint: (
    paint: (context: CanvasRenderingContext2D) => ReadonlyArray<HudHitRegion>,
  ) => void;
  readonly end: () => void;
}

/**
 * Shows the panel over passthrough, following the head. Must be called from a click,
 * since the browser only starts an immersive session on a user gesture.
 */
export async function startHudSession(options: {
  readonly onAction: (action: Exclude<HudAction, { kind: "hide" }>) => void;
  readonly onEnd: () => void;
}): Promise<HudSession> {
  const xr = navigator.xr;
  if (xr === undefined) throw new Error("WebXR is not available.");
  const session = await xr.requestSession("immersive-ar", { optionalFeatures: ["hand-tracking"] });

  const panelCanvas = document.createElement("canvas");
  panelCanvas.width = HUD_PANEL_WIDTH_PX;
  panelCanvas.height = HUD_PANEL_HEIGHT_PX;
  const panelContext = panelCanvas.getContext("2d");
  const gl = document.createElement("canvas").getContext("webgl2", {
    alpha: true,
    xrCompatible: true,
  });
  if (panelContext === null || gl === null) {
    await session.end();
    throw new Error("Could not create the HUD drawing surface.");
  }

  const program = compileProgram(gl);
  const mvpLocation = gl.getUniformLocation(program, "uMvp");
  const solidLocation = gl.getUniformLocation(program, "uSolid");
  const positionLocation = gl.getAttribLocation(program, "aPosition");
  const buffer = gl.createBuffer();
  gl.bindBuffer(gl.ARRAY_BUFFER, buffer);
  gl.bufferData(
    gl.ARRAY_BUFFER,
    new Float32Array([-0.5, -0.5, 0.5, -0.5, -0.5, 0.5, 0.5, 0.5]),
    gl.STATIC_DRAW,
  );
  const texture = gl.createTexture();
  gl.bindTexture(gl.TEXTURE_2D, texture);
  gl.texParameteri(gl.TEXTURE_2D, gl.TEXTURE_MIN_FILTER, gl.LINEAR);
  gl.texParameteri(gl.TEXTURE_2D, gl.TEXTURE_WRAP_S, gl.CLAMP_TO_EDGE);
  gl.texParameteri(gl.TEXTURE_2D, gl.TEXTURE_WRAP_T, gl.CLAMP_TO_EDGE);
  gl.pixelStorei(gl.UNPACK_FLIP_Y_WEBGL, true);
  gl.pixelStorei(gl.UNPACK_PREMULTIPLY_ALPHA_WEBGL, true);

  await session.updateRenderState({ baseLayer: new XRWebGLLayer(session, gl) });
  const space = await session.requestReferenceSpace("local");

  let regions: ReadonlyArray<HudHitRegion> = [];
  let textureDirty = false;
  let hidden = false;
  let panel: Quad | null = null;
  let lastTime: number | null = null;

  /** Where a pointing ray meets the panel: the point in space and in panel pixels. */
  const hitPanel = (frame: XRFrame, source: XRInputSource) => {
    if (panel === null) return null;
    const pose = frame.getPose(source.targetRaySpace, space);
    if (!pose) return null;
    const matrix = pose.transform.matrix;
    const origin: Vec3 = [matrix[12]!, matrix[13]!, matrix[14]!];
    const direction: Vec3 = [-matrix[8]!, -matrix[9]!, -matrix[10]!];
    const facing = dot(direction, panel.normal);
    if (facing >= 0) return null;
    const distance = dot(sub(panel.center, origin), panel.normal) / facing;
    if (distance <= 0) return null;
    const point = addScaled(origin, direction, distance);
    const local = sub(point, panel.center);
    const u = dot(local, panel.right) / PANEL_WIDTH_M + 0.5;
    const v = dot(local, panel.up) / PANEL_HEIGHT_M + 0.5;
    if (u < 0 || u > 1 || v < 0 || v > 1) return null;
    return { point, x: u * HUD_PANEL_WIDTH_PX, y: (1 - v) * HUD_PANEL_HEIGHT_PX };
  };

  session.addEventListener("select", (event) => {
    if (hidden) {
      hidden = false;
      return;
    }
    const hit = hitPanel(event.frame, event.inputSource);
    const action = hit === null ? null : hitHudRegion(regions, hit.x, hit.y);
    if (action === null) return;
    if (action.kind === "hide") {
      hidden = true;
      return;
    }
    options.onAction(action);
  });

  session.addEventListener("end", () => {
    gl.getExtension("WEBGL_lose_context")?.loseContext();
    options.onEnd();
  });

  const drawQuad = (viewProjection: Float32Array, model: Float32Array, solid: boolean) => {
    gl.uniformMatrix4fv(mvpLocation, false, multiply(viewProjection, model));
    gl.uniform1f(solidLocation, solid ? 1 : 0);
    gl.drawArrays(gl.TRIANGLE_STRIP, 0, 4);
  };

  const onFrame: XRFrameRequestCallback = (time, frame) => {
    session.requestAnimationFrame(onFrame);
    const viewer = frame.getViewerPose(space);
    const layer = session.renderState.baseLayer;
    if (!viewer || !layer) return;

    const headMatrix = viewer.transform.matrix;
    const head: Vec3 = [headMatrix[12]!, headMatrix[13]!, headMatrix[14]!];
    const target = transformPoint(headMatrix, PANEL_OFFSET);
    const follow =
      panel === null || lastTime === null
        ? 1
        : 1 - Math.exp((-FOLLOW_RATE * (time - lastTime)) / 1000);
    lastTime = time;
    panel = facingQuad(
      panel === null ? target : addScaled(panel.center, sub(target, panel.center), follow),
      head,
    );

    gl.bindFramebuffer(gl.FRAMEBUFFER, layer.framebuffer);
    gl.clearColor(0, 0, 0, 0);
    gl.clear(gl.COLOR_BUFFER_BIT);
    if (hidden) return;

    gl.useProgram(program);
    gl.bindBuffer(gl.ARRAY_BUFFER, buffer);
    gl.enableVertexAttribArray(positionLocation);
    gl.vertexAttribPointer(positionLocation, 2, gl.FLOAT, false, 0, 0);
    gl.disable(gl.DEPTH_TEST);
    gl.enable(gl.BLEND);
    gl.blendFunc(gl.ONE, gl.ONE_MINUS_SRC_ALPHA);
    gl.bindTexture(gl.TEXTURE_2D, texture);
    if (textureDirty) {
      gl.texImage2D(gl.TEXTURE_2D, 0, gl.RGBA, gl.RGBA, gl.UNSIGNED_BYTE, panelCanvas);
      textureDirty = false;
    }

    const panelModel = quadMatrix(panel, PANEL_WIDTH_M, PANEL_HEIGHT_M);
    const cursors: Float32Array[] = [];
    for (const source of session.inputSources) {
      if (source.targetRayMode !== "tracked-pointer") continue;
      const hit = hitPanel(frame, source);
      if (hit === null) continue;
      cursors.push(
        quadMatrix(
          { ...panel, center: addScaled(hit.point, panel.normal, 0.002) },
          CURSOR_SIZE_M,
          CURSOR_SIZE_M,
        ),
      );
    }
    for (const view of viewer.views) {
      const viewport = layer.getViewport(view);
      if (!viewport) continue;
      gl.viewport(viewport.x, viewport.y, viewport.width, viewport.height);
      const viewProjection = multiply(view.projectionMatrix, view.transform.inverse.matrix);
      drawQuad(viewProjection, panelModel, false);
      for (const cursor of cursors) drawQuad(viewProjection, cursor, true);
    }
  };
  session.requestAnimationFrame(onFrame);

  return {
    repaint: (paint) => {
      regions = paint(panelContext);
      textureDirty = true;
    },
    end: () => {
      void session.end().catch(() => undefined);
    },
  };
}
