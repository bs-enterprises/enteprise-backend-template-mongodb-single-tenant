package com.bs_enterprises.enterprise_backend_template.services.base;

import com.bs_enterprises.enterprise_backend_template.models.users.KeycloakUserModel;
import org.keycloak.representations.idm.UserRepresentation;

import java.util.List;

public interface KeycloakUserService {

    /**
     * Create a Keycloak user in the configured realm and return the created user id.
     */
    String createUser(KeycloakUserModel model);

    /**
     * Get a user by id from the configured realm.
     */
    UserRepresentation getUser(String studioId, String userId);

    /**
     * Update a user by id (overwrites fields from model).
     */
    void updateUser(String userId, KeycloakUserModel model);

    /**
     * Delete a user by id.
     */
    void deleteUser(String userId);

    /**
     * Search users in the configured realm.
     */
    List<UserRepresentation> searchUsers(String search, int first, int max);

    /**
     * Find users by username (fuzzy) in the configured realm.
     */
    List<UserRepresentation> findByUsername(String username, int first, int max);

    /**
     * Set password for a user (non-temporary by default).
     */
    void setPassword(String studioId, String userId, String password, boolean temporary);
}
