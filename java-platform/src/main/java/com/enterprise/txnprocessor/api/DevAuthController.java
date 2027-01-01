package com.enterprise.txnprocessor.api;

import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.HttpServletRequest;
import java.net.InetAddress;
import java.net.UnknownHostException;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.time.Instant;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import javax.crypto.Mac;
import javax.crypto.SecretKey;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/**
 * Local development-only token minter for the web UI when running with SPRING_PROFILES_ACTIVE=dev.
 * Restricted to loopback clients and non-admin batch scopes.
 */
@RestController
@Profile("dev")
@RequestMapping("/api/v1/dev")
public class DevAuthController {

    private static final Base64.Encoder B64_URL = Base64.getUrlEncoder().withoutPadding();
    private static final String DEV_SCOPES = "batch:read batch:write batch:run";

    private final SecretKey devJwtSigningKey;
    private final ObjectMapper objectMapper;

    public DevAuthController(SecretKey devJwtSigningKey, ObjectMapper objectMapper) {
        this.devJwtSigningKey = devJwtSigningKey;
        this.objectMapper = objectMapper;
    }

    @PostMapping("/token")
    public Map<String, Object> issueDevToken(HttpServletRequest request) throws Exception {
        if (!isLoopback(request.getRemoteAddr())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Dev token endpoint is loopback-only");
        }

        Instant now = Instant.now();
        Instant exp = now.plusSeconds(3600);

        String header = B64_URL.encodeToString(
                objectMapper.writeValueAsBytes(Map.of("alg", "HS256", "typ", "JWT")));

        Map<String, Object> claims = new LinkedHashMap<>();
        claims.put("sub", "dev-operator");
        claims.put("iss", "txn-processor-dev");
        claims.put("aud", List.of("txn-processor"));
        claims.put("scope", DEV_SCOPES);
        claims.put("iat", now.getEpochSecond());
        claims.put("exp", exp.getEpochSecond());

        String payload = B64_URL.encodeToString(objectMapper.writeValueAsBytes(claims));
        String signingInput = header + "." + payload;
        String signature = B64_URL.encodeToString(sign(signingInput));

        return Map.of(
                "access_token", signingInput + "." + signature,
                "token_type", "Bearer",
                "expires_in", 3600,
                "scope", DEV_SCOPES
        );
    }

    private static boolean isLoopback(String remoteAddr) {
        if (remoteAddr == null || remoteAddr.isBlank()) {
            return false;
        }
        try {
            return InetAddress.getByName(remoteAddr).isLoopbackAddress();
        } catch (UnknownHostException e) {
            return false;
        }
    }

    private byte[] sign(String input) throws GeneralSecurityException {
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(devJwtSigningKey);
        return mac.doFinal(input.getBytes(StandardCharsets.UTF_8));
    }
}
