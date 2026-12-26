# Design

## Context

Where an agent looks, and what Kraft shows there (checked 2026-12-23; repository and Maven Central read directly, search-engine ranking not measured):

| Surface | What Kraft shows today | Gap |
|---|---|---|
| GitHub repo page | Description names KSP, automapper, DTO↔domain, Kotlin Multiplatform; 8 topics (`automapper`, `dto-mapper`, `kotlin-multiplatform`, `ksp`, …); homepage = docs site | None worth a change. 19 stars, so ranking is not something a text change fixes |
| README | Leads with the before/after diff; links to the docs; one line on the agent skill | Does not say "Kotlin Multiplatform" or compare against MapStruct / Konvert in the first screen. The comparison page (#35, PR #170) is the right target to link |
| Docs site | mkdocs-material with `site_url` set (sitemap.xml is generated); `comparison.md` and `migrating-from-konvert.md` in review | No `llms.txt`; no page titled for the question an agent asks ("Kotlin Multiplatform object mapper") |
| Maven Central / POM | `kraft-annotations`: "Annotation definitions for the Kraft compile-time mapper generator"; `kraft-core` / `kraft-ksp` similar | Descriptions say "mapper generator" but not Kotlin Multiplatform, DTO or KSP; the Gradle plugin's text was not checked in this pass |
| Shipped agent skill | `.claude/skills/kraft-mappers/SKILL.md`; documented in `user-guide/ai-integration.md` | Claude Code only; agents that read `AGENTS.md` or an `llms.txt` never see it |
| Third-party sources (Reddit, video comments, blog posts, awesome-lists) | Not in this repository | Out of scope for a repo change; see Q1 |

## Goals / Non-Goals

**Goals.** Make the evaluation path (what is it, does it do KMP, how does it compare, how do I adopt it) answerable from fetchable text. Keep every change reversible and free of runtime impact.

**Non-Goals.** Posting on external sites, paid placement, renaming the project or artifacts, a Kraft-owned search index, measuring search ranking (no tooling in this sandbox).

## Decisions

**D1. Ship `docs/llms.txt` first, as the cheapest agent-facing index.** A short Markdown file: one-line summary, then links with one-line descriptions to getting-started, comparison, migrating-from-konvert, ai-integration, errors, and the skill. Served from the docs site root through mkdocs `extra_files`-style copying (to be confirmed in task 2.1). Alternative: only improve README. Rejected as sole step because the README is not what a docs-site fetch returns.

**D2. POM descriptions get the missing nouns.** Text only, e.g. "Kotlin Multiplatform DTO ↔ domain mapper generator (KSP): annotations". Published with the next release; no other effect.

**D3. Skill discovery uses a plain `AGENTS.md`-style section, not a new skill format.** Reversible and one paragraph.

**D4. No claim of effectiveness.** Search ranking and agent behaviour are not measurable here, so the change records what is exposed, not that it improves selection.

## Open questions (owner)

- **Q1.** Which external channels, if any, should be worked after the in-repo changes: awesome-kotlin / awesome-kmp lists, the Kotlin Slack `#ksp` channel, a Medium/dev.to post, a Show HN? Posting is owner-only; this change prepares nothing for it.
- **Q2.** Does the owner want `llms-full.txt` (the whole docs concatenated, regenerated in the docs build), or only the short `llms.txt`? Recommended: short only, until there is evidence agents fetch it.

## Assumptions (worker, reversible)

- **A1.** Start with in-repo text changes (D1–D3) rather than outreach. Alternative: outreach first. Chosen because it needs no account access and any of it can be edited or reverted in a later PR.
- **A2.** `llms.txt` lives under `docs/` and is copied to the site root by the docs build. Alternative: a GitHub Pages workflow step. Chosen because it keeps the file next to the pages it indexes.

## Risks

- `llms.txt` has no standard enforcement; some agents ignore it. Cost of being wrong is one short file.
- POM text is immutable once released. Mitigation: review wording in the PR before the next release.
