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

## Phase 1, part 2: app module on the emulator (2026-12-15)

Where it ran: Matthew's Windows PC, driven by a Claude Code session through Remote Control, because the cloud session cannot reach Google's or PICO's download hosts. Matthew chose the PC, chose to reinstall the emulator in place, and approved pushes from it.

PICO CLI commands used there (`npx --yes @picoxr/pico-cli@1.0.0`, telemetry off):

| Command | Used for |
| --- | --- |
| `pico-cli project create` | The official template, read for the build setup (SDK 6.3.4, AGP 8.13.2, Kotlin 2.1.20). |
| `pico-cli project icon create` | Launcher and 3D icon resources from `branding/icon-layers`. |
| `pico-cli emulator install 6.3.1 --yes` | Reinstall of the emulator (this accepts PICO's SDK license; Matthew was told). |
| `pico-cli emulator start --avd NeuffXR_Code` | Start the emulator. |
| `pico-cli interact query` / `perform` / `act` | Find and press controls through accessibility. |
| `pico-cli emulator input tap --source eye_hand` | Gaze and pinch simulation. |
| `pico-cli capture screenshot`, `pico-cli capture camera move` | Screenshots, head turns. |

Plus `gradlew :app:assembleDebug`, `adb install -r`, `adb shell monkey` to launch, and `javap` on the SDK jars to confirm API signatures before use.

Seen on the emulator: the app starts in demo mode with no crash; Approve, a three-choice answer and Dismiss work; the launcher shows the icon and name. Screenshots: `docs/screens/phase1`.

Matthew's feedback from this build, by voice: the window looked white behind dark cards (fixed by turning off the system's glass and drawing a dark background), and opening a card was jittery (fixed with one short cross-fade and height ease).

## Phase 2: two modes, tabs, look, voice (2026-12-15)

Directed by Matthew:

- HUD behaviour: "it should show status like as it's like passive mode. And then like if one is actively asking like a question or wants an update, then it brings up those expands to those options. Or you can like click on it to see more about that thread or like have like shortcuts."
- "Improve the pico design to make it more sleek and professional".
- Voice: he chose to bundle an offline speech model after the emulator was found to have no speech recognizer, and approved the model download.

Built by the agent (cloud session writes and unit-tests `core`; the PC session compiles, runs, fixes what only a compiler or the emulator shows, and takes screenshots):

- HUD: a Stage in mixed passthrough with one panel on a camera anchor. Passive status rows; a thread that needs an approval or an answer opens by itself; results never do. Found on the emulator and fixed there: the system does not hide the window when a Stage opens (the app minimizes it by id and restores it on return), and the panel jumped when it shrank (fixed frame anchored at its top-right corner).
- Workspace window: tabs for Needs you, Threads and About. About shows the unofficial notice and the NOTICE file packaged from the repository.
- Look: own buttons with one white primary action per card, status chips, hairline edges. PICO's hover effect was added to the custom controls after the emulator showed they had lost the gaze highlight.
- Voice reply: Speak, live words, transcript, Send or Redo. Speech to text runs on the device with the Vosk library 0.3.75 and its small English model, both Apache 2.0; the model is fetched at build time and checked by SHA-256. The library's API was confirmed with `javap` on the published AAR before it was used.

Tests: `core` has 33 unit tests (protocol, attention rules, demo server, controller including HUD auto-open and voice).

Seen on the emulator: handoff in both directions, HUD auto-open and answer by eye-hand taps, tabs, the restyle (`docs/screens/design`, before and after), and the voice flow in the window and in the HUD (`docs/screens/phase2`). Not established: smoothness and edge shimmer (the emulator draws 8 to 10 frames a second) and speech accuracy with a real voice (the test played speech from speakers into the PC microphone and the words came out wrong).

Models: Claude Fable 5.2 in the cloud session; Claude Opus 5.5 in the PC session (per its commit trailers).

## Phase 3: thread windows, view in room, live pairing (2026-12-15 to 2026-12-16)

Directed by Matthew:

- A card with one question, "Choose what placement should do, since PICO won't let apps pin windows". He chose "Skip placement": no plane snapping and no saved anchors; windows are placed by hand as PICO allows. The agent had found, with probes on the emulator, that an app can place a window only when it opens, and that saved anchors return "provider not ready" in the emulator.
- A comment on a screenshot: "what are these white corners?" on a thread window.

Built by the agent:

- Thread windows: each thread in its own window, with Changes (diff) and Output (commands) as smaller companion windows under it that close with it. Opening the same thread twice brings its window forward. The window API was confirmed with `javap` and a throwaway probe app before use.
- View in room: a small original garden-bed model (34 KB, made by a script in `tools/`, no image or 3D generation model) ships with the demo; move, turn and scale rules are in `core` with tests.
- Live pairing: the link is traded for an access token, each socket gets a one-time ticket, a dropped connection reconnects with a growing pause, and an ended session returns to the demo. The first draft would have been turned away by a real server: reading the server's socket code showed it requires a protocol-version parameter, which was added before anything was run. In the app: a Server tab, the token encrypted with a device-keystore key, OkHttp 4.12.0 (Apache 2.0) for the two HTTP calls and the socket.
- README for judges, signing steps and submission notes.

Tests: `core` has 45 unit tests; the pairing tests use a scripted HTTP answerer and the demo server as the socket.

Commands in the cloud session: `gradle -p <scratch settings> :core:test` after each change (the cloud session cannot build the Android app).

Models: Claude Fable 5.2 in the cloud session; Claude Opus 5.5 in the PC session (per its commit trailers).

## Live demo replies (2026-12-16)

Directed by Matthew: "I will also have a demo mode if its not connected to your PC where itll be connected to claude API, haiku". The agent pointed out that a key inside a public APK can be extracted and that the brief said never to bundle or request one, and asked where the key should live. Matthew chose "Small relay you host".

Built by the agent: `relay/`, first as a Cloudflare Worker and then, at Matthew's request ("could a page work?" ... "ok do it. get it on my personal cloudflare account. Ill then go in and set the API KEy"), as a Cloudflare Pages project with a server-side function (TypeScript, official Anthropic SDK, model `claude-haiku-5-5`, low effort) with a fixed prompt and daily caps per address and overall; in `core`, a `DemoReplier` the demo server asks before falling back to its scripted line after 15 seconds or any failure; in the app, a switch and a plain statement of what is sent on the Server tab. Also this round: formatted replies (headings, lists, code, tables) from a small Markdown reader in `core`.

Tests: `core` has 52 unit tests. The Worker type-checks; it has not been deployed or called, because that needs Matthew's Cloudflare account and API key, which the agent does not handle.

## Answering from threads, scrolling, guided demo (2026-12-16 afternoon)

Directed by Matthew, after pairing the emulator app with his own server:

- "In the app itself, i need to be able to scroll menus easilt"
- "Connected to my comuter is doesnt show my current thrad, and shows threads that should be settled"
- "whys in hud mode it says it needs the full thread to answer? but then I open the full thread and there is not an otpion to input or answer?"
- "Demo mode has to be better. Its a bit open-ended right now and hard to udnerstadn teh benfit of the HUD and spatial interface. Need a better strucutred demo mode. and stuff. And the projects need to be easier to understand and stuff"
- "The first step of the connection tutorial needs to explain it connects to T3."

Built by the agent:

- Thread windows can answer: a pending approval, every question of a request (single choice, several choices, typed) and a reply box. The agent read the server's contracts to find that all questions of one request are answered in a single command, with a list for multi-select. Cards take up to six choices.
- Thread list: threads the user has settled are left out, newest activity first; each row and card names its project and the Threads tab groups by project.
- Lists have a rail with page arrows and a thumb.
- Guided demo: the bundled demo server can start small and bring in the rest on cue, and can be put back to its opening. A tour in `core` (a pure step function plus a small runner) follows what the user does: answer an approval, start the HUD, answer a question that arrives there, come back, open a thread, view the model in the room. Demo content was rewritten in plain words across two fictional projects.

Tests: `core` has 59 unit tests, run in the cloud session after each change. The app side of this round was written in the cloud session, which cannot build Android, and compiled and checked on the emulator by the PC session afterwards.

A correction the agent made to itself: while matching the tutorial pictures to the real settings page, the PC session recorded short loops of Matthew's own settings page and began to place them in the tutorial. Matthew had chosen drawn pictures and said "none of my real info should be used", so the cloud session stopped it before anything was committed; the tutorial stays drawn, with made-up values.

## Review round and model change (2026-12-21)

Directed by Matthew: "Review and improve", then "update api to use 5.6".

Reviewed by the agent: every screen in docs/screens/phase6 and the code behind it. Found and changed:

- One thread the server refused made the app drop its whole connection and retry forever. It now retries that thread three times and says it could not be loaded.
- With a paired computer switched off, the app started with the demo's threads on screen as if they were the user's. It now says it is connecting and shows nothing else.
- When a session ended, the app went back to the demo without a word. It now says so. A connection that keeps dropping is retried less and less often.
- The HUD says when it is reconnecting, so old status is not read as current.
- Approvals show the agent's reason as well as its question. Requests the app cannot answer are shown instead of "Loading…". Long card text opens at its first line and says when there is more.
- Snoozed threads come back on time without news from the server.
- Guided demo: the busy agent starts working when the tour begins, not while the setup is being read; the first step waits for the right card; the recap has the window to itself; every demo thread opens with the user's request.
- Tutorial: step 1 shortened to fit, no Skip on the last step. Lists use the full width when nothing is out of view.

The relay's model moved from `claude-haiku-5-5` to `claude-sonnet-5-6` (there is no Haiku 5.6; Sonnet is the agent's reading of the request), and its fixed prompt now names both demo projects.

The PC session reviewed the same code at the same time, and its fixes were merged with the ones above:

- An open card keeps its buttons in view however little height it gets. On the tour's recap they had been pushed out, which an earlier round had missed.
- Skip step answers the request it skips, so no card is left in the way of the next step. The recap offers to connect a computer.
- A HUD card answered on the computer closes, so the next request can open. A request with several questions can be answered by voice.
- A pairing link the app cannot read is reported instead of leaving Connect greyed out.

The relay was redeployed with the new model; three fictional replies came back in 1.9 to 2.5 seconds.

Tests: `core` has 70 unit tests, all passing. Debug and release builds compile. This round has not been looked at on the emulator or a headset, so docs/screens/phase6 shows the screens from before it.

Later the same day Matthew asked for API work to go through the `claude-api` skill ("for api tools and stuff use the /claude-api skills to migrate and update our stuff"). The agent ran its model migration, API version and prompt audit steps on the relay, the only code here that calls the Claude API. The model settings, API version (2026-10-21) and prompt already matched the guide. Changed: a message that a safety check declines is retried by the API on another model (`fallbacks: "default"`), the SDK moved from 1.21.0 to 1.24.0, and the README's SDK license was corrected to Apache 2.0. Type check passes, and a run against a stubbed API confirmed the request and the handling of a normal, a retried and a declined reply.

## Interactions and systems round (2026-12-21, late evening)

Directed by Matthew: "Review and improve interactions, systems, etc". The agent read every flow in `core` and `app` and changed:

- Answers: a pinch in the first 0.6 seconds after a request appears is ignored, because a card can open by itself, or be replaced by the next one, under a hand that is already pinching. While the connection is down the buttons are off and the card says why. A send that gets no reply within 15 seconds stops waiting and says it was not confirmed, instead of staying busy.
- HUD: a thread that starts asking while another card is being read is offered on that card, and opens once the card is put away. A card can go straight to its thread's window in the Workspace. "+N more" opens the rest of the list, there and on the Needs you tab.
- Voice: the card says when the microphone is really on; before, it said "Listening" while the speech model was still loading. Cancelling during that load used to leave the microphone on with nothing on screen; it now never opens. Listening starts by itself once the permission is given. Thread windows can take a spoken reply, which lands in the text field to be checked before Send.
- Threads: opening a finished thread's window marks it as seen. Long threads open on their latest 30 messages, and very long diffs and outputs are cut with a note. The thread list decodes only the rows that changed.

The PC session then compiled it, walked the main flows on the emulator with the sound off, and fixed what it found: listening did not start after the permission was given; an answer could be sent twice by closing and reopening its card; one unreadable message from the server dropped the connection. "Back to demo" now asks first, and lists keep their place. It also counted Tailscale's address range as local, which the agent took out again: Matthew's choice was plain http for local addresses only, and phone carriers use that range too. Screens are in docs/screens/phase7.

Not checked on the emulator: a second request arriving while another HUD card is open, "+N more" on the HUD, spoken words landing in a thread window, and losing the connection to a real server.

Tests: `core` has 75 unit tests, all passing.

Models: Claude Opus 5.6 in the cloud session.
