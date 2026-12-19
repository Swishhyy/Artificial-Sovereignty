# LLM-authored villager behaviors

Kings receive a registry of **allowed primitives**, not predefined jobs. The mod validates behavior JSON and will later connect primitives to Minecraft. The example is illustrative, **not a hardcoded lumberjack profession**.

```json
{
  "id": "collect_wood_v1",
  "initialState": "find",
  "states": {
    "find": {
      "action": "find_block",
      "arguments": {"tag": "minecraft:logs"},
      "onSuccess": "approach",
      "onFailure": "STOP"
    },
    "approach": {
      "action": "move_to",
      "arguments": {"target": "last_observation"},
      "onSuccess": "harvest",
      "onFailure": "find"
    },
    "harvest": {
      "action": "mine_block",
      "arguments": {"target": "last_observation"},
      "onSuccess": "find",
      "onFailure": "find"
    }
  }
}
```

Current validation: 1–128 states, known state references, known primitive names, bounded string arguments; `STOP` or an omitted transition terminates. The interpreter can take only a bounded number of steps per tick; a `RUNNING` primitive yields without advancing.

Primitive names currently describe a **future interface**, not implemented Minecraft effects. `check_condition` requires the future adapter to evaluate approved predicates and return success/failure. A future implementation must validate each primitive's argument schema, entity permissions, resource costs and real-world targets. Behavior generation, assigning templates and world adapters remain roadmap items.
