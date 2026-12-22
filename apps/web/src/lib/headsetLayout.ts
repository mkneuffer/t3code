import type { HeadsetLayoutMode } from "@t3tools/contracts";
import { msg } from "gt-react";

import { toastManager } from "../components/ui/toast";
import {
  ensureClientSettingsHydrated,
  getClientSettings,
  updateClientSettings,
  useClientSettings,
} from "../hooks/useSettings";
import type { MessageResolver } from "../i18n/messages";

/** Text and targets grow by this much, since a headset window is read from farther away. */
const HEADSET_LAYOUT_SCALE = 1.25;

// Meta Quest and Pico name their browsers. Vision Pro's Safari sends a Mac user agent, but
// Safari on a Mac has no WebXR. Android XR looks like any Android Chrome, so it is not detected.
function isHeadsetBrowser(): boolean {
  const userAgent = navigator.userAgent;
  if (/OculusBrowser|PicoBrowser/.test(userAgent)) return true;
  return /Macintosh/.test(userAgent) && !/Chrom/.test(userAgent) && "xr" in navigator;
}

export function headsetLayoutScale(mode: HeadsetLayoutMode): number {
  return mode === "on" ? HEADSET_LAYOUT_SCALE : 1;
}

export function useHeadsetLayoutScale(): number {
  return useClientSettings((settings) => headsetLayoutScale(settings.headsetLayout));
}

/** Offers the layout once a headset browser is detected, until the offer is answered. */
export function startHeadsetLayoutPrompt(m: MessageResolver): () => void {
  let stopped = false;
  if (isHeadsetBrowser()) {
    void ensureClientSettingsHydrated().then(() => {
      if (!stopped && getClientSettings().headsetLayout === "auto") offerHeadsetLayout(m);
    });
  }
  return () => {
    stopped = true;
  };
}

function offerHeadsetLayout(m: MessageResolver): void {
  const answer = (headsetLayout: HeadsetLayoutMode) => {
    toastManager.close(id);
    void updateClientSettings({ headsetLayout });
  };
  const id = toastManager.add({
    type: "info",
    title: m(msg("Using a headset?")),
    description: m(
      msg("Headset layout makes text and controls larger. Change it in Settings → Appearance."),
    ),
    timeout: 0,
    actionProps: { children: m(msg("Turn on")), onClick: () => answer("on") },
    data: {
      secondaryActionProps: { children: m(msg("Not now")), onClick: () => answer("off") },
      secondaryActionVariant: "ghost",
    },
  });
}
