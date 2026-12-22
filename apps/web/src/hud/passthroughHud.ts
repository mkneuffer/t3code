/// <reference types="webxr" />
import { THREAD_STATUS_TEXT } from "@t3tools/client-runtime/state/thread-activity-announcement";
import {
  buildPendingUserInputAnswers,
  setPendingUserInputCustomAnswer,
  togglePendingUserInputOptionSelection,
} from "@t3tools/client-runtime/state/pending-user-input";
import { runAtomCommand } from "@t3tools/client-runtime/state/runtime";
import { AuthOrchestrationOperateScope, type ScopedThreadRef } from "@t3tools/contracts";
import { msg } from "gt-react";
import { useSyncExternalStore } from "react";

import { toastManager } from "../components/ui/toast";
import type { MessageResolver } from "../i18n/messages";
import { newMessageId } from "../lib/utils";
import { appAtomRegistry } from "../rpc/atomRegistry";
import { readThreadShell } from "../state/entities";
import { readEnvironmentScope } from "../state/session";
import { liveShellEnvironmentIdsAtom } from "../state/shell";
import {
  environmentThreadDetails,
  environmentThreadShells,
  threadEnvironment,
} from "../state/threads";
import { buildHudModel, type HudCard, type HudCardTone } from "./hudCards";
import { paintHudDetail, paintHudPanel, type HudButton, type HudDetail } from "./hudPanel";
import { startHudSession } from "./hudSession";
import { readHudVoice, setHudVoiceTarget, subscribeHudVoice, writeHudVoiceDraft } from "./hudVoice";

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

const HUD_MAX_CHOICES = 3;

let running = false;

function toneLabels(m: MessageResolver): Record<HudCardTone, string> {
  return {
    approval: m(THREAD_STATUS_TEXT.approval),
    input: m(THREAD_STATUS_TEXT.input),
    failed: m(THREAD_STATUS_TEXT.failed),
    done: m(THREAD_STATUS_TEXT.done),
  };
}

/** What the expanded card shows for one thread, with the answers it can send from here. */
function buildHudDetail(card: HudCard, error: string | null, m: MessageResolver): HudDetail {
  const { ref } = card;
  const back: HudButton = { label: m(msg("Back")), action: { kind: "back" } };
  const open: HudButton = { label: m(msg("Open")), action: { kind: "open", ref } };
  const canRespond = readEnvironmentScope(ref.environmentId, AuthOrchestrationOperateScope);
  const pending = appAtomRegistry.get(environmentThreadDetails.pendingRequestsAtom(ref));
  const voice = readHudVoice();
  const speech = voice.speech;
  const base = {
    tone: card.tone,
    title: card.title,
    error: error ?? (speech?.phase === "error" ? speech.error : null),
    choices: [],
  };
  const cancel: HudButton = {
    label: m(msg("Cancel")),
    action: { kind: "voice", step: "cancel" },
  };
  if (speech !== null && speech.phase !== "idle" && speech.phase !== "error") {
    const recording = speech.phase === "recording";
    return {
      ...base,
      body: recording ? speech.preview || m(msg("Listening…")) : m(msg("Transcribing…")),
      actions: recording
        ? [
            cancel,
            { label: m(msg("Done")), action: { kind: "voice", step: "stop" }, primary: true },
          ]
        : [cancel],
    };
  }
  if (voice.draft.trim().length > 0) {
    return {
      ...base,
      body: voice.draft.trim(),
      actions: [
        cancel,
        { label: m(msg("Redo")), action: { kind: "voice", step: "redo" } },
        { label: m(msg("Send")), action: { kind: "voice", step: "send" }, primary: true },
      ],
    };
  }
  const speak: ReadonlyArray<HudButton> =
    canRespond && speech?.available
      ? [{ label: m(msg("Speak")), action: { kind: "voice", step: "start" } }]
      : [];

  const approval = pending?.approvals[0];
  if (approval !== undefined) {
    return {
      ...base,
      body: approval.detail || approval.reason || approval.requestKind,
      actions:
        canRespond && approval.responseCapability === "live"
          ? [
              back,
              { label: m(msg("Deny")), action: { kind: "approval", decision: "decline" } },
              {
                label: m(msg("Approve")),
                action: { kind: "approval", decision: "accept" },
                primary: true,
              },
            ]
          : [back, open],
    };
  }

  const userInput = pending?.userInputs[0];
  const question = userInput?.questions[0];
  if (userInput !== undefined && question !== undefined) {
    // Several questions, checkboxes and typed answers need the full composer.
    const answerable =
      canRespond &&
      userInput.responseCapability !== "not_resumable" &&
      userInput.questions.length === 1 &&
      !question.multiSelect &&
      question.options.length > 0 &&
      question.options.length <= HUD_MAX_CHOICES;
    return {
      ...base,
      body: question.question,
      choices: answerable
        ? question.options.map((option) => ({
            label: option.label,
            action: { kind: "answer", value: option.value ?? option.label },
          }))
        : [],
      actions:
        userInput.responseCapability !== "not_resumable" &&
        userInput.questions.length === 1 &&
        question.allowCustomAnswer !== false
          ? [back, open, ...speak]
          : [back, open],
    };
  }

  const structure = appAtomRegistry.get(environmentThreadDetails.quietThreadAtom(ref));
  const lastMessage = structure?.projection.turnItems.findLast(
    (item) => item.type === "assistant_message",
  );
  const text =
    lastMessage === undefined
      ? ""
      : appAtomRegistry.get(environmentThreadDetails.assistantMessageTextAtom(ref, lastMessage.id));
  return {
    ...base,
    body: text?.trim() || m(msg("Loading…")),
    actions:
      card.tone === "done" || card.tone === "failed"
        ? [back, { label: m(msg("Dismiss")), action: { kind: "dismiss" } }, open, ...speak]
        : [back, open],
  };
}

/** Call from a click. Leaves the page for cards over passthrough until the user exits or opens one. */
export async function startPassthroughHud(
  m: MessageResolver,
  openThread: (ref: ScopedThreadRef) => void,
) {
  if (running) return;
  running = true;
  let unsubscribes: ReadonlyArray<() => void> = [];
  let detailUnsubscribes: ReadonlyArray<() => void> = [];
  let expanded: HudCard | null = null;
  let error: string | null = null;
  let responding = false;
  try {
    const fontFamily = getComputedStyle(document.body).fontFamily;
    const repaint = () => {
      const model = buildHudModel(
        appAtomRegistry.get(environmentThreadShells.quietThreadShellsAtom),
        appAtomRegistry.get(liveShellEnvironmentIdsAtom),
        new Date().toISOString(),
      );
      const labels = {
        tone: toneLabels(m),
        working: m(msg`${{ count: model.workingCount }} working`),
        more: model.moreCount > 0 ? m(msg`+${{ count: model.moreCount }} more`) : null,
        hide: m(msg("Hide")),
        exit: m(msg("Exit")),
      };
      const detail = expanded === null ? null : buildHudDetail(expanded, error, m);
      session.repaint((context) =>
        detail === null
          ? paintHudPanel(context, model, labels, fontFamily)
          : paintHudDetail(context, detail, labels, fontFamily),
      );
    };
    const showList = () => {
      for (const unsubscribe of detailUnsubscribes) unsubscribe();
      detailUnsubscribes = [];
      expanded = null;
      error = null;
      setHudVoiceTarget(null);
      repaint();
    };
    /** Sends an answer, then returns to the list; a failure stays on the card. */
    const respond = async (send: () => Promise<{ readonly _tag: string }>) => {
      if (responding) return;
      responding = true;
      const result = await send();
      responding = false;
      if (result._tag === "Failure") {
        error = m(msg("Could not send. Open the thread to answer."));
        repaint();
        return;
      }
      showList();
    };
    const session = await startHudSession({
      onAction: (action) => {
        const card = expanded;
        switch (action.kind) {
          case "exit":
            session.end();
            return;
          case "open":
            openThread(action.ref);
            session.end();
            return;
          case "back":
            showList();
            return;
          case "expand": {
            const model = buildHudModel(
              appAtomRegistry.get(environmentThreadShells.quietThreadShellsAtom),
              appAtomRegistry.get(liveShellEnvironmentIdsAtom),
              new Date().toISOString(),
            );
            expanded =
              model.cards.find(
                (candidate) =>
                  candidate.ref.threadId === action.ref.threadId &&
                  candidate.ref.environmentId === action.ref.environmentId,
              ) ?? null;
            if (expanded === null) return;
            const projectId = readThreadShell(action.ref)?.projectId;
            if (projectId !== undefined) setHudVoiceTarget({ ref: action.ref, projectId });
            // Subscribing loads the thread's detail, which the list does without.
            detailUnsubscribes = [
              appAtomRegistry.subscribe(
                environmentThreadDetails.pendingRequestsAtom(action.ref),
                repaint,
              ),
              appAtomRegistry.subscribe(
                environmentThreadDetails.quietThreadAtom(action.ref),
                repaint,
              ),
            ];
            repaint();
            return;
          }
          case "dismiss":
            if (card === null) return;
            void respond(() =>
              runAtomCommand(
                appAtomRegistry,
                threadEnvironment.visit,
                {
                  environmentId: card.ref.environmentId,
                  input: { threadId: card.ref.threadId, visitedAt: new Date().toISOString() },
                },
                { reportFailure: false },
              ),
            );
            return;
          case "approval": {
            const requestId = card
              ? appAtomRegistry.get(environmentThreadDetails.pendingRequestsAtom(card.ref))
                  ?.approvals[0]?.requestId
              : undefined;
            if (card === null || requestId === undefined) return;
            void respond(() =>
              runAtomCommand(
                appAtomRegistry,
                threadEnvironment.respondToApproval,
                {
                  environmentId: card.ref.environmentId,
                  input: { threadId: card.ref.threadId, requestId, decision: action.decision },
                },
                { reportFailure: false },
              ),
            );
            return;
          }
          case "answer": {
            const userInput = card
              ? appAtomRegistry.get(environmentThreadDetails.pendingRequestsAtom(card.ref))
                  ?.userInputs[0]
              : undefined;
            const question = userInput?.questions[0];
            if (card === null || userInput === undefined || question === undefined) return;
            const answers = buildPendingUserInputAnswers(userInput.questions, {
              [question.id]: togglePendingUserInputOptionSelection(
                question,
                undefined,
                action.value,
              ),
            });
            if (answers === null) return;
            void respond(() =>
              runAtomCommand(
                appAtomRegistry,
                threadEnvironment.respondToUserInput,
                {
                  environmentId: card.ref.environmentId,
                  input: { threadId: card.ref.threadId, requestId: userInput.requestId, answers },
                },
                { reportFailure: false },
              ),
            );
            return;
          }
          case "voice": {
            const { speech, draft } = readHudVoice();
            error = null;
            if (action.step === "start" || action.step === "redo") {
              writeHudVoiceDraft("");
              speech?.start();
              return;
            }
            if (action.step === "stop") {
              speech?.stop();
              return;
            }
            if (action.step === "cancel") {
              speech?.cancel();
              writeHudVoiceDraft("");
              return;
            }
            const text = draft.trim();
            const thread = card ? readThreadShell(card.ref) : null;
            if (card === null || thread === null || text.length === 0) return;
            const userInput = appAtomRegistry.get(
              environmentThreadDetails.pendingRequestsAtom(card.ref),
            )?.userInputs[0];
            const question = userInput?.questions[0];
            if (userInput !== undefined && question !== undefined) {
              const answers = buildPendingUserInputAnswers(userInput.questions, {
                [question.id]: setPendingUserInputCustomAnswer(question, undefined, text),
              });
              if (answers === null) return;
              void respond(() =>
                runAtomCommand(
                  appAtomRegistry,
                  threadEnvironment.respondToUserInput,
                  {
                    environmentId: card.ref.environmentId,
                    input: { threadId: card.ref.threadId, requestId: userInput.requestId, answers },
                  },
                  { reportFailure: false },
                ),
              );
              return;
            }
            void respond(() =>
              runAtomCommand(
                appAtomRegistry,
                threadEnvironment.startTurn,
                {
                  environmentId: card.ref.environmentId,
                  input: {
                    threadId: card.ref.threadId,
                    message: { messageId: newMessageId(), role: "user", text, attachments: [] },
                    ...(thread.modelSelection ? { modelSelection: thread.modelSelection } : {}),
                    runtimeMode: thread.runtimeMode,
                    interactionMode: thread.interactionMode,
                  },
                },
                { reportFailure: false },
              ),
            );
            return;
          }
        }
      },
      onEnd: () => {
        for (const unsubscribe of [...unsubscribes, ...detailUnsubscribes]) unsubscribe();
        setHudVoiceTarget(null);
        running = false;
      },
    });
    unsubscribes = [
      appAtomRegistry.subscribe(environmentThreadShells.quietThreadShellsAtom, repaint),
      appAtomRegistry.subscribe(liveShellEnvironmentIdsAtom, repaint),
      subscribeHudVoice(repaint),
    ];
    repaint();
  } catch {
    running = false;
    toastManager.add({ type: "error", title: m(msg("Could not start the passthrough HUD")) });
  }
}
