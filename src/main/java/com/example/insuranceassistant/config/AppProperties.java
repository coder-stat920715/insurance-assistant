package com.example.insuranceassistant.config;

import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "app")
public record AppProperties(VectorStore vectorStore, Rag rag, Browser browser, Security security) {
    public record VectorStore(String provider) {}
    public record Rag(int defaultTopK, int maxTopK, double similarityThreshold,
                      int chunkSize, int chunkOverlap, int maxContextChars) {}
    public record Browser(boolean enabled, String portalOrigin, List<String> allowedTools, int timeoutSeconds) {}
    public record Security(String password, List<DemoUser> users) {}
    public record DemoUser(String username, String tenant, List<String> roles) {}
}
