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
