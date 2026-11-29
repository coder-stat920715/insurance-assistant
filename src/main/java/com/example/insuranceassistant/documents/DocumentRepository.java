package com.example.insuranceassistant.documents;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
public class DocumentRepository {
    private final JdbcClient jdbc;
    public DocumentRepository(JdbcClient jdbc) { this.jdbc = jdbc; }

    private static DocumentView map(java.sql.ResultSet rs, int i) throws java.sql.SQLException {
        return new DocumentView(rs.getObject("id", UUID.class), rs.getString("title"), rs.getString("source"),
            rs.getString("status"), rs.getInt("chunk_count"), rs.getString("error"),
            rs.getObject("created_at", java.time.OffsetDateTime.class));
    }

    public Optional<UUID> findByHash(String tenant, String hash) {
        return jdbc.sql("SELECT id FROM documents WHERE tenant_id=? AND content_hash=?")
            .params(tenant, hash).query(UUID.class).optional();
    }
    public void insert(UUID id, String tenant, String title, String source, String hash) {
        jdbc.sql("INSERT INTO documents(id,tenant_id,title,source,content_hash,status) VALUES (?,?,?,?,?,'QUEUED')")
            .params(id, tenant, title, source, hash).update();
    }
    public void markProcessing(UUID id) { jdbc.sql("UPDATE documents SET status='PROCESSING' WHERE id=?").param(id).update(); }
    public void markCompleted(UUID id, int chunks) {
        jdbc.sql("UPDATE documents SET status='COMPLETED', chunk_count=? WHERE id=?").params(chunks, id).update();
    }
    public void markFailed(UUID id, String error) {
        jdbc.sql("UPDATE documents SET status='FAILED', error=? WHERE id=?").params(error, id).update();
    }
    public Optional<DocumentView> find(String tenant, UUID id) {
        return jdbc.sql("SELECT * FROM documents WHERE tenant_id=? AND id=?").params(tenant, id)
            .query(DocumentRepository::map).optional();
    }
    public List<DocumentView> list(String tenant, int limit, int offset) {
        return jdbc.sql("SELECT * FROM documents WHERE tenant_id=? ORDER BY created_at DESC LIMIT ? OFFSET ?")
            .params(tenant, limit, offset).query(DocumentRepository::map).list();
    }
    public void delete(UUID id) { jdbc.sql("DELETE FROM documents WHERE id=?").param(id).update(); }
}
