# Model provider setup

The mod creates `config/artificial-sovereignty/config.json` on first launch. Each configured King has its own `provider`, `model`, `endpoint`, `apiKeyEnvironmentVariable` and optional `cliCommand`. Kings are **disabled by default**, and the foundation does not yet schedule any model calls.

| provider | endpoint example | authentication |
| --- | --- | --- |
| `ollama` | `http://127.0.0.1:11434` | none |
| `openai` | `https://api.openai.com/v1` | environment variable |
| `openai_compatible` | `http://127.0.0.1:1234/v1` | environment variable (may be dummy for local endpoints) |
| `anthropic` | `https://api.anthropic.com` | environment variable |
| `gemini` | `https://generativelanguage.googleapis.com` | environment variable |
| `cli` | unused | administrator-maintained `cliCommand` list |

For example, to use Anthropic, set `provider` to `anthropic`, `model` to an available model identifier, and `apiKeyEnvironmentVariable` to `ANTHROPIC_API_KEY`. Configure that variable **on the server process**, not in a tracked file. To run local Ollama, set `provider` to `ollama`; its local HTTP endpoint does not require a key.

CLI adapters launch the exact executable and argument vector defined by the server operator, pass the prompt on standard input, and read stdout. A CLI tool must support noninteractive stdin/stdout operation. Never configure a shell interpreter or feed arbitrary model-generated command text to the CLI. No CLI auto-detection or authentication is currently implemented.

Current transports are infrastructure only. In particular, native provider formats are basic single-turn text messages, not tool-calling loops; no inference scheduler, budget enforcement, King entity linkage or in-game configuration exists yet. The eventual scheduler must track cost, enforce concurrency and rate limits, redact logs and validate decision schemas before taking any world action.
