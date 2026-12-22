# NeuffXR Code brand (draft 3, waiting for approval)

- **Name:** NeuffXR Code (capital N, X, R and C) in all text. Studio: NeuffXR.
- **Tagline:** Your coding agents, around your room.
- The look comes from Matthew's own NeuffXR logo: black, white, and the silver gradient on the x.
  It uses no T3 name, logo, wordmark, icon or asset and is separate from T3 Tools, Inc.

## Mark and app icon

Three panels with code lines orbiting a point: your agents' windows around you. Chosen by Matthew
on 2026-12-15 (orbit, variant 3). The x from the logo is not used as the icon. Files:
`branding/mark.svg`, `mark-on-light.svg`, `mark-mono.svg`, `lockup.svg`, `app-icon.svg`,
`app-icon-512.png`, and `branding/android/` (adaptive foreground, background, monochrome).

- Clear space: one panel-height on every side. Minimum size: 24 px.
- Do not recolor, rotate, outline or add effects.

## Wordmark

Artwork: lowercase "neuffxr" in Inter Bold with the silver gradient on the x, then "code" in Inter
Regular, converted to paths (`branding/wordmark.svg`, `wordmark-on-light.svg`). No other effects on
the x. Inter is licensed under the SIL Open Font License 1.1 (see NOTICE). Running text always
spells the name "NeuffXR Code".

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

The brand is monochrome. The four card tones are the only color in the app. Cards draw their own
dark plate, so text never sits directly on passthrough or on a system-tinted material. Measured
contrast on the plate with pure white behind it (the worst case): white text 12.9:1, approval 8.2:1,
question 6.8:1, failed 5.1:1, done 9.1:1, steel 5.2:1. Tone is never shown by color alone: each card
also has a word label.

Not yet checked: appearance against PICO's real glass materials in the emulator.

## In the app (2026-12-15)

Matthew, on seeing the first emulator build: the system's light glass behind black cards does not fit; everything should be shades of black. The window now turns the system glass off and draws its own background.

| Role | Value |
| --- | --- |
| Window background | `#0B0C0E` at 95% |
| Cards and panels | Graphite `#1E1F23` |
| Pills, small raised parts | `#2A2C31` |
| Text | White `#F5F5F7`, secondary Steel `#9A9EA8` |

Colour appears only as the card tones.

### Surfaces and buttons (2026-12-15)

- Shells (the window, the HUD) are near black with a faint top-to-bottom shade and a thin light edge. Cards sit one step lighter with a hairline outline; there are no shadows and no glass.
- One white button per card for the action it is waiting for (Approve, Send, Start HUD). Other actions are charcoal; ways out (Back, Cancel, Hide) are plain text.
- A thread's status is a small tinted chip. Colour appears nowhere else.
