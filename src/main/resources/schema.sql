CREATE TABLE IF NOT EXISTS documents (
  id           UUID PRIMARY KEY,
  tenant_id    VARCHAR(100) NOT NULL,
  title        VARCHAR(300) NOT NULL,
  source       VARCHAR(30)  NOT NULL,           -- UPLOAD | PORTAL
  content_hash CHAR(64)     NOT NULL,
  status       VARCHAR(20)  NOT NULL,           -- QUEUED | PROCESSING | COMPLETED | FAILED
  chunk_count  INT          NOT NULL DEFAULT 0,
  error        VARCHAR(500),
  created_at   TIMESTAMPTZ  NOT NULL DEFAULT now(),
  UNIQUE (tenant_id, content_hash)
);
CREATE INDEX IF NOT EXISTS idx_documents_tenant ON documents(tenant_id, created_at DESC);
