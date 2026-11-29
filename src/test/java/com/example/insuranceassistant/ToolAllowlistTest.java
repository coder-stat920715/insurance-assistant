package com.example.insuranceassistant;

import static org.junit.jupiter.api.Assertions.*;
import com.example.insuranceassistant.browser.ToolAllowlist;
import org.junit.jupiter.api.Test;

class ToolAllowlistTest {
    @Test void allowsOnlyConfiguredOrigin() {
        String o = "http://localhost:9000";
        assertTrue(ToolAllowlist.isAllowedOrigin("http://localhost:9000/docs/a.html", o));
        assertFalse(ToolAllowlist.isAllowedOrigin("http://localhost:9001/", o));
        assertFalse(ToolAllowlist.isAllowedOrigin("https://evil.example/", o));
        assertFalse(ToolAllowlist.isAllowedOrigin("http://localhost:9000.evil.example/", o));
        assertFalse(ToolAllowlist.isAllowedOrigin("not a url", o));
    }
}
