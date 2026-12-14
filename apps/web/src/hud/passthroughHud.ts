/// <reference types="webxr" />
import { THREAD_STATUS_TEXT } from "@t3tools/client-runtime/state/thread-activity-announcement";
import type { ScopedThreadRef } from "@t3tools/contracts";
import { msg } from "gt-react";
import { useSyncExternalStore } from "react";

import { toastManager } from "../components/ui/toast";
import { m } from "../i18n/messages";
import { appAtomRegistry } from "../rpc/atomRegistry";
import { liveShellEnvironmentIdsAtom } from "../state/shell";
import { environmentThreadShells } from "../state/threads";
import { buildHudModel } from "./hudCards";
import { paintHudPanel } from "./hudPanel";
import { startHudSession } from "./hudSession";

let supported = false;
let supportChecked = false;
const supportListeners = new Set<() => void>();

function subscribeSupport(listener: () => void): () => void {
  supportListeners.add(listener);
  if (!supportChecked) {
    supportChecked = true;
    void navigator.xr
      ?.isSessionSupported("immersive-ar")
      .then((value) => {
        supported = value;
        for (const notify of supportListeners) notify();
      })
      .catch(() => undefined);
  }
  return () => {
    supportListeners.delete(listener);
  };
}

/** True in a browser that can show passthrough, such as Meta Quest or Android XR. */
export function usePassthroughHudSupported(): boolean {
  return useSyncExternalStore(subscribeSupport, () => supported);
}

let running = false;

/** Call from a click. Leaves the page for cards over passthrough until the user exits or opens one. */
export async function startPassthroughHud(openThread: (ref: ScopedThreadRef) => void) {
  if (running) return;
  running = true;
  let unsubscribes: ReadonlyArray<() => void> = [];
  try {
    const session = await startHudSession({
      onAction: (action) => {
        if (action.kind === "open") openThread(action.ref);
        session.end();
      },
      onEnd: () => {
        for (const unsubscribe of unsubscribes) unsubscribe();
        running = false;
      },
    });
    const fontFamily = getComputedStyle(document.body).fontFamily;
    const repaint = () => {
      const model = buildHudModel(
        appAtomRegistry.get(environmentThreadShells.quietThreadShellsAtom),
        appAtomRegistry.get(liveShellEnvironmentIdsAtom),
        new Date().toISOString(),
      );
      session.repaint((context) =>
        paintHudPanel(
          context,
          model,
          {
            tone: {
              approval: m(THREAD_STATUS_TEXT.approval),
              input: m(THREAD_STATUS_TEXT.input),
              failed: m(THREAD_STATUS_TEXT.failed),
              done: m(THREAD_STATUS_TEXT.done),
            },
            working: m(msg`${{ count: model.workingCount }} working`),
            more: model.moreCount > 0 ? m(msg`+${{ count: model.moreCount }} more`) : null,
            hide: m(msg("Hide")),
            exit: m(msg("Exit")),
          },
          fontFamily,
        ),
      );
    };
    unsubscribes = [
      appAtomRegistry.subscribe(environmentThreadShells.quietThreadShellsAtom, repaint),
      appAtomRegistry.subscribe(liveShellEnvironmentIdsAtom, repaint),
    ];
    repaint();
  } catch {
    running = false;
    toastManager.add({ type: "error", title: m(msg("Could not start the passthrough HUD")) });
  }
}
