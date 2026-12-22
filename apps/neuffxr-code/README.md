# NeuffXR Code

Your coding agents, around your room.

Unofficial. Not affiliated with, endorsed by or maintained by T3 Tools, Inc. Connects to servers running the open-source T3 Code project (MIT).

NeuffXR Code is a native PICO OS 6 app, written in Kotlin with the PICO Spatial SDK. It is a spatial remote control for coding agents: you see which agents are working and which ones need you, and you approve, answer or reply by look, pinch or voice, without leaving what you are doing in the room.

![The Workspace window](docs/screens/design/after-01-window.jpg)

## What it does

The app has two modes that hand over to each other.

- **Workspace** is for when you are using the app. One window has four tabs: Needs you, Threads, Server and About. Any thread opens in its own window, with its file changes and command output as companion windows under it, and a 3D model an agent produced can be viewed in the room.
- **HUD** is for when you are doing something else. Passthrough is the focus. A small panel that follows your head shows what each agent is doing. When an agent needs an approval or an answer, its card opens by itself with the choices; everything else stays a quiet status line. Hide shrinks it to a pill, and Open app returns to the Workspace.

Voice replies are transcribed on the device. Audio never leaves the headset.

## Requirements

- The official PICO emulator for PICO OS 6 (tested with emulator 6.3.1), or a PICO OS 6 device.
- `adb` on your path.
- To build from source: JDK 17, the Android SDK (platform 35), and network access to Google's Maven, Maven Central and PICO's Maven repository.

## Install on the PICO emulator

1. Start the emulator. With the PICO CLI: `pico-cli emulator start --avd <your AVD>`.
2. Install the APK from the GitHub release:

   ```
   adb install -r neuffxr-code.apk
   ```

3. Start it from the launcher (the icon with three orbiting panels), or:

   ```
   adb shell monkey -p com.mkneuffer.neuffxrcode -c android.intent.category.LAUNCHER 1
   ```

## Demo mode

The app starts in demo mode. Nothing has to be set up: the app carries its own scripted server and needs no account or key.

When the build names a reply relay (see [relay/README.md](relay/README.md)), the demo agents write their answers with a frontier model, Claude Sonnet 5.6, instead of fixed lines: say anything to an agent and it answers in character. The model's key lives only on the relay, never in the app. What is sent is the fictional thread and what you said to it. The Server tab has the switch, and with it off, or with no network, the agents use their scripted lines and demo mode makes no network call.

The demo is fictional: two small projects worked on by two agents, "Agent A" and "Agent B". "Garden Planner app" is a phone app that tells gardeners what to plant and when; "Seed Shop website" is the online shop where people buy seeds. Each project's one-line description shows under its name in Threads.

It opens with a guided tour. A setup screen says what the demo is, names the projects and lists three chapters; each chapter shows one reason to use the app in a headset. A strip at the top says what to try next and moves on when you do it (Skip step and End tour are always there):

| Chapter | What you do | What it shows |
| --- | --- | --- |
| 1. Answer from anywhere | Open the card of the agent that stopped, then Approve or Deny | Agents stop when they need you, and you answer from wherever you are |
| 2. Get your room back | Press **Start HUD**, wait a few seconds until a second agent's question opens by itself, pick a choice or press Speak, then press Open app | The app shrinks to a small status over passthrough and reaches you only when an agent needs you |
| 3. Work all around you | Open "Design a raised bed in 3D", which has just finished, press Open thread, then View in room | A thread in its own window, and the model the agent made, in the room |

Skip step does the step for you, so nothing is left waiting. The tour ends with a recap and a button to connect your own computer.

After the tour the whole demo is there to explore: a failed thread to follow up on, file changes and command output, and an agent whose text is still arriving. The Server tab has **Restart tour**.

In the emulator, the hand-tracking simulation (eye and hand taps) operates every control. A mouse works too.

## Live mode (optional)

Live mode connects the app to T3 Code running on your computer (get it from t3.codes, then add a project and an agent). It is the recommended way to use the app, and the first-launch welcome offers it first. It is not needed to judge the app.

1. On the computer that runs your agents, create a one-time pairing link. In the server's desktop app that is Settings, Sharing & access, **Create link**; with its CLI, `t3 pair`. The link ends in `#token=` and 12 characters: those are the code. For a headset on your Wi-Fi, switch on **Network access** on the same page first: the server restarts once, and the line under **Network access** then reads *Reachable at* and the address to enter (like `192.168.1.20:3773`). A code works once and expires after a few minutes.
2. In the app, choose **Connect my computer** on the welcome, or open the **Server** tab. Enter the address and the code and press **Connect**. The address is remembered, so pairing again needs only a new code.
3. If you would rather not type the address and code, put the whole pairing link (`t3 pair`) in **Or the whole link**, typed or pasted with the headset keyboard; it fills both. adb can also hand one over, which only fills the fields:

   ```
   adb shell am start -n com.mkneuffer.neuffxrcode/.platform.PairActivity --es pair "https://your-server/pair#token=..."
   ```

4. The pill in the header shows the server's address. If the connection drops, the app reconnects by itself. **Back to demo** forgets the server.

What the app stores and sends:

- The pairing code is used once, to sign this headset in. The server answers with an access token for this headset only, which is kept encrypted with a key in the device keystore.
- The app never asks for, bundles or stores any API key, provider token or subscription login. Your agents and their credentials stay on your computer.
- Addresses must be `https`, with one exception: a numeric address on your local network (for example `192.168.1.20:3773`), which a server on home Wi-Fi answers over plain `http`. Names are never treated as local.
- When the session ends on the server, the app returns to demo mode and you pair again.

## Build from source

This folder is a complete Gradle project. It does not use the rest of the repository it sits in, and it can be split out with `git subtree split --prefix=apps/neuffxr-code`.

```
./gradlew :core:test          # unit tests: protocol, attention rules, demo server, pairing
./gradlew assembleDebug       # debug APK in app/build/outputs/apk/debug
./gradlew assembleRelease     # release APK in app/build/outputs/apk/release
```

The first build downloads the small English speech model (41 MB, Apache 2.0) and checks its SHA-256. `-PskipSpeechModel` builds without it; the app then has no Speak button.

Layout:

- `core/`: plain Kotlin, no Android or PICO dependency. The protocol client, the attention rules, pairing and reconnect rules, and the scripted demo server that the tests also use.
- `app/`: the PICO app. Windows, the HUD Stage, voice, the model viewer, storage and networking.
- `relay/`: the optional Cloudflare Pages function that writes live demo replies. It holds the model key; the app never does.
- `branding/`: the mark, wordmark, icon and palette. See [docs/BRAND.md](docs/BRAND.md).
- `docs/`: [build log](docs/BUILD_LOG.md), [plan](docs/PLAN.md), [submission notes](docs/SUBMISSION.md), screenshots.

## Signing a release

The keystore and its passwords never go in git. `.gitignore` excludes `*.jks`, `*.keystore` and `keystore.properties`.

1. Create a keystore once, outside the repository, and back it up. The same key must sign every later version.

   ```
   keytool -genkeypair -v -keystore /path/outside/the/repo/neuffxr-code.jks -alias neuffxr-code -keyalg RSA -keysize 4096 -validity 10000
   ```

2. Create `keystore.properties` in this folder (it is ignored by git):

   ```
   storeFile=/path/outside/the/repo/neuffxr-code.jks
   storePassword=...
   keyAlias=neuffxr-code
   keyPassword=...
   ```

3. Build and check the signature:

   ```
   ./gradlew assembleRelease
   apksigner verify --print-certs app/build/outputs/apk/release/app-release.apk
   ```

Without `keystore.properties`, `assembleRelease` still builds, and the APK is unsigned (`app-release-unsigned.apk`).

4. Attach the signed APK to a GitHub release as `neuffxr-code.apk`. Do not replace it after submitting.

## License

MIT, Copyright (c) 2026 Matthew Neuffer. See [LICENSE](LICENSE). Third-party notices and license texts are in [NOTICE](NOTICE) and are shown in the app under About.
