# NeuffXR Code: plan (phase 0)

Status: waiting for Matthew's approval. Nothing below is built yet except the branding drafts.

NeuffXR Code is a native PICO OS 6 app (Kotlin, PICO Spatial SDK). It is a spatial remote control
for coding agents and connects to an existing T3 Code server the way the web and mobile clients
do. Unofficial. Not affiliated with, endorsed by or maintained by T3 Tools, Inc.

- Package id: `com.mkneuffer.neuffxrcode`. Folder: `apps/neuffxr-code/`. Future repo: `mkneuffer/neuffxr-code`.
- Contest: PICO Space Program "Build with AI", Android track (Kotlin + PICO Spatial SDK), plus Best
  Use of Frontier Models and Best Use of Agentic Workflow. Closes 2027-02-01 12:00 PT. Working build
  by mid-January.

## 0. Direction change, 2026-12-15: HUD first

Matthew, after the first build: the PICO app should work like the WebXR passthrough HUD. It is something you glance at and talk to while you do other things, not a full window you sit in front of. Where this section and the sections below disagree, this section wins.

What changes:

- **The HUD is the app.** The main experience is a mixed-reality Stage (passthrough) with a small stack of cards held at the edge of view. An empty queue means nothing is drawn and the room is clear. The cards follow the head with a lazy catch-up, as in the WebXR HUD, and can be hidden with one action.
- **Voice is the main input.** Every card that takes a reply offers Speak, and the spoken draft shows on the card with Send, Redo and Cancel. Approve, Deny, the up-to-three choices and Dismiss stay as pinch targets.
- **The planar window becomes the doorway, not the destination.** It is what the launcher opens: start the HUD, switch demo and live mode, About. The attention list built in phase 1 stays there as the fallback for when the Stage is not open.
- **Thread windows are secondary.** "Open" on a card still opens that thread in its own window with diff and terminal companions, but they are no longer the centre of phase 2.

PICO APIs for the HUD (from the PICO CLI reference files; to be confirmed by building, as before):

| Need | API |
| --- | --- |
| Passthrough space | `openStage` / `closeStage`, Stage style mixed |
| Cards that stay with the head | `AnchorEntity(AnchorTarget.createCameraTarget())` from `com.pico.spatial.core.ecs`, holding the card panel |
| Compose cards in 3D | `SpatialView` with an attachment panel on that entity |
| Pinch on a card | spatial tap gesture on the panel; gaze targets it |
| Voice | Android `SpeechRecognizer` if PICO OS 6 provides an on-device service; checked in the emulator before anything is built on it |

Open points to settle by testing, not by guessing:

1. Whether a camera-anchored panel is comfortable when rigidly locked. If it is not, the panel is placed in the world and moved toward the head's pose when it drifts out of view, which is what the WebXR HUD does.
2. Whether the emulator's hand simulation can pinch a head-anchored panel.
3. Whether speech recognition exists on PICO OS 6. If it does not, Matthew decides the fallback.

Revised phases:

1. Done in code: core, demo server, attention list window. Emulator run and screenshots pending.
2. **HUD:** Stage with head-following cards, expand in place, Approve / Deny / choices / Dismiss by pinch, Hide and Exit. Screenshots, then stop.
3. **Voice** on the HUD cards, then "Open" into thread windows with diff and terminal.
4. Placement with anchors for opened windows, view in room for the model.
5. Live pairing, polish, README, signed APK, BUILD_LOG, SUBMISSION.

## 1. What was read, and what could not be

| Source | Result |
| --- | --- |
| `AGENTS.md`, `docs/user/remote-access.md`, `docs/user/devices.md`, `docs/internals/00,01,04,09` | Read on `main`. |
| `docs/user/headsets.md` | Exists only on `claude/project-thread-4c9ue1`; read from there. |
| `packages/contracts`, `packages/client-runtime`, `packages/shared/src/remote.ts`, `apps/server/src/ws.ts` | Read for the protocol subset in section 2. |
| WebXR prototype: `apps/web/src/hud/*`, `roomModelViewer.ts` | Read for the rules in section 3. |
| `@picoxr/pico-cli` 1.0.0 | Installed in the cloud container. `pico-cli setup --agent-tool claude-code --region row --yes` installed the agent plugins (PICO-Intelligent-Plugins) with their skills and reference files. |
| PICO development knowledge base (`pico-cli knowledge pull`) | **Not available.** The cloud container's network policy blocks `lf-devtools.picoxr.com` and `setting-global-api.picovr.com`. |
| Project template (`pico-cli project create --template planar`) | **Not available** for the same reason. The CLI reported embedded SDK version 6.3.4, template line 6.3. |
| developer.picoxr.com pages | The pages are rendered by script; fetching returned only navigation. Not usable from here. |
| PICO emulator | Needs a Windows or macOS hypervisor. It cannot run in the cloud container. |

Consequence: every PICO API named in this plan comes from the reference files shipped inside the
PICO CLI plugins (cited as `plugin:` paths, relative to
`PICO-Intelligent-Plugins/pico-spatial-agentic-tools/skills/`). Those files say they were checked
against the SDK source, but several were written for SDK 6.2.x. Each API must be confirmed against
the 6.3 knowledge base and by compiling before it is used. Items marked UNVERIFIED have no source yet.

## 2. Protocol subset (stock server, no server changes)

Wire facts, from `packages/contracts` and `packages/client-runtime`:

**Pairing and auth (bearer path, no DPoP, no cookies)**

1. Pairing link: `https://<host>/pair#token=<token>` (`?token=` and the hosted form
   `…/pair?host=<host>#token=…` are also accepted). Source: `packages/shared/src/remote.ts`.
2. `GET /.well-known/t3/environment` gives the environment descriptor (id, label, capabilities).
3. `POST /oauth/token`, form-encoded: `grant_type=urn:ietf:params:oauth:grant-type:token-exchange`,
   `subject_token=<token>`, `subject_token_type=urn:t3:params:oauth:token-type:environment-bootstrap`,
   `requested_token_type=urn:ietf:params:oauth:token-type:access_token`, optional `scope`,
   `client_label`, `client_device_type`, `client_os`. Returns `access_token`, `token_type`,
   `expires_in`, `scope`.
4. `POST /api/auth/websocket-ticket/rpc` with `Authorization: Bearer <access_token>` returns a
   short-lived `ticket` (fall back to `/api/auth/websocket-ticket` on 404 for older servers).
5. WebSocket `wss://<host>/ws?wsTicket=<ticket>`.
6. `GET /api/auth/session` with the bearer token checks the session and its scopes.

The app requests only `orchestration:read`, `orchestration:operate` and `filesystem:read`. The
access token is stored in the Android Keystore. No provider key, token or login ever passes through
the app.

**RPC framing.** Effect RPC over the socket, JSON, one message per frame:

- Client sends `{_tag:"Request", id, tag, payload, headers:[]}`, `{_tag:"Ack", requestId}` for each
  stream chunk, `{_tag:"Interrupt", requestId}` to end a stream, `{_tag:"Ping"}`.
- Server sends `{_tag:"Chunk", requestId, values:[…]}`, `{_tag:"Exit", requestId, exit}`
  (`Success` or `Failure` with a cause list), `{_tag:"Defect"}`, `{_tag:"Pong"}`,
  `{_tag:"ClientProtocolError"}`.

**Methods used** (`ORCHESTRATION_V2_WS_METHODS`):

| Need | Method | Notes |
| --- | --- | --- |
| Thread list and attention state | `orchestration.subscribeShell` | Sent without the compact options, so rows arrive whole. Items: `snapshot`, `thread.updated`, `thread.removed`, `project.updated`, `project.removed`, `synchronized`. Resume with `afterSequence`. One subscription for the whole app. |
| One open thread | `orchestration.subscribeThread` `{threadId, afterSequence?}` | `snapshot` (a full projection), then `event` items. Only for a thread that has an expanded card or an open window; interrupted when it closes. |
| Approve / Deny | `orchestration.dispatchCommand` `runtime-request.respond` `{commandId, threadId, requestId, decision: "accept" \| "decline"}` | |
| Answer a question | same, with `answers` | Built like `buildPendingUserInputAnswers` in client-runtime. |
| Reply (new turn) | `dispatchCommand` `message.dispatch` `{commandId, threadId, messageId, text, attachments: [], modelSelection?, dispatchMode…}` | Exact required fields are copied from `threadCommands.ts` `startTurn` in phase 4. |
| Dismiss a done/failed card | `dispatchCommand` `thread.visit` `{commandId, threadId, visitedAt}` | Same as the HUD's Dismiss. |
| Diff companion | `orchestration.getTurnDiff` / `getFullThreadDiff` | Fetched when the companion opens. |
| Terminal companion | `orchestration.subscribeCommandOutput` `{threadId, itemId}` | `replace` / `append` frames; only while the companion is open. |
| `.glb` bytes | UNVERIFIED: `projects.readFile` or the `/api/assets` route | Settled in phase 4; demo mode bundles its model. |

**Thread events.** The thread stream sends domain events, mostly `<entity>.updated` carrying the
whole entity. The app reduces only what it shows: `message.updated`, `turn-item.updated`,
`runtime-request.updated`, `run.created`, `run.updated`, and the text-delta items (not requested at
first). Unknown events are ignored; a gap in `sequence` triggers a fresh subscribe. All JSON decoding
ignores unknown keys, so a newer server does not break the app.

**Data discipline (AGENTS.md).** One shell stream; thread streams only for what is on screen; no
polling; diffs and terminal output only on demand; reconnect with one backoff owner.

## 3. Rules ported from the WebXR prototype (re-implemented in Kotlin)

- A thread is listed only if it is not archived, not a subagent, side chat or workflow step, and not
  snoozed (`effectiveSnoozed`).
- Card tone, in priority order: **approval** (pending approval), **question** (pending user input,
  an action only the user can take, or a guest request), **failed** (failed or usage-limited, and
  not yet opened since), **done** (latest run completed after the last visit, not interrupted,
  cancelled or quiet). Other threads only add to a "N working" count.
- Sort approval, question, failed, done. Show at most 4 cards, then "+N more".
- Expanded card: approval shows detail and Deny / Approve when the request can still be answered;
  a question shows its options as buttons only when there is one question, single-select, with
  1 to 3 options, otherwise **Open**; done/failed shows the agent's last message with Dismiss, Open.
- Voice: Speak, Listening (live text), Done, transcript, then **Send / Redo / Cancel**. On a question
  that allows a custom answer the words are the answer; on a done or failed thread they start a new
  turn with the thread's saved model and modes.
- A failed send stays on the card with an error; success returns to the list.
- View in room: model normalised to 0.4 m, placed in front; one hand grabs and moves; a second hand
  scales by the change in distance between hands.

## 4. Architecture

Self-contained Gradle project. No dependency on the pnpm workspace.

```
apps/neuffxr-code/
  app/src/main/kotlin/com/mkneuffer/neuffxrcode/
    platform/      Application entry, containers, Keystore, speech, PICO integration
    domain/model/  ThreadShell, Card, PendingRequest, Message… (pure Kotlin)
    domain/usecase/ AttentionRules, CardDetail, VoiceDraft (pure Kotlin, unit tested)
    data/protocol/ RpcFrame, RpcClient, Pairing, DTOs (kotlinx.serialization)
    data/repository/ AgentServer interface, LiveAgentServer, DemoAgentServer
    ui/<feature>/  Screen + ViewModel + UiState/Event, per the PICO app-reference layout
  app/src/main/assets/demo/   scripted scenario JSON, demo .glb
  app/src/test/               protocol and rule tests using the demo server as fixture
  branding/  docs/  README.md  LICENSE  NOTICE  .gitignore
```

- `AgentServer` is the one seam: `shell: Flow`, `thread(id): Flow`, `respond`, `reply`, `visit`,
  `diff`, `commandOutput`, `file`. The UI never knows which implementation it has.
- **Demo mode** is `DemoAgentServer` speaking the same frames as section 2 through an in-memory
  transport, driven by a scripted JSON scenario: one approval, one multiple-choice question, one
  failure, one finished build with a diff, one running thread that streams text, one small `.glb`.
  Fictional project, "Agent A" / "Agent B". No network, accounts or keys. On by default at first
  launch. Because it uses the real frame codec, the same fixture backs the unit tests.
- Libraries (all with licenses listed in NOTICE): Kotlin coroutines, kotlinx.serialization, OkHttp
  (HTTP + WebSocket), PICO Spatial SDK via its BOM. Nothing else planned.

## 5. PICO APIs per feature

| Feature | APIs | Reference |
| --- | --- | --- |
| App entry, main window | `launch(::mainApp)`, `DefaultWindowContainer`, `PicoTheme`; launcher metadata `pico.spatial.windowcontainer.defaultsize`, `.materialbackground`, `.resizetype` | plugin: `spatial-design-to-app/app-reference/containers/planar.md` |
| Attention queue | Planar `WindowContainer` holding the card list; SpatialUI `Button`, `Text`, `ListItem`, `Badge` | same, plus `app-reference/components/*` |
| Multi-window threads | `WindowContainer(id=…)` declared per kind; `LocalSpatialNavigator.current.openWindowContainer(id, tag, bundle)` and `closeWindowContainer(id, tag)`; one instance per thread via `tag`; `Subwindow` or a second `WindowContainer` for diff and terminal with `placement = { Placement.right(main, offset) }` | plugin: `containers/planar.md`, `spatial-sdk-guideline/reference/models-beside-window.md`, `porting-android-app/references/multi-window-placement.md` |
| Gaze + pinch | Built-in SpatialUI controls take gaze/ray hover and pinch select from the OS; `spatialHoverEffect` on custom views; `detectSpatialTapGesture`, `detectSpatialDragGesture`, `detectSpatialScaleGesture`, `detectSpatialTransformGesture` from `com.pico.spatial.ui.foundation.gesture` | plugin: `app-reference/capabilities/gestures.md`, `hover.md` |
| Controller, keyboard, mouse | Standard Compose focus and pointer input on the same controls | UNVERIFIED on device; emulator check in phase 2 |
| Plane detection | `com.pico.spatial.sense.plane.PlaneTrackingManager` (`start`, `stop`, `subscribeAnchorUpdate`, `loadAllAnchors`) | plugin: `spatial-sdk-guideline/examples/Plane.kt`, `playbooks/scene-surface-placement.md` |
| Persistent anchors | `com.pico.spatial.sense.world.WorldTrackingManager` (`createAnchor`, `loadAnchor`, `removeAnchor`, `subscribeAnchorUpdate`), `WorldTrackingResult`; `AnchorEntity` | plugin: `app-reference/capabilities/world-anchors.md` |
| Room placement surface | `openStage` / `closeStage` (`com.pico.spatial.ui.platform.containers`), mixed style (`pico.spatial.stage.style=1`), `SpatialView`, `AttachmentPanel` on entities | plugin: `containers/stage.md`, `components/AttachmentPanel/README.md` |
| View in room | `Entity.loadSuspend("asset://…glb")`, `CollisionComponent` + `InteractableComponent`, transform gestures | plugin: `spatial-sdk-guideline/SKILL.md`, `reference/interaction-hit-testing.md` |
| Materials and readability | `PicoTheme`, window material background, `backgroundMaterial(Material.Regular)`; sizes from the designer skill | plugin: `pico-spatial-app-designer/design/*` |
| Voice | UNVERIFIED. No speech API appears in the CLI material. See question 3. | |

Naming note: the public overview calls the families SpatialCore, InteractionKit and SensePack. In
the Kotlin material available here, sensing is the `com.pico.spatial.sense.*` packages and gestures
live in `com.pico.spatial.ui.foundation.gesture`; I found no Kotlin package named InteractionKit.
To confirm once the knowledge base is reachable.

## 6. Decisions I need from Matthew

1. **Pinning windows to the room.** PICO's plane and anchor APIs work only in Full Space (a Stage);
   `WorldTrackingManager` is marked `@RequiredFullSpace`. Ordinary OS windows (`WindowContainer`)
   live in Shared Space, the user moves them, and an app can only request a starting position
   beside another window. So real windows cannot be pinned to a wall by the app. Proposed:
   - **Desk mode** (default): true PICO multi-window in Shared Space, next to other apps.
   - **Room mode**: one mixed-reality Stage in which each thread, diff and terminal is a Compose
     panel attached to an anchored entity, pinned to detected planes or the air, saved by anchor
     UUID and restored on relaunch. Opening a Stage hides other apps' windows.
   This satisfies both feature 4 and feature 5, at the cost of two layouts.
2. **Where builds and the emulator run.** Either allow the PICO hosts in this environment's network
   settings (so the knowledge base, template and SDK download here) and still run the emulator on
   the Windows PC, or do all PICO builds on the PC through Remote Control. The emulator needs the
   PC either way.
3. **Voice.** Plan: try Android `SpeechRecognizer` on the emulator and a device in phase 3 and report
   what it does. If PICO has no recognizer, options are the server's own `/api/voice/transcribe`
   (live mode only, uses the model set up on the host, no key in the app) and a scripted transcript
   in demo mode. No choice is made until the test.
4. **SDK line.** The CLI resolves SDK 6.3.4. Contest rules bar unreleased features, so the app uses
   only stable APIs: no `@Experimental*` opt-ins and no `pico.spatial.use_experimental_api`.

## 7. Risks

- PICO API details drift between 6.2 references and the 6.3 SDK. Mitigation: confirm in the
  knowledge base, compile early, keep PICO calls inside `platform/`.
- The emulator may not simulate planes, anchors or the microphone. Room mode and voice then need
  the scripted demo path to look right in emulator footage, and a real device for proof.
- No PICO headset is on hand (Quest 3 only). Everything is verified in the emulator.
- The thread event stream is large. Mitigation: reduce a small set, resubscribe on gaps.
- `./gradlew assembleRelease` standalone depends on how the Spatial SDK is distributed (the CLI
  material describes a local Maven repository under `~/.m2`). The README must state the SDK install
  step if it is not on a public repository.
- Signing: the keystore stays out of git; the release APK must not change after submission.

## 8. Milestones

| Phase | Contents | Ends with |
| --- | --- | --- |
| 0 | This plan, branding drafts | Approval |
| 1 (to ~Dec 22) | Gradle skeleton from the PICO template, protocol codec, demo server, attention cards, Approve / Deny / answer, unit tests | Emulator build and screenshots |
| 2 (to ~Jan 1) | Thread windows, diff and terminal companions, gaze + pinch, controller and keyboard checks | Screenshots |
| 3 (to ~Jan 10) | Room mode with anchors and saved layout, voice reply, view in room | Screenshots |
| 4 (to ~Jan 17) | Live pairing, polish, README, signed APK, BUILD_LOG, SUBMISSION | Release candidate |
| Buffer (to Feb 1) | Demo video, fixes, submission | Submitted |
