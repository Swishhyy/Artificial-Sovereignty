# Architecture decisions

## ADR-1 Primitive registry

Each behavior primitive is a class that declares its name, argument summary and prompt line, and implements execution against a world context. `BehaviorMachine.PRIMITIVES` and the King prompt's primitive list derive from the registry so they cannot drift. Metadata is kept free of Minecraft classes so validation stays unit-testable without bootstrapping the game.

## ADR-2 Validate-all-then-apply decisions

A King decision is fully parsed and validated into an immutable plan before any kingdom state changes. If any field is invalid the whole decision is rejected and the King receives the reason on the next review.

## ADR-3 Versioned save envelope with rotating backups

World state is stored as `{"formatVersion": N, "kingdoms": {...}}`. Legacy saves (a bare kingdom map) still load. Before each overwrite the previous file is rotated into `artificial-sovereignty.backups/`. A file that fails to load is never overwritten; the newest backup that loads is used and the corrupt file is preserved alongside.
