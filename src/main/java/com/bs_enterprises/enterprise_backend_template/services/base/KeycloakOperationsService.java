package com.bs_enterprises.enterprise_backend_template.services.base;

import com.bs_enterprises.enterprise_backend_template.models.keycloak.BulkOperationPayload;
import com.bs_enterprises.enterprise_backend_template.models.keycloak.BulkOperationResponse;

/**
 * Service for Keycloak bulk operations (deactivate, enable, delete).
 * Uses the single configured realm internally.
 */
public interface KeycloakOperationsService {

    /**
     * Get a valid access token for the configured realm.
     * Handles token refresh if expired.
     *
     * @return valid access token
     */
    String getValidAccessToken();

    /**
     * Bulk deactivate users in Keycloak
     *
     * @param payload contains list of identifiers to deactivate
     * @param token authorization token
     * @return BulkOperationResponse with success/failure details
     */
    BulkOperationResponse bulkDeactivate(BulkOperationPayload payload, String token);

    /**
     * Bulk enable users in Keycloak
     *
     * @param payload contains list of identifiers to enable
     * @param token authorization token
     * @return BulkOperationResponse with success/failure details
     */
    BulkOperationResponse bulkEnable(BulkOperationPayload payload, String token);

    /**
     * Bulk delete users in Keycloak
     *
     * @param payload contains list of identifiers to delete
     * @param token authorization token
     * @return BulkOperationResponse with success/failure details
     */
    BulkOperationResponse bulkDelete(BulkOperationPayload payload, String token);
}
