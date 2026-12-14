# Headsets

T3 Code runs in a headset's browser as the same web app you use on a computer. Open `app.t3.codes`, or your own server's address, in the headset browser and pair it like any other device ([Remote access](./remote-access.md)).

## Headset layout

**Settings → Appearance → Headset layout** makes text and controls larger, so a window placed at arm's length or farther stays readable and easy to pinch.

- **Automatic** (default): on in the Meta Quest and Pico browsers, off everywhere else.
- **On**: use this on Apple Vision Pro, Samsung Galaxy XR, and other Android XR devices. Their browsers look like a tablet or computer browser, so T3 Code cannot tell them apart.
- **Off**: keeps the normal size in a headset.

The setting belongs to the device. Your font sizes in **Settings → Appearance → Typography** still apply, and the headset layout scales them up to the largest size those settings allow.

Dictation needs a secure (HTTPS) connection in a headset browser. T3 Connect, Tailscale HTTPS, and `app.t3.codes` provide one; a plain `http://` LAN address does not ([Voice input](./voice-input.md)).
