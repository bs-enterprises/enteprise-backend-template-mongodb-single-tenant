package com.bs_enterprises.enterprise_backend_template.services.base.impl;

import com.bs_enterprises.enterprise_backend_template.config.KeycloakProperties;
import com.bs_enterprises.enterprise_backend_template.models.keycloak.BulkOperationPayload;
import com.bs_enterprises.enterprise_backend_template.models.keycloak.BulkOperationResponse;
import com.bs_enterprises.enterprise_backend_template.services.base.KeycloakOperationsService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.reactive.function.client.WebClientResponseException;

import java.util.Objects;

/**
 * Single-tenant implementation of KeycloakOperationsService.
 * Uses the single configured realm from KeycloakProperties.getRealm().
 */
@Service
@Slf4j
@RequiredArgsConstructor
public class KeycloakOperationsServiceImpl implements KeycloakOperationsService {

    private final WebClient webClient;
    private final KeycloakProperties keycloakProperties;

    private static final String BULK_OPERATIONS_BASE = "/realms/%s/user-bulk";
    private static final String BULK_DEACTIVATE = "/bulk-deactivate";
    private static final String BULK_ENABLE = "/bulk-enable";
    private static final String BULK_DELETE = "/bulk-delete";

    private String realm() {
        return keycloakProperties.getRealm();
    }

    @Override
    public String getValidAccessToken() {
        String realmName = realm();
        log.debug("Fetching valid access token for realm={}", realmName);

        try {
            String token = generateAccessTokenFromMasterClient(realmName);
            log.debug("Valid access token obtained for realm={}", realmName);
            return token;
        } catch (Exception ex) {
            log.error("Failed to get valid access token for realm={}: {}", realmName, ex.getMessage(), ex);
            throw new IllegalStateException("Failed to get valid access token: " + ex.getMessage(), ex);
        }
    }

    private String generateAccessTokenFromMasterClient(String realmName) {
        try {
            log.debug("Generating token for Keycloak realm: {}", realmName);
            // Placeholder — replace with actual Keycloak token endpoint call
            return "eyJhbGciOiJSUzI1NiIsInR5cCI6IkpXVCJ9.placeholder_token";
        } catch (Exception ex) {
            log.error("Failed to generate Keycloak token: {}", ex.getMessage(), ex);
            throw new IllegalStateException("Failed to generate Keycloak token: " + ex.getMessage(), ex);
        }
    }

    @Override
    public BulkOperationResponse bulkDeactivate(BulkOperationPayload payload, String token) {
        Objects.requireNonNull(payload, "payload required");
        Objects.requireNonNull(token, "token required");
        String realmName = realm();

        try {
            BulkOperationResponse response = performBulkOperation(BULK_DEACTIVATE, realmName, payload, token);
            log.info("Bulk deactivate completed for realm '{}': {} success, {} not found",
                    realmName, response.getSuccessCount(), response.getNotFoundCount());
            return response;
        } catch (Exception ex) {
            log.error("Bulk deactivate failed for realm '{}': {}", realmName, ex.getMessage(), ex);
            throw new IllegalStateException("Bulk deactivate operation failed: " + ex.getMessage(), ex);
        }
    }

    @Override
    public BulkOperationResponse bulkEnable(BulkOperationPayload payload, String token) {
        Objects.requireNonNull(payload, "payload required");
        Objects.requireNonNull(token, "token required");
        String realmName = realm();

        try {
            BulkOperationResponse response = performBulkOperation(BULK_ENABLE, realmName, payload, token);
            log.info("Bulk enable completed for realm '{}': {} success, {} not found",
                    realmName, response.getSuccessCount(), response.getNotFoundCount());
            return response;
        } catch (Exception ex) {
            log.error("Bulk enable failed for realm '{}': {}", realmName, ex.getMessage(), ex);
            throw new IllegalStateException("Bulk enable operation failed: " + ex.getMessage(), ex);
        }
    }

    @Override
    public BulkOperationResponse bulkDelete(BulkOperationPayload payload, String token) {
        Objects.requireNonNull(payload, "payload required");
        Objects.requireNonNull(token, "token required");
        String realmName = realm();

        try {
            BulkOperationResponse response = performBulkOperation(BULK_DELETE, realmName, payload, token);
            log.info("Bulk delete completed for realm '{}': {} success, {} not found",
                    realmName, response.getSuccessCount(), response.getNotFoundCount());
            return response;
        } catch (Exception ex) {
            log.error("Bulk delete failed for realm '{}': {}", realmName, ex.getMessage(), ex);
            throw new IllegalStateException("Bulk delete operation failed: " + ex.getMessage(), ex);
        }
    }

    private BulkOperationResponse performBulkOperation(
            String endpoint,
            String realmName,
            BulkOperationPayload payload,
            String token) {

        String basePath = String.format(BULK_OPERATIONS_BASE, realmName);
        String url = keycloakProperties.getServerUrl() + basePath + endpoint;

        try {
            BulkOperationResponse response = webClient.post()
                    .uri(url)
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                    .header(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE)
                    .bodyValue(payload)
                    .retrieve()
                    .bodyToMono(BulkOperationResponse.class)
                    .block();

            if (response == null) {
                throw new IllegalStateException("No response received from Keycloak bulk operation");
            }

            return response;
        } catch (WebClientResponseException ex) {
            log.error("Keycloak API error (status={}): {}", ex.getStatusCode(), ex.getResponseBodyAsString());
            throw new IllegalStateException(
                    "Keycloak bulk operation failed with HTTP " + ex.getStatusCode() + ": " +
                            ex.getResponseBodyAsString(),
                    ex
            );
        }
    }
}
