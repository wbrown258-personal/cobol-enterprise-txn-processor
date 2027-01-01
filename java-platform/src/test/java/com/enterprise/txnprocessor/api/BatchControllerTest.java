package com.enterprise.txnprocessor.api;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.head;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

@SpringBootTest
@AutoConfigureMockMvc
@TestPropertySource(properties = "pipeline.export-files=false")
class BatchControllerTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;

    @Test
    void enforcesOAuth2JwtAuthenticationAndScopes() throws Exception {
        // Health probe remains accessible without authentication
        mockMvc.perform(get("/actuator/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"));

        // Unauthenticated requests to batch endpoints return 401
        mockMvc.perform(get("/api/v1/batches")).andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/v1/batches")).andExpect(status().isUnauthorized());

        // Read-only scope can list batches but cannot create or run
        mockMvc.perform(get("/api/v1/batches")
                        .with(jwt().authorities(new SimpleGrantedAuthority("SCOPE_batch:read"))))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/v1/batches")
                        .with(jwt().authorities(new SimpleGrantedAuthority("SCOPE_batch:read"))))
                .andExpect(status().isForbidden());

        // Write scope can create a batch but cannot execute /run
        MvcResult created = mockMvc.perform(post("/api/v1/batches")
                        .with(jwt().authorities(new SimpleGrantedAuthority("SCOPE_batch:write"))))
                .andExpect(status().isCreated())
                .andReturn();
        String batchRunId = objectMapper.readTree(created.getResponse().getContentAsString())
                .get("batchRunId").asText();

        // Authenticated token without batch scopes cannot probe batch existence via HEAD or GET
        mockMvc.perform(head("/api/v1/batches/{id}", batchRunId).with(jwt()))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/batches/{id}", batchRunId).with(jwt()))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/v1/batches/{id}/run", batchRunId)
                        .with(jwt().authorities(new SimpleGrantedAuthority("SCOPE_batch:write"))))
                .andExpect(status().isForbidden());
    }

    @Test
    void fullRestLifecycleAndValidationGuards() throws Exception {
        var adminJwt = jwt().authorities(new SimpleGrantedAuthority("SCOPE_batch:admin"));

        MvcResult created = mockMvc.perform(post("/api/v1/batches").with(adminJwt))
                .andExpect(status().isCreated())
                .andReturn();
        JsonNode createdJson = objectMapper.readTree(created.getResponse().getContentAsString());
        String batchRunId = createdJson.get("batchRunId").asText();

        String accountsJson = """
                [{
                  "accountNum": "ACCT00000001",
                  "accountName": "ACME CORP",
                  "accountType": "CHK",
                  "tier": "P",
                  "status": "A",
                  "currency": "USD",
                  "openingBalance": 50000.00,
                  "dailyXfrLimit": 100000.00,
                  "overdraftLimit": 5000.00,
                  "riskWeight": 0.50,
                  "sectorCode": "TECH"
                }]
                """;
        mockMvc.perform(post("/api/v1/batches/{id}/accounts", batchRunId)
                        .with(adminJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(accountsJson))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.accountsAdded").value(1));

        String txnsJson = """
                [{
                  "sequenceNum": 1,
                  "date": "20260331",
                  "time": "100000",
                  "type": "DEP",
                  "sourceAccount": "ACCT00000001",
                  "amount": 15000.00,
                  "currency": "USD",
                  "description": "API WIRE DEPOSIT",
                  "batchId": 1
                }]
                """;
        mockMvc.perform(post("/api/v1/batches/{id}/transactions", batchRunId)
                        .with(adminJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(txnsJson))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.transactionsAdded").value(1));

        mockMvc.perform(post("/api/v1/batches/{id}/run", batchRunId)
                        .with(jwt().authorities(new SimpleGrantedAuthority("SCOPE_batch:run"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SUCCESS"))
                .andExpect(jsonPath("$.finalReturnCode").value(0))
                .andExpect(jsonPath("$.steps.length()").value(6));

        mockMvc.perform(get("/api/v1/batches/{id}/accounts", batchRunId)
                        .with(jwt().authorities(new SimpleGrantedAuthority("SCOPE_batch:read"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].currentBalance").value(65000.00));

        mockMvc.perform(get("/api/v1/batches/{id}/audit", batchRunId)
                        .with(jwt().authorities(new SimpleGrantedAuthority("SCOPE_batch:read"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(5));

        mockMvc.perform(get("/api/v1/batches/{id}/journal", batchRunId)
                        .with(jwt().authorities(new SimpleGrantedAuthority("SCOPE_batch:read"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1));

        mockMvc.perform(get("/api/v1/batches/{id}/reports", batchRunId)
                        .with(jwt().authorities(new SimpleGrantedAuthority("SCOPE_batch:read"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.RECON00").isNotEmpty());

        // Repeated /run on already-completed batch returns 409 Conflict
        mockMvc.perform(post("/api/v1/batches/{id}/run", batchRunId).with(adminJwt))
                .andExpect(status().isConflict());

        // Path traversal in /import returns 400 Bad Request
        mockMvc.perform(post("/api/v1/batches/{id}/import", batchRunId)
                        .with(adminJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"accountsFile\":\"../../etc/passwd\"}"))
                .andExpect(status().isBadRequest());

        // Overlength account number returns 400 Bad Request (not silently truncated)
        mockMvc.perform(post("/api/v1/batches/{id}/transactions", batchRunId)
                        .with(adminJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                [{
                                  "sequenceNum": 99,
                                  "date": "20260331",
                                  "time": "100000",
                                  "type": "DEP",
                                  "sourceAccount": "ACCT000000019999",
                                  "amount": 100.00,
                                  "currency": "USD",
                                  "batchId": 1
                                }]
                                """))
                .andExpect(status().isBadRequest());

        // Non-ISO-8859-1 operatorId returns 400 Bad Request (not silently corrupted on fixed-width export)
        mockMvc.perform(post("/api/v1/batches/{id}/transactions", batchRunId)
                        .with(adminJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                [{
                                  "sequenceNum": 100,
                                  "date": "20260331",
                                  "time": "100000",
                                  "type": "DEP",
                                  "sourceAccount": "ACCT00000001",
                                  "amount": 100.00,
                                  "currency": "USD",
                                  "operatorId": "OP-\u2603",
                                  "batchId": 1
                                }]
                                """))
                .andExpect(status().isBadRequest());
    }
}
