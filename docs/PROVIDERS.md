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
