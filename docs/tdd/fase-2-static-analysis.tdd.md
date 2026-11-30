# TDD evidence — Phase 2: Static Analysis Engine + Code Extractor

**Source plan:** `/ecc:plan` "Gerador inteligente de documentação de APIs" (approved in chat), phase 2.
No `*.plan.md` file was used; journeys below were derived during this run.

## Context

The parser (`JavacSourceParser` on the JDK `com.sun.source` Tree API) was written before its tests
(commit `db5ff80`), so existing behaviour is covered by characterization tests (commit `55e32cc`).
New behaviour followed RED → GREEN. Tests ran with `javac` + a local JUnit 5 API stand-in because
Maven Central is unreachable from the build environment; confirm with `mvn verify`.

## User journeys

1. As an API consumer, I want every endpoint, parameter and payload documented exactly as Spring MVC
   binds it, so the reference matches real behaviour.
2. As a maintainer, I want test code, build output and files outside the repository to be ignored,
   so nothing unintended is documented or sent to an LLM.

## Task report

| Task | Summary | Command | Result |
|---|---|---|---|
| Characterization | 21 tests: parser on `examples/sample-api`, helpers, rules file, writer | `run-tests.sh infra` | 35/35 PASS (commit `55e32cc`) |
| Binding gaps — RED | Unannotated project enum → query param; `Optional<T>` `@RequestParam`/`@RequestHeader` → not required | `run-tests.sh infra` | 38 run, 3 FAIL: `expected: <QUERY> but was: <OTHER>`, `expected false` ×2 (commit `88c4faf`) |
| Binding gaps — GREEN | Second pass after all files are parsed resolves enum params; `Optional` makes params optional | `run-tests.sh infra` / `core` | infra 38/38, core 41/41 PASS (commit `d40b7aa`) |
| Regression smoke | CLI `--no-ai` on the example, diffed with the pre-change output | `diff -r` | identical |

## Test specification

| # | What is guaranteed | Test | Type | Result |
|---|---|---|---|---|
| 1 | Types land in Controllers / Services / Repositories / DTOs / Entities | `JavacSourceParserTest.classifiesEveryTypeIntoItsLayer` | integration | PASS |
| 2 | `src/test` sources never appear in the docs | `JavacSourceParserTest.ignoresTestSources` | integration | PASS |
| 3 | Paths, verbs and `@ResponseStatus` codes are extracted | `JavacSourceParserTest.extractsEndpointsWithPathsMethodsAndStatuses` | integration | PASS |
| 4 | Path/query/header/body binding, renames, defaults, constraints | `JavacSourceParserTest.bindsHandlerParametersLikeSpringMvc` | integration | PASS |
| 5 | Unannotated project enum is an optional query param | `SpringBindingTest.unannotatedProjectEnumIsAnOptionalQueryParameter` | integration | PASS (RED→GREEN) |
| 6 | `Optional<T>` request params/headers are not required | `SpringBindingTest.optional…IsNotRequired` | integration | PASS (RED→GREEN) |
| 7 | Record components keep constraints and `@param` Javadoc | `JavacSourceParserTest.readsRecordComponentsWithConstraintsAndParamJavadoc` | integration | PASS |
| 8 | Business rules extracted from guarded `throw` / `orElseThrow` | `JavacSourceParserTest.extractsBusinessRulesFromGuardedThrows` | integration | PASS |
| 9 | Parsing is deterministic | `JavacSourceParserTest.outputIsDeterministic` | integration | PASS |
| 10 | Rules file outside the repo or symlinked is never read | `FileBusinessRulesSourceTest.refuses…`, `ignoresSymlinks…` | integration | PASS |
| 11 | Writer refuses traversal/absolute paths and writes nothing on error | `FileSystemArtifactWriterTest` | integration | PASS |

## Coverage and known gaps

- Coverage not measured (no JaCoCo offline). Target ≥ 80% via `mvn verify` + `jacoco-maven-plugin`.
- Known limitations, documented rather than silently guessed:
  - `@RequestMapping` without `method` is documented as GET.
  - Duplicate simple class names in different packages resolve to the first one found.
  - `@JsonProperty` / `@JsonIgnore` renames are not applied to schemas yet.
  - Error responses from `@ExceptionHandler` are not yet added to the OpenAPI document.
