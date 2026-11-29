package com.example.insuranceassistant.browser;

import com.example.insuranceassistant.common.TenantResolver;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import com.example.insuranceassistant.documents.DocumentView;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/browser")
public class BrowserController {
    public record BrowserSearchRequest(@NotBlank @Size(max = 200) @Pattern(regexp = "^[\\p{L}\\p{N} .,'_-]+$") String query) {}

    private final BrowserService service;
    private final TenantResolver tenants;
    public BrowserController(BrowserService service, TenantResolver tenants) { this.service = service; this.tenants = tenants; }

    @PostMapping("/search")
    @ResponseStatus(HttpStatus.ACCEPTED)
    public DocumentView search(@Valid @RequestBody BrowserSearchRequest req, Authentication auth) {
        return service.searchAndIngest(tenants.tenantOf(auth), req.query());
    }
}
