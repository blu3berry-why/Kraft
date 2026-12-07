# Tasks

## 1. Policy model and option parsing

- [ ] 1.1 Add `UnmappedTargetPolicy`, `NullCollectionPolicy` and `TargetPolicies` (with `DEFAULT` and `parseFromOptions`) to `kraft-core`, the option keys `kraft.unmappedTargets` / `kraft.nullCollections` to `KraftKspConstants`, and `KRAFT-E074` to `KraftDiagnostic` with its message; verify `:kraft-core` compiles
- [ ] 1.2 Add `policies: TargetPolicies = TargetPolicies.DEFAULT` to `MappingContext`; thread it from `DescriptorBuilder(logger, policies)` through the class, config and reverse descriptor builders; verify existing `:kraft-ksp:jvmTest` stays green
- [ ] 1.3 Parse the policies in `AutoMapperProcessor` next to the side registry; on an unknown value report `KRAFT-E074` and stop the round (design D9)
- [ ] 1.4 Test in `kraft-ksp/src/jvmTest/.../policies/PolicyOptionsTest.kt`: options absent = IGNORE/EMPTY behaviour, lower-case value accepted, unknown `kraft.unmappedTargets` and unknown `kraft.nullCollections` fail with the exact `KRAFT-E074` first lines from the spec
- [ ] 1.5 Add the `KRAFT-E074` entry to `docs/user-guide/errors.md`; verify the diagnostic-catalogue test (errors page vs `KraftDiagnostic`) passes

## 2. Unmapped-target policy

- [ ] 2.1 Add `KRAFT-W012` and `KRAFT-E072` to `KraftDiagnostic` with messages (first lines and fix lines as in the spec), and apply the policy in `PropertyResolver.missingSourceFallback` (design D3–D6), with `W012` suppression via `KRAFT-W012`, or `KRAFT-W009` for a nullable no-default target
- [ ] 2.2 Test `UnmappedTargetPolicyTest`: explicit IGNORE (W009 only, no W012); WARN defaulted, WARN nullable (W012 replaces W009, generated code unchanged), WARN fix lines; STRICT defaulted and nullable with exact `E072` lines and fix lines, no W009
- [ ] 2.3 Test `UnmappedTargetOptOutTest`: under STRICT, `@MapIgnoreField`, `@MapIgnore`, `@MapUsing`, `@MapConstant` each compile; required target under STRICT is `E004` alone
- [ ] 2.4 Test `W012SuppressionTest`: suppression on the mapping declaration; a W009 suppression carries over for a nullable target; a W009 suppression does not cover a defaulted target
- [ ] 2.5 Test `UnmappedTargetMapperKindsTest`: reverse mapper under STRICT (`E072` for `createdAt` in `PersonSource`); `@MapFrom` under WARN
- [ ] 2.6 Add `KRAFT-E072` and `KRAFT-W012` entries to `errors.md` (W012 with its `@Suppress` rules), and a pointer from the `KRAFT-W009` entry; verify the catalogue test passes

## 3. Null-collection policy

- [ ] 3.1 Add `KRAFT-E073` to `KraftDiagnostic` with its message, a `ContainerShape.fallsBackToEmpty()` walk, and the check in `ContainerRule` that reports it and returns `Reported` under `ERROR` (design D7)
- [ ] 3.2 Test `NullCollectionPolicyTest`: explicit EMPTY keeps `?: emptyList()`; ERROR fails for a top-level nullable list (exact first line and `@MapUsing` fix line), a nullable map and an inner nullable level; nullable target and nullable elements still compile under ERROR; whole-source `@MapUsing` opts out with no `E073` and no `W001`
- [ ] 3.3 Add the `KRAFT-E073` entry to `errors.md`; verify the catalogue test passes

## 4. Gradle DSL

- [ ] 4.1 Add `UnmappedTargetPolicy` / `NullCollectionPolicy` enums to `kraft-gradle-plugin`, `unmappedTargets` / `nullCollections` properties and the bare-name members on `KraftExtension`, and their emission in `KraftKspArgEmitter` (design D10)
- [ ] 4.2 Functional test in `KraftGradlePluginFunctionalTest`: `kraft { unmappedTargets = STRICT; nullCollections = ERROR }` emits both KSP args, an empty `kraft { }` emits neither; verify with `:kraft-gradle-plugin:test`
- [ ] 4.3 Document both keys in `docs/user-guide/ksp-options.md` (DSL and raw `ksp { arg(...) }` forms)

## 5. Coverage in kraft.report

- [ ] 5.1 Add `byFallback` to `PropertyMappingStrategy.Ignored`, set it in the fallback; add `policies` and `mappers` to `KraftReport` and the collector, fed from `AutoMapperProcessor` after generation (design D11)
- [ ] 5.2 Test in `ProcessorReportTest` (or a new `ProcessorReportCoverageTest`): default `policies` object with `schemaVersion` 1; one entry for a `@MapFrom` mapper; `"mappers": []` with no mappers; every `from` kind in one mapper, in constructor order; reverse mapper gives two entries with the config object as `declaredBy`
- [ ] 5.3 Document the `policies` and `mappers` sections in `docs/user-guide/processor-report.md`

## 6. User guide and docs sweep

- [ ] 6.1 Write `docs/user-guide/target-policies.md` (both settings, values, opt-outs, the WARN-then-STRICT adoption path, raw KSP form), add it to `mkdocs.yml` nav, and link it from `collection-mapping.md`, `processor-report.md`, `ksp-options.md` and the `KRAFT-W009` entry
- [ ] 6.2 Update `.claude/skills/kraft-mappers/SKILL.md` with the two settings and their opt-outs
- [ ] 6.3 Docs sweep: grep `docs/user-guide/`, `.claude/skills/kraft-mappers/SKILL.md` and `README.md` for `unmappedTargetPolicy`, "silently becomes empty", "no unmapped-target policy", "#34", "#3" and other statements this change makes false; update each hit
- [ ] 6.4 Roadmap: this run's owner instruction forbids editing `docs/ROADMAP.md`; write the heading status lines for #3 and #34 (`done in 0.15 (add-target-policies)`) to the run report for the owner to apply

## 7. Full gate

- [ ] 7.1 Run `./gradlew detekt :kraft-ksp:jvmTest :kraft-gradle-plugin:test :integration-tests:kmp-consumer:jvmTest :integration-tests:kmp-consumer:compileKotlinJs --continue` and verify it passes with the test tasks actually executed (not UP-TO-DATE / FROM-CACHE)
