package com.example.insuranceassistant.documents;

import com.example.insuranceassistant.common.TenantResolver;
import java.io.IOException;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/v1")
public class DocumentController {
    private final IngestionService service;
    private final DocumentRepository repo;
    private final TenantResolver tenants;

    public DocumentController(IngestionService service, DocumentRepository repo, TenantResolver tenants) {
        this.service = service; this.repo = repo; this.tenants = tenants;
    }

    @PostMapping(value = "/documents", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.ACCEPTED)
    public DocumentView upload(@RequestPart("file") MultipartFile file,
                               @RequestParam(required = false) String title, Authentication auth) throws IOException {
        String name = file.getOriginalFilename() == null ? "upload" : file.getOriginalFilename();
        String t = (title == null || title.isBlank()) ? name : title.strip();
        return service.submit(tenants.tenantOf(auth), t.substring(0, Math.min(t.length(), 300)), "UPLOAD", name, file.getBytes());
    }

    @GetMapping("/documents")
    public List<DocumentView> list(@RequestParam(defaultValue = "0") int page,
                                   @RequestParam(defaultValue = "20") int size, Authentication auth) {
        int s = Math.min(Math.max(size, 1), 100);
        return repo.list(tenants.tenantOf(auth), s, Math.max(page, 0) * s);
    }

    @GetMapping({"/documents/{id}", "/ingestion/{id}"}) // job id == document id
    public DocumentView get(@PathVariable UUID id, Authentication auth) {
        return service.get(tenants.tenantOf(auth), id);
    }

    @DeleteMapping("/documents/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable UUID id, Authentication auth) { service.delete(tenants.tenantOf(auth), id); }
}
