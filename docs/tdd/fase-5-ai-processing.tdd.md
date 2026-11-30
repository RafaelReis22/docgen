# TDD evidence — Phase 5: AI Processing

**Source plan:** `/ecc:plan` "Gerador inteligente de documentação de APIs" (approved in chat), phase 5.
No `*.plan.md` file was used; journeys below were derived during this run.

## Context and honesty note

Phases 1–5 and the CLI were implemented **before** their tests (commit `db5ff80`), so the tests for
pre-existing behaviour are characterization tests, not RED→GREEN evidence. TDD applies from commit
`0e6fdf0` onwards.

Maven Central was unreachable from the build environment (proxy 403), so tests were executed with
`javac` + a minimal local stand-in for the JUnit 5 API (`@Test`, `@BeforeEach`, `@AfterEach`,
`@TempDir`, `Assertions`). The test sources are standard JUnit 5 and must be confirmed with
`mvn verify` on a machine with Maven Central access.

## User journeys

1. As a maintainer, I want the AI step to never change the documented structure, so docs stay truthful.
2. As a maintainer, I want AI cost bounded and reruns cheap, so CI runs on every push are affordable.
3. As a maintainer, when the model returns an unusable answer, I want the next run to retry it
   instead of reusing the bad answer forever.

## Task report

| Task | Summary | Command | Result |
|---|---|---|---|
| Characterize LLM client | 8 tests against a local `HttpServer` | `run-tests.sh infra` | 13/13 PASS (commit `a91b43c`) |
| Characterize cache | 5 tests with a temp dir | `run-tests.sh infra` | included above |
| Journey 3 — RED | Tests require `discard` on enricher + cache | `run-tests.sh core` / `infra` | compile-time RED: `method does not override…` / `cannot find symbol discard` (commit `0e6fdf0`) |
| Journey 3 — GREEN | `LlmPort.discard`, `CachingLlmClient.discard`, enricher discards rejected answers | `run-tests.sh core` / `infra` | core 41/41, infra 14/14 PASS (commit `167dfcf`) |

## Test specification

| # | What is guaranteed | Test | Type | Result |
|---|---|---|---|---|
| 1 | AI cannot add or remove documented endpoints | `DescriptionEnricherTest.aiCannotChangeTheSetOfDocumentedEndpoints` | unit | PASS |
| 2 | No paid call beyond the budget; cached answers still served | `DescriptionEnricherTest.respectsTheBudgetAndServesCachedAnswersBeyondIt` | unit | PASS |
| 3 | 3 consecutive failures stop further calls | `DescriptionEnricherTest.stopsCallingAfterRepeatedFailures` | unit | PASS |
| 4 | Rejected answers are discarded, valid ones kept | `DescriptionEnricherTest.discardsRejectedAnswersSoTheNextRunRetriesThem` | unit | PASS (RED→GREEN) |
| 5 | Discard is persisted and the prompt is refetched | `CachingLlmClientTest.discardedAnswersAreForgottenAndRefetched` | integration (file system) | PASS (RED→GREEN) |
| 6 | Cache file stores hashes, never prompts | `CachingLlmClientTest.storesHashesNotPrompts` | integration | PASS |
| 7 | Changing model invalidates cached answers | `CachingLlmClientTest.changingTheModelInvalidatesCachedAnswers` | integration | PASS |
| 8 | 429/5xx retried honouring `Retry-After`; 4xx not retried | `OpenAiCompatibleLlmClientTest.retriesTransientFailures…`, `doesNotRetryClientErrors` | integration (HTTP) | PASS |
| 9 | Plain HTTP only allowed for loopback; API key never printed | `OpenAiCompatibleLlmClientTest.refusesPlainHttpForRemoteHosts`, `neverPrintsTheApiKey` | unit | PASS |
| 10 | Secrets are redacted before leaving the machine | `SecretRedactorTest`, `PromptAssemblerTest.redactsSecretsFoundInProjectText` | unit | PASS |

## Coverage and known gaps

- Coverage was **not measured**: JaCoCo is not available offline. Add `jacoco-maven-plugin` and run
  `mvn verify` to get the number (target ≥ 80%).
- Not yet tested: `JavacSourceParser`, `FileBusinessRulesSource`, `FileSystemArtifactWriter`, CLI.
  These belong to phases 2 and 6 and are next.
