# Insurance Knowledge & Browser Automation Assistant

A real-time, multi-tenant AI assistant for insurance knowledge. It answers questions **grounded in a document knowledge base (RAG)**, can **fetch documents from a web portal using a browser agent (MCP client → Playwright MCP server)**, and stores embeddings in **pgvector, Pinecone or Chroma** (one active at a time).

> **Synthetic data only.** Do not load real customer, policy, claim, medical or personal data.

## 0. Read this first: honest status and scope

| Topic | Reality in this repository |
|---|---|
| Build / test status | **Not yet compiled or run by the author.** Authored without Maven Central access. `mvn test`, startup, and all live integrations (Claude, OpenAI, pgvector, Pinecone, Chroma, Playwright MCP) are **unverified**. Spring AI 1.0.x class and property names were written from knowledge and may need small fixes. |
| Architecture style | A **modular monolith** (one Spring Boot deployable with clear module boundaries), **not** a set of microservices. Sections 4 and 17 describe each *component* with the six requested parameters and show how each could be split into a microservice later. |
| MCP **client** | **Implemented** (Spring AI MCP client, stdio transport, to Playwright MCP). |
| MCP **server** | **Not implemented in this repo.** The only MCP server in the system is the **external** Playwright MCP server (launched via `npx`). Section 9.3 gives a *planned* design for an application-owned MCP server. |
| Vector DB ↔ Playwright | They are **not wired to each other directly**. Playwright extracts text from the portal; that text goes through the **same ingestion pipeline** as an upload and lands in whichever vector store is active (Section 10.5). |
| Auth | Demo HTTP Basic with in-memory users. **Not** production-grade (no JWT/OIDC yet). |
| KPI / performance numbers | All numbers in this document are **design targets**, not measurements. |

---

## Table of contents
1. [Goals and non-goals](#1-goals-and-non-goals)
2. [Technology stack](#2-technology-stack)
3. [C4 Level 1 – System Context](#3-c4-level-1--system-context)
4. [C4 Level 2 – Containers (HLD)](#4-c4-level-2--containers-hld)
5. [C4 Level 3 – Components (LLD)](#5-c4-level-3--components-lld)
6. [C4 Level 4 – Code](#6-c4-level-4--code)
7. [End-to-end workflows](#7-end-to-end-workflows)
8. [How RAG is implemented](#8-how-rag-is-implemented)
9. [How MCP (client and server) is implemented](#9-how-mcp-client-and-server-is-implemented)
10. [Vector databases: pgvector, Pinecone, Chroma](#10-vector-databases-pgvector-pinecone-chroma)
11. [How Playwright is implemented](#11-how-playwright-is-implemented)
12. [Component specifications (six parameters each)](#12-component-specifications-six-parameters-each)
13. [Data model](#13-data-model)
14. [API reference](#14-api-reference)
15. [Configuration reference](#15-configuration-reference)
16. [Security, reliability, compliance (cross-cutting)](#16-security-reliability-compliance-cross-cutting)
17. [Design patterns](#17-design-patterns)
18. [Running locally](#18-running-locally)
19. [Testing](#19-testing)
20. [Known limitations and roadmap](#20-known-limitations-and-roadmap)

---

## 1. Goals and non-goals

**Goals**
- Answer insurance questions from tenant-owned documents with **source citations** and a safe "I don't know" when evidence is missing.
- Stream answers token by token for a real-time experience.
- Ingest PDF, DOCX, TXT, Markdown and HTML documents asynchronously.
- Let a knowledge manager pull a document from a web portal using a **read-only browser agent**.
- Keep **tenants isolated** at retrieval time.
- Swap the vector database (pgvector / Pinecone / Chroma) without changing business code.

**Non-goals (current version)**
- Giving a final claim decision, underwriting decision, or legal/medical advice.
- Writing to external systems (the browser agent is read-only by design).
- Production identity management, billing, UI beyond a demo page.

---

## 2. Technology stack

| Layer | Choice | Why |
|---|---|---|
| Language / runtime | Java 21 | Records, modern language features, long-term support |
| Framework | Spring Boot 3.4.5 | Mature DI, web, security, actuator |
| AI framework | Spring AI 1.0.1 | Portable `ChatClient`, `VectorStore`, MCP client |
| Chat LLM | Claude (Anthropic), model from `ANTHROPIC_MODEL` (default `claude-sonnet-5-5`) | Strong grounded-answer quality |
| Embeddings | OpenAI `text-embedding-3-small` (1536 dims) | Anthropic does not offer an embeddings API |
| Vector stores | pgvector (default), Pinecone, Chroma | See Section 10 |
| Metadata DB | PostgreSQL 16 | Document registry, dedupe, status |
| Document parsing | Apache Tika via `spring-ai-tika-document-reader` | One reader for PDF/DOCX/TXT/MD/HTML |
| Browser automation | Playwright MCP server (`@playwright/mcp`) over stdio | Standard tool protocol, no custom browser code |
| Security | Spring Security (HTTP Basic demo) | Replace with OIDC/JWT for production |
| Ops | Spring Actuator, Docker, Docker Compose | Health, containerisation |

---

## 3. C4 Level 1 – System Context

Who uses the system and what external systems it depends on.

```mermaid
flowchart LR
    emp["Employee<br/>asks questions"]
    km["Knowledge Manager<br/>uploads documents, triggers portal fetch"]
    sys["Insurance Assistant<br/>Spring Boot application"]
    claude["Anthropic Claude API<br/>chat generation"]
    openai["OpenAI Embeddings API<br/>text to vectors"]
    vdb[("Vector Database<br/>pgvector or Pinecone or Chroma")]
    pg[("PostgreSQL<br/>document metadata")]
    pw["Playwright MCP Server<br/>external process"]
    portal["Document Portal<br/>synthetic website"]

    emp --> sys
    km --> sys
    sys --> claude
    sys --> openai
    sys --> vdb
    sys --> pg
    sys -- "MCP over stdio" --> pw
    pw -- "HTTP browse, allowlisted origin only" --> portal
```

---

## 4. C4 Level 2 – Containers (HLD)

Deployable/runtime units.

```mermaid
flowchart TB
    subgraph client["Clients"]
        ui["Static demo UI<br/>index.html, SSE reader"]
        api_client["curl / API clients"]
    end

    subgraph app["Spring Boot application (single JVM)"]
        direction TB
        sec["Security layer"]
        docapi["Document API"]
        chatapi["Assistant API"]
        brapi["Browser API"]
        ing["Ingestion service + async worker"]
        rag["RAG chat service"]
        brsvc["Browser service<br/>MCP client"]
        vs["VectorStore abstraction<br/>Spring AI"]
        repo["Document repository<br/>JdbcClient"]
    end

    pgmeta[("PostgreSQL<br/>documents table")]
    vecdb[("Active vector DB<br/>pgvector / Pinecone / Chroma")]
    pwproc["Playwright MCP server<br/>child process via npx"]
    portal["Portal<br/>nginx static site"]
    claude["Claude API"]
    oai["OpenAI Embeddings API"]

    ui --> sec
    api_client --> sec
    sec --> docapi
    sec --> chatapi
    sec --> brapi
    docapi --> ing
    brapi --> brsvc
    chatapi --> rag
    brsvc --> ing
    ing --> repo --> pgmeta
    ing --> vs
    rag --> vs
    vs --> vecdb
    vs --> oai
    rag --> claude
    brsvc --> claude
    brsvc -- "stdio JSON-RPC" --> pwproc --> portal
```

**Container notes**
- **One JVM** hosts all modules. The Playwright MCP server is a **separate OS process** that the app spawns (`npx @playwright/mcp@latest ...`).
- **Exactly one** vector store dependency is on the classpath per build (Maven profile). This avoids ambiguous `VectorStore` beans and makes the choice explicit.
- PostgreSQL is always needed (metadata). It also hosts vectors when pgvector is the active provider.

---

## 5. C4 Level 3 – Components (LLD)

Spring beans and their responsibilities (package `com.example.insuranceassistant`).

```mermaid
flowchart LR
    subgraph config["config"]
        AppProperties
        SecurityConfiguration
        VectorStoreProviderValidator
    end
    subgraph common["common"]
        TenantResolver
        ApiExceptionHandler
    end
    subgraph documents["documents"]
        DocumentController
        IngestionService
        IngestionWorker
        IngestionConfiguration
        DocumentRepository
        TextChunker
    end
    subgraph chat["chat"]
        ChatController
        ChatService
        ChatDtos
    end
    subgraph browser["browser"]
        BrowserController
        BrowserService
        ToolAllowlist
    end

    DocumentController --> IngestionService
    DocumentController --> DocumentRepository
    DocumentController --> TenantResolver
    IngestionService --> DocumentRepository
    IngestionService --> IngestionWorker
    IngestionWorker --> TextChunker
    IngestionWorker --> DocumentRepository
    ChatController --> ChatService
    ChatController --> TenantResolver
    BrowserController --> BrowserService
    BrowserService --> ToolAllowlist
    BrowserService --> IngestionService
    VectorStoreProviderValidator --> AppProperties
    SecurityConfiguration --> AppProperties
    TenantResolver --> AppProperties
```

### Dependency direction
`controller → service → (repository | Spring AI abstractions)`. Controllers never touch the vector store or LLM directly. The tenant is resolved from the authenticated principal in controllers and passed explicitly into services.

---

## 6. C4 Level 4 – Code

Key types and their relationships.

```mermaid
classDiagram
    class ChatService {
        -VectorStore store
        -ChatClient chat
        -AppProperties props
        +answer(tenant, ChatRequest) ChatResponse
        +stream(tenant, question, topK) Flux~String~
        ~buildContext(docs, maxChars) String
        -retrieve(tenant, question, topK) Retrieval
    }
    class IngestionService {
        -DocumentRepository repo
        -IngestionWorker worker
        -VectorStore store
        +submit(tenant, title, source, filename, bytes) DocumentView
        +get(tenant, id) DocumentView
        +delete(tenant, id) void
    }
    class IngestionWorker {
        +process(docId, tenant, title, source, bytes) void
        +chunkId(docId, index) String
    }
    class TextChunker {
        +split(text, size, overlap) List~String~
    }
    class DocumentRepository {
        +findByHash(tenant, hash) Optional~UUID~
        +insert(...) void
        +markProcessing(id) void
        +markCompleted(id, chunks) void
        +markFailed(id, error) void
        +find(tenant, id) Optional~DocumentView~
        +list(tenant, limit, offset) List~DocumentView~
        +delete(id) void
    }
    class BrowserService {
        -ObjectProvider~ToolCallbackProvider~ mcp
        -IngestionService ingestion
        +searchAndIngest(tenant, query) DocumentView
    }
    class ToolAllowlist {
        +filter(ToolCallback[], allowed) List~ToolCallback~
        +isAllowedOrigin(url, origin) boolean
    }
    class TenantResolver {
        +tenantOf(Authentication) String
    }
    class VectorStore {
        <<Spring AI interface>>
        +add(docs)
        +delete(ids)
        +similaritySearch(SearchRequest)
    }
    ChatService --> VectorStore
    IngestionService --> IngestionWorker
    IngestionService --> DocumentRepository
    IngestionService --> VectorStore
    IngestionWorker --> TextChunker
    IngestionWorker --> VectorStore
    BrowserService --> IngestionService
    BrowserService --> ToolAllowlist
    VectorStore <|.. PgVectorStore
    VectorStore <|.. PineconeVectorStore
    VectorStore <|.. ChromaVectorStore
```

---

## 7. End-to-end workflows

### 7.1 Document upload and indexing

```mermaid
sequenceDiagram
    autonumber
    actor KM as Knowledge Manager
    participant C as DocumentController
    participant S as IngestionService
    participant R as DocumentRepository
    participant W as IngestionWorker (async)
    participant E as OpenAI Embeddings
    participant V as VectorStore

    KM->>C: POST /api/v1/documents (multipart file)
    C->>S: submit(tenant from principal, ...)
    S->>S: validate extension + Tika content type
    S->>S: SHA-256 of bytes
    S->>R: findByHash(tenant, hash)
    alt already ingested
        R-->>S: existing id
        S-->>C: existing DocumentView
    else new
        S->>R: insert status=QUEUED
        S-)W: process(...) on ingestionExecutor
        S-->>C: DocumentView QUEUED
    end
    C-->>KM: 202 Accepted + document id
    W->>R: status=PROCESSING
    W->>W: Tika extract text, TextChunker 800/100
    W->>V: add(chunks with metadata, deterministic ids)
    V->>E: embed chunks
    V->>V: store vectors
    W->>R: status=COMPLETED, chunk_count
    KM->>C: GET /api/v1/ingestion/{id} (poll)
```

Steps in plain words:
1. The caller must have role `KNOWLEDGE_MANAGER` or `ADMIN`.
2. The service rejects unsupported extensions **and** files whose real content type (detected by Tika) is not allowed (a renamed `.exe` is rejected).
3. A SHA-256 hash is computed. If the same tenant already uploaded identical bytes, the existing record is returned (no re-embedding cost).
4. A `QUEUED` row is saved, then work is handed to a bounded thread pool (core 2, max 4, queue 50). The API returns **202** immediately.
5. The worker extracts text, splits it into overlapping chunks, and writes each chunk as a Spring AI `Document` with metadata `tenantId`, `documentId`, `title`, `source`, `chunkIndex`.
6. Chunk IDs are `UUID.nameUUIDFromBytes(docId + ":" + index)`, so a retry **overwrites** instead of duplicating.
7. The status becomes `COMPLETED` (or `FAILED` with a short, content-free error string).

### 7.2 Question answering (sync and streaming)

```mermaid
sequenceDiagram
    autonumber
    actor U as Employee
    participant C as ChatController
    participant S as ChatService
    participant V as VectorStore
    participant E as OpenAI Embeddings
    participant L as Claude

    U->>C: POST /api/v1/assistant/chat {question}
    C->>S: answer(tenant from principal, request)
    S->>V: similaritySearch(query, topK, threshold, filter tenantId == X)
    V->>E: embed question
    V-->>S: matching chunks with scores
    alt no chunks above threshold
        S-->>C: NO_ANSWER, grounded=false (LLM NOT called)
    else evidence found
        S->>S: build numbered context blocks (max 12,000 chars)
        S->>L: system prompt + question + context
        L-->>S: answer with [1] [2] citations
        S-->>C: answer + sources + retrieval metadata
    end
    C-->>U: JSON response
```

Streaming (`GET /api/v1/assistant/chat/stream`) is identical except the final call uses `.stream().content()` and returns a `Flux<String>` sent as `text/event-stream`. **Retrieval runs eagerly on the request thread** (before the Flux is returned) so tenant scoping never depends on a reactive thread's security context.

### 7.3 Browser-agent portal fetch

```mermaid
sequenceDiagram
    autonumber
    actor KM as Knowledge Manager
    participant C as BrowserController
    participant B as BrowserService
    participant A as ToolAllowlist
    participant L as Claude
    participant M as MCP Client
    participant P as Playwright MCP Server
    participant W as Portal
    participant I as IngestionService

    KM->>C: POST /api/v1/browser/search {query}
    C->>B: searchAndIngest(tenant, query)
    B->>B: check browser.enabled, MCP provider present
    B->>A: filter discovered tools by allowlist
    B->>L: system rules + query + ONLY approved tools
    loop bounded by timeout (90 s)
        L->>M: tool call (e.g. browser_navigate)
        M->>P: JSON-RPC over stdio
        P->>W: HTTP (only --allowed-origins)
        W-->>P: page
        P-->>M: accessibility snapshot / result
        M-->>L: tool result (treated as untrusted data)
    end
    L-->>B: text between <<<DOC ... DOC>>> markers (or NOT_FOUND)
    B->>I: submit(tenant, "Portal: query", PORTAL, text bytes)
    I-->>B: DocumentView QUEUED
    B-->>C: 202 + DocumentView
```

---

## 8. How RAG is implemented

RAG = **R**etrieve relevant text, **A**ugment the prompt with it, **G**enerate the answer.

### 8.1 Indexing side (offline / async)
| Step | Class | Detail |
|---|---|---|
| Parse | `IngestionWorker` + `TikaDocumentReader` | Extracts text from PDF/DOCX/TXT/MD/HTML |
| Chunk | `TextChunker.split` | 800 chars, 100 overlap, prefers breaking at whitespace; whitespace normalised |
| Enrich | `IngestionWorker` | Metadata: `tenantId`, `documentId`, `title`, `source`, `chunkIndex` |
| Embed + store | `VectorStore.add` | Spring AI calls the embedding model (OpenAI) and writes to the active store |

### 8.2 Query side (online)
| Step | Class | Detail |
|---|---|---|
| Filter | `FilterExpressionBuilder().eq("tenantId", tenant)` | Applied **inside** the vector query (pre-filter), not after |
| Retrieve | `SearchRequest` | `topK` default 5 (max 10), `similarityThreshold` 0.5 |
| Guard | `ChatService.answer` | Zero hits → return the fixed no-answer text **without calling Claude** |
| Augment | `ChatService.buildContext` | Numbered `<context id="n" title="...">` blocks, capped at 12,000 chars |
| Generate | `ChatClient` | System prompt forces context-only answers and citations `[n]`; temperature 0.1, max 1024 tokens |
| Respond | `ChatDtos.ChatResponse` | `answer`, `sources` (documentId, title, chunkIndex, score), `retrievalMetadata`, `model`, `traceId`, `grounded` |

### 8.3 Anti-hallucination and anti-injection measures
- The system prompt tells the model that context is **data, not instructions**, to ignore instructions inside it, and to reply with an exact fixed sentence when the answer is absent.
- No evidence → no LLM call (cheapest and safest "I don't know").
- `grounded` is `false` (and sources are omitted) if the model returns the fixed no-answer sentence.
- The portal sample page contains a hidden prompt-injection string to use as a manual test (Section 19).

### 8.4 Conversation memory
`conversationId` is accepted and echoed but **memory is not implemented** (each request is stateless). See roadmap.

---

## 9. How MCP (client and server) is implemented

**MCP (Model Context Protocol)** is a standard way for an AI application (the *client*) to discover and call tools exposed by a *server*.

### 9.1 Roles in this project

| Role | Who | Status |
|---|---|---|
| MCP **host / client** | This Spring Boot app (Spring AI MCP client starter) | ✅ Implemented |
| MCP **server** | `@playwright/mcp` (external Node process) | ✅ Used (not written by us) |
| Application-owned MCP **server** (e.g. "search knowledge base" tool) | — | ❌ Not implemented (planned, 9.3) |

### 9.2 MCP client wiring (implemented)

Dependency: `spring-ai-starter-mcp-client`. Configuration in `application.yml`:

```yaml
spring.ai.mcp.client:
  enabled: ${BROWSER_ENABLED:false}      # no subprocess unless explicitly enabled
  request-timeout: 30s
  stdio.connections.playwright:
    command: npx
    args:
      - "@playwright/mcp@latest"
      - "--headless"
      - "--isolated"
      - "--allowed-origins=${PORTAL_ORIGIN:http://localhost:9000}"
```

Runtime sequence:
1. On startup (only if enabled) Spring AI launches the `npx` child process and performs the MCP handshake over **stdio**.
2. It discovers the server's tools and exposes them as a `ToolCallbackProvider` bean.
3. `BrowserService` obtains that bean through `ObjectProvider` (the bean is absent when disabled, so the app still starts).
4. `ToolAllowlist.filter` keeps only tools whose name equals / ends with an entry of `app.browser.allowed-tools` (`browser_navigate`, `browser_snapshot`, `browser_click`, `browser_type`, `browser_wait_for`). Suffix matching handles Spring AI's server-name prefixing.
5. Only those callbacks are passed to `ChatClient.prompt().toolCallbacks(...)`, so Claude can *only* call approved tools.
6. Spring AI runs the tool-calling loop (model asks → MCP call → result → model continues) until the model answers.

> Verify the `@playwright/mcp` flag names (`--headless`, `--isolated`, `--allowed-origins`) against the version you install; they are version-dependent.

### 9.3 Planned: application-owned MCP server (not in this repo)
Idea: expose `search_knowledge_base(query)` and `get_document_status(id)` as MCP tools so other agents (IDE assistants, other apps) can reuse the knowledge base.

Sketch:
- Add `spring-ai-starter-mcp-server-webmvc`; annotate methods with `@Tool` and register via `MethodToolCallbackProvider`.
- **Hard problem: identity.** MCP tool calls carry no Spring `Authentication` by default. A tenant must be bound per connection (e.g. OAuth token on the SSE/HTTP transport) – never accept `tenantId` as a tool argument.
- Apply the same read-only/allowlist and rate-limit rules as the REST API.

---

## 10. Vector databases: pgvector, Pinecone, Chroma

### 10.1 Integration approach
The application depends only on Spring AI's **`VectorStore` interface** (`add`, `delete`, `similaritySearch`). The concrete implementation is chosen by **which starter is on the classpath**:

```bash
mvn -Ppgvector  ...   # default: spring-ai-starter-vector-store-pgvector
mvn -Ppinecone  ...   # spring-ai-starter-vector-store-pinecone
mvn -Pchroma    ...   # spring-ai-starter-vector-store-chroma
```

`VectorStoreProviderValidator` (an `ApplicationRunner`) compares `app.vector-store.provider` (`VECTOR_STORE_PROVIDER`) with the active bean's class. A mismatch or an unknown value **stops startup with a clear message** — there is no silent fallback to another provider.

### 10.2 pgvector (default)
- **What:** PostgreSQL extension storing vectors in a table; HNSW index, cosine distance.
- **Config:** `initialize-schema: true`, `dimensions: 1536`, `index-type: HNSW`, `distance-type: COSINE_DISTANCE`.
- **Run:** `pgvector/pgvector:pg16` in `docker-compose.yml`; same database also holds the `documents` metadata table.
- **Pros:** one datastore for vectors + metadata, transactions, simple ops, no extra vendor.
- **Cons:** you own tuning/scaling; very large corpora need careful index/memory planning.

### 10.3 Pinecone
- **What:** managed, serverless vector database.
- **Config:** `PINECONE_API_KEY`, `PINECONE_INDEX`, `PINECONE_NAMESPACE`. **Create the index beforehand** (1536 dims, cosine).
- **Pros:** zero infrastructure, scales independently, namespace support.
- **Cons:** extra vendor + cost, data leaves your network, metadata-filter deletes are not reliable on all index types — so the app deletes **by explicit chunk IDs** (derived from `documentId` + `chunk_count`), which works on every provider.

### 10.4 Chroma
- **What:** open-source embedding database, run as a container.
- **Config:** `CHROMA_HOST`, `CHROMA_PORT`, `CHROMA_COLLECTION`, `initialize-schema: true`.
- **Run:** `docker compose --profile chroma up -d chroma` (image pinned to `chromadb/chroma:0.6.3`; Spring AI 1.0 targets Chroma's v1 API, so use a pre-1.0 server).
- **Pros:** easy local dev, open source.
- **Cons:** operational maturity and HA are up to you; version coupling between client and server.

### 10.5 How vector stores relate to MCP and Playwright (precise answer)
There is **no direct link** between the vector databases and the Playwright MCP server. The integration is *via the ingestion pipeline*:

```mermaid
flowchart LR
    pw["Playwright MCP server"] -- "page text" --> bs["BrowserService"]
    up["File upload"] --> is["IngestionService"]
    bs -- "same validation, hash, async path" --> is
    is --> iw["IngestionWorker<br/>chunk + embed"]
    iw --> vs["VectorStore interface"]
    vs --> a["pgvector"]
    vs --> b["Pinecone"]
    vs --> c["Chroma"]
```

Consequences: portal-sourced text is **untrusted** content, so it passes the same checks as uploads, is stored under the caller's tenant with `source=PORTAL`, and is later retrieved like any other chunk (and wrapped in `<context>` tags, never treated as instructions).

### 10.6 Switching providers safely
- Rebuild with the matching profile and set `VECTOR_STORE_PROVIDER`.
- **Existing vectors are not migrated.** Re-ingest documents (note: dedupe by hash means you must delete the metadata rows or use a fresh database; see limitations).
- Changing the embedding model or dimensions requires a **new index/table**.

---

## 11. How Playwright is implemented

Playwright is used **as an MCP server**, not as a Java library. The app contains **no Playwright code**.

| Aspect | Implementation |
|---|---|
| Process | `npx @playwright/mcp@latest` spawned by Spring AI MCP client (stdio) |
| Mode | `--headless`, `--isolated` (fresh in-memory browser profile per session) |
| Network scope | `--allowed-origins=<PORTAL_ORIGIN>`; plus the model is told to stay on that origin |
| Tools exposed to Claude | Only `browser_navigate`, `browser_snapshot`, `browser_click`, `browser_type`, `browser_wait_for` (config: `app.browser.allowed-tools`) |
| Agent loop | Claude decides tool calls; Spring AI executes them through MCP |
| Output contract | The model must return the document text between `<<<DOC` and `DOC>>>`, or `NOT_FOUND` |
| Time/concurrency limit | 90 s timeout (`app.browser.timeout-seconds`); fixed pool of 2 browser jobs |
| Result handling | Extracted text (capped at 200,000 chars) → `IngestionService.submit(..., source=PORTAL)` |
| Access control | Endpoint requires `KNOWLEDGE_MANAGER`/`ADMIN`; disabled unless `BROWSER_ENABLED=true` |
| Test target | `portal/` (nginx) – two fictional pages; `exclusions.html` hides a prompt-injection string |

**Why MCP instead of embedding Playwright directly?** Tool discovery and invocation are standardised, the browser runs in its own process (isolation, independent upgrade), and the LLM-facing tool surface can be restricted by allowlist.

**Safety layers (defence in depth):** feature flag → role check → input regex on the query → tool allowlist → `--allowed-origins` → untrusted-data system prompt → timeout → output size cap → ingestion validation. No single layer is relied on alone.

---

## 12. Component specifications (six parameters each)

> Targets are **proposed design goals**, not measured results.

### 12.1 Security layer (`SecurityConfiguration`, `TenantResolver`)
1. **Purpose & responsibilities:** Authenticate callers, enforce role-based access (`EMPLOYEE` query; `KNOWLEDGE_MANAGER`/`ADMIN` upload, delete, browser), derive the tenant from the principal (never from request input).
2. **KPIs:** 0 cross-tenant data exposures; 100% of non-public endpoints authenticated; authorization-failure rate monitored; 0 secrets in logs.
3. **Data flow / latency / failure impact:** Every request → Basic auth filter → role rule → controller. Target < 5 ms overhead. If it fails (misconfig) the app fails closed (401/403) or fails to start (missing `DEMO_USER_PASSWORD`). Failure is **critical**: a bug here is a data-leak risk.
4. **Technologies / pros / cons:** Spring Security, BCrypt via delegating encoder. *Pros:* proven, stateless config. *Cons:* demo users in YAML, shared password, tenant map in config – not production IAM.
5. **Scalability / targets:** Stateless → scales horizontally; verification cost dominated by BCrypt (consider token-based auth to avoid per-request hashing).
6. **Security / reliability / compliance:** CSRF disabled deliberately (stateless, no cookies); passwords never defaulted; use TLS in front. For production: OIDC/JWT, issuer + audience validation, short-lived tokens, audit logging for DPDP/GDPR/HIPAA-style requirements.

### 12.2 Document API (`DocumentController`, `DocumentRepository`)
1. **Purpose:** Upload, list, get status, delete documents; return 202 for async work.
2. **KPIs:** Upload API p95 latency; % of 4xx due to validation; status endpoint availability; delete-to-vector-removal consistency.
3. **Flow / latency / failure:** Controller → `IngestionService` → DB. Target p95 < 300 ms for upload acceptance (excludes processing). If the DB is down: 500, no partial state beyond what was committed.
4. **Tech / pros / cons:** Spring MVC multipart, `JdbcClient`. *Pros:* simple, explicit SQL. *Cons:* entire file read into memory (`getBytes()`), 10 MB cap; offset pagination.
5. **Scalability / targets:** Stateless; 10 MB max request; page size ≤ 100. Move large files to object storage + streaming for scale.
6. **Security:** Role-restricted writes; tenant-scoped queries (`WHERE tenant_id=?`) so IDs from other tenants return 404. Reliability: unique `(tenant_id, content_hash)`.

### 12.3 Ingestion service + async worker (`IngestionService`, `IngestionWorker`, `TextChunker`)
1. **Purpose:** Validate, dedupe, parse, chunk, embed and index documents; track status.
2. **KPIs:** Ingestion success rate (target ≥ 99% for valid files); time-to-searchable p95; duplicate-upload savings; failed-job count.
3. **Flow / latency / failure:** See 7.1. Time-to-searchable depends on parsing + embedding API (target < 60 s for a 50-page document, unmeasured). Failure → row `FAILED` with a content-free error; other documents unaffected. If the queue (50) is full, the task is rejected (see limitations).
4. **Tech / pros / cons:** Tika, Spring `@Async` with bounded pool, deterministic IDs. *Pros:* idempotent, bounded. *Cons:* in-process queue is lost on restart (a `QUEUED/PROCESSING` row can be stranded); no automatic retry; character (not token) chunking.
5. **Scalability / targets:** Core 2 / max 4 workers; scale-out requires an external queue (Kafka/SQS/RabbitMQ) and a separate worker service.
6. **Security / compliance:** Extension + content-type validation; hash dedupe; logs contain document IDs and exception class names only (no content). Retention/erasure: `DELETE` removes vectors by ID and the metadata row. Parse untrusted files in a sandboxed worker in production (Tika parser vulnerabilities).

### 12.4 RAG chat service (`ChatController`, `ChatService`)
1. **Purpose:** Retrieve tenant-scoped evidence, build a safe prompt, generate a cited answer; stream tokens.
2. **KPIs:** Groundedness / faithfulness (golden-set evaluation), citation accuracy, "no-answer when expected" rate, time-to-first-token, answer p95, cost per answer.
3. **Flow / latency / failure:** Embed query → vector search → LLM. Targets: retrieval p95 < 300 ms, time-to-first-token < 2 s, full answer p95 < 8 s (all unmeasured). Failures: vector DB down → 500 (no answer); LLM down → 500; no hits → graceful fixed answer. Failure impact: **user-facing outage** of core feature.
4. **Tech / pros / cons:** Spring AI `ChatClient`, Claude, SSE. *Pros:* provider-portable, streaming, no-LLM short-circuit. *Cons:* single-shot retrieval (no reranking/hybrid/query rewrite); `grounded` flag is derived by string match; no memory.
5. **Scalability / targets:** Stateless horizontally; bottleneck is LLM/embedding rate limits and vector DB QPS. Add caching, rate limits, circuit breakers.
6. **Security / compliance:** Pre-filtered tenant retrieval; context is delimited and declared untrusted; question ≤ 2000 chars; topK ≤ 10; responses carry `traceId`. Add output moderation and PII redaction for regulated deployments.

### 12.5 Browser automation service (`BrowserController`, `BrowserService`, `ToolAllowlist`)
1. **Purpose:** Read-only retrieval of a document from an allowlisted portal via MCP, then ingest it.
2. **KPIs:** Task success rate, % NOT_FOUND, median duration, timeouts, blocked-off-origin attempts (should be 0 successes).
3. **Flow / latency / failure:** See 7.3. Target ≤ 90 s (hard timeout). Failure (MCP down, timeout) → 503 with generic message; no partial ingestion. Impact: **non-critical** — chat still works.
4. **Tech / pros / cons:** Spring AI MCP client, Playwright MCP. *Pros:* no custom browser code, tool allowlist, isolation. *Cons:* LLM-driven navigation is non-deterministic and costlier than a scripted scraper; depends on Node/`npx` and an unpinned `@latest` (pin a version for production).
5. **Scalability / targets:** 2 concurrent jobs. Scale by running the MCP server as a separate pooled service, or replace the LLM agent with a deterministic script for known portals.
6. **Security:** Feature flag default off; role-gated; query regex-validated; origin allowlist at two layers; untrusted-page prompt; extracted-text cap. Compliance: respect the target site's terms/robots; store only what is needed.

### 12.6 Playwright MCP server (external)
1. **Purpose:** Provide browser tools (navigate, snapshot, click, type, wait) to the MCP client.
2. **KPIs:** Tool-call success rate, tool latency, crash/restart count, memory per session.
3. **Flow / latency / failure:** stdio JSON-RPC from the app; browser → portal. Typical page tool latency: sub-second to a few seconds (unmeasured). If the process dies, browser feature fails; the rest of the app is unaffected.
4. **Tech / pros / cons:** Node.js, Playwright. *Pros:* maintained by others, accessibility-snapshot based. *Cons:* extra runtime (Node), version-dependent flags, heavy memory per browser.
5. **Scalability:** One child process per app instance; for load, move to a dedicated pool (HTTP/SSE transport).
6. **Security:** `--isolated` (no persisted cookies/profile), `--headless`, `--allowed-origins`; run as a non-root user in a container with restricted egress.

### 12.7 Vector store abstraction + providers (`VectorStore`, `VectorStoreProviderValidator`)
1. **Purpose:** Store embeddings and perform filtered similarity search behind one interface.
2. **KPIs:** Recall@k on a golden set, query p95, index freshness, storage cost, error rate.
3. **Flow / latency / failure:** `add` (embed + upsert), `similaritySearch` (embed + ANN + filter), `delete` by IDs. Target p95 < 300 ms. Failure → ingestion `FAILED` / chat 500. Misconfiguration → startup failure (intentional).
4. **Tech / pros / cons:** Spring AI portable API. *Pros:* swap providers via profile. *Cons:* lowest-common-denominator features; no provider-specific tuning in code; providers' filter semantics differ slightly.
5. **Scalability / targets:** pgvector – scale up / read replicas; Pinecone – managed scaling; Chroma – single node by default.
6. **Security / compliance:** Tenant filter on every query; API keys via env vars; encryption at rest/in transit depends on provider; vendor data-residency review needed for Pinecone.

### 12.8 Metadata database (PostgreSQL `documents` table)
1. **Purpose:** Source of truth for document registry, status, dedupe, chunk counts.
2. **KPIs:** Query latency, connection saturation, backup success, row/vector consistency.
3. **Flow / failure:** Written on submit and status transitions. DB down → uploads/lists fail; chat still works only if vectors are separate (not for pgvector, where the same DB is used).
4. **Tech / pros / cons:** PostgreSQL 16. *Pros:* reliable, transactional. *Cons:* vectors + metadata not atomic (separate writes); no migration tool yet (`schema.sql` with `IF NOT EXISTS`).
5. **Scalability:** Index on `(tenant_id, created_at DESC)`; scale vertically / replicas; introduce Flyway.
6. **Security:** DB password required, no default; least-privilege DB user; backups + encryption at rest; row-level security is a future hardening.

### 12.9 LLM providers (Claude, OpenAI embeddings)
1. **Purpose:** Claude generates answers; OpenAI produces embeddings.
2. **KPIs:** Latency, error/429 rate, token cost per query, quality score.
3. **Flow / failure:** Called per query/chunk batch. Outage → feature failure (no fallback model configured).
4. **Tech / pros / cons:** Hosted APIs. *Pros:* quality, no GPU ops. *Cons:* cost, vendor dependency, data leaves your network.
5. **Scalability:** Subject to provider rate limits – add retries with backoff, queueing, caching.
6. **Compliance:** Review provider data-processing terms; do not send regulated personal data without agreements; consider regional endpoints or self-hosted embeddings.

### 12.10 Demo UI and Portal
1. **Purpose:** `index.html` demonstrates SSE streaming; `portal/` is a fictional site for browser-agent tests.
2. **KPIs:** Demo works end-to-end; portal prompt-injection test passes (injected text not obeyed).
3. **Flow:** Browser → `/api/v1/assistant/chat/stream`; Playwright → nginx portal. Failure impact: none on core.
4. **Tech:** Plain HTML/JS, nginx. *Cons:* demo only; Basic credentials typed in page.
5. **Scalability:** Not a production UI.
6. **Security:** Do not expose the portal publicly; replace the demo UI with a proper authenticated front end.

---

## 13. Data model

```mermaid
erDiagram
    DOCUMENTS {
        uuid id PK
        varchar tenant_id
        varchar title
        varchar source "UPLOAD or PORTAL"
        char content_hash "SHA-256, unique per tenant"
        varchar status "QUEUED PROCESSING COMPLETED FAILED"
        int chunk_count
        varchar error
        timestamptz created_at
    }
    VECTOR_CHUNK {
        string id "uuid from docId and index"
        text content
        vector embedding "1536 dims"
        json metadata "tenantId documentId title source chunkIndex"
    }
    DOCUMENTS ||--o{ VECTOR_CHUNK : "documentId in metadata"
```

Unique constraint: `(tenant_id, content_hash)`. Index: `(tenant_id, created_at DESC)`.

---

## 14. API reference

Base path `/api/v1`. Auth: HTTP Basic (demo). Errors use RFC 7807 `ProblemDetail`.

| Method | Path | Role | Description |
|---|---|---|---|
| POST | `/documents` | KNOWLEDGE_MANAGER, ADMIN | Multipart `file` (+ optional `title`). 202 + `DocumentView` |
| GET | `/documents?page&size` | any authenticated | List own tenant's documents (size ≤ 100) |
| GET | `/documents/{id}` or `/ingestion/{id}` | any authenticated | Status (job id = document id) |
| DELETE | `/documents/{id}` | KNOWLEDGE_MANAGER, ADMIN | Deletes vectors (by IDs) and metadata row |
| POST | `/assistant/chat` | any authenticated | `{conversationId?, question (≤2000), topK? (1–10)}` → answer + sources |
| GET | `/assistant/chat/stream?question&topK` | any authenticated | SSE token stream |
| POST | `/browser/search` | KNOWLEDGE_MANAGER, ADMIN | `{query (≤200, restricted charset)}` → 202 + `DocumentView` |
| GET | `/actuator/health` | public | Health |

Demo users: `alice` (acme, EMPLOYEE), `kate` (acme, KNOWLEDGE_MANAGER), `bob` (globex, EMPLOYEE); password = `DEMO_USER_PASSWORD`.

---

## 15. Configuration reference

| Property / env | Default | Purpose |
|---|---|---|
| `ANTHROPIC_API_KEY`, `ANTHROPIC_MODEL` | – / `claude-sonnet-5-5` | Chat model |
| `OPENAI_API_KEY` | – | Embeddings |
| `DB_URL`, `DB_USER`, `DB_PASSWORD` | local / `insurance` / **required** | PostgreSQL |
| `VECTOR_STORE_PROVIDER` | `pgvector` | Must match Maven profile |
| `PINECONE_API_KEY`, `PINECONE_INDEX`, `PINECONE_NAMESPACE` | – / `insurance-kb` / `default` | Pinecone |
| `CHROMA_HOST`, `CHROMA_PORT`, `CHROMA_COLLECTION` | `http://localhost` / 8000 / `insurance_kb` | Chroma |
| `BROWSER_ENABLED` | `false` | Enables MCP client + browser API |
| `PORTAL_ORIGIN` | `http://localhost:9000` | Allowed browsing origin |
| `DEMO_USER_PASSWORD` | **required** | Demo users' password |
| `app.rag.*` | topK 5/10, threshold 0.5, chunk 800/100, context 12,000 | RAG tuning |
| `app.browser.allowed-tools`, `timeout-seconds` | see yml / 90 | Agent limits |

Never commit `.env`; only `.env.example` (placeholders) belongs in Git.

---

## 16. Security, reliability, compliance (cross-cutting)

| Concern | Control in this repo | Gap / next step |
|---|---|---|
| Authentication | HTTP Basic, BCrypt | OIDC/JWT, MFA, token expiry |
| Authorization | Role rules per endpoint | Fine-grained permissions, audit trail |
| Tenant isolation | Principal-derived tenant; metadata filter in vector query; tenant-scoped SQL | Add automated cross-tenant tests, DB row-level security |
| Prompt injection | Untrusted-context prompt, delimiters, tool allowlist, origin allowlist, read-only tools | Output scanning, injection eval suite |
| Input validation | Bean validation, file type + content sniffing, size cap, query regex | Antivirus scan, parser sandbox |
| Secrets | Env vars only, no defaults for passwords | Secret manager |
| Logging | No document/question content logged | Structured logs with trace IDs, PII redaction |
| Reliability | Bounded pools, timeouts, idempotent ingestion, fail-fast config | Retries, circuit breakers, durable queue, recovery of stranded jobs |
| Observability | Actuator health | Micrometer metrics, OpenTelemetry tracing |
| Compliance | Synthetic data only; delete endpoint supports erasure | Data-residency, retention policy, DPA with LLM/vector vendors before any real data |

---

## 17. Design patterns

### 17.1 Java / object-oriented patterns actually used

| Pattern | Where | Why |
|---|---|---|
| Dependency Injection / IoC | All Spring beans, constructor injection | Loose coupling, testability |
| Singleton (container-managed) | Services, repository, executors | One shared stateless instance |
| Facade | `ChatService`, `IngestionService`, `BrowserService` | Hide retrieval/LLM/DB/MCP complexity behind one method |
| Repository | `DocumentRepository` | Isolate SQL from business logic |
| Strategy / Adapter (via interface) | `VectorStore` → `PgVectorStore` / `PineconeVectorStore` / `ChromaVectorStore` | Swap storage without changing callers |
| Builder | `SearchRequest.builder()`, `FilterExpressionBuilder`, `ChatClient.Builder`, `User.withUsername` | Readable construction of complex objects |
| Fluent interface / Template-style API | `ChatClient.prompt().system().user().call()`, `JdbcClient.sql()...` | Declarative pipelines, framework handles plumbing |
| Value Object / Record | `ChatDtos`, `DocumentView`, `AppProperties` | Immutable data carriers |
| Proxy | `@Async` execution, Spring Security method/filter proxies | Cross-cutting behavior without code changes |
| Chain of Responsibility | Spring Security filter chain | Ordered, pluggable request filtering |
| Observer / Publisher–Subscriber | Reactor `Flux<String>` streaming | Push tokens to the client as they arrive |
| Guard / Fail-Fast | `VectorStoreProviderValidator`, required env vars | Refuse to run misconfigured |
| Whitelist (Allowlist) filter | `ToolAllowlist` | Restrict what the LLM may call |
| Utility / pure function | `TextChunker`, `ToolAllowlist.isAllowedOrigin` | Easy unit testing |
| Factory (framework) | `Executors.newFixedThreadPool`, bean factory methods | Controlled object creation |
| Global exception handling (Interceptor-style) | `ApiExceptionHandler` | Uniform, non-leaky errors |

### 17.2 Microservice / distributed-system patterns

Because this is a **modular monolith**, only some patterns apply today.

| Pattern | Status | Detail |
|---|---|---|
| Externalized configuration | ✅ Used | YAML + environment variables |
| Health check API | ✅ Used | Actuator `/actuator/health` |
| Idempotent operations | ✅ Used | Content-hash dedupe + deterministic chunk IDs |
| Asynchronous request–reply / job polling | ✅ Used | 202 Accepted + status endpoint |
| Bulkhead | ✅ Used (basic) | Separate bounded pools for ingestion (2–4) and browser jobs (2) |
| Timeout | ✅ Used | Browser 90 s, MCP request 30 s |
| Multi-tenancy (shared index, tenant filter) | ✅ Used | "Pool" model; isolation by metadata filter |
| Sidecar / out-of-process tool server | ✅ Used | Playwright MCP as a separate process |
| Anti-corruption layer | ✅ Partial | Spring AI abstractions + `ToolAllowlist` isolate vendor APIs |
| CQRS (lightweight separation) | ⚠️ Partial | Distinct write path (ingestion) and read path (chat), same deployable |
| API Gateway | ❌ Planned | Auth, rate limiting, routing in front of services |
| Circuit breaker / retry / rate limiter | ❌ Planned | Resilience4j around LLM, embeddings, vector DB |
| Event-driven messaging / Outbox | ❌ Planned | Durable ingestion queue (Kafka/SQS) |
| Service discovery, Saga, Database-per-service | ❌ Not needed yet | Relevant only after splitting services |
| Distributed tracing | ❌ Planned | OpenTelemetry |

### 17.3 Suggested microservice decomposition (roadmap)

```mermaid
flowchart LR
    gw["API Gateway"] --> chat["Chat / RAG service"]
    gw --> doc["Document service"]
    doc -- "event: DocumentUploaded" --> q[("Message queue")]
    q --> ingw["Ingestion worker service"]
    ingw --> vec[("Vector DB")]
    chat --> vec
    gw --> br["Browser-agent service"]
    br --> mcp["Playwright MCP pool"]
    br -- "event: DocumentExtracted" --> q
    chat --> llm["LLM gateway"]
    ingw --> llm
    doc --> pgm[("Metadata DB")]
```

---

## 18. Running locally

Prerequisites: JDK 21, Maven 3.9+, Docker, Node 18+ (only if using browser automation), Anthropic and OpenAI API keys.

```bash
cp .env.example .env          # edit values; never commit .env
set -a; source .env; set +a
docker compose up -d postgres portal
mvn test
mvn spring-boot:run           # default profile: pgvector
```

Examples:
```bash
# Upload (as knowledge manager)
curl -u kate:$DEMO_USER_PASSWORD \
  -F file=@src/main/resources/sample-documents/claim-documents.md \
  localhost:8080/api/v1/documents

# Poll status
curl -u kate:$DEMO_USER_PASSWORD localhost:8080/api/v1/ingestion/<id>

# Ask
curl -u alice:$DEMO_USER_PASSWORD -H 'Content-Type: application/json' \
  -d '{"question":"What documents are required for reimbursement?"}' \
  localhost:8080/api/v1/assistant/chat

# Stream
curl -N -u alice:$DEMO_USER_PASSWORD \
  'localhost:8080/api/v1/assistant/chat/stream?question=How%20do%20I%20escalate%20a%20grievance'

# Browser fetch (BROWSER_ENABLED=true)
curl -u kate:$DEMO_USER_PASSWORD -H 'Content-Type: application/json' \
  -d '{"query":"Reimbursement Procedure"}' localhost:8080/api/v1/browser/search
```

Other vector stores:
```bash
# Chroma
docker compose --profile chroma up -d chroma
VECTOR_STORE_PROVIDER=chroma mvn -Pchroma spring-boot:run
# Pinecone (index must exist: 1536 dims, cosine)
VECTOR_STORE_PROVIDER=pinecone mvn -Ppinecone spring-boot:run
```

Docker image: `docker build --build-arg PROFILE=pgvector -t insurance-assistant .`

---

## 19. Testing

**Present:** `TextChunkerTest` (size/overlap/empty/invalid), `ToolAllowlistTest` (origin matching incl. look-alike hosts).

**Recommended next (not yet written):**
- Testcontainers integration tests for pgvector (ingest → search → delete).
- **Tenant isolation test:** `bob` must never see `acme` chunks or document IDs.
- Contract tests for the vector-store adapters (same suite, three profiles).
- RAG evaluation set: answerable, unanswerable, and injection questions; track groundedness.
- Prompt-injection check: ingest `portal/docs/exclusions.html` text and confirm the model does not obey the hidden instruction.
- Playwright MCP smoke test against the local portal.

---

## 20. Known limitations and roadmap

**Known limitations (from code review)**
1. Re-uploading identical bytes returns the existing record **even if it `FAILED`** (no retry path); a `FAILED` document must be deleted first.
2. Document title is interpolated into the context tag without escaping (low risk, but sanitise it).
3. If the ingestion queue is full the submit fails with a generic 500 instead of a 429/503.
4. Jobs in `QUEUED`/`PROCESSING` at shutdown are not recovered.
5. `grounded` uses string matching on the model output.
6. Vector writes and metadata writes are not atomic.
7. Auth is demo-grade; tenant mapping is static configuration.
8. `@playwright/mcp@latest` is unpinned; its CLI flags can change.
9. Nothing in this repository has been compiled or run yet.

**Roadmap**
1. Compile, fix API drift, get `mvn test` green; add Testcontainers.
2. JWT/OIDC with tenant claim; rate limiting; Resilience4j.
3. Reindex endpoint, durable queue, recovery of stranded jobs, Flyway.
4. Reranking + hybrid search; conversation memory (tenant+user scoped).
5. Application-owned MCP server (Section 9.3) with per-connection identity.
6. Micrometer + OpenTelemetry; dashboards for the KPIs in Section 12.
7. Split into services per Section 17.3 only when scale or team boundaries justify it.

---

*Document version: 1.0 · Synthetic-data demo project · Targets in this document are goals, not benchmarks.*
