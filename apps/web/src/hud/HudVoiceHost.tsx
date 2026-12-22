import { scopeProjectRef } from "@t3tools/client-runtime/environment";
import { useEffect } from "react";

import { useEnvironmentSpeechInput } from "../speech/useEnvironmentSpeechInput";
import { useProject } from "../state/entities";
import {
  publishHudVoiceSpeech,
  readHudVoiceDraft,
  useHudVoiceTarget,
  writeHudVoiceDraft,
  type HudVoiceTarget,
} from "./hudVoice";

function HudVoiceSession({ target }: { target: HudVoiceTarget }) {
  const { environmentId } = target.ref;
  const project = useProject(scopeProjectRef(environmentId, target.projectId));
  const speech = useEnvironmentSpeechInput({
    environmentId,
    projectId: target.projectId,
    projectName: project?.title,
    ownerKey: JSON.stringify(["passthrough-hud", target.ref]),
    // The setup dialog cannot be shown over passthrough, so voice is offered only once chosen.
    offerSetup: false,
    readDraft: () => {
      const text = readHudVoiceDraft();
      return { text, selection: { start: text.length, end: text.length } };
    },
    commitDraft: writeHudVoiceDraft,
  });
  const { available, state, preview, start, stop, cancel } = speech;
  const setupOpen = speech.setup.open;
  const previewText = preview ? preview.committed + preview.tentative : "";
  // oxlint-disable-next-line t3code/no-unreasoned-state-sync -- mirrors committed dictation state to the WebXR HUD, which is drawn outside React
  useEffect(() => {
    publishHudVoiceSpeech({
      available: available && !setupOpen,
      phase: state.phase,
      preview: previewText,
      error: state.error,
      start: () => void start(),
      stop: () => void stop(),
      cancel,
    });
  }, [available, setupOpen, state.phase, state.error, previewText, start, stop, cancel]);
  // oxlint-disable-next-line t3code/no-unreasoned-state-sync -- releases the microphone and the HUD's handle when the HUD leaves this thread
  useEffect(
    () => () => {
      cancel();
      publishHudVoiceSpeech(null);
    },
    [cancel],
  );
  return null;
}

/** Runs dictation for the passthrough HUD while it has a thread open. */
export function HudVoiceHost() {
  const target = useHudVoiceTarget();
  return target === null ? null : (
    <HudVoiceSession key={`${target.ref.environmentId}:${target.ref.threadId}`} target={target} />
  );
}
