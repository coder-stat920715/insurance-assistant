package com.example.insuranceassistant.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.crypto.factory.PasswordEncoderFactories;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.provisioning.InMemoryUserDetailsManager;
import org.springframework.security.web.SecurityFilterChain;

/** Demo-grade auth (HTTP Basic + in-memory users). Production: OIDC/JWT with issuer+audience validation. */
@Configuration
public class SecurityConfiguration {

    @Bean
    PasswordEncoder passwordEncoder() { return PasswordEncoderFactories.createDelegatingPasswordEncoder(); }

    @Bean
    UserDetailsService users(AppProperties props, PasswordEncoder encoder) {
        String hash = encoder.encode(props.security().password());
        return new InMemoryUserDetailsManager(props.security().users().stream()
            .map(u -> User.withUsername(u.username()).password(hash).roles(u.roles().toArray(String[]::new)).build())
            .toList());
    }

    @Bean
    SecurityFilterChain chain(HttpSecurity http) throws Exception {
        http.csrf(c -> c.disable()) // stateless API, Basic auth, no cookies
            .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
            .authorizeHttpRequests(a -> a
                .requestMatchers("/actuator/health", "/", "/index.html").permitAll()
                .requestMatchers("/api/v1/browser/**").hasAnyRole("KNOWLEDGE_MANAGER", "ADMIN")
                .requestMatchers(HttpMethod.POST, "/api/v1/documents/**").hasAnyRole("KNOWLEDGE_MANAGER", "ADMIN")
                .requestMatchers(HttpMethod.DELETE, "/api/v1/documents/**").hasAnyRole("KNOWLEDGE_MANAGER", "ADMIN")
                .anyRequest().authenticated())
            .httpBasic(Customizer.withDefaults());
        return http.build();
    }
}
