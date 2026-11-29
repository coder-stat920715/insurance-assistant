package com.example.insuranceassistant.config;

import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

/** Fail fast if app.vector-store.provider does not match the starter on the classpath. No silent fallback. */
@Component
public class VectorStoreProviderValidator implements ApplicationRunner {
    private static final Logger log = LoggerFactory.getLogger(VectorStoreProviderValidator.class);
    private static final Map<String, String> CLASS_HINT = Map.of(
        "pgvector", "PgVectorStore", "pinecone", "PineconeVectorStore", "chroma", "ChromaVectorStore");
    private final VectorStore store;
    private final AppProperties props;

    public VectorStoreProviderValidator(VectorStore store, AppProperties props) { this.store = store; this.props = props; }

    @Override
    public void run(ApplicationArguments args) {
        String provider = props.vectorStore().provider();
        String hint = CLASS_HINT.get(provider);
        if (hint == null) throw new IllegalStateException(
            "Invalid app.vector-store.provider='" + provider + "'. Use pgvector | pinecone | chroma.");
        if (!store.getClass().getSimpleName().contains(hint)) throw new IllegalStateException(
            "app.vector-store.provider=" + provider + " but active VectorStore is " + store.getClass().getSimpleName()
            + ". Build with the matching Maven profile: mvn -P" + provider + " ...");
        log.info("Vector store provider: {} | browser automation: {}", provider, props.browser().enabled());
    }
}
