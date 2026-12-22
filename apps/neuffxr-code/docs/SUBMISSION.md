# Submission notes

For the PICO Space Program "Build with AI" entry. Android track; Best Use of Frontier Models; Best Use of Agentic Workflow. Submissions close 2027-02-01 12:00 PT.

## Description

**Short (one line).** NeuffXR Code keeps your coding agents around your room: see what they are doing and approve, answer or reply by look, pinch or voice.

**Long.** Coding agents work for minutes at a time and then stop to ask something: may I run this command, which of these options, here is the result. Today that means watching a monitor. NeuffXR Code moves that waiting into the room. In HUD mode you keep working in passthrough while a small panel follows your head and shows each agent's status in a line. When an agent needs you, its card opens by itself with the choices; a pinch approves, a spoken sentence answers, and the panel goes quiet again. When you want the detail, the Workspace gives each thread its own window with its conversation, file changes and command output, and a 3D model an agent produced can be placed in the room at real size, moved with one hand and scaled with two.

The app is a native PICO OS 6 app in Kotlin on the PICO Spatial SDK. It starts in a self-contained demo with fictional agents and needs no network, account or key. Optionally it pairs with your own open-source agent server over HTTPS; it never asks for or stores any provider key or login.

It was built almost entirely by AI coding agents under one person's direction, with every step recorded in [BUILD_LOG.md](BUILD_LOG.md).

## Demo video shot list (under 3 minutes, emulator footage only)

| Time | Shot | Says |
| --- | --- | --- |
| 0:00 to 0:20 | HUD over passthrough. Status lines tick; an approval card opens by itself; pinch Approve; the card folds away and the line changes to Working. | "My agents are working. One needs me. Done." This is the best moment, so it goes first. |
| 0:20 to 0:40 | Title: name, tagline, icon. Then the Workspace window with its tabs. | What the app is, in one sentence. |
| 0:40 to 1:05 | Needs you tab: open the question card, press Speak, the words appear, Send. | Voice is transcribed on the device. |
| 1:05 to 1:35 | Threads tab: open the finished thread; open changed files and Output under it; open a second thread beside it. | Each thread is a window; companions stay with their thread. |
| 1:35 to 1:55 | View in room: the model appears; grab and move it, then scale it. | Agents make 3D things too. |
| 1:55 to 2:20 | Start HUD: windows step away. Answer a question in the HUD. Hide to the pill, turn the head, bring it back, Open app. | Two modes, one handoff. |
| 2:20 to 2:40 | Server tab: demo mode text, the pairing field, the line about no keys. About tab with the notices. | Optional live mode; nothing leaves the device in demo mode. |
| 2:40 to 2:55 | Build log on screen, then the title again. | Built by agents, directed by one person. |

Recording rules for this video: PICO emulator footage only; no AI-generated footage; no third-party brands, real people or copyrighted media in view; English narration and captions; demo mode only, so every name on screen is fictional.

## Rules checklist

| Rule | Where it is met | State |
| --- | --- | --- |
| App runs on the official PICO emulator | Demo mode, README "Install on the PICO emulator" | Seen on emulator 6.3.1 |
| Demo needs no account or key, and works with no network | Bundled scripted server; live replies fall back to scripted lines | Seen for scripted; live replies not yet run |
| Frontier model inside the spatial experience | Demo agents answer through the reply relay with Claude Sonnet 5.6; in live mode the user's own agents | Seen on emulator 6.3.1 (docs/screens/phase4/09, 10): approval and question replies written by the model, 1.5 to 1.9 s each. Those runs used Claude Haiku 5.5; the move to Sonnet 5.6 (2026-12-21) is to be seen again after the relay is redeployed |
| License shown in the app | About tab shows the NOTICE file packaged at build time | Seen |
| Unofficial notice | Top of README, NOTICE, About | Done |
| No third-party brands, ads, real people or copyrighted media | Demo content is fictional ("Agent A", "Agent B", "Garden Planner app", "Seed Shop website"); original branding in `branding/` | Check again on the final APK |
| English | All UI strings | Done |
| Signed APK on a GitHub release, unchanged until winners are announced | README "Signing a release" | To do by Matthew |
| Keystore out of git | `.gitignore` | Done |
| Emulator footage only, no AI-generated footage | Shot list above | To do |
| AI use recorded accurately | BUILD_LOG.md; full prompt history is in the project thread | Updated each phase |

## Before submitting

- Run the brand search in `apps/neuffxr-code/` for "T3", "t3code", "t3.codes", "t3tools" and list every hit with its reason.
- Inspect the built APK and confirm it contains no file from the parent repository's `assets/` folder.
- Confirm the NOTICE lists every dependency in the release APK.
- Record the video from the same APK that is attached to the release.
