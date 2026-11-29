package com.example.insuranceassistant.browser;

import java.net.URI;
import java.util.List;
import org.springframework.ai.tool.ToolCallback;

/** Only explicitly approved MCP tools are ever handed to the model. */
public final class ToolAllowlist {
    private ToolAllowlist() {}

    /** Matches by suffix because Spring AI may prefix MCP tool names with the server name. */
    public static List<ToolCallback> filter(ToolCallback[] all, List<String> allowedNames) {
        return java.util.Arrays.stream(all).filter(cb -> {
            String n = cb.getToolDefinition().name();
            return allowedNames.stream().anyMatch(a -> n.equals(a) || n.endsWith("_" + a));
        }).toList();
    }

    /** Defence in depth: also enforced by Playwright MCP's --allowed-origins flag. */
    public static boolean isAllowedOrigin(String url, String allowedOrigin) {
        try {
            URI u = URI.create(url), o = URI.create(allowedOrigin);
            return u.getScheme() != null && u.getScheme().equals(o.getScheme())
                && u.getHost() != null && u.getHost().equalsIgnoreCase(o.getHost()) && u.getPort() == o.getPort();
        } catch (Exception e) { return false; }
    }
}
