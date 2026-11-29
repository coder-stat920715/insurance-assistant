# Insurance Knowledge & Browser Automation Assistant

Spring Boot 3.4 / Java 21 / Spring AI 1.0.x. Claude (chat) + OpenAI (embeddings) + RAG over a vector store
(pgvector | Pinecone | Chroma) + Playwright MCP for read-only browsing of a synthetic portal.
Synthetic data only.

> **Status: NOT yet compiled or run.** This was authored in a sandbox with no Maven Central access, so
> `mvn test`, the app start, and every live integration (Claude, OpenAI, pgvector, Pinecone, Chroma, Playwright MCP)
> are **unverified**. Spring AI class/property names were written from knowledge of 1.0.x; fix any that differ.

## Run (pgvector)
```bash
cp .env.example .env   # fill in keys; then: set -a; source .env; set +a
docker compose up -d postgres portal
mvn test
mvn spring-boot:run          # default profile = pgvector
```
Open http://localhost:8080 (user `alice`/`kate`/`bob`, password = DEMO_USER_PASSWORD).
`kate` (KNOWLEDGE_MANAGER) may upload/delete and use browser search; `alice`/`bob` may only query.

```bash
curl -u kate:$DEMO_USER_PASSWORD -F file=@src/main/resources/sample-documents/claim-documents.md localhost:8080/api/v1/documents
curl -u kate:$DEMO_USER_PASSWORD -H 'Content-Type: application/json' \
  -d '{"question":"What documents are required for reimbursement?"}' localhost:8080/api/v1/assistant/chat
curl -N -u kate:$DEMO_USER_PASSWORD 'localhost:8080/api/v1/assistant/chat/stream?question=How%20do%20I%20escalate%20a%20grievance'
```
Tenants: `alice`,`kate` = acme; `bob` = globex. Filtering by tenant happens inside the vector query.

## Switching vector store
Exactly one starter is on the classpath (Maven profile), and `VECTOR_STORE_PROVIDER` must match or startup fails.
| Provider | Build | Env |
|---|---|---|
| pgvector | `mvn -Ppgvector ...` | `DB_*` |
| chroma | `mvn -Pchroma ...` + `docker compose --profile chroma up -d chroma` | `VECTOR_STORE_PROVIDER=chroma`, `CHROMA_HOST/PORT` |
| pinecone | `mvn -Ppinecone ...` | `VECTOR_STORE_PROVIDER=pinecone`, `PINECONE_API_KEY`, `PINECONE_INDEX` (create index first, 1536 dims, cosine) |
Metadata documents table always lives in PostgreSQL. Changing provider/embedding model needs a fresh index (dimension match).

## Playwright MCP
Needs Node 18+. `BROWSER_ENABLED=true PORTAL_ORIGIN=http://localhost:9000`, then (as kate):
`curl -u kate:$DEMO_USER_PASSWORD -H 'Content-Type: application/json' -d '{"query":"Reimbursement Procedure"}' localhost:8080/api/v1/browser/search`
The app launches `npx @playwright/mcp@latest --headless --isolated --allowed-origins=...` over stdio (verify flags against
the current Playwright MCP docs). Only tools in `app.browser.allowed-tools` reach the model; page text is treated as untrusted data.

## Implemented vs deferred
Implemented: ingestion (type+content validation, hash dedupe, async, deterministic chunk ids), tenant-filtered RAG,
no-answer short-circuit, SSE streaming, provider fail-fast, allowlisted Playwright MCP search + ingest, ProblemDetail errors.
Deferred: JWT/OIDC (demo uses Basic), reindex endpoint, conversation memory, application-owned MCP *server* tools,
rate limits, metrics/tracing, Testcontainers/contract/RAG-eval tests, Mermaid Four-C's docs.
