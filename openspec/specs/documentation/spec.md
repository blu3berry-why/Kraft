# documentation Specification

## Purpose

TBD - created by archiving change add-comparison-page. Update Purpose after archive.

## Requirements

### Requirement: Comparison and migration pages
The docs site SHALL include a page comparing Kraft with MapStruct and Konvert and a guide for moving a Konvert mapper to Kraft. Statements about other libraries SHALL carry the date they were checked, and the pages SHALL say where Kraft is not the better choice.

#### Scenario: Pages are part of the site
- **WHEN** `mkdocs build --strict` runs
- **THEN** both pages build and are reachable from the navigation

#### Scenario: Time-sensitive claims are dated
- **WHEN** a page states another library's Kotlin Multiplatform status
- **THEN** the statement names the date it was checked
