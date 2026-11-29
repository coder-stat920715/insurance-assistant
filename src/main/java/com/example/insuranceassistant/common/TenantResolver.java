package com.example.insuranceassistant.common;

import com.example.insuranceassistant.config.AppProperties;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Component;

/** Tenant always comes from the authenticated principal, never from request input. */
@Component
public class TenantResolver {
    private final AppProperties props;
    public TenantResolver(AppProperties props) { this.props = props; }

    public String tenantOf(Authentication auth) {
        return props.security().users().stream()
            .filter(u -> u.username().equals(auth.getName()))
            .map(AppProperties.DemoUser::tenant).findFirst()
            .orElseThrow(() -> new AccessDeniedException("No tenant for user"));
    }
}
