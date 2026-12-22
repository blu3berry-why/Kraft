## Context

The roadmap's Positioning section (checked 2026-10-11) holds the competitor facts Kraft already relies on. This change publishes them, and must not state more about other libraries than that check and the libraries' own documented basics.

## Decisions

- Two pages, not one: the comparison is for choosing, the migration page is for people who already chose.
- Competitor claims are limited to platform support, processing mechanism and the annotation shape each library documents. Anything time-sensitive (Konvert's KMP status) carries its check date.
- Migration snippets are written from Konvert's documented `@Konverter` / `@Mapping` shape; the page says to check them against the Konvert version in use.

## Assumptions (worker, reversible)

- A1: the comparison names MapStruct and Konvert only. The small KMP mappers (komap, kMapper, ...) are mentioned in one line, without a table row each. Alternative: a row per library.
- A2: no performance numbers. The benchmark item (#36, board 77) lands first, then numbers can be added.
- A3: the page lives in the User Guide nav, right after Getting Started. Alternative: a top-level "Why Kraft" entry.
