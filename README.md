# DocGen

[![CI](https://github.com/RafaelReis22/docgen/actions/workflows/ci.yml/badge.svg)](https://github.com/RafaelReis22/docgen/actions/workflows/ci.yml)
![Java 21](https://img.shields.io/badge/Java-21-blue)
![Coverage ≥ 80%](https://img.shields.io/badge/line%20coverage-%E2%89%A580%25-brightgreen)

AI-assisted API documentation generator for Spring-style Java projects. On every push it reads the
source code, extracts the API **structure statically**, lets an LLM write the **prose**, and opens a
pull request with three deliverables:

| Deliverable | Contents |
|---|---|
| **API Reference** | OpenAPI 3.1 (`openapi.yaml`) + Markdown: endpoints, parameters, validation rules, schemas |
| **Technical Documentation** | Components by layer, public methods, business rules (documented + detected in code) |
| **Architectural Overview** | Mermaid layer diagram, dependency arrows, request flow per endpoint |

🇧🇷 **Guia passo a passo em português:** [docs/COMO-USAR.md](docs/COMO-USAR.md)

The demo workflow runs DocGen on [`examples/sample-api`](examples/sample-api) and opens a pull request
with the result.

## How it works

```mermaid
flowchart TB
  repo["GitHub repository"] -->|push / Action| ci["CI pipeline"]
  subgraph analysis["Static Analysis Engine (javac Tree API)"]
    extractor["Code Extractor"]
    extractor --> layers["Controllers · DTOs · Services · Repositories · Entities"]
  end
  ci --> extractor
  layers -->|Structure & Logic| ai
  layers -->|Data Schemas| ai
  subgraph ai["AI Processing"]
    rules["Business Rules"] --> llm["Large Language Model"]
    context["Contextual Prompts"] --> llm
    instructions["Instruction Set"] --> llm
  end
  llm --> delivery
  layers -->|deterministic structure| delivery
  subgraph delivery["Final Delivery (pull request)"]
    tech["Technical Documentation"]
    api["API Reference"]
    arch["Architectural Overview"]
  end
```

**Key design decision — the LLM never decides structure.** Paths, parameters, schemas, status codes
and diagrams come only from the parsed model; the LLM may only fill `summary`/`description` text.
Its answers are validated (JSON, expected keys, length, no HTML), and any failure falls back to
deterministic text, so the docs are always complete and never invent an endpoint.

## Quick start

### As a GitHub Action

```yaml
# .github/workflows/docs.yml
on:
  push:
    branches: [main]
permissions:
  contents: write
  pull-requests: write
jobs:
  docs:
    runs-on: ubuntu-latest
    steps:
      - uses: actions/checkout@v7
      - uses: RafaelReis22/docgen/.github/actions/docgen@main
        with:
          source: .
          llm-model: ${{ vars.DOCGEN_LLM_MODEL }}        # optional: omit for docs without AI
          llm-api-key: ${{ secrets.DOCGEN_LLM_API_KEY }}
```

Enable *Settings → Actions → General → Allow GitHub Actions to create and approve pull requests*.

### As a CLI

```bash
mvn -B package
java -jar docgen-cli/target/docgen.jar generate --source path/to/project --no-ai

# With any OpenAI-compatible provider (OpenAI, Ollama, Groq, OpenRouter...)
export DOCGEN_LLM_MODEL=llama3.1
export DOCGEN_LLM_BASE_URL=http://localhost:11434/v1   # Ollama; API key optional on localhost
java -jar docgen-cli/target/docgen.jar generate --source path/to/project --language Portuguese
```

Run `java -jar docgen-cli/target/docgen.jar --help` for all options. Requires a JDK 21 (not a JRE).

### Business rules

Write the rules the team wants reflected in the docs in `docgen/business-rules.md` (one bullet per
rule). DocGen also detects rules encoded in code, e.g.
`if (order.getStatus() == SHIPPED) throw new BusinessException("...")`.

## Architecture

Hexagonal, multi-module Maven build:

| Module | Responsibility |
|---|---|
| `docgen-core` | Domain model, ports, use case, prompt assembly, deterministic renderers. No framework, no I/O. |
| `docgen-infra` | Adapters: javac-based parser, rules file, file writer, OpenAI-compatible client, answer cache |
| `docgen-cli` | Composition root and command line used by the GitHub Action |

Notable choices:

- **Parser on the JDK's own compiler front-end** (`com.sun.source`): every Java 21 syntax, zero
  dependencies, no classpath needed, annotation processing off (project code is never executed).
- **Cost control:** answers cached by SHA-256 of model + prompt (unchanged code costs nothing),
  a paid-call budget per run, and a circuit breaker after repeated failures. Rejected answers are
  evicted so the next run retries them.
- **Security:** secrets redacted before any prompt leaves the machine; prompts treat repository text
  as data (prompt-injection guard); HTTPS enforced for remote LLMs; rules/output paths cannot escape
  the repository; Action inputs reach shell only through `env` (no script injection); actions pinned
  to commit SHAs.

## Quality

- 100 tests (unit, integration with a local HTTP server, end-to-end CLI), line coverage per module
  published on every CI run and enforced at **≥ 80%** (currently ~88–91%).
- Workflows are guarded by tests too (permissions, pinning, injection safety).
- TDD evidence per phase in [`docs/tdd`](docs/tdd).

## Known limitations

- `@RequestMapping` without an HTTP method is documented as `GET`.
- `@JsonProperty`/`@JsonIgnore` are not applied to schemas yet.
- Error responses from `@ExceptionHandler` are not yet part of the OpenAPI document.
- Duplicate simple class names across packages resolve to the first one found.

## License

[MIT](LICENSE) © 2026 Rafael Dos Reis
