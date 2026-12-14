# Headsets

T3 Code runs in a headset's browser as the same web app you use on a computer. Open `app.t3.codes`, or your own server's address, in the headset browser and pair it like any other device ([Remote access](./remote-access.md)).

## Headset layout

**Settings → Appearance → Headset layout** makes text and controls larger, so a window placed at arm's length or farther stays readable and easy to pinch.

When T3 Code detects a Meta Quest, Pico, or Apple Vision Pro browser, it asks once whether to turn the layout on. Samsung Galaxy XR and other Android XR browsers look like a phone or tablet browser, so turn it on there yourself.

The setting belongs to the device. Your font sizes in **Settings → Appearance → Typography** still apply, and the headset layout scales them up to the largest size those settings allow.

Dictation needs a secure (HTTPS) connection in a headset browser. T3 Connect, Tailscale HTTPS, and `app.t3.codes` provide one; a plain `http://` LAN address does not ([Voice input](./voice-input.md)).
