# Definition of Done

## Purpose

This checklist defines when a User Story (US) is complete. It is a shared process rule for the whole project,
not a report of work already completed.

An item may be "in progress" or "partially complete", but the US is not Done until every applicable criterion
below is satisfied.

## Checklist

- [ ] Every Acceptance Criterion of the US is covered by the implementation or by an explicitly documented
  limitation.
- [ ] The relevant automated tests have been added or updated and pass.
- [ ] The build and CI workflow succeed, including the JavaScript tests and `mvn -B verify` with Checkstyle.
- [ ] The Pull Request has been reviewed and approved by another team member.
- [ ] The approved change has been merged into `main`.
- [ ] The related documentation has been updated where the behavior, configuration, API or setup changed.

## How the team applies it

1. Start from a GitHub issue and a short-lived branch created from `main`.
2. Keep the implementation focused on the US and add focused tests for changed behavior.
3. Run the smallest relevant tests first, then `./mvnw verify` and the JavaScript test command when applicable.
4. Open a PR, complete the repository PR template, link the issue and request review from another member.
5. Address review findings and require successful CI before merge.
6. Merge only after approval and verify that the documentation reflects the real implementation.

This workflow matches the team's existing process: one focused branch/PR per US, automated verification,
peer review and merge into `main`. It also requires changes to be small enough that tests and documentation
can describe the actual behavior rather than a best-case description.
