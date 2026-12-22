# Reply relay

A small Cloudflare Pages project that lets the demo agents in NeuffXR Code answer with a real model. The app sends the fictional thread and what the user said; a server-side function (`functions/reply.ts`, served at `POST /reply`) asks Claude Sonnet 5.6 for the agent's next message and returns the text. If a safety check declines a message, the API may retry it on an earlier Claude model.

Why it exists: the model's API key must never be inside the APK, where anyone could extract it. The key lives only here, as a secret of the Pages project. The prompt is fixed in the function, so the address cannot be used as a general model endpoint.

Without this relay the app still works: demo agents use their scripted replies.

## Limits that bound the cost

- `DAILY_REPLY_CAP` replies per UTC day for everyone (400) and `DAILY_REPLY_CAP_PER_DEVICE` per headset address (80), counted in KV (`wrangler.toml`). Each reply costs two KV writes; the free plan allows 1,000 writes a day, and when they run out the relay stops answering rather than run uncounted.
- Each request is cut to the last 8 messages, 2,000 characters a message, and the reply to a 2,000-token ceiling at low effort.

Set a spend limit on the API key's workspace in the Claude Console as the hard stop.

## Deploy

```
cd relay
npm install
npx wrangler login
npx wrangler pages project create neuffxr-code-relay --production-branch main   # once
npx wrangler pages deploy --branch main      # prints https://neuffxr-code-relay.pages.dev
```

`wrangler.toml` names the KV namespace that holds the counters. For another Cloudflare account, create one with `npx wrangler kv namespace create USAGE` and put its id there.

Then add the key, which is never typed into a file: in the Cloudflare dashboard open Workers & Pages, the project `neuffxr-code-relay`, Settings, Variables and Secrets, Add. Type **Secret**, name **`ANTHROPIC_API_KEY`**, value your Claude API key, environment Production. Deploy once more (or use Retry deployment) so the function picks it up. The same from a terminal: `npx wrangler pages secret put ANTHROPIC_API_KEY --project-name neuffxr-code-relay`.

Until the key is set, the relay answers `503 relay_not_set_up` and the app uses its scripted lines.

Build the app with the relay's address, in `gradle.properties` (`relayUrl=https://...`) or on the command line:

```
./gradlew assembleRelease -PrelayUrl=https://neuffxr-code-relay.pages.dev
```

## Check it

```
curl -s https://neuffxr-code-relay.pages.dev/reply \
  -H 'content-type: application/json' \
  -d '{"agent":"Agent A","thread":"Add planting calendar","event":"message","said":"Can you also add frost dates?","history":[]}'
```

It answers `{"text":"..."}`. Anything else (`429`, `502`, `503`) makes the app fall back to its scripted line.

## What is sent where

The app sends the demo thread's title, its last messages, and the user's words to this function. The function forwards them to the Claude API and stores nothing except daily counters keyed by date and network address, which expire after two days. No account, device id or key is sent by the app.

Uses the `@anthropic-ai/sdk` package (Apache 2.0). It runs in the function only and is not part of the APK.
