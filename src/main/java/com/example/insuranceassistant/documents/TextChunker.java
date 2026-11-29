package com.example.insuranceassistant.documents;

import java.util.ArrayList;
import java.util.List;

/** Fixed-size character chunker with overlap; prefers breaking on whitespace. Pure and unit-tested. */
public final class TextChunker {
    private TextChunker() {}

    public static List<String> split(String text, int size, int overlap) {
        if (size <= 0 || overlap < 0 || overlap >= size) throw new IllegalArgumentException("need 0 <= overlap < size");
        String t = text == null ? "" : text.replaceAll("\\s+", " ").trim();
        List<String> out = new ArrayList<>();
        int start = 0;
        while (start < t.length()) {
            int end = Math.min(start + size, t.length());
            if (end < t.length()) {
                int ws = t.lastIndexOf(' ', end);
                if (ws > start + size / 2) end = ws;
            }
            out.add(t.substring(start, end).trim());
            if (end >= t.length()) break;
            start = Math.max(end - overlap, start + 1);
        }
        return out;
    }
}
