package com.example.insuranceassistant.chat;

import com.example.insuranceassistant.chat.ChatDtos.*;
import com.example.insuranceassistant.common.TenantResolver;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import org.springframework.http.MediaType;
import org.springframework.security.core.Authentication;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;
import reactor.core.publisher.Flux;

@RestController
@RequestMapping("/api/v1/assistant")
@Validated
public class ChatController {
    private final ChatService service;
    private final TenantResolver tenants;
    public ChatController(ChatService service, TenantResolver tenants) { this.service = service; this.tenants = tenants; }

    @PostMapping("/chat")
    public ChatResponse chat(@Valid @RequestBody ChatRequest req, Authentication auth) {
        return service.answer(tenants.tenantOf(auth), req);
    }

    @GetMapping(value = "/chat/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public Flux<String> stream(@RequestParam @NotBlank @Size(max = 2000) String question,
                               @RequestParam(required = false) @Min(1) @Max(10) Integer topK, Authentication auth) {
        return service.stream(tenants.tenantOf(auth), question, topK);
    }
}
