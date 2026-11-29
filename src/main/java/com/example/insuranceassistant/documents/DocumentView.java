package com.example.insuranceassistant.documents;

import java.time.OffsetDateTime;
import java.util.UUID;

public record DocumentView(UUID id, String title, String source, String status, int chunkCount,
                           String error, OffsetDateTime createdAt) {}
