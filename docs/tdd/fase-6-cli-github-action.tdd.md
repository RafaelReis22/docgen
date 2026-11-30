# TDD evidence — Phase 6: CLI + GitHub Action

**Source plan:** `/ecc:plan` "Gerador inteligente de documentação de APIs" (approved in chat), phase 6.
No `*.plan.md` file was used; journeys below were derived during this run.

## Context

The CLI was written before its tests (commit `db5ff80`) and is covered by characterization tests
(commit `d0ab711`). The GitHub Action and workflows were written test-first. Tests ran with `javac` +
a local JUnit 5 API stand-in (Maven Central unreachable); confirm with `mvn verify`.

## User journeys

1. As a developer, I want one command that turns my source tree into the three deliverables, with or
   without AI, so I can run it locally or in CI.
2. As a repository owner, I want every push to propose updated docs as a pull request, without
   leaking my LLM key or letting untrusted input reach shell scripts.

## Task report

| Task | Summary | Command | Result |
|---|---|---|---|
| CLI characterization | 12 tests incl. end-to-end with a fake local LLM | `run-tests.sh cli` | 12/12 PASS (commit `d0ab711`) |
| Action/workflows — RED | 6 tests specifying inputs, injection safety, key handling, pinning, permissions, no loop | `run-tests.sh cli` | 18 run, 6 FAIL with `NoSuchFileException` (commit `623439f`) |
| Action/workflows — GREEN | `action.yml`, `ci.yml`, `docgen-demo.yml` | `run-tests.sh cli` / `core` / `infra` | 18/18, 41/41, 38/38 PASS (commit `61ae4b5`) |

## Test specification

| # | What is guaranteed | Test | Type | Result |
|---|---|---|---|---|
| 1 | `--no-ai` produces OpenAPI, technical, architecture and index docs for the example | `DocGenCliTest.generatesTheThreeDeliverablesWithoutAi` | e2e (CLI) | PASS |
| 2 | Without model or key the run still succeeds deterministically, and says why | `DocGenCliTest.disablesAi…` | e2e | PASS |
| 3 | Plain HTTP to a remote LLM is refused (exit 1) | `DocGenCliTest.refusesPlainHttpToRemoteProviders` | e2e | PASS |
| 4 | AI prose lands in the docs; a second run on unchanged code makes zero LLM calls | `DocGenCliTest.usesTheLlmAndItsCacheEndToEnd` | e2e (fake LLM over HTTP) | PASS |
| 5 | Usage errors exit 2 with help text | `DocGenCliTest.reportsUsageErrorsWithExitCode2`, `CliOptionsTest` | unit | PASS |
| 6 | Action is composite with documented inputs | `GithubAutomationTest.actionIsCompositeAndDeclaresItsInputs` | static | PASS (RED→GREEN) |
| 7 | No `${{ }}` inside any `run:` (script injection) | `GithubAutomationTest.runScriptsNeverInterpolateExpressions` | static | PASS (RED→GREEN) |
| 8 | API key reaches the CLI only via `env` | `GithubAutomationTest.apiKeyReachesTheCliOnlyThroughTheEnvironment` | static | PASS (RED→GREEN) |
| 9 | Every external action is pinned to a version | `GithubAutomationTest.externalActionsArePinnedToAVersion` | static | PASS (RED→GREEN) |
| 10 | CI is read-only and runs `mvn -B verify` | `GithubAutomationTest.ciIsReadOnlyAndRunsTheFullBuild` | static | PASS (RED→GREEN) |
| 11 | Demo workflow has only PR permissions and ignores its own generated docs | `GithubAutomationTest.demoWorkflowHas…CannotLoop` | static | PASS (RED→GREEN) |

## Coverage and known gaps

- Coverage not measured (no JaCoCo offline).
- The workflows were validated structurally, not executed: the first real run on GitHub is the
  integration test. `actionlint` is recommended as an extra CI step.
- Actions are pinned to major tags (`@v4`, `@v7`), not commit SHAs. Pinning to SHAs is stronger
  supply-chain hygiene; do it once the repository is on GitHub (e.g. with Dependabot).
- Repository setup needed for the demo workflow: variable `DOCGEN_LLM_MODEL` (and optionally
  `DOCGEN_LLM_BASE_URL`), secret `DOCGEN_LLM_API_KEY`, and "Allow GitHub Actions to create pull
  requests" enabled in the repository settings. Without them it still produces deterministic docs.
