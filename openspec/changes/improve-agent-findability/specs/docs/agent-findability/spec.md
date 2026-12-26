## ADDED Requirements

### Requirement: Published artifacts describe what Kraft is
The POM `description` of every published Kraft module SHALL name Kotlin Multiplatform, DTO or domain mapping, and KSP.

#### Scenario: Generated POM carries the description
- **WHEN** `generatePomFileForMavenPublication` runs for `kraft-annotations`
- **THEN** the generated POM `<description>` contains "Kotlin Multiplatform" and "KSP"

### Requirement: The docs site serves an agent index
The docs build SHALL publish `llms.txt` at the site root, listing the getting-started, comparison, migration, AI-integration and error-reference pages with one line each.

#### Scenario: Built site contains the index
- **WHEN** `mkdocs build --strict` completes
- **THEN** `site/llms.txt` exists and every link in it resolves to a built page

### Requirement: The shipped skill is discoverable outside Claude Code
The README and the AI-integration page SHALL point to the skill and to `llms.txt` in an agent-instructions paragraph.

#### Scenario: Pointer present
- **WHEN** a reader opens the README
- **THEN** it contains a link to `.claude/skills/kraft-mappers/SKILL.md` and to the docs `llms.txt`
