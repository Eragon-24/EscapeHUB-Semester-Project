# Changelog

All notable changes to EscapeHub are documented here, newest first. Versions are Git tags; the Docker image `ghcr.io/eragon-24/escapehub` is published for each `vX.Y.Z` tag. Entries reference user stories (US-nnn). Format follows [Keep a Changelog](https://keepachangelog.com/).

## [Unreleased]
- Complete gameplay MVP acceptance with both missions (US-056): `GameplayMvpAcceptanceTest` and `docs/testing/US-056-GAMEPLAY-MVP-ACCEPTANCE.md`.

## [v0.1.7] – (date of the release tag)
Final release candidate; verified with the [release verification checklist](docs/release/RELEASE-VERIFICATION.md) (US-058). Changes since v0.1.6:
## [Unreleased] – changes on `main` after v0.1.6
- Engineering process artifacts (US-053): published Definition of Done, sprint AI usage log and accepted ADRs for configurable missions and external data snapshots.
- Mission progress and completion interface (US-049).
- Open Library publication-year fix (duplicate external source).
- Project documentation refresh and API reference (US-052): README, `docs/api/API-REFERENCE.md`, this changelog.
- Standalone distribution now defaults to image tag `v0.1.7`; release verification checklist (US-058).

## [v0.1.6] – 2026-12-10
- Standalone Docker Compose distribution (`distribution/`) and GHCR publish workflow, with Docker build and Compose verification on pull requests (US-047).
- Second configurable mission `sealed-archive`, defined only in `application.yml` (US-043, migration V11 stores the mission of a run).
- Core mission content and room expansion (US-042).
- Critical scenario and concurrency tests (US-045), mutation testing profile (US-046), MVP gameplay requirements audit (US-044).

## [v0.1.5] – 2026-12-07
(The Git tag is spelled `V0.1.5`, with a capital letter.)
- Mission completion tracking with completion time and duration; gameplay changes are rejected after completion (US-038, migration V10).
- Save and resume of mission runs (US-037).
- Branch routes with a shared final objective (US-036).
- Configuration-based mission loading (US-039).
- Backend acceptance, security and concurrency tests (US-041).
- External data snapshots per mission run (US-035, migration V8, scoped evidence V9) and external API reliability policy (US-034); Wikidata publication-year selection fixes.

## [v0.1.4] – 2026-12-01
- Mission runs (US-027, migration V7) as owner of the game state and progress.
- Persistence migrated to PostgreSQL; cooperative puzzles and player position persistence.
- Lab power stage and next-stage activation on puzzle completion (US-026), item use on interactions with inventory validation (US-029), exit unlock (US-024).

## [v0.1.3] – 2026-11-29
- Evidence journal with typed exceptions and unique evidence IDs (US-020, migrations V4–V5).
- Common puzzle progress and puzzle catalogue titles (US-023).
- Shared game state improvements.

## [v0.1.2] – 2026-11-24
- Real-time shared game state over Server-Sent Events (US-015) and per-session game state (US-013).
- Player movement, bounds and viewing other players (US-016, US-017, US-018).
- Room navigation, object inspection in the UI, leave-session action.

## [v0.1.1] – 2026-11-19
- User registration (US-007) and login/logout with form login (US-008).
- Team creation (US-009) and join by code (US-010, US-012) domain code.
- Browser multiplayer foundation: session creation (US-011) and room layout (US-014).

## [v0.1.0] – 2026-11-18
- First playable release: landing page and the single-player V0.1 room (US-001–US-006).
