# Model provider setup

The mod creates `config/artificial-sovereignty/config.json` on first launch. Every King has independent provider/model settings and personal memory. Kings are **disabled by default**. After enabling, the model receives bounded strategic reviews and event prompts; routine citizen actions do not consume inference.

| provider | endpoint example | authentication |
| --- | --- | --- |
| `ollama` | `http://127.0.0.1:11434` | none |
| `openai` | `https://api.openai.com/v1` | environment variable |
| `openai_compatible` | `http://127.0.0.1:1234/v1` | optional environment variable for local endpoints |
| `anthropic` | `https://api.anthropic.com` | environment variable |
| `gemini` | `https://generativelanguage.googleapis.com` | environment variable |
| `cli` | unused | administrator-maintained `cliCommand` list |

For Ollama, install the selected model (e.g. `ollama pull llama3.2`), run Ollama on the server's machine, then enable the King in `/sovereignty panel`. On a dedicated server, localhost means the **server machine**, not the player's desktop. Use a reachable HTTP(S) host for a remote inference service.

For Anthropic, set provider to `anthropic`, model to an available model ID, and in the server file set the key environment-variable name to `ANTHROPIC_API_KEY`. Configure the actual key **on the server process**. OpenAI and Gemini are analogous. Never put secrets, userinfo, or tokens in endpoint URLs or repository files.

CLI adapters launch the exact administrator-configured executable and argument vector, pass the prompt on standard input, and read stdout. The CLI must support noninteractive stdin/stdout operation and return the decision JSON. Never configure a shell interpreter or let the model generate the command. There is no automated account sign-in. When a CLI request times out, the process and every process it started (for example the model process behind a `claude.cmd` wrapper) are killed.

Tested CLI commands (adjust the paths). Both send the King's prompt on stdin and give the model **no tools**, which matters because King prompts include player chat:

- **Codex (ChatGPT plan):** `["C:\\Program Files\\nodejs\\node.exe", "<npm>\\@openai\\codex\\bin\\codex.js", "exec", "--model", "gpt-6-luna", "--config", "model_reasoning_effort=low", "--sandbox", "read-only", "--disable", "shell_tool", "--skip-git-repo-check", "--ephemeral", "--color", "never", "-"]`
- **Claude Code (Claude plan):** `["<home>\\.local\\bin\\claude.exe", "-p", "--model", "haiku", "--effort", "low", "--tools=", "--strict-mcp-config", "--setting-sources", "project", "--no-session-persistence", "--system-prompt", "Answer the message with exactly what it asks for."]`. Keep `--tools=`: without it Claude Code can read files on the server. `--setting-sources project` and `--system-prompt` keep your personal plugins and Claude Code's own instructions out of every request (about 1,700 tokens of overhead instead of 7,500). Do not use `--bare`: it ignores a plan sign-in and needs a paid API key.

Provider requests are asynchronous, limited globally by configuration and concurrency, and have response/timeout bounds. A failed response does not halt existing state machines. The admin diagnostics report request counts, failures, character counts and token totals when reported by the provider. Monetary cost is estimated only from prices the administrator enters in `providers.json` (see below); prices are never fetched.

Native live services and arbitrary third-party CLI tools need real-provider testing. The dedicated-server smoke test uses a local mock Ollama-compatible HTTP service and does not spend tokens.

Secret environment bindings and authenticated endpoint/provider changes are file-only. This prevents an in-game settings edit from forwarding server credentials elsewhere.

## Reliability, fallback and budgets (`providers.json`)

`config/artificial-sovereignty/providers.json` is created with defaults on first launch and re-read by `/sovereignty reload`. An invalid file is never reset; the server refuses to start (or the reload is rejected) until it is fixed.

```json
{
  "maxRetries": 2,
  "baseBackoffMillis": 1000,
  "maxBackoffMillis": 30000,
  "requestTimeoutSeconds": 180,
  "unhealthyAfterFailures": 3,
  "fallbackCooldownSeconds": 300,
  "kings": {
    "king_1": {
      "dailyRequestBudget": 200,
      "dailyTokenBudget": 2000000,
      "fallback": {"provider": "openai", "model": "gpt-4o-mini", "endpoint": "https://api.openai.com/v1", "apiKeyEnvironmentVariable": "OPENAI_API_KEY"}
    }
  }
}
```

- **Retries**: connection errors, timeouts, HTTP 408, 429 and 5xx are retried up to `maxRetries` times with exponential backoff (half fixed, half random jitter, capped at `maxBackoffMillis`). Authentication errors (401/403), other 4xx, missing keys and malformed provider responses are not retried. `Retry-After` headers are not read.
- **Health**: each King's primary and fallback route track successes, failures, consecutive failures, the last error class (e.g. `http_429`, never the response body) and average successful latency. Health lives in memory and resets on server restart. See `/sovereignty inspect <king>` or `/sovereignty provider <king> health`.
- **Fallback**: after `unhealthyAfterFailures` consecutive failed attempts on the primary, requests go to the fallback until `fallbackCooldownSeconds` pass without a new primary failure; the next request then tries the primary again. The fallback names an environment variable, never a key. A `cli` fallback must list its own `cliCommand` argument vector in this file.
- **Daily budgets** (0 = unlimited) count requests and tokens per UTC day and persist with the world. Token usage is the provider-reported input+output count, or an estimate of 4 characters per token when the provider does not report usage. Tokens are counted after a response arrives, so the last request of a day can overshoot the token budget. When a budget is spent, strategic reviews pause (citizens keep running their current state machines) and a `provider_budget_exhausted` event is recorded once per day.
- **Correction**: if a decision is rejected while parsing or validating (before any state changed), the King gets exactly one follow-up request with the rejection reason and its own output (truncated to 4000 characters). A rejected correction is not corrected again. The last rejection reason also appears in the King's next observation until a decision is accepted. Corrections count against both the per-minute and the daily budget and are skipped when either is spent.
- **Parsing**: the decision is the first balanced `{...}` object in the response, so markdown fences and surrounding prose are ignored. Responses over 64,000 characters are rejected.
- `/sovereignty provider <king> models` (moderator only) asks the King's primary endpoint for its model list (Ollama `/api/tags`, OpenAI and compatible `/models`, Anthropic `/v1/models`, Gemini `/v1beta/models`, generation models only). At most 200 IDs are kept, entries that do not look like model IDs are dropped, and each line can be clicked to fill in (never run) the `configure <king> model <id>` command. CLI providers have no listing.
- `/sovereignty provider <king> test` (moderator only) sends one tiny request to the primary provider without retries and reports latency or the error class. It updates health but does not count against daily budgets.

## Concurrency, context, structured output and cost (`providers.json`)

```json
{
  "maxConcurrentRequests": 2,
  "providerConcurrency": {"ollama": 1},
  "maxResponseTokens": 4096,
  "maxContextCharacters": 200000,
  "maxObservationSectionCharacters": 12000,
  "currency": "USD",
  "pricing": {"gpt-4o-mini": {"inputPerMillion": 0.15, "outputPerMillion": 0.6}},
  "kings": {
    "king_1": {"dailyCostBudget": 1.5, "maxResponseTokens": 2048, "maxContextCharacters": 60000, "structuredOutput": true}
  }
}
```

- **Concurrency**: at most `maxConcurrentRequests` (1-16, default 2) strategic requests are in flight server-wide. `providerConcurrency` caps one provider type further, counted per endpoint (provider plus endpoint URL, or the CLI executable), so two Ollama hosts each get their own slots. A King whose endpoint is full waits for its next review.
- **Response tokens**: `maxResponseTokens` (256-65536, default 4096; per King override) is sent as `max_completion_tokens` (OpenAI), `max_tokens` (OpenAI-compatible servers and Anthropic), `maxOutputTokens` (Gemini) or `num_predict` (Ollama). Ollama's `num_ctx` is sized to the prompt plus the response, rounded up to 8192 tokens, at most 131072.
- **Context budget**: `maxContextCharacters` (20000-2000000, default 200000; per King override) bounds system prompt plus observation. The system prompt (the capability reference) is never cut. An oversized observation loses its middle, keeping the start (identity, inventory) and the end (the trigger), with a marker that says how many characters were omitted. The diagnostics record the trimmed amount. A budget too small for the system prompt plus 2000 characters fails the request with an actionable error.
- **System prompt size**: the system prompt is a compact index (about 14,100 characters with the wave-3 catalog, down from about 56,900): every primitive with a one-line summary, every condition name, the item names `craft item=` accepts, every optional decision field with its JSON shape (top-level keys, or `name → {keys}` for maps of names the King chooses), the base JSON shape and the core rules. Full argument text, publish-time checks and examples are answered on demand through the `knowledge` field: `primitive:NAME`, `field:NAME`, `condition:NAME` (see [BEHAVIORS.md](BEHAVIORS.md#reference-queries)). A unit test keeps the prompt under 16,000 characters and checks that every name is listed; if added primitives or fields push it over, lower `KingReference.SUMMARY_CHARACTERS`.
- **Observation section budget**: `maxObservationSectionCharacters` (2000-1000000, default 12000; global only) bounds the optional labelled observation sections together (food, storage, jobs, known facts and so on). When they exceed it, the lowest-priority sections are trimmed or left out first (low: known facts, recalled events, equipment, identity, portals and similar; high and essential: the last rejection, jobs, threats, alarm, injuries, food, tasks, housing, storage, construction, military, civic and foreign affairs), and the observation names what was left out or trimmed and says to ask with `"knowledge":["section:LABEL"]`. The fixed head of the observation (identity, inventory, citizens, reports, memory, government, offers, nearby blocks, correspondence) is not covered by this budget; `maxContextCharacters` still applies to the whole request. Not yet measured with a real model: set `maxContextCharacters` to roughly 3.5 characters per token of the model's context (for example about 100000 for 32k tokens) and lower the section budget if a small local model loses the trigger.
- **Structured output** (`structuredOutput`, per King; default on, except `openai_compatible`): OpenAI gets `response_format: json_object`, Ollama `format: json`, Gemini `responseMimeType: application/json`, and Anthropic a forced `submit_decision` tool whose input is the decision object. No full JSON schema is sent: the decision schema has many optional, open fields, so the mod's own validator stays authoritative. Turn it on for an OpenAI-compatible server that supports `response_format`. CLI output is parsed as before.
- **Cost**: `pricing` maps model IDs to administrator-entered prices per million input and output tokens in `currency`. Each answered request is charged from provider-reported tokens, or from a 4-characters-per-token estimate split between prompt and response when usage is not reported. A King's `dailyCostBudget` (0 or absent = unlimited) pauses its reviews for the rest of the UTC day once reached, like the request and token budgets. Unpriced models cost 0. The estimate is not the provider's bill: cached tokens, tool overhead and price changes are not modelled.
- **History and diagnostics**: each King keeps per-UTC-day totals (requests, tokens, failures, cost) for 30 days and the last 20 requests (time, primary or fallback route, provider/model, latency, tokens, cost, accepted/rejected/failed with the rejection reason or error class, correction flag, trimmed characters). They persist with the world and never contain prompts, responses, endpoints or keys. `/sovereignty inspect <king>` and the admin panel show them; the health report adds p50/p95 latency over the last 64 successful requests and the in-flight count per endpoint.

Limits: a single fallback per King, not a chain. `Retry-After` is not read. There is no per-King requests-per-minute override; `maxRequestsPerMinute` in `config.json` is global. Kings take turns: when the shared slots are full, the King that has waited longest gets the next one, so a slow or often-retried King cannot starve the others. With several Kings, give `maxRequestsPerMinute` at least one per King.
