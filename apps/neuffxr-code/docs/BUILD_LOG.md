# NeuffXR Code build log

For the Agentic Workflow category. Updated at the end of each phase. Times are UTC.

## Phase 0: research, plan, branding drafts (2026-12-15)

**AI tools and models.** Claude Code (Anthropic), cloud session, working in a Claude project
thread. Models: Claude Opus 5.5, then Claude Fable 5.2, as reported by the session. No other AI
tool was used. No sub-agents were used.

**What Matthew directed.** Two prompts, kept verbatim in the project thread:
1. The full brief: goal, branch and layout, the phase 0 reading list, nine features in priority
   order, licensing and branding rules, contest deliverables, verification, phases.
2. The follow-up naming the app NeuffXR Code, the package id, the folder, the tagline, and asking
   for original branding shown as PNGs before it is applied.

**What the agent did.**
- Created branch `pico-native` from `origin/main`.
- Read the repo documents and code listed in PLAN.md section 1 and derived the protocol subset.
- Read the WebXR prototype on `claude/project-thread-4c9ue1` for the card, voice and model rules.
- Wrote `docs/PLAN.md`.
- Designed the mark, wordmark, palette and adaptive icon with a Python script (fontTools for the
  wordmark outlines) and rendered previews with headless Chromium (Playwright). No image-generation
  model was used. Font: Sora SemiBold (SIL OFL 1.1), from the `@fontsource/sora` npm package.

**PICO CLI commands run** (cloud container, Linux):

| Command | Result |
| --- | --- |
| `npm i @picoxr/pico-cli` | Installed 1.0.0 |
| `pico-cli --version`, `--help`, `knowledge --help`, `setup --help`, `doctor --help`, `interact --help`, `project create --help` | OK |
| `pico-cli telemetry disable` | Telemetry disabled |
| `pico-cli doctor --format json` | Failed checks: PICO_HOME, Android SDK, knowledge not selected |
| `pico-cli setup --agent-tool claude-code --region row --yes` | Agent plugins installed. PICO_HOME, knowledge data and Unity CLI not ready (hosts blocked by the container's network policy) |
| `pico-cli doctor --fix` | Could not repair PICO_HOME or Unity CLI |
| `pico-cli knowledge pull` | Failed: `lf-devtools.picoxr.com` and `setting-global-api.picovr.com` not reachable |
| `pico-cli project create --sdk-type spatial --template planar …` (scratch directory) | Failed: template manifest not reachable. Reported SDK 6.3.4 |

**Not done / not verified.** No app code exists. No build, no emulator run. PICO APIs in the plan
come from the CLI plugins' reference files only and are not yet compiled.

## Rebrand step (2026-12-15)

The working folder name `apps/pico-spatial/` was never created; the project starts directly as
`apps/neuffxr-code/` with the name NeuffXR Code. Branding drafts are in `branding/` and
`docs/screens/branding/`, waiting for approval before they are applied to the app.

## Branding, second draft (2026-12-15)

Matthew rejected the first draft (three panels orbiting a point, mint and coral palette, Sora
wordmark) and supplied his NeuffXR logo: lowercase bold "neuffxr", white on near-black, with a
silver gradient on the x. The agent sampled the logo's colors and rebuilt the mark (gradient x plus
a cursor bar), the wordmark (Inter Bold and Regular, SIL OFL 1.1, as paths), a monochrome palette
with four card tones, and two icon options, using the same script-and-headless-Chromium method. No
image-generation model was used. The agent also noted that the official T3 Code icon is a silver
letterform on black and offered a light-tile icon as the distinct option. Waiting for approval.

## Branding, third draft (2026-12-15)

Matthew asked for chromatic aberration on the x and said the x should not be the icon. The agent
added a red and cyan fringe to the x in the wordmark (subtle and stronger versions), removed the x
mark and its icon files, and drew four icon concepts without the x, by script as before. Waiting
for his pick.

Later the same day Matthew asked to remove the chromatic aberration; the x went back to the plain
silver gradient. The four icon concepts are unchanged.

Matthew then chose the orbit direction and asked that it read more clearly as a coding app. The
agent drew four orbit variants with code cues. Waiting for his pick.

Matthew picked variant 3 (code lines on the panels). The agent made the final mark, lockup, 512 px
icon and Android adaptive icon layers from it, with slightly bolder code lines.

## Phase 1, part 1: core module (2026-12-15)

Model: Claude Fable 5.2 in a Claude Code cloud session. No sub-agents. Matthew's prompt for this step was "cool now build it".

Agent-built, in `core/` (plain Kotlin, no Android or PICO dependency):

- `data/protocol`: frame codec for the server's JSON RPC frames, a client that runs requests and streams over a text transport (acknowledges each chunk, interrupts a stream when its reader leaves), the pairing-link parser, and reducers for the thread list and one thread.
- `data/repository`: the `AgentServer` interface the UI talks to, and its RPC implementation (approve, deny, answer, mark seen, send a message).
- `domain/usecase`: which threads make a card and in what order, what an expanded card shows, the voice-reply state machine, and a UI-free controller for the attention queue.
- `data/demo`: the scripted demo server and its fictional "garden-planner" project with Agent A and Agent B: one approval, one three-choice question, one failure, one finished build with a diff and command output, one thread that streams text.

How it was directed: the rules were re-implemented from reading the server project's TypeScript (thread status, unseen completion, snooze wake, pending requests) and the WebXR prototype's card logic. No TypeScript was copied.

Commands run in the cloud session:

| Command | Result |
| --- | --- |
| `gradle :core:compileKotlin` | Failed twice: `dl.google.com` is blocked by the session's network policy, then Maven Central answered 429. Passed after scoping the Google repository to Android groups and waiting. |
| `gradle :core:test` | First run: 23 tests, 2 failed. Both were wrong test expectations (a fifth card is counted as "+1 more", and a stream that is left early is interrupted without an acknowledgement). |
| `gradle :core:test --tests '*DemoServerTest'` | 10 passed. |
| `gradle :core:test --tests '*AttentionControllerTest'` | First run 1 of 4 failed (test expected the wrong card order); 4 passed after the fix. |
| `gradle wrapper --gradle-version 8.14.3` | Wrote `gradlew`. |

Not done in this step: nothing was built for Android or run on the PICO emulator. `dl.google.com` (Android Gradle plugin, AndroidX) and the PICO download hosts are blocked in the cloud session, so the app module has to be built on Matthew's PC.

## Direction change (2026-12-15)

Matthew, by voice after the first build: "for the Pico version, it needs to be more like our WebXR version, where it's more like oriented towards like a HUD, where you can like just talk to it and not be like a full screen sort of thing." PLAN.md section 0 records the change: the HUD in passthrough becomes the main experience, voice the main input, and the planar window the doorway. Directed by Matthew; the plan text and API lookup were done by the agent.

## Refinement: two modes (2026-12-15)

Matthew, by voice: the panels and the HUD felt mixed together; it has to be "one fluid experience" where the menu with tabs and windows is one thing for when he is using the app, and the HUD is a separate thing where passthrough is the focus and he tracks status while working in the real world. He also asked for an all-dark look and for smooth card opening. PLAN.md section 0 was rewritten as Workspace mode, HUD mode and the handoff between them. Directed by Matthew; written by the agent.
