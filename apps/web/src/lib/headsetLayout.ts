import type { HeadsetLayoutMode } from "@t3tools/contracts";

import { useClientSettings } from "../hooks/useSettings";

/** Text and targets grow by this much, since a headset window is read from farther away. */
const HEADSET_LAYOUT_SCALE = 1.25;

// Meta Quest and Pico name their browsers. Vision Pro and Android XR do not, so they opt in.
const HEADSET_BROWSER_PATTERN = /OculusBrowser|PicoBrowser/;

function resolveHeadsetLayout(
  mode: HeadsetLayoutMode,
  userAgent: string = navigator.userAgent,
): boolean {
  return mode === "on" || (mode === "auto" && HEADSET_BROWSER_PATTERN.test(userAgent));
}

export function headsetLayoutScale(mode: HeadsetLayoutMode): number {
  return resolveHeadsetLayout(mode) ? HEADSET_LAYOUT_SCALE : 1;
}

export function useHeadsetLayoutScale(): number {
  return useClientSettings((settings) => headsetLayoutScale(settings.headsetLayout));
}
