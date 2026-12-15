# NeuffXR Code brand (draft 2, waiting for approval)

- **Name:** NeuffXR Code (capital N, X, R and C) in all text. Studio: NeuffXR.
- **Tagline:** Your coding agents, around your room.
- The look comes from Matthew's own NeuffXR logo: black, white, and the silver gradient on the x.
  It uses no T3 name, logo, wordmark, icon or asset and is separate from T3 Tools, Inc.

## Mark

The gradient x from the NeuffXR logo, followed by a cursor bar. Files: `branding/mark.svg`,
`mark-on-light.svg`, `mark-mono.svg`, `app-icon.svg` (option A, on black), `app-icon-light.svg`
(option B, on a white-to-silver tile), 512 px PNG exports, and `branding/android/` (adaptive
foreground, background and monochrome layers, currently option A).

- Clear space: the height of the cursor bar on every side. Minimum size: 20 px.
- Do not recolor, rotate, outline or add effects.

Open point: the official T3 Code app icon is also a silver-gradient letterform on a black tile.
Option A shares that general look; option B does not.

## Wordmark

Artwork: lowercase "neuffxr" in Inter Bold with the gradient x, then "code" in Inter Regular,
converted to paths (`branding/wordmark.svg`, `wordmark-on-light.svg`). Inter is licensed under the
SIL Open Font License 1.1 (see NOTICE). Running text always spells the name "NeuffXR Code".

## Colors

| Role | Hex |
| --- | --- |
| Black (backgrounds) | `#131416` |
| Graphite (surfaces) | `#1E1F23` |
| White (text) | `#F5F5F7` |
| X gradient | `#F6F6F8` to `#B8BDC8` to `#E4E6EB`, diagonal |
| Silver (secondary text) | `#C4C8D2` |
| Steel (muted text) | `#9A9EA8` |
| Card: approval | `#FFB84D` |
| Card: question | `#C9A2FF` |
| Card: failed | `#FF6B6B` |
| Card: done | `#6EE7A0` |
| Card plate | `#131416` at 90% |

The brand is monochrome; the four card tones are the only color in the app. Cards draw their own
dark plate, so text never sits directly on passthrough or on a system-tinted material. Measured
contrast on the plate with pure white behind it (the worst case): white text 12.9:1, approval 8.2:1,
question 6.8:1, failed 5.1:1, done 9.1:1, steel 5.2:1. Tone is never shown by color alone: each card
also has a word label.

Not yet checked: appearance against PICO's real glass materials in the emulator.
