package com.example.insuranceassistant.chat;

import jakarta.validation.constraints.*;
import java.util.List;

public final class ChatDtos {
    private ChatDtos() {}
    public record ChatRequest(String conversationId,
                              @NotBlank @Size(max = 2000) String question,
                              @Min(1) @Max(10) Integer topK) {}
    public record Source(String documentId, String title, Integer chunkIndex, Double score) {}
    public record RetrievalMetadata(int requestedTopK, int retrieved, double similarityThreshold, long retrievalMs) {}
    public record ChatResponse(String conversationId, String answer, List<Source> sources,
                               RetrievalMetadata retrievalMetadata, String model, String traceId, boolean grounded) {}
}
