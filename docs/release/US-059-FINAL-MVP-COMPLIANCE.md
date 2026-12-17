# US-059 — Final MVP Compliance & Demonstration Readiness

## Purpose

This document is the final, practical checklist for confirming that EscapeHub covers the nine mandatory MVP requirements and can be demonstrated by the team. It links each requirement to the relevant implementation and existing evidence. A reference to a test or document is not a substitute for checking the current `main` branch and the running application.

## 1. MVP requirements traceability

| # | Mandatory requirement | Implementation / related US | Evidence to use | Status |
|---|---|---|---|---|
| 1 | User accounts, teams and session participation | Registration/login (US-007–008), teams (US-009–010), game sessions (US-011–012) | Registration/login tests; US-054 acceptance test; API reference; live registration and session join | Implemented; final demo check |
| 2 | Mission catalogue and mission selection | Configuration-based mission catalogue (US-039), mission selection (US-048) | Mission catalogue/selection tests; README; mission-selection API; live creator selection | Implemented; final demo check |
| 3 | Non-linear mission with three routes and a shared final objective, including the required puzzles | Branch routes and discoveries (US-036), mission content (US-042), MVP audit (US-044) | `US-044-MVP-GAMEPLAY-REQUIREMENTS-AUDIT.md`; route, progression and puzzle tests; live route exploration | Implemented; verify full flow |
| 4 | Hints, clues and a shared evidence journal | Evidence journal (US-020) and room inspection / clue reveal behavior | Journal and room inspection tests; API reference; live clue discovery and shared journal | Implemented; final demo check |
| 5 | Required puzzle mechanisms, including ordered actions and cooperative solving | Puzzle validation/progress (US-022–023), stage progression (US-026), item interactions (US-029), cooperative action sequence | Puzzle, action-sequence, stage and item-interaction tests; live two-player puzzle | Implemented; final demo check |
| 6 | Integration with two public external APIs | Wikidata and Open Library integrations (US-032–033) | Correlation tests; `US-033-CORRELATED-ARCHIVE.md`; API failure scenario tests; live lookup only if network is available | Implemented; offline tests are primary evidence |
| 7 | External data snapshots, reliability and deterministic test fixtures | Reliability (US-034), snapshots (US-035), acceptance (US-050, US-057) | `US-035-EXTERNAL-DATA-SNAPSHOTS.md`; US-050/057 tests; failure/retry scenarios | Implemented; tests use stubs/fixtures |
| 8 | Shared mission progress and completion tracking | Mission runs (US-027), save/resume (US-037), completion (US-038), progress/completion UI (US-049) | Mission run, completion and persistence tests; API reference; live completion and duration display | Implemented; final demo check |
| 9 | A second mission defined through configuration | Second mission (US-043), configuration-based mission loading (US-039) | `US-043-SECOND-MISSION.md`; mission catalogue tests; verify `sealed-archive` can be selected and played | Implemented; final demo check |

## 2. Build, tests and quality checks

- [ ] Latest GitHub Actions `build-and-test` workflow on `main` is green.
- [ ] `./mvnw verify` (Windows: `./mvnw.cmd verify`) passes, including Checkstyle.
- [ ] Frontend JavaScript tests pass in CI.
- [ ] PostgreSQL-backed integration tests pass in CI.
- [ ] No mandatory test depends on live Wikidata or Open Library availability.

## 3. Mutation testing

The US-046 report records 636 generated mutants, 571 killed (90%), 16 survived and 49 with no coverage; PIT test strength is 97%. The report explicitly distinguishes no-coverage mutants and discusses representative survivors. These figures are mutation-testing results, not a claim of 90% code coverage.

Evidence: [US-046 Mutation Testing Report](../testing/US-046-MUTATION-TESTING.md).

- [ ] Confirm the report is present on the final `main` branch.
- [ ] Be ready to explain what killed, survived and no-coverage mutants mean.

## 4. GitHub workflow and collaboration

- [ ] All required US issues are linked to their implementation PRs where applicable.
- [ ] Relevant PRs have substantive peer reviews and approvals, not only automatic CI results.
- [ ] Required CI checks passed before merge.
- [ ] The `main` branch protection/ruleset is active and requires the agreed review and CI checks.
- [ ] Review history shows at least two substantive reviews per member, where required by the course.
- [ ] Peer-assessment material is available and reflects each member's contribution.

Record any exception rather than marking an unchecked item as complete. Review counts and peer assessment must be confirmed from GitHub/course records; they are not inferred from this document.

## 5. Documentation and release

- [ ] README explains setup, execution and the standalone Docker Compose distribution.
- [ ] API reference matches the implemented endpoints and authorization behavior.
- [ ] CHANGELOG accurately describes the released version and unreleased changes.
- [ ] Definition of Done is available and used by the team.
- [ ] AI usage log and accepted ADRs are present.
- [ ] Release verification checklist has been completed against the actual published image and a clean deployment.
- [ ] The release tag and published container image are available.

## 6. Final demonstration

Before presenting:

1. Start the application using the documented standalone Docker Compose instructions.
2. Register and log in with demo accounts.
3. Create a team/session and join with a second participant.
4. Select a mission as the session creator.
5. Demonstrate room navigation, clues, evidence journal and shared progress.
6. Demonstrate the required puzzle mechanisms and the route-dependent final objective.
7. Show mission completion and the recorded duration.
8. Show that the second configured mission is selectable and playable.
9. If external services are unavailable, explain the snapshot/fixture tests and demonstrate the documented failure/retry behavior instead of depending on a live API.

Each team member should be able to explain their own user stories, the main implementation decisions and the tests that verify their work.

## Final result

**Overall status: Pending final verification.**

Complete the checkboxes using the final `main` branch, GitHub Actions, release artifacts and a real demonstration run. Do not mark the project fully compliant until every mandatory requirement has concrete evidence or a clearly documented limitation.
