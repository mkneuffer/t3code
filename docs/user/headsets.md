# Headsets

T3 Code runs in a headset's browser as the same web app you use on a computer. Open `app.t3.codes`, or your own server's address, in the headset browser and pair it like any other device ([Remote access](./remote-access.md)).

## Headset layout

**Settings → Appearance → Headset layout** makes text and controls larger, so a window placed at arm's length or farther stays readable and easy to pinch.

When T3 Code detects a Meta Quest, Pico, or Apple Vision Pro browser, it asks once whether to turn the layout on. Samsung Galaxy XR and other Android XR browsers look like a phone or tablet browser, so turn it on there yourself.

The setting belongs to the device. Your font sizes in **Settings → Appearance → Typography** still apply, and the headset layout scales them up to the largest size those settings allow.

## Passthrough HUD

On a headset that can show your room, such as Meta Quest, a **Passthrough HUD** button appears at the bottom of the sidebar and in the command palette. It swaps the app window for a few small cards that float up and to the right of where you look. Only threads that need you appear: approvals, questions, failures, and finished work you have not opened.

- Pinch or pull the trigger on a card to expand it in place. It shows the approval, the question, or the agent's latest message.
- Answer from the expanded card: **Approve** or **Deny** an approval, or pick one of a question's choices. Questions that need typing, several answers, or more than three choices need **Open**.
- **Dismiss** clears a finished or failed card. **Open** leaves the HUD and opens the thread in the app window.
- **Hide** removes the cards so you see only your room. Pinch anywhere to bring them back.
- **Exit** returns to the app window.

The HUD needs a secure (HTTPS) connection. Apple Vision Pro's browser cannot show passthrough to a web page, so the button does not appear there.

Dictation needs a secure (HTTPS) connection in a headset browser. T3 Connect, Tailscale HTTPS, and `app.t3.codes` provide one; a plain `http://` LAN address does not ([Voice input](./voice-input.md)).
