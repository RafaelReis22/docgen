# Como usar o DocGen em um projeto

Guia rápido em português para gerar a documentação de qualquer API Java/Spring.
Tudo é feito no **Terminal** (Mac: `Cmd + Espaço` → "Terminal").

---

## 1. Conferir se tem Java e Maven (uma vez só)

```bash
java -version   # precisa ser 21 ou maior
mvn -v
```

Se der erro em algum dos dois, instale antes (Mac com Homebrew):

```bash
brew install openjdk@21 maven
```

## 2. Baixar e montar o DocGen (uma vez só)

```bash
cd ~
git clone https://github.com/RafaelReis22/docgen
cd docgen
mvn -B package
```

O programa fica em `~/docgen/docgen-cli/target/docgen.jar`.

## 3. Gerar a documentação do projeto (sempre que quiser atualizar)

```bash
cd ~/docgen
java -jar docgen-cli/target/docgen.jar generate --no-ai --source <PASTA-DO-PROJETO>
```

**Troque `<PASTA-DO-PROJETO>` pelo caminho da pasta do projeto que você quer documentar** (qualquer
projeto, seu ou de outra pessoa). Exemplos:

```bash
java -jar docgen-cli/target/docgen.jar generate --no-ai --source ~/Documents/api-loja
java -jar docgen-cli/target/docgen.jar generate --no-ai --source ~/Downloads/projeto-do-cliente
```

> **Não sabe o caminho?** Digite o comando até `--source ` (com espaço no final) e **arraste a pasta do
> projeto do Finder para dentro do Terminal** — o caminho aparece sozinho. Depois aperte Enter.
>
> Se o caminho tiver espaços, ele precisa estar entre aspas: `--source "/Users/voce/Meus Projetos/api"`
> (arrastando a pasta, o Terminal já resolve isso).

## 4. Ver o resultado

Dentro do projeto aparece a pasta **`docs/generated/`**:

| Arquivo | O que tem |
|---|---|
| `README.md` | Índice com resumo (quantos endpoints, camadas, regras) |
| `api-reference/README.md` | Todas as rotas explicadas: parâmetros, corpo, resposta |
| `api-reference/openapi.yaml` | Especificação OpenAPI — abre no Swagger Editor ou Postman |
| `technical/README.md` | Componentes por camada e regras de negócio |
| `architecture/README.md` | Diagrama das camadas (Mermaid) |

---

## Opcional: textos escritos por IA (grátis com Ollama)

```bash
brew install ollama
ollama serve &              # deixa o Ollama rodando
ollama pull llama3.1        # baixa o modelo (uma vez só)

export DOCGEN_LLM_MODEL=llama3.1
export DOCGEN_LLM_BASE_URL=http://localhost:11434/v1

cd ~/docgen
java -jar docgen-cli/target/docgen.jar generate --language Portuguese --source <PASTA-DO-PROJETO>
```

Com OpenAI em vez de Ollama: `export DOCGEN_LLM_MODEL=gpt-4o-mini` e `export DOCGEN_LLM_API_KEY=sua-chave`
(sem `DOCGEN_LLM_BASE_URL`).

## Opcional: regras de negócio

Crie dentro da pasta do projeto o arquivo `docgen/business-rules.md`, uma regra por linha. Exemplo
(troque pelas regras do seu sistema):

```markdown
- Um pedido só pode ser cancelado antes de ser enviado.
- O e-mail do cliente deve ser único.
```

O DocGen inclui essas regras na documentação (e também detecta sozinho as que estão no código, tipo
`throw new BusinessException(...)` dentro de um `if`).

## Opcional: automático no GitHub (a cada push)

1. No repositório do projeto, crie `.github/workflows/docs.yml`:

   ```yaml
   name: Docs
   on:
     push:
       branches: [main]
       paths-ignore: ["docs/generated/**"]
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
   ```

2. No GitHub do projeto: **Settings → Actions → General** → marque
   **"Allow GitHub Actions to create and approve pull requests"**.
3. Faça um push: vai abrir um Pull Request com a documentação pronta.

---

## Todas as opções

```bash
java -jar docgen-cli/target/docgen.jar --help
```

| Opção | Para que serve |
|---|---|
| `--source <pasta>` | Projeto a documentar (obrigatório) |
| `--output <pasta>` | Onde salvar (padrão: `<projeto>/docs/generated`) |
| `--no-ai` | Gera sem IA |
| `--language Portuguese` | Idioma dos textos da IA |
| `--project-name "Nome"` | Nome que aparece nos títulos (padrão: nome da pasta) |
| `--max-llm-calls 40` | Limite de chamadas pagas à IA por execução |
