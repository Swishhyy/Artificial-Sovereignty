# Example configurations

Each folder (and `two-kings.json`) is a complete set of files for `config/artificial-sovereignty/` (or for a world's own
`<world>/serverconfig/artificial-sovereignty/`). Copy the files of one set into that directory;
files you do not copy keep their defaults. No set contains a credential: authenticated providers name
an environment variable (for example `OPENAI_API_KEY`) that you set on the server process.

| Set | What it shows |
|-----|---------------|
| `single-ollama` | One King on a local Ollama model (`llama3.2`). |
| `two-kings.json` | Two Kings sharing one local Ollama model (a single `config.json`). |
| `multiple-providers` | Kings on Ollama, OpenAI and Anthropic; `providers.json` adds fallbacks and daily budgets. |
| `peaceful` | Player hostility and King warfare off; forced fines off. |
| `warfare` | Hostility and warfare on, a larger claim radius, and per-King overrides in `king-overrides.json`. |
| `low-resource` | Small population, one request a minute, slower citizen updates in `server/performance.json`. |
| `dedicated-server` | Kings start disabled and do not auto-spawn; budgets per King; Kingdoms limited to the Overworld and Nether. |
| `large-population` | Four Kings, up to 512 citizens, more citizen updates per tick. |
| `player-protected` | Protected areas around spawn, no membership, no hostility toward players, no contracts. |

Every file carries `"configVersion": 1`, so loading it does not trigger a migration backup.
`example-king.json` is a single entry of the `kings` list in `config.json`, not a whole file.
The test suite loads and validates every file here.
