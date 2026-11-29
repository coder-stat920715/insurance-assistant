package com.example.insuranceassistant.documents;

import com.example.insuranceassistant.config.AppProperties;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.document.Document;
import org.springframework.ai.reader.tika.TikaDocumentReader;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;

@Component
public class IngestionWorker {
    private static final Logger log = LoggerFactory.getLogger(IngestionWorker.class);
    private final DocumentRepository repo;
    private final VectorStore store;
    private final AppProperties props;

    public IngestionWorker(DocumentRepository repo, VectorStore store, AppProperties props) {
        this.repo = repo; this.store = store; this.props = props;
    }

    /** Deterministic chunk id => retries/re-ingestion overwrite instead of duplicating vectors. */
    public static String chunkId(UUID docId, int index) {
        return UUID.nameUUIDFromBytes((docId + ":" + index).getBytes(java.nio.charset.StandardCharsets.UTF_8)).toString();
    }

    @Async("ingestionExecutor")
    public void process(UUID docId, String tenant, String title, String source, byte[] bytes) {
        try {
            repo.markProcessing(docId);
            var reader = new TikaDocumentReader(new ByteArrayResource(bytes));
            StringBuilder text = new StringBuilder();
            reader.get().forEach(d -> text.append(d.getText()).append('\n'));
            var chunks = TextChunker.split(text.toString(), props.rag().chunkSize(), props.rag().chunkOverlap());
            if (chunks.isEmpty()) throw new IllegalStateException("No extractable text");
            List<Document> docs = new ArrayList<>();
            for (int i = 0; i < chunks.size(); i++) {
                docs.add(new Document(chunkId(docId, i), chunks.get(i), Map.of(
                    "tenantId", tenant, "documentId", docId.toString(), "title", title,
                    "source", source, "chunkIndex", i)));
            }
            store.add(docs);
            repo.markCompleted(docId, docs.size());
        } catch (Exception e) {
            log.warn("Ingestion failed for document {}: {}", docId, e.getClass().getSimpleName()); // no content in logs
            repo.markFailed(docId, "Ingestion failed: " + e.getClass().getSimpleName());
        }
    }
}
