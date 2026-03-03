package com.bs_enterprises.enterprise_backend_template.services.base;

import com.bs_enterprises.enterprise_backend_template.models.users.KeycloakUserModel;
import com.bs_enterprises.enterprise_backend_template.models.users.LoadedArtifacts;

import java.util.List;
import java.util.Map;

public interface UserAccountService {

    /**
     * Ensure id exists (generate if missing) and perform uniqueness checks for uid/email/phone.
     * Returns the final id to use.
     */
    String prepareAndValidateIdentifiers(String userId,
                                         String email,
                                         String phone,
                                         List<String> companyIds,
                                         boolean companyRequired);

    /**
     * Provision a new user:
     * - create user in Keycloak
     * - persist KeycloakUserModel via repository
     * - persist UserSecrets via UserSecretService
     * - create index entries for uid/email/phone
     */
    void provisionNewUser(KeycloakUserModel kcUser);

    /**
     * Load essentials for a user: KeycloakUserModel and UserSecrets. Throws if missing.
     */
    LoadedArtifacts loadArtifacts(String userId);

    /**
     * Apply updates to kcUser, manage index updates for email/phone and persist.
     * AllowedKeys controls which kcUser fields this method will accept updates for.
     * Returns the persisted KeycloakUserModel.
     */
    KeycloakUserModel updateUser(String userId,
                                 Map<String, Object> updates,
                                 List<String> allowedKeys);

    /**
     * Delete common user resources: delete in Keycloak, delete indices, remove stored user doc and secrets.
     */
    void deleteUser(String userId);

    /**
     * Set password for a user.
     * Uses the phone number as default password during user provisioning.
     * Sets the password as non-temporary, allowing users to login with this password.
     *
     * @param userId the user identifier
     * @param password the password to set
     * @throws IllegalArgumentException if password is blank
     * @throws IllegalStateException if UserSecrets not found or password setting fails
     */
    void setPassword(String userId, String password);

}
