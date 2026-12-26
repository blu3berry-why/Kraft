# Proposal

## Why

Coding agents choose a Kotlin mapper from what they can fetch: search results, a repository README, a docs page, Maven Central metadata, and, increasingly, `llms.txt`-style index files. Kraft ships an agent skill (`.claude/skills/kraft-mappers`) and a docs page about it, but both only help once an agent already uses Kraft. Nothing in the repository helps an agent that is *choosing* a mapper for a Kotlin Multiplatform project, which is where Kraft is strongest (Konvert has no KMP release, MapStruct is JVM-only). This item was parked on 2026-10-18 with "work out where agents look before choosing channels"; this change does that and proposes the smallest set of in-repo changes that follow from it.

Roadmap: #39.

## What Changes

Proposal and design only. Implementation is a follow-up once the owner has answered the open questions in `design.md`.

- A findings table: each place an agent looks, what Kraft shows there today (checked 2026-12-23), the gap.
- Three candidate work packages, each separately shippable, none touching annotations, the DSL or generated signatures:
  1. Published-artifact metadata: POM `description` and keywords on all four modules say "Kotlin Multiplatform mapper" and the problem it solves.
  2. A machine-readable docs index: `docs/llms.txt` (and, if cheap, `llms-full.txt`) served from the docs site root, linking the pages an agent needs to choose and adopt Kraft.
  3. Discovery of the shipped skill beyond Claude Code: an `AGENTS.md`-style pointer in the README and docs, in the format other agents read.
- No outreach on external sites; that stays with the owner (open question Q1).

## Capabilities

### New Capabilities
- `docs/agent-findability`: what the repository and docs site expose so that an agent evaluating Kotlin mappers can find, compare and adopt Kraft without a human.

### Modified Capabilities
None.

## Impact

`kraft-*/build.gradle.kts` (POM text only), `mkdocs.yml` and `docs/` (new index file, one README paragraph). No code, no API, no behaviour change.
