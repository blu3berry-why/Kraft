## 1. POM metadata

- [ ] 1.1 Update `description.set(...)` in `kraft-annotations`, `kraft-core`, `kraft-ksp` and `kraft-gradle-plugin` to name Kotlin Multiplatform, DTO/domain mapping and KSP (design D2)
- [ ] 1.2 Verify: `./gradlew generatePomFileForMavenPublication` for each module, grep the generated POMs for the new text

## 2. Docs index

- [ ] 2.1 Add `docs/llms.txt` with the links in design D1 and make `mkdocs build --strict` copy it to the site root; check `site/llms.txt` exists
- [ ] 2.2 Link it from `docs/user-guide/ai-integration.md`

## 3. Skill discovery

- [ ] 3.1 Add an agent-instructions paragraph (`AGENTS.md` convention) pointing at the skill and `llms.txt`, in the README and `ai-integration.md` (design D3)
