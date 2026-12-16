# ADR 0002 — Provider boundaries

Use MapLibre with local inventory overlays and an opt-in OpenFreeMap style. Create regional offline MBTiles with explicitly bounded, user-initiated downloads. External navigation and configurable BRouter endpoints remain optional. Never ship a public demo router as a dependency. The mounted BRouter service can use its own downloaded regional segments when present.
