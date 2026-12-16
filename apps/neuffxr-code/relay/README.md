# Reply relay

A small Cloudflare Worker that lets the demo agents in NeuffXR Code answer with a real model. The app sends the fictional thread and what the user said; the Worker asks Claude Haiku 5.5 for the agent's next message and returns the text.

Why it exists: the model's API key must never be inside the APK, where anyone could extract it. The key lives only here, as a Worker secret. The prompt is fixed in the Worker, so the address cannot be used as a general model endpoint.

Without this relay the app still works: demo agents use their scripted replies.

## Limits that bound the cost

- 8 replies a minute per headset address and 60 a minute for everyone (`wrangler.toml`, `[[ratelimits]]`). Cloudflare counts these per location and approximately.
- `DAILY_REPLY_CAP` replies per UTC day for everyone (default 2000), counted in KV.
- Each request is cut to the last 8 messages, 2,000 characters a message, and the reply to a 2,000-token ceiling at low effort.

Set a spend limit on the API key's workspace in the Claude Console as the hard stop.

## Deploy

You need a Cloudflare account and a Claude API key. Run these yourself, so the key is typed only into Wrangler:

```
cd relay
npm install
npx wrangler login
npx wrangler kv namespace create USAGE      # paste the printed id into wrangler.toml
npx wrangler secret put ANTHROPIC_API_KEY   # paste the key when asked
npx wrangler deploy                         # prints https://neuffxr-code-relay.<you>.workers.dev
```

Then build the app with that address, either in `gradle.properties` (`relayUrl=https://...`) or on the command line:

```
./gradlew assembleRelease -PrelayUrl=https://neuffxr-code-relay.<you>.workers.dev
```

## Check it

```
curl -s https://neuffxr-code-relay.<you>.workers.dev/reply \
  -H 'content-type: application/json' \
  -d '{"agent":"Agent A","thread":"Add planting calendar","event":"message","said":"Can you also add frost dates?","history":[]}'
```

It answers `{"text":"..."}`. Anything else (`429`, `502`) makes the app fall back to its scripted line.

## What is sent where

The app sends the demo thread's title, its last messages, and the user's words to this Worker. The Worker forwards them to the Claude API and stores nothing except a daily counter. No account, device id or key is sent by the app.

Uses the `@anthropic-ai/sdk` package (MIT). It runs in the Worker only and is not part of the APK.
