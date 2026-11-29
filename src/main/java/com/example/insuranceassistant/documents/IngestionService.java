package com.example.insuranceassistant.documents;

import com.example.insuranceassistant.common.ApiExceptionHandler.BadRequest;
import com.example.insuranceassistant.common.ApiExceptionHandler.NotFound;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.Set;
import java.util.UUID;
import org.apache.tika.Tika;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.stereotype.Service;

@Service
public class IngestionService {
    private static final Set<String> EXT = Set.of("pdf", "docx", "txt", "md", "html");
    private static final Set<String> MIME = Set.of("application/pdf",
        "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
        "text/plain", "text/html", "application/xhtml+xml");
    private static final Tika TIKA = new Tika();

    private final DocumentRepository repo;
    private final IngestionWorker worker;
    private final VectorStore store;

    public IngestionService(DocumentRepository repo, IngestionWorker worker, VectorStore store) {
        this.repo = repo; this.worker = worker; this.store = store;
    }

    /** Validates (extension AND detected content type), dedupes by hash, then queues async ingestion. */
    public DocumentView submit(String tenant, String title, String source, String filename, byte[] bytes) {
        if (bytes == null || bytes.length == 0) throw new BadRequest("Empty file");
        String ext = filename != null && filename.contains(".")
            ? filename.substring(filename.lastIndexOf('.') + 1).toLowerCase() : "";
        if (!EXT.contains(ext)) throw new BadRequest("Unsupported file type. Allowed: " + EXT);
        String mime = TIKA.detect(bytes);
        if (!MIME.contains(mime)) throw new BadRequest("File content does not match an allowed type");

        String hash = sha256(bytes);
        var existing = repo.findByHash(tenant, hash);
        if (existing.isPresent()) return repo.find(tenant, existing.get()).orElseThrow();

        UUID id = UUID.randomUUID();
        repo.insert(id, tenant, title, source, hash);
        worker.process(id, tenant, title, source, bytes);
        return repo.find(tenant, id).orElseThrow();
    }

    public DocumentView get(String tenant, UUID id) {
        return repo.find(tenant, id).orElseThrow(() -> new NotFound("Document not found"));
    }

    public void delete(String tenant, UUID id) {
        var doc = get(tenant, id); // tenant-scoped lookup => cannot delete another tenant's document
        var ids = java.util.stream.IntStream.range(0, Math.max(doc.chunkCount(), 0))
            .mapToObj(i -> IngestionWorker.chunkId(id, i)).toList();
        if (!ids.isEmpty()) store.delete(ids);
        repo.delete(id);
    }

    private static String sha256(byte[] b) {
        try { return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(b)); }
        catch (Exception e) { throw new IllegalStateException(e); }
    }
}
