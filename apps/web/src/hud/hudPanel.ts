import type { ProviderApprovalDecision, ScopedThreadRef } from "@t3tools/contracts";

import type { HudCardTone, HudModel } from "./hudCards";

export type HudAction =
  | { readonly kind: "expand"; readonly ref: ScopedThreadRef }
  | { readonly kind: "open"; readonly ref: ScopedThreadRef }
  | { readonly kind: "back" }
  | { readonly kind: "dismiss" }
  | { readonly kind: "approval"; readonly decision: ProviderApprovalDecision }
  | { readonly kind: "answer"; readonly value: string }
  | { readonly kind: "voice"; readonly step: "start" | "stop" | "cancel" | "redo" | "send" }
  | { readonly kind: "hide" }
  | { readonly kind: "exit" };

export interface HudHitRegion {
  readonly x: number;
  readonly y: number;
  readonly width: number;
  readonly height: number;
  readonly action: HudAction;
}

export interface HudButton {
  readonly label: string;
  readonly action: HudAction;
  readonly primary?: boolean;
}

/** One thread, opened inside the HUD. */
export interface HudDetail {
  readonly tone: HudCardTone;
  readonly title: string;
  /** The approval, the question, or the agent's latest message. */
  readonly body: string;
  readonly error: string | null;
  /** A question's options, one per row. */
  readonly choices: ReadonlyArray<HudButton>;
  readonly actions: ReadonlyArray<HudButton>;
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
const PRIMARY = "#2f5fe0";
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

function wrapText(
  context: CanvasRenderingContext2D,
  text: string,
  maxWidth: number,
  maxLines: number,
): ReadonlyArray<string> {
  const lines: string[] = [];
  for (const paragraph of text.split(/\n+/)) {
    let line = "";
    for (const word of paragraph.split(/\s+/).filter(Boolean)) {
      const next = line === "" ? word : `${line} ${word}`;
      if (line !== "" && context.measureText(next).width > maxWidth) {
        lines.push(line);
        line = word;
      } else {
        line = next;
      }
    }
    if (line !== "") lines.push(line);
  }
  if (lines.length <= maxLines) return lines.map((line) => fitText(context, line, maxWidth));
  const kept = lines.slice(0, maxLines).map((line) => fitText(context, line, maxWidth));
  let last = kept[maxLines - 1] ?? "";
  while (last.length > 1 && context.measureText(`${last}…`).width > maxWidth) {
    last = last.slice(0, -1);
  }
  kept[maxLines - 1] = `${last.trimEnd()}…`;
  return kept;
}

function button(
  context: CanvasRenderingContext2D,
  regions: HudHitRegion[],
  item: HudButton,
  x: number,
  y: number,
  width: number,
  height: number,
): void {
  context.beginPath();
  context.roundRect(x, y, width, height, 10);
  context.fillStyle = item.primary ? PRIMARY : "rgba(255, 255, 255, 0.1)";
  context.fill();
  context.fillStyle = FOREGROUND;
  context.textAlign = "center";
  context.fillText(fitText(context, item.label, width - 20), x + width / 2, y + height / 2 + 1);
  context.textAlign = "left";
  regions.push({ x, y, width, height, action: item.action });
}

function paintHeader(
  context: CanvasRenderingContext2D,
  labels: HudLabels,
  fontFamily: string,
): HudHitRegion[] {
  const regions: HudHitRegion[] = [];
  const width = HUD_PANEL_WIDTH_PX - PADDING * 2;
  context.clearRect(0, 0, HUD_PANEL_WIDTH_PX, HUD_PANEL_HEIGHT_PX);
  context.textBaseline = "middle";

  surface(context, PADDING, PADDING, width, HEADER_HEIGHT);
  const headerMiddle = PADDING + HEADER_HEIGHT / 2;
  context.font = `500 22px ${fontFamily}`;
  let buttonRight = PADDING + width - 8;
  for (const item of [
    { label: labels.exit, action: { kind: "exit" } },
    { label: labels.hide, action: { kind: "hide" } },
  ] as const) {
    const buttonWidth = context.measureText(item.label).width + 32;
    const x = buttonRight - buttonWidth;
    context.beginPath();
    context.roundRect(x, PADDING + 8, buttonWidth, HEADER_HEIGHT - 16, 10);
    context.fillStyle = "rgba(255, 255, 255, 0.1)";
    context.fill();
    context.fillStyle = FOREGROUND;
    context.textAlign = "center";
    context.fillText(item.label, x + buttonWidth / 2, headerMiddle + 1);
    // The whole header height is the target, so a shaky ray still lands.
    regions.push({
      x: x - 4,
      y: PADDING,
      width: buttonWidth + 8,
      height: HEADER_HEIGHT,
      action: item.action,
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

  return regions;
}

/** Draws the cards and returns where a pinch or trigger lands. */
export function paintHudPanel(
  context: CanvasRenderingContext2D,
  model: HudModel,
  labels: HudLabels,
  fontFamily: string,
): ReadonlyArray<HudHitRegion> {
  const regions = paintHeader(context, labels, fontFamily);
  const width = HUD_PANEL_WIDTH_PX - PADDING * 2;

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
      action: { kind: "expand", ref: card.ref },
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

/** Draws one thread in place of the card list, with its answer buttons. */
export function paintHudDetail(
  context: CanvasRenderingContext2D,
  detail: HudDetail,
  labels: HudLabels,
  fontFamily: string,
): ReadonlyArray<HudHitRegion> {
  const regions = paintHeader(context, labels, fontFamily);
  const width = HUD_PANEL_WIDTH_PX - PADDING * 2;
  const top = PADDING + HEADER_HEIGHT + GAP + 4;
  const bottom = HUD_PANEL_HEIGHT_PX - PADDING;
  const inner = width - 40;
  const left = PADDING + 20;
  surface(context, PADDING, top, width, bottom - top);

  context.beginPath();
  context.arc(PADDING + 26, top + 26, 7, 0, Math.PI * 2);
  context.fillStyle = TONE_COLOR[detail.tone];
  context.fill();
  context.font = `500 20px ${fontFamily}`;
  context.fillText(labels.tone[detail.tone], PADDING + 44, top + 27);
  context.font = `500 26px ${fontFamily}`;
  context.fillStyle = FOREGROUND;
  context.fillText(fitText(context, detail.title, inner), left, top + 58);

  const rowHeight = 44;
  let rowTop = bottom - 14 - rowHeight;
  context.font = `500 22px ${fontFamily}`;
  const actionWidth = (inner - GAP * (detail.actions.length - 1)) / detail.actions.length;
  detail.actions.forEach((item, index) => {
    button(
      context,
      regions,
      item,
      left + index * (actionWidth + GAP),
      rowTop,
      actionWidth,
      rowHeight,
    );
  });
  for (const choice of detail.choices.toReversed()) {
    rowTop -= rowHeight + GAP;
    button(context, regions, choice, left, rowTop, inner, rowHeight);
  }

  const bodyTop = top + 96;
  const lineHeight = 28;
  const errorLines = detail.error === null ? 0 : 1;
  const maxLines = Math.max(1, Math.floor((rowTop - 10 - bodyTop) / lineHeight) + 1 - errorLines);
  context.fillStyle = MUTED;
  const lines = wrapText(context, detail.body, inner, maxLines);
  lines.forEach((line, index) => {
    context.fillText(line, left, bodyTop + index * lineHeight);
  });
  if (detail.error !== null) {
    context.fillStyle = TONE_COLOR.failed;
    context.fillText(
      fitText(context, detail.error, inner),
      left,
      bodyTop + lines.length * lineHeight,
    );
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
