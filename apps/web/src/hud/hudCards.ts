import { scopeThreadRef } from "@t3tools/client-runtime/environment";
import type { EnvironmentThreadShell } from "@t3tools/client-runtime/state/models";
import { effectiveSnoozed } from "@t3tools/client-runtime/state/thread-settled";
import {
  hasUnseenCompletion,
  resolveThreadListRowStatus,
  type ThreadListStatus,
} from "@t3tools/client-runtime/state/thread-status";
import {
  isListedThreadLineage,
  type EnvironmentId,
  type ScopedThreadRef,
} from "@t3tools/contracts";

export type HudCardTone = "approval" | "input" | "failed" | "done";

export interface HudCard {
  readonly ref: ScopedThreadRef;
  readonly title: string;
  readonly tone: HudCardTone;
}

export interface HudModel {
  readonly cards: ReadonlyArray<HudCard>;
  /** Cards that did not fit. */
  readonly moreCount: number;
  readonly workingCount: number;
}

const HUD_MAX_CARDS = 4;

const TONE_ORDER: Record<HudCardTone, number> = { approval: 0, input: 1, failed: 2, done: 3 };

function cardTone(thread: EnvironmentThreadShell, status: ThreadListStatus): HudCardTone | null {
  if (status === "approval") return "approval";
  if (status === "input" || status === "action" || status === "request") return "input";
  if (status === "failed" || status === "limited") return "failed";
  return hasUnseenCompletion(thread) ? "done" : null;
}

/** The same threads the sidebar lists: no archived, snoozed, subagent or offline-environment rows. */
export function buildHudModel(
  threads: ReadonlyArray<EnvironmentThreadShell>,
  liveEnvironmentIds: ReadonlySet<EnvironmentId>,
  now: string,
): HudModel {
  const cards: HudCard[] = [];
  let workingCount = 0;
  for (const thread of threads) {
    if (thread.archivedAt !== null || !isListedThreadLineage(thread.lineage)) continue;
    if (!liveEnvironmentIds.has(thread.environmentId)) continue;
    if (effectiveSnoozed(thread, { now })) continue;
    const status = resolveThreadListRowStatus(thread);
    const tone = cardTone(thread, status);
    if (tone !== null) {
      cards.push({
        ref: scopeThreadRef(thread.environmentId, thread.id),
        title: thread.title,
        tone,
      });
    } else if (status === "working" || status === "preparing") {
      workingCount += 1;
    }
  }
  cards.sort((a, b) => TONE_ORDER[a.tone] - TONE_ORDER[b.tone]);
  return {
    cards: cards.slice(0, HUD_MAX_CARDS),
    moreCount: Math.max(0, cards.length - HUD_MAX_CARDS),
    workingCount,
  };
}
