import Anthropic from "@anthropic-ai/sdk";

// The reply relay for NeuffXR Code's demo mode, as a Cloudflare Pages Function at POST /reply.
// The app sends what the user said to a fictional demo agent; this function asks the model for
// the agent's answer and returns the text. The API key lives here as a secret and never ships in
// the app. The prompt is fixed here too, so the relay cannot be used as a general model endpoint.

interface Env {
  ANTHROPIC_API_KEY?: string;
  USAGE: KVNamespace;
  DAILY_REPLY_CAP: string;
  DAILY_REPLY_CAP_PER_DEVICE: string;
}

interface Turn {
  role: "user" | "agent";
  text: string;
}

interface ReplyRequest {
  agent: string;
  thread: string;
  event: "message" | "answer" | "approved" | "declined";
  said: string;
  history: Turn[];
}

const MODEL = "claude-sonnet-5-6";
const MAX_HISTORY = 8;
const MAX_TURN_CHARS = 2000;
const MAX_SAID_CHARS = 1000;
const MAX_BODY_BYTES = 32_000;

const SYSTEM = `You are playing a coding agent inside the demo mode of a mixed reality app that lets people supervise coding agents. There are two projects, both fictional: "Garden Planner app", a phone app that tells gardeners what to plant and when, and "Seed Shop website", the online shop where people buy seeds. Nothing is really being built or run.

You will get the thread's title, its recent messages, and what just happened: the person sent a message, answered your question, approved your request, or declined it. Write the agent's next message in the thread.

How to write it:
- Stay in character as a capable, friendly coding agent who has just acted on what the person said. Report in the past tense what you did or decided, with one or two concrete, plausible details that fit the thread.
- Two to four sentences. The reply is read on a small floating panel, so it must be short. A short list or one short code snippet is fine when it truly helps; otherwise plain sentences.
- If the person asks something you can answer from the thread, answer it directly.
- If the person asks for something outside these fictional projects, or asks who or what you are, say briefly that you are a demo agent in a scripted example project and steer back to the thread.
- Do not mention any company, product or model name, and do not ask a follow-up question: the demo cannot show a new question card.`;

const EVENTS: Record<ReplyRequest["event"], string> = {
  message: "The person sent you this message",
  answer: "The person answered your question with",
  approved: "The person approved your request",
  declined: "The person declined your request",
};

function json(status: number, body: unknown): Response {
  return new Response(JSON.stringify(body), { status, headers: { "content-type": "application/json" } });
}

function clip(value: unknown, max: number): string {
  return typeof value === "string" ? value.slice(0, max) : "";
}

function parse(raw: unknown): ReplyRequest | null {
  if (typeof raw !== "object" || raw === null) return null;
  const body = raw as Record<string, unknown>;
  const event = body.event;
  if (event !== "message" && event !== "answer" && event !== "approved" && event !== "declined") return null;
  const history = Array.isArray(body.history) ? body.history.slice(-MAX_HISTORY) : [];
  return {
    agent: clip(body.agent, 40) || "Agent",
    thread: clip(body.thread, 120),
    event,
    said: clip(body.said, MAX_SAID_CHARS),
    history: history.flatMap((turn): Turn[] => {
      if (typeof turn !== "object" || turn === null) return [];
      const { role, text } = turn as Record<string, unknown>;
      const clipped = clip(text, MAX_TURN_CHARS);
      return clipped ? [{ role: role === "user" ? "user" : "agent", text: clipped }] : [];
    }),
  };
}

function prompt(request: ReplyRequest): string {
  const transcript = request.history
    .map((turn) => `<message from="${turn.role === "user" ? "person" : request.agent}">\n${turn.text}\n</message>`)
    .join("\n");
  const said = request.said ? `:\n<said>\n${request.said}\n</said>` : ".";
  return `You are ${request.agent}. Thread title: ${request.thread}

Recent messages in the thread:
${transcript || "(none yet)"}

${EVENTS[request.event]}${said}

Write your next message in the thread.`;
}

/**
 * Counts one reply against a daily allowance and says whether it was still inside it. KV counts
 * are approximate, which is fine for a cap. A failed write (the free plan allows 1,000 a day)
 * counts as over the cap, so the relay stops instead of running uncounted.
 */
async function spend(env: Env, key: string, cap: number): Promise<boolean> {
  try {
    const used = Number(await env.USAGE.get(key)) || 0;
    if (used >= cap) return false;
    await env.USAGE.put(key, String(used + 1), { expirationTtl: 60 * 60 * 48 });
    return true;
  } catch {
    return false;
  }
}

export const onRequestPost: PagesFunction<Env> = async ({ request, env }) => {
  if (!env.ANTHROPIC_API_KEY) return json(503, { error: "relay_not_set_up" });

  const raw = await request.text();
  if (raw.length > MAX_BODY_BYTES) return json(413, { error: "too_large" });
  let parsed: ReplyRequest | null = null;
  try {
    parsed = parse(JSON.parse(raw));
  } catch {
    parsed = null;
  }
  if (!parsed) return json(400, { error: "bad_request" });

  const day = new Date().toISOString().slice(0, 10);
  const device = request.headers.get("cf-connecting-ip") ?? "unknown";
  const perDevice = Number(env.DAILY_REPLY_CAP_PER_DEVICE) || 0;
  const everyone = Number(env.DAILY_REPLY_CAP) || 0;
  if (!(await spend(env, `device:${day}:${device}`, perDevice))) return json(429, { error: "device_cap" });
  if (!(await spend(env, `all:${day}`, everyone))) return json(429, { error: "daily_cap" });

  const client = new Anthropic({ apiKey: env.ANTHROPIC_API_KEY, maxRetries: 1, timeout: 20_000 });
  try {
    const response = await client.beta.messages.create({
      model: MODEL,
      // If a safety check declines a harmless message, the API retries it on another model.
      betas: ["server-side-fallback-2026-07-01"],
      fallbacks: "default",
      // Thinking is always on for this model and shares this budget with the reply.
      max_tokens: 2000,
      output_config: { effort: "low" },
      system: SYSTEM,
      messages: [{ role: "user", content: prompt(parsed) }],
    });
    // A declined or cut-off reply is not shown; the app falls back to its scripted line.
    if (response.stop_reason !== "end_turn") return json(502, { error: response.stop_reason ?? "no_reply" });
    const text = response.content
      .flatMap((block) => (block.type === "text" ? [block.text] : []))
      .join("")
      .trim();
    return text ? json(200, { text }) : json(502, { error: "empty" });
  } catch (error) {
    if (error instanceof Anthropic.RateLimitError) return json(429, { error: "upstream_busy" });
    if (error instanceof Anthropic.AuthenticationError) return json(500, { error: "relay_key" });
    if (error instanceof Anthropic.APIError) return json(502, { error: "upstream" });
    throw error;
  }
};
