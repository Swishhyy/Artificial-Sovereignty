# Technical debt

- `SovereigntyGame` (~960 lines) mixes lifecycle, spawning, ticking, recruitment, law hooks, prompts and persistence. Split along those lines as features land.
- `WorldActions` holds every primitive in one class; move to the primitive registry (ADR-1).
- Prompt observation is one long concatenated string; move to a structured builder with per-section budgets.
- Entity lookup scans all levels by UUID per citizen per second.
