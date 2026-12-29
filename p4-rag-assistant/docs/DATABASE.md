# Database

Checked 2026-12-28 on `pgvector/pgvector:pg16`: the migration SQL runs cleanly, and the search query returned the right documents
for a learner, a learner with no courses, a trainer and an admin.

## The tables
Think of a library:

| Table | Library version | Holds |
|---|---|---|
| `documents` | The catalogue card | Name, who may see it, which version is live |
| `document_versions` | Each edition of the book | File checksum, storage key, processing status |
| `chunks` | Pages cut into passages | The text, plus page and section for citations |
| `chunk_embeddings` | The "what is this about" index | The vector for each chunk, per model |
| `ingestion_jobs` | The processing to-do list | Status, attempts, error code |
| `conversations` | A reader's visit | Who owns the chat session, when it expires |
| `conversation_messages` | What was said | Question and answer history |
| `audit_events` | The sign-in log | Who did what, and the outcome |

How they connect:
```
documents 1--* document_versions 1--* chunks 1--* chunk_embeddings
    |                  |
    |                  +--* ingestion_jobs
    +-- active_version_id --> the one version that search may use

conversations 1--* conversation_messages        audit_events (stands alone)
```

## Design choices
- **A new version stays hidden** until its chunks and vectors are saved. Setting `documents.active_version_id` makes it live.
- **`document_versions` is its own table** (the guide puts `version` on Document), so the old version stays searchable while the new one processes.
- **`chunks.content` stores the text.** The guide's field list leaves it out, but the LLM needs it.
- **A reindex makes a new version** of the same file. The duplicate check applies to uploads only, or it would block reindexing.
- **Chunk ids include the first 8 characters of the document id.** The guide's format (`java-guide-v3-p004-c02`) clashes when two courses
  each upload a `java-guide.pdf`: tested, and the second one is refused.
- **No vector index yet.** Postgres compares every vector, which is exact and fast enough for a demo-sized set. An HNSW index is approximate,
  and with access filters it can return fewer results than asked for. Revisit if search gets slow. It also needs a fixed vector size.
- **`visibility` is ALL, COURSE or TRAINER.** `ALL` means any logged-in user. Learner-private is left out: the guide forbids indexing private learner data without approval.
- **`tenant_id` defaults to `'lms'`,** because P3 has no tenants.
- **No access-policy table.** Rules come from the token, P3, and the `visibility` / `course_id` columns.
- **No foreign keys to P3 users or courses,** because they live in other databases.
- **`ingestion_jobs` is the queue.** The worker takes jobs with `FOR UPDATE SKIP LOCKED`, so no Kafka or Redis is needed.

## Files to create (task RET-1)
```
p4-rag-assistant/
  .env                 (never commit)
  .env.example
  .gitignore
  requirements.txt
  docker-compose.yml
  alembic.ini          (created by alembic init)
  migrations/
    env.py             (created by alembic init, then edited)
    sql/0001_baseline.sql
    versions/0001_baseline.py
```

### requirements.txt
```text
alembic
sqlalchemy>=2
psycopg[binary]
pgvector
python-dotenv
```

### .env.example
```text
DB_PASSWORD=change-me
DB_PORT=5432
DATABASE_URL=postgresql+psycopg://p4app:change-me@localhost:5432/p4rag
```

### .gitignore
```text
.env
CLAUDE.local.md
.venv/
__pycache__/
.idea/
```

### docker-compose.yml
```yaml
services:
  db:
    image: pgvector/pgvector:pg16
    environment:
      POSTGRES_DB: p4rag
      POSTGRES_USER: p4app
      POSTGRES_PASSWORD: ${DB_PASSWORD}
    ports: ["${DB_PORT:-5432}:5432"]
    volumes: [pgdata:/var/lib/postgresql/data]
    healthcheck:
      test: ["CMD-SHELL", "pg_isready -U p4app -d p4rag"]
      interval: 10s
      timeout: 5s
      retries: 5
volumes:
  pgdata:
```

### migrations/sql/0001_baseline.sql
```sql
CREATE EXTENSION IF NOT EXISTS vector;

CREATE TABLE documents (
  id                UUID         PRIMARY KEY DEFAULT gen_random_uuid(),
  tenant_id         VARCHAR(50)  NOT NULL DEFAULT 'lms',
  source_name       VARCHAR(255) NOT NULL,            -- shown in citations
  source_type       VARCHAR(50)  NOT NULL,            -- e.g. course_material, policy
  visibility        VARCHAR(20)  NOT NULL,
  course_id         BIGINT,                           -- P3 course id (BIGINT), no FK
  active_version_id UUID,                             -- FK added below
  created_by        UUID         NOT NULL,            -- P3 user id, no FK
  created_at        TIMESTAMPTZ  NOT NULL DEFAULT now(),
  updated_at        TIMESTAMPTZ  NOT NULL DEFAULT now(),
  deleted_at        TIMESTAMPTZ,                      -- set = soft deleted
  CONSTRAINT ck_documents_visibility CHECK (visibility IN ('ALL', 'COURSE', 'TRAINER')),
  CONSTRAINT ck_documents_course CHECK (visibility <> 'COURSE' OR course_id IS NOT NULL)
);

CREATE TABLE document_versions (
  id           UUID         PRIMARY KEY DEFAULT gen_random_uuid(),
  document_id  UUID         NOT NULL REFERENCES documents (id) ON DELETE CASCADE,
  version_no   INT          NOT NULL,
  checksum     CHAR(64)     NOT NULL,                 -- SHA-256 hex, finds duplicates
  object_key   VARCHAR(500) NOT NULL,                 -- where the original file is stored
  mime_type    VARCHAR(100) NOT NULL,
  status       VARCHAR(20)  NOT NULL DEFAULT 'RECEIVED',
  created_at   TIMESTAMPTZ  NOT NULL DEFAULT now(),
  updated_at   TIMESTAMPTZ  NOT NULL DEFAULT now(),
  CONSTRAINT uk_versions_document_no UNIQUE (document_id, version_no),
  CONSTRAINT uk_versions_document_id UNIQUE (document_id, id),
  CONSTRAINT ck_versions_no CHECK (version_no >= 1),
  CONSTRAINT ck_versions_status CHECK (status IN
    ('RECEIVED', 'VALIDATING', 'REJECTED', 'QUEUED', 'PROCESSING',
     'INDEXED', 'FAILED', 'REINDEX_QUEUED', 'DELETED'))
);

-- The live version must belong to the same document.
ALTER TABLE documents ADD CONSTRAINT fk_documents_active_version
  FOREIGN KEY (id, active_version_id) REFERENCES document_versions (document_id, id);

CREATE TABLE chunks (
  id           VARCHAR(200) PRIMARY KEY,              -- e.g. java-guide-1a2b3c4d-v3-p004-c02
  version_id   UUID         NOT NULL REFERENCES document_versions (id) ON DELETE CASCADE,
  ordinal      INT          NOT NULL,                 -- order within the version
  page         INT,
  section      VARCHAR(255),
  content      TEXT         NOT NULL,
  content_hash CHAR(64)     NOT NULL,
  token_count  INT          NOT NULL,
  created_at   TIMESTAMPTZ  NOT NULL DEFAULT now(),
  CONSTRAINT uk_chunks_version_ordinal UNIQUE (version_id, ordinal)
);

CREATE TABLE chunk_embeddings (
  chunk_id      VARCHAR(200) NOT NULL REFERENCES chunks (id) ON DELETE CASCADE,
  model         VARCHAR(100) NOT NULL,
  model_version VARCHAR(50)  NOT NULL,
  embedding     vector       NOT NULL,                -- size not fixed until the model is chosen
  created_at    TIMESTAMPTZ  NOT NULL DEFAULT now(),
  PRIMARY KEY (chunk_id, model, model_version)
);

CREATE TABLE ingestion_jobs (
  id          UUID        PRIMARY KEY DEFAULT gen_random_uuid(),
  version_id  UUID        NOT NULL REFERENCES document_versions (id) ON DELETE CASCADE,
  status      VARCHAR(20) NOT NULL DEFAULT 'QUEUED',
  attempts    INT         NOT NULL DEFAULT 0,
  error_code  VARCHAR(50),
  created_at  TIMESTAMPTZ NOT NULL DEFAULT now(),
  updated_at  TIMESTAMPTZ NOT NULL DEFAULT now(),
  CONSTRAINT ck_jobs_status CHECK (status IN ('QUEUED', 'RUNNING', 'SUCCEEDED', 'FAILED'))
);

CREATE TABLE conversations (
  id          UUID        PRIMARY KEY DEFAULT gen_random_uuid(),   -- the session_id in the API
  tenant_id   VARCHAR(50) NOT NULL DEFAULT 'lms',
  user_id     UUID        NOT NULL,                   -- check this on every call
  created_at  TIMESTAMPTZ NOT NULL DEFAULT now(),
  expires_at  TIMESTAMPTZ NOT NULL
);

CREATE TABLE conversation_messages (
  id              BIGINT      GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
  conversation_id UUID        NOT NULL REFERENCES conversations (id) ON DELETE CASCADE,
  role            VARCHAR(20) NOT NULL,
  content         TEXT        NOT NULL,
  created_at      TIMESTAMPTZ NOT NULL DEFAULT now(),
  CONSTRAINT ck_messages_role CHECK (role IN ('USER', 'ASSISTANT'))
);

CREATE TABLE audit_events (
  id             BIGINT       GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
  actor_id       UUID,                                -- null when the caller is unknown
  action         VARCHAR(50)  NOT NULL,               -- e.g. DOCUMENT_UPLOAD, REINDEX
  resource_type  VARCHAR(50)  NOT NULL,
  resource_id    VARCHAR(200),
  outcome        VARCHAR(20)  NOT NULL,
  correlation_id VARCHAR(100),
  occurred_at    TIMESTAMPTZ  NOT NULL DEFAULT now(),
  CONSTRAINT ck_audit_outcome CHECK (outcome IN ('SUCCESS', 'DENIED', 'FAILED'))
);

CREATE INDEX ix_documents_scope       ON documents (tenant_id, visibility, course_id);
CREATE INDEX ix_versions_checksum     ON document_versions (checksum);
CREATE INDEX ix_jobs_version          ON ingestion_jobs (version_id);
CREATE INDEX ix_jobs_status           ON ingestion_jobs (status, created_at);
CREATE INDEX ix_conversations_user    ON conversations (user_id);
CREATE INDEX ix_conversations_expiry  ON conversations (expires_at);
CREATE INDEX ix_messages_conversation ON conversation_messages (conversation_id, id);
CREATE INDEX ix_audit_occurred        ON audit_events (occurred_at);
```

### migrations/versions/0001_baseline.py
```python
"""baseline tables"""
from pathlib import Path

from alembic import op

revision = "0001"
down_revision = None
branch_labels = None
depends_on = None

SQL_FILE = Path(__file__).parents[1] / "sql" / "0001_baseline.sql"


def upgrade() -> None:
    op.get_bind().exec_driver_sql(SQL_FILE.read_text(encoding="utf-8"))


def downgrade() -> None:
    op.get_bind().exec_driver_sql(
        "DROP TABLE IF EXISTS audit_events, conversation_messages, conversations, "
        "ingestion_jobs, chunk_embeddings, chunks, document_versions, documents CASCADE"
    )
```

### Edit to migrations/env.py
Add this directly under the line `config = context.config`:
```python
import os

from dotenv import load_dotenv

load_dotenv()
# "%" is doubled because alembic's config treats a single one as special
config.set_main_option("sqlalchemy.url", os.environ["DATABASE_URL"].replace("%", "%%"))
```

## Setup in PyCharm
1. Start Docker Desktop.
2. Install Python 3.12 if you don't have it (Mac: `brew install python@3.12`).
3. Open the `p4-rag-assistant` folder in PyCharm and add a Python 3.12 virtual environment called `.venv`. Create `requirements.txt`, `.env.example`, `.gitignore` and `docker-compose.yml` from above, but nothing in `migrations/` yet: `alembic init` needs that folder to be missing or empty.
4. Copy `.env.example` to `.env`. Choose a local password with letters and numbers only, and put the same one in both lines.
5. In PyCharm's terminal, with `.venv` active:
   ```
   pip install -r requirements.txt
   docker compose up -d
   alembic init migrations
   ```
6. Make the `env.py` edit, then add the `.sql` and `.py` migration files.
7. Create the tables:
   ```
   alembic upgrade head
   ```
8. List them:
   ```
   docker compose exec db psql -U p4app -d p4rag -c "\dt"
   ```
   Expect 9 tables: the 8 above plus `alembic_version`.

If port 5432 is in use, set `DB_PORT=5433` in `.env` and use 5433 in `DATABASE_URL` too.
`alembic downgrade base` drops all the tables and their data. Local use only.

## Search query (task RET-4)
The role and course list come from the checked token and P3. Only `course_id` comes from the request, and it can only narrow the results.
`taught_course_ids` is separate because P3 lets one person be a trainer and a learner. Trainer-only documents of a course
they only take must stay hidden.
```sql
SELECT c.id, c.content, c.page, c.section, d.source_name,
       e.embedding <=> CAST(:query_vector AS vector) AS distance
FROM documents d
JOIN chunks c           ON c.version_id = d.active_version_id
JOIN chunk_embeddings e ON e.chunk_id = c.id
WHERE d.deleted_at IS NULL
  AND d.tenant_id = :tenant_id
  AND e.model = :model
  AND e.model_version = :model_version
  AND (   CAST(:course_id AS bigint) IS NULL
       OR d.course_id IS NULL
       OR d.course_id = CAST(:course_id AS bigint))
  AND (   :is_admin
       OR d.visibility = 'ALL'
       OR (d.visibility = 'COURSE' AND d.course_id = ANY(CAST(:allowed_course_ids AS bigint[])))
       OR (d.visibility = 'TRAINER' AND :is_trainer
           AND (d.course_id IS NULL OR d.course_id = ANY(CAST(:taught_course_ids AS bigint[])))) )
ORDER BY distance, c.id
LIMIT :top_k;
```
