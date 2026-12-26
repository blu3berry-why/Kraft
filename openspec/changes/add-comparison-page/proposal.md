## Why

Roadmap #35 (board item 75): a developer choosing a mapper, or leaving Konvert, has no page that compares Kraft with the alternatives or shows the Konvert annotations next to Kraft's. Tier 1 of the roadmap closes the "falls back to hand-written" gaps; this makes the result findable and the move easy.

## What Changes

- New user-guide page `comparison.md`: Kraft next to MapStruct and Konvert, an honest "when not to pick Kraft" list, and a dated statement of what was checked.
- New user-guide page `migrating-from-konvert.md`: concept table, a before/after example, a step list, differences that can bite.
- Both pages in the `mkdocs.yml` nav and linked from the docs home.

No code, no annotation or generator change.

## Impact

Docs only. `mkdocs build --strict` (the docs-check workflow) is the gate.
