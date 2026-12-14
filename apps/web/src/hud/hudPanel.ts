import type { ScopedThreadRef } from "@t3tools/contracts";

import type { HudCardTone, HudModel } from "./hudCards";

export type HudAction =
  | { readonly kind: "open"; readonly ref: ScopedThreadRef }
  | { readonly kind: "hide" }
  | { readonly kind: "exit" };

export interface HudHitRegion {
  readonly x: number;
  readonly y: number;
  readonly width: number;
  readonly height: number;
  readonly action: HudAction;
}

export interface HudLabels {
  readonly tone: Record<HudCardTone, string>;
  readonly working: string;
  readonly more: string | null;
  readonly hide: string;
  readonly exit: string;
}

// The panel is drawn 0.32 m wide about 0.8 m away, so 26 px text stands about 1° tall.
export const HUD_PANEL_WIDTH_PX = 640;
export const HUD_PANEL_HEIGHT_PX = 480;

const PADDING = 16;
const HEADER_HEIGHT = 56;
const CARD_HEIGHT = 80;
const GAP = 8;
const RADIUS = 14;

const SURFACE = "rgba(10, 10, 10, 0.92)";
const BORDER = "rgba(255, 255, 255, 0.14)";
const FOREGROUND = "#fafafa";
const MUTED = "#a1a1aa";
const TONE_COLOR: Record<HudCardTone, string> = {
  approval: "#f59e0b",
  input: "#7c9cff",
  failed: "#f87171",
  done: "#34d399",
};

function surface(
  context: CanvasRenderingContext2D,
  x: number,
  y: number,
  width: number,
  height: number,
): void {
  context.beginPath();
  context.roundRect(x, y, width, height, RADIUS);
  context.fillStyle = SURFACE;
  context.fill();
  context.strokeStyle = BORDER;
  context.lineWidth = 2;
  context.stroke();
}

function fitText(context: CanvasRenderingContext2D, text: string, maxWidth: number): string {
  if (context.measureText(text).width <= maxWidth) return text;
  let end = text.length;
  while (end > 1 && context.measureText(`${text.slice(0, end)}…`).width > maxWidth) end -= 1;
  return `${text.slice(0, end).trimEnd()}…`;
}

/** Draws the cards and returns where a pinch or trigger lands. */
export function paintHudPanel(
  context: CanvasRenderingContext2D,
  model: HudModel,
  labels: HudLabels,
  fontFamily: string,
): ReadonlyArray<HudHitRegion> {
  const regions: HudHitRegion[] = [];
  const width = HUD_PANEL_WIDTH_PX - PADDING * 2;
  context.clearRect(0, 0, HUD_PANEL_WIDTH_PX, HUD_PANEL_HEIGHT_PX);
  context.textBaseline = "middle";

  surface(context, PADDING, PADDING, width, HEADER_HEIGHT);
  const headerMiddle = PADDING + HEADER_HEIGHT / 2;
  context.font = `500 22px ${fontFamily}`;
  let buttonRight = PADDING + width - 8;
  for (const button of [
    { label: labels.exit, action: { kind: "exit" } },
    { label: labels.hide, action: { kind: "hide" } },
  ] as const) {
    const buttonWidth = context.measureText(button.label).width + 32;
    const x = buttonRight - buttonWidth;
    context.beginPath();
    context.roundRect(x, PADDING + 8, buttonWidth, HEADER_HEIGHT - 16, 10);
    context.fillStyle = "rgba(255, 255, 255, 0.1)";
    context.fill();
    context.fillStyle = FOREGROUND;
    context.textAlign = "center";
    context.fillText(button.label, x + buttonWidth / 2, headerMiddle + 1);
    // The whole header height is the target, so a shaky ray still lands.
    regions.push({
      x: x - 4,
      y: PADDING,
      width: buttonWidth + 8,
      height: HEADER_HEIGHT,
      action: button.action,
    });
    buttonRight = x - 8;
  }
  context.textAlign = "left";
  context.fillStyle = MUTED;
  context.fillText(
    fitText(context, labels.working, buttonRight - PADDING - 28),
    PADDING + 20,
    headerMiddle + 1,
  );

  let y = PADDING + HEADER_HEIGHT + GAP + 4;
  for (const card of model.cards) {
    surface(context, PADDING, y, width, CARD_HEIGHT);
    context.beginPath();
    context.arc(PADDING + 26, y + 26, 7, 0, Math.PI * 2);
    context.fillStyle = TONE_COLOR[card.tone];
    context.fill();
    context.font = `500 20px ${fontFamily}`;
    context.fillText(labels.tone[card.tone], PADDING + 44, y + 27);
    context.font = `500 26px ${fontFamily}`;
    context.fillStyle = FOREGROUND;
    context.fillText(fitText(context, card.title, width - 40), PADDING + 20, y + 56);
    regions.push({
      x: PADDING,
      y,
      width,
      height: CARD_HEIGHT,
      action: { kind: "open", ref: card.ref },
    });
    y += CARD_HEIGHT + GAP;
  }
  if (labels.more !== null) {
    context.font = `500 20px ${fontFamily}`;
    context.fillStyle = MUTED;
    context.fillText(labels.more, PADDING + 20, y + 12);
  }
  return regions;
}

export function hitHudRegion(
  regions: ReadonlyArray<HudHitRegion>,
  x: number,
  y: number,
): HudAction | null {
  for (const region of regions) {
    if (
      x >= region.x &&
      x <= region.x + region.width &&
      y >= region.y &&
      y <= region.y + region.height
    ) {
      return region.action;
    }
  }
  return null;
}
