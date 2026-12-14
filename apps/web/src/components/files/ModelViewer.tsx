import {
  createRoomModelViewer,
  type RoomModelViewer,
} from "@t3tools/client-runtime/device/room-model-viewer";
import { BoxIcon } from "lucide-react";
import { T, useGT } from "gt-react";
import { useEffect, useRef, useState } from "react";

import { usePassthroughHudSupported } from "~/hud/passthroughHud";
import { observeResize } from "~/lib/observeResize";

import { Button } from "../ui/button";
import { toastManager } from "../ui/toast";
import { FileSurfaceLoading } from "./fileSurfaceChrome";

export default function ModelViewer(props: { readonly src: string; readonly name: string }) {
  const gt = useGT();
  const roomSupported = usePassthroughHudSupported();
  const canvasRef = useRef<HTMLCanvasElement>(null);
  const viewerRef = useRef<RoomModelViewer | null>(null);
  const [state, setState] = useState<"loading" | "ready" | "error">("loading");

  // oxlint-disable-next-line t3code/no-unreasoned-state-sync -- The WebGL viewer lives outside React and follows the canvas element and its size.
  useEffect(() => {
    const canvas = canvasRef.current;
    if (canvas === null) return;
    const controller = new AbortController();
    let stopObserving: (() => void) | null = null;
    let viewer: RoomModelViewer | null = null;
    void createRoomModelViewer({ canvas, url: props.src, signal: controller.signal })
      .then((created) => {
        if (controller.signal.aborted) {
          created.dispose();
          return;
        }
        viewer = created;
        viewerRef.current = created;
        const fit = () =>
          created.resize(
            canvas.clientWidth,
            canvas.clientHeight,
            Math.min(window.devicePixelRatio, 2),
          );
        stopObserving = observeResize(canvas, fit);
        fit();
        setState("ready");
      })
      .catch(() => {
        if (!controller.signal.aborted) setState("error");
      });
    return () => {
      controller.abort();
      stopObserving?.();
      viewer?.dispose();
      viewerRef.current = null;
    };
  }, [props.src]);

  const viewInRoom = () => {
    void viewerRef.current?.viewInRoom(gt`Exit`).catch(() => {
      toastManager.add({ type: "error", title: gt`Could not place the model in your room` });
    });
  };

  if (state === "error") {
    return (
      <div className="flex min-h-0 flex-1 items-center justify-center p-6 text-sm text-muted-foreground">
        <T>The 3D model could not be loaded.</T>
      </div>
    );
  }
  return (
    <div className="relative flex min-h-0 flex-1">
      <canvas
        ref={canvasRef}
        aria-label={gt`3D model ${{ name: props.name }}`}
        className="size-full min-h-64 cursor-grab touch-none active:cursor-grabbing"
        onPointerDown={(event) => event.currentTarget.setPointerCapture(event.pointerId)}
        onPointerMove={(event) => {
          if (event.buttons !== 0) viewerRef.current?.orbit(event.movementX, event.movementY);
        }}
        onWheel={(event) => viewerRef.current?.zoom(event.deltaY > 0 ? 1.1 : 0.9)}
      />
      {state === "loading" ? (
        <div className="absolute inset-0 flex">
          <FileSurfaceLoading />
        </div>
      ) : null}
      {state === "ready" && roomSupported ? (
        <Button className="absolute bottom-4 left-1/2 -translate-x-1/2" onClick={viewInRoom}>
          <BoxIcon />
          <T>View in room</T>
        </Button>
      ) : null}
    </div>
  );
}
