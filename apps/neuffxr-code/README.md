# NeuffXR Code

Your coding agents, around your room.

Unofficial. Not affiliated with, endorsed by or maintained by T3 Tools, Inc. NeuffXR Code connects to servers running the open-source T3 Code project (MIT).

NeuffXR Code is a native PICO OS 6 app, written in Kotlin with the PICO Spatial SDK. It puts the coding agents you already run into the room around you: the ones that need you float up as cards, and you approve, answer or dismiss them with a look and a pinch.

## Status

In development. This page grows into the full guide for judges (requirements, emulator install, demo mode, live pairing, signing) as the phases in [docs/PLAN.md](docs/PLAN.md) land.

What exists today:

- `core/`: the protocol client, the attention rules, and the scripted demo server, in plain Kotlin with unit tests. It has no Android or PICO dependency.
- `branding/`: the mark, wordmark, app icon and palette. See [docs/BRAND.md](docs/BRAND.md).

The PICO app module that draws the cards is next.

## Demo mode

Demo mode is on by default. The app carries its own scripted server with a fictional project and two fictional agents, "Agent A" and "Agent B". It needs no network, account or key.

## Build and test

You need JDK 17 or newer. From this folder:

```
./gradlew :core:test
```

This folder is a complete Gradle project. It does not use the rest of the repository it sits in.

## License

MIT, Copyright (c) 2026 Matthew Neuffer. See [LICENSE](LICENSE) and [NOTICE](NOTICE).
