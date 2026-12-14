import type { VoiceInputState } from "@t3tools/client-runtime/voice-input";
import type { ProjectId, ScopedThreadRef } from "@t3tools/contracts";
import { useSyncExternalStore } from "react";

/** The thread the HUD has open, which is the one a spoken reply goes to. */
export interface HudVoiceTarget {
  readonly ref: ScopedThreadRef;
  readonly projectId: ProjectId;
}

export interface HudVoiceSpeech {
  readonly available: boolean;
  readonly phase: VoiceInputState["phase"];
  readonly preview: string;
  readonly error: string | null;
  readonly start: () => void;
  readonly stop: () => void;
  readonly cancel: () => void;
}

// Dictation lives in React hooks and the HUD does not, so the two meet in this module.
let target: HudVoiceTarget | null = null;
let speech: HudVoiceSpeech | null = null;
let draft = "";
const targetListeners = new Set<() => void>();
const hudListeners = new Set<() => void>();

function notifyHud() {
  for (const notify of hudListeners) notify();
}

export function setHudVoiceTarget(next: HudVoiceTarget | null) {
  target = next;
  draft = "";
  for (const notify of targetListeners) notify();
}

export function useHudVoiceTarget(): HudVoiceTarget | null {
  return useSyncExternalStore(
    (listener) => {
      targetListeners.add(listener);
      return () => targetListeners.delete(listener);
    },
    () => target,
  );
}

export function publishHudVoiceSpeech(next: HudVoiceSpeech | null) {
  speech = next;
  notifyHud();
}

export function readHudVoiceDraft(): string {
  return draft;
}

export function writeHudVoiceDraft(text: string) {
  draft = text;
  notifyHud();
}

export function readHudVoice(): { readonly speech: HudVoiceSpeech | null; readonly draft: string } {
  return { speech, draft };
}

export function subscribeHudVoice(listener: () => void): () => void {
  hudListeners.add(listener);
  return () => hudListeners.delete(listener);
}
