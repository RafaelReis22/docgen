# TDD evidence — Phase 8: portfolio polish

**Source plan:** `/ecc:plan` "Gerador inteligente de documentação de APIs" (approved in chat), phase 8.

## User journeys

1. As a repository owner, I want third-party actions that cannot change under me and dependency
   updates that do not flood the repository with pull requests.
2. As a reviewer, I want coverage visible on every CI run and a build that fails if it regresses.
3. As a visitor, I want to understand what the project does and how to use it from the README.

## Task report

| Task | RED | GREEN | Verified on GitHub |
|---|---|---|---|
| Actions pinned to commit SHAs + Dependabot | `bae3051`: 2 failures ("not pinned to a SHA: actions/setup-java@v4", missing `dependabot.yml`) | `2336244`: cli 19/19; SHAs resolved with `git ls-remote` | CI #3 passed |
| Grouped Dependabot updates, no weekly majors + JaCoCo report published in CI | `d0fa971`: 2 failures | `a58b31a`: cli 21/21 | CI #16 passed; summary: cli 90.7%, core 90.6%, infra 88.3% line coverage |
| 80% line-coverage gate | `3983eca`: 1 failure | `72fd791`: cli 21/21 | CI #18 passed with the gate active |
| README | — (documentation) | — | commit `958defd` |

## Test specification (added in this phase)

| # | What is guaranteed | Test | Result |
|---|---|---|---|
| 1 | Every external action is pinned to a 40-char commit SHA | `GithubAutomationTest.externalActionsArePinnedToAFullCommitSha` | PASS (RED→GREEN) |
| 2 | Dependabot covers GitHub Actions and Maven | `GithubAutomationTest.dependabotKeepsPinnedActionsAndMavenDependenciesUpToDate` | PASS (RED→GREEN) |
| 3 | One grouped PR per ecosystem, semver-major upgrades ignored | `GithubAutomationTest.dependabotOpensOneGroupedPullRequestPerEcosystemWithoutMajorUpgrades` | PASS (RED→GREEN) |
| 4 | JaCoCo report + 80% gate in the build, coverage published in the CI summary | `GithubAutomationTest.buildMeasuresCoverageAndCiPublishesIt` | PASS (RED→GREEN) |

## Coverage

Measured by JaCoCo on GitHub Actions (CI #16, commit `a58b31a`):

| Module | Covered lines | Total lines | Coverage |
|---|---|---|---|
| docgen-cli | 117 | 129 | 90.7% |
| docgen-core | 869 | 959 | 90.6% |
| docgen-infra | 534 | 605 | 88.3% |

## Known gaps / follow-ups

- CI warns that `actions/checkout@v4` and `actions/setup-java@v4` target the deprecated Node.js 20
  runtime. Major upgrades are deliberately excluded from Dependabot's weekly run; upgrade them in a
  dedicated change (Dependabot already opened PRs for them before grouping was configured).
- No license file yet: choosing a license is the owner's decision.
