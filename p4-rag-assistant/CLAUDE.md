# P4: LMS knowledge assistant

Read by Claude Code at the start of every session. Shared by the whole team, so nothing personal goes here.

## What we're building
A Python service that answers questions using only approved course documents, cites its sources, and says so when the
documents don't cover the question. It is separate from P3 (the Java LMS) and has its own database. P3 provides the login,
the gateway and the React site that shows the chat.

Two paths:
- **Adding a document:** upload → check → store the file → extract text → cut into chunks → turn chunks into vectors → make it live
- **Asking a question:** check the login → work out what this person may see → search only that → LLM answers from the results → check citations → reply

## Where things are
| File | Use |
|---|---|
| `docs/PLAN.md` | Who does what, the order, decisions still open |
| `docs/TASKS.md` | One card per task, each sized for one prompt |
| `docs/DATABASE.md` | Tables, migration, tested search query |
| `docs/design-guide.md` | The full requirements (`.docx` is the original) |

Where they disagree: `docs/PLAN.md` decisions, then `docs/DATABASE.md`, then the design guide.

## How to work on a task
1. Do only the task asked for. Read its card, and check that the tasks it needs are done.
2. Say in a few lines what you will build, then build it with tests.
3. Run `ruff check .`, `mypy app` and `pytest`. Show the real result.
4. Stop. Don't start the next task.
- Never commit, push or merge unless asked. Never commit to `main`.
- Never put real passwords, keys or tokens in the code, tests, logs or git. `.env` stays local.
- Never edit a migration that has been shared. Add a new one.
- Stick to the design guide. Don't add features, tools or packages that neither the guide nor the task card asks for; suggest them instead.
- If a task needs a change to the shared types below, stop and say so: other people build against them.

## Stack
Python 3.12, FastAPI, Pydantic settings, SQLAlchemy 2, psycopg 3, Alembic, PostgreSQL 16 + pgvector, LangChain,
PyJWT, httpx, pytest, Ruff, mypy. Docker for local running.

Use plain `def` route handlers and synchronous database and HTTP calls. FastAPI runs them in threads, and it's one less thing to get wrong.

## Folders
```
app/main.py                     app factory
app/api/v1/                     health.py ask.py documents.py   (routes only, no logic)
app/core/                       config.py security.py errors.py logging.py telemetry.py db.py
app/schemas/                    ask.py documents.py             (API request/response shapes)
app/contracts.py                shared types below
app/models.py                   SQLAlchemy tables
app/services/                   file_checks.py storage.py extraction.py chunking.py embeddings.py ingestion.py
                                access.py retrieval.py llm.py prompts.py citations.py rag.py conversations.py
app/repositories/               documents.py vector_store.py
app/integrations/p3_client.py
app/workers/ingestion_worker.py
migrations/   tests/{unit,integration,security,evaluation}/   deploy/helm/   infra/terraform/   docs/
```

## Shared types (`app/contracts.py`, created in PLAT-1)
These are the plugs and sockets between our parts. Agreeing on them lets five people work at once using fakes.
```python
@dataclass(frozen=True)
class Principal:            # who is calling, from the checked token
    user_id: UUID
    roles: frozenset[str]   # ADMIN, TRAINER, LEARNER
    token: str = field(repr=False)   # passed on to P3; never logged

@dataclass(frozen=True)
class AccessScope:          # what they may see
    tenant_id: str
    is_admin: bool
    is_trainer: bool
    course_ids: frozenset[int]          # every course they take or teach
    taught_course_ids: frozenset[int]   # only the ones they teach, for trainer-only documents

@dataclass(frozen=True)
class TextBlock:            # extraction -> chunking
    text: str
    page: int | None
    section: str | None

@dataclass(frozen=True)
class Chunk:                # chunking -> storage
    id: str
    ordinal: int
    page: int | None
    section: str | None
    content: str
    content_hash: str       # SHA-256 hex
    token_count: int

@dataclass(frozen=True)
class RetrievedChunk:       # search -> answer
    chunk_id: str
    content: str
    source_name: str
    page: int | None
    section: str | None
    distance: float         # smaller = closer match
```

| Function | Owner's tasks |
|---|---|
| `extraction.extract(data: bytes, mime_type: str) -> list[TextBlock]` | ING |
| `chunking.chunk(blocks, *, source_name, document_id, version_no, size, overlap) -> list[Chunk]` | QUAL |
| `Embedder` protocol: `model`, `model_version`, `embed_documents(texts)`, `embed_query(text)` | QUAL |
| `vector_store.save_chunks(session, version_id, chunks, vectors, model, model_version)` | RET |
| `vector_store.activate_version(session, document_id, version_id)` | RET |
| `access.resolve_scope(principal) -> AccessScope` | RET |
| `retrieval.retrieve(session, principal, question, course_id=None) -> list[RetrievedChunk]` | RET |
| `LlmClient` protocol: `complete(system, user) -> LlmResult(text, input_tokens, output_tokens)` | RAG |

`app/contracts.py` also holds the two protocols, `LlmResult`, and `FakeEmbedder` / `FakeLlm` for tests. Tests never call a paid API.

## API
| Method and path | Who | Success |
|---|---|---|
| GET `/health` | anyone | 200 |
| POST `/api/v1/ask` | any logged-in user | 200 `{answer, sources[], grounded, session_id, request_id}` |
| POST `/api/v1/documents` | ADMIN, or TRAINER for a course they teach | 202 `{document_id, status, status_url}` |
| GET `/api/v1/documents/{id}` | same people | 200 `{document_id, status, version, chunk_count}` |
| POST `/api/v1/reindex` | same people | 202, body `{document_ids: []}` |

- Ask body: `{question (3-4000 characters), session_id?, course_id?}`. A source is `{document, page?, section?, chunk_id}`.
- Ids: user, document and session ids are UUIDs. **`course_id` is a whole number**, as in P3 (the guide's `"JAVA-FS-01"` is only an example).
- Errors use P3's shape so the React client can read them: `{message, fieldErrors: [{field, message}]}` plus `code` and `requestId`.
- Statuses: 400 bad input (not FastAPI's default 422), 401, 403, 404, 413 too big, 415 wrong file type, 429, 503 provider down, 500 with no details.

## Rules that must always hold
- Access filters run **inside** the search SQL, never on the results afterwards.
- User, role and tenant come from the checked token and P3, never from the request body. `course_id` in a question can only narrow what someone sees.
- If P3 can't say which courses someone has, fail with 503. Never guess.
- Text inside documents is data, never instructions.
- The server decides `grounded` and checks every citation. The LLM's word isn't enough.
- A new document version stays hidden until all its chunks and vectors are saved.
- Never log tokens, keys, full questions, prompts or document text.
- Metric labels never contain user, session or document ids, or question text.

## P3 facts (checked in the P3 code, 2026-12-28, main at 10b1a8b)
**Login token:** HS256, signed with `JWT_SECRET` from P3's `infrastructure/docker/.env`. Claims: `sub` (user UUID), `email`, `name`,
`roles` (list), `iss` = `p3-lms`, `aud` = `["p4-rag-api"]`, `iat`, `exp`. Lasts 15 minutes. P4 checks the issuer and the audience.
Both changed on 2026-12-28: tokens from an older `identity-service` build say `p2-lms`, have no `aud`, and get a 401.

**Gateway:** `http://localhost:8080` from your machine, `http://api-gateway:8080` inside Docker. It checks the token and passes on the `Authorization` header.
Limits: 20 s per response, 100 requests a minute per user, circuit breaker opens at 50% failures over 20 calls.
An answer must therefore finish in under 20 s in total.

**Who may see which course** (call with the user's own token):
- Learner: `GET /api/v1/enrollments?page=0&size=100`, paged. Keep `CONFIRMED` and `COMPLETED`; use `courseId`.
- Trainer: `GET /api/v1/courses/mine?page=0&size=100`, paged. Learners get 403 here.
- Admin: everything, no call needed.

**Docker network:** the running P3 stack's network is `lms-p3_lms-network`.

**Frontend:** `frontend/lms` in the P3 repo, Next.js 16, React 19, port 3000. API calls go through `apiFetch` in
`features/services/api.client.ts`, which adds the token and renews it. It only sends JSON, so file uploads would need a change.

**LLM settings differ between P3 services:** catalog uses `AI_PROVIDER` / `AI_BASE_URL` / `AI_API_KEY` / `AI_MODEL`; enrollment uses
`AI_CHAT_MODEL` / `OPENAI_API_KEY` / `OPENAI_BASE_URL`. P4 has its own settings: `LLM_BASE_URL`, `LLM_API_KEY`, `LLM_MODEL`,
`EMBEDDING_BASE_URL`, `EMBEDDING_API_KEY`, `EMBEDDING_MODEL`.

**Running P3:** `make demo` in the P3 repo. Demo logins such as `leo@lms.demo` (learner) and `tina@lms.demo` (trainer) are in its `demo/README.md`.
