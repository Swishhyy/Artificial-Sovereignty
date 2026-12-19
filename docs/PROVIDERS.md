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

CLI adapters launch the exact administrator-configured executable and argument vector, pass the prompt on standard input, and read stdout. The CLI must support noninteractive stdin/stdout operation and return the decision JSON. Never configure a shell interpreter or let the model generate the command. There is no automated account sign-in.

Provider requests are asynchronous, limited globally by configuration and concurrency, and have response/timeout bounds. A failed response does not halt existing state machines. The admin diagnostics report request counts, failures, character counts and token totals when reported by the provider. Exact pricing depends on the selected model and provider; monetary cost is not automatically estimated.

Native live services and arbitrary third-party CLI tools need real-provider testing. The dedicated-server smoke test uses a local mock Ollama-compatible HTTP service and does not spend tokens.

Secret environment bindings and authenticated endpoint/provider changes are file-only. This prevents an in-game settings edit from forwarding server credentials elsewhere.

## Reliability, fallback and budgets (`providers.json`)

`config/artificial-sovereignty/providers.json` is created with defaults on first launch and re-read by `/sovereignty reload`. An invalid file is never reset; the server refuses to start (or the reload is rejected) until it is fixed.

```json
{
  "maxRetries": 2,
  "baseBackoffMillis": 1000,
  "maxBackoffMillis": 30000,
  "requestTimeoutSeconds": 90,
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
- `/sovereignty provider <king> test` (moderator only) sends one tiny request to the primary provider without retries and reports latency or the error class. It updates health but does not count against daily budgets.
