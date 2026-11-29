package com.example.insuranceassistant;

import static org.junit.jupiter.api.Assertions.*;
import com.example.insuranceassistant.documents.TextChunker;
import org.junit.jupiter.api.Test;

class TextChunkerTest {
    @Test void splitsWithOverlapAndNeverExceedsSize() {
        String text = "word ".repeat(500);
        var chunks = TextChunker.split(text, 200, 40);
        assertTrue(chunks.size() > 5);
        chunks.forEach(c -> assertTrue(c.length() <= 200));
    }
    @Test void emptyTextGivesNoChunks() { assertTrue(TextChunker.split("   ", 100, 10).isEmpty()); }
    @Test void rejectsBadOverlap() { assertThrows(IllegalArgumentException.class, () -> TextChunker.split("x", 10, 10)); }
}
