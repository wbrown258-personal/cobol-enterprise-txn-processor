package com.enterprise.txnprocessor.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;

@Configuration
@EnableWebSecurity
public class SecurityConfig {

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        return http
                .csrf(AbstractHttpConfigurer::disable)
                .sessionManagement(sm -> sm.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers("/actuator/health", "/actuator/health/**", "/actuator/info").permitAll()
                        .requestMatchers(HttpMethod.POST, "/api/v1/batches/*/run")
                        .hasAnyAuthority("SCOPE_batch:run", "SCOPE_batch:admin")
                        .requestMatchers(HttpMethod.POST, "/api/v1/batches", "/api/v1/batches/**")
                        .hasAnyAuthority("SCOPE_batch:write", "SCOPE_batch:admin")
                        .requestMatchers(HttpMethod.GET, "/api/v1/batches", "/api/v1/batches/**")
                        .hasAnyAuthority("SCOPE_batch:read", "SCOPE_batch:write", "SCOPE_batch:run", "SCOPE_batch:admin")
                        .requestMatchers(HttpMethod.HEAD, "/api/v1/batches", "/api/v1/batches/**")
                        .hasAnyAuthority("SCOPE_batch:read", "SCOPE_batch:write", "SCOPE_batch:run", "SCOPE_batch:admin")
                        .anyRequest().authenticated())
                .oauth2ResourceServer(oauth2 -> oauth2.jwt(Customizer.withDefaults()))
                .build();
    }
}
