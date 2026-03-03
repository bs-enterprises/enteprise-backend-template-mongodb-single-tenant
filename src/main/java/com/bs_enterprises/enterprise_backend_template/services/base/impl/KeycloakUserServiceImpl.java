package com.bs_enterprises.enterprise_backend_template.services.base.impl;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.bs_enterprises.enterprise_backend_template.config.KeycloakProperties;
import com.bs_enterprises.enterprise_backend_template.models.users.KeycloakUserModel;
import com.bs_enterprises.enterprise_backend_template.services.base.KeycloakUserService;
import jakarta.ws.rs.core.Response;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.keycloak.admin.client.Keycloak;
import org.keycloak.admin.client.resource.UserResource;
import org.keycloak.representations.idm.CredentialRepresentation;
import org.keycloak.representations.idm.UserRepresentation;
import org.springframework.stereotype.Service;

import java.util.*;

/**
 * Single-tenant implementation of KeycloakUserService.
 * Uses the single configured realm from KeycloakProperties.getRealm().
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class KeycloakUserServiceImpl implements KeycloakUserService {

    private final Keycloak keycloak;
    private final KeycloakProperties keycloakProperties;
    private final ObjectMapper objectMapper;

    private String realm() {
        return keycloakProperties.getRealm();
    }

    private UserRepresentation toRepresentation(KeycloakUserModel model) {
        UserRepresentation user = new UserRepresentation();

        if (model.getUsername() != null) {
            user.setUsername(model.getUsername());
        }

        user.setEnabled(model.isEnabled());
        user.setEmailVerified(model.isEmailVerified());

        if (model.getEmail() != null) {
            user.setEmail(model.getEmail());
        }
        if (model.getFirstName() != null) {
            user.setFirstName(model.getFirstName());
        }
        if (model.getLastName() != null) {
            user.setLastName(model.getLastName());
        }

        Map<String, List<String>> attrs = new HashMap<>();

        if (model.getAttributes() != null) {
            model.getAttributes().forEach((key, value) -> {
                if (value != null && !value.isBlank()) {
                    attrs.put(key, List.of(value));
                }
            });
        }
        if (!attrs.isEmpty()) {
            user.setAttributes(attrs);
        }

        if (model.getId() != null) {
            user.setId(model.getId());
        }

        return user;
    }

    @Override
    public String createUser(KeycloakUserModel model) {
        Objects.requireNonNull(model, "model required");
        String realmName = realm();

        UserRepresentation user = toRepresentation(model);

        try (Response response = keycloak.realm(realmName).users().create(user)) {
            int status = response.getStatus();

            if (status == 201 || status == 204) {
                String location = response.getLocation() != null ? response.getLocation().toString() : null;

                if (location != null) {
                    String id = location.substring(location.lastIndexOf('/') + 1);
                    log.info("Created user '{}' in realm '{}' (id={})", model.getUsername(), realmName, id);
                    return id;
                }

                return fallbackFetchCreatedId(model.getUsername());
            }

            String body = null;
            try {
                body = response.readEntity(String.class);
            } catch (Exception e) {
                log.warn("Unable to read Keycloak response body while creating user: {}", e.getMessage());
            }

            String message = extractErrorMessage(body);
            String field = extractField(body);
            String detail = (message != null ? message : (body != null ? body : "No error details"));

            if (status == 409) {
                String msg = "Conflict creating user (username=" + model.getUsername() + "): " + detail;
                if (field != null) msg += " (field: " + field + ")";
                throw new IllegalArgumentException(msg);
            }

            if (status == 400) {
                throw new IllegalArgumentException(
                        "Bad request while creating user (username=" + model.getUsername() + "): " + detail);
            }

            if (status == 401 || status == 403) {
                throw new IllegalStateException(
                        "Unauthorized/Forbidden creating user: HTTP " + status + " - " + detail);
            }

            throw new IllegalStateException(
                    "Failed to create user (username=" + model.getUsername() +
                            "). HTTP " + status + " - " + detail);
        }
    }

    private String fallbackFetchCreatedId(String username) {
        List<UserRepresentation> found = findByUsername(username, 0, 5);

        if (!found.isEmpty()) {
            String id = found.get(0).getId();
            log.info("Fallback match: Keycloak user '{}' found (id={})", username, id);
            return id;
        }

        throw new IllegalStateException(
                "User creation succeeded but could not determine user ID " +
                        "(no Location header and search fallback failed)");
    }

    private String extractErrorMessage(String body) {
        if (body == null) return null;
        try {
            JsonNode node = objectMapper.readTree(body);
            if (node.has("errorMessage")) return node.get("errorMessage").asText();
            if (node.has("error")) return node.get("error").asText();
            return null;
        } catch (Exception ignore) {
            return null;
        }
    }

    private String extractField(String body) {
        if (body == null) return null;
        try {
            JsonNode node = objectMapper.readTree(body);
            if (node.has("field")) return node.get("field").asText();
            return null;
        } catch (Exception ignore) {
            return null;
        }
    }

    @Override
    public UserRepresentation getUser(String ignoredStudio, String keycloakUserId) {
        Objects.requireNonNull(keycloakUserId, "keycloakUserId required");
        String realmName = realm();

        try {
            return keycloak.realm(realmName).users().get(keycloakUserId).toRepresentation();
        } catch (Exception e) {
            log.error("Failed to fetch Keycloak user (realm={}, id={}): {}", realmName, keycloakUserId, e.getMessage(), e);
            throw new IllegalStateException("User not found: " + keycloakUserId, e);
        }
    }

    @Override
    public void updateUser(String keycloakUserId, KeycloakUserModel model) {
        Objects.requireNonNull(keycloakUserId, "keycloakUserId required");
        Objects.requireNonNull(model, "model required");
        String realmName = realm();

        try {
            UserResource userResource = keycloak.realm(realmName).users().get(keycloakUserId);

            UserRepresentation existing;
            try {
                existing = userResource.toRepresentation();
            } catch (Exception e) {
                log.error("Failed fetching Keycloak user for update: {}", e.getMessage(), e);
                throw new IllegalStateException("Unable to fetch existing Keycloak user: " + keycloakUserId, e);
            }

            if (model.getUsername() != null &&
                    !model.getUsername().equalsIgnoreCase(existing.getUsername())) {
                throw new IllegalArgumentException(
                        "Username cannot be changed. Existing=" + existing.getUsername() +
                                ", attempted=" + model.getUsername());
            }

            UserRepresentation updateRep = new UserRepresentation();
            updateRep.setId(existing.getId());
            updateRep.setUsername(existing.getUsername());

            updateRep.setFirstName(model.getFirstName() != null ? model.getFirstName() : existing.getFirstName());
            updateRep.setLastName(model.getLastName() != null ? model.getLastName() : existing.getLastName());
            updateRep.setEmail(model.getEmail() != null ? model.getEmail() : existing.getEmail());
            updateRep.setEnabled(model.isEnabled());
            updateRep.setEmailVerified(model.isEmailVerified());

            Map<String, List<String>> attrs =
                    existing.getAttributes() == null ? new HashMap<>() : new HashMap<>(existing.getAttributes());

            if (attrs.isEmpty()) {
                updateRep.setAttributes(null);
            } else {
                updateRep.setAttributes(attrs);
            }

            try {
                userResource.update(updateRep);
                log.info("Updated Keycloak user {} in realm {}", keycloakUserId, realmName);
            } catch (jakarta.ws.rs.BadRequestException bre) {
                String body = null;
                try {
                    if (bre.getResponse() != null) body = bre.getResponse().readEntity(String.class);
                } catch (Exception ignore) {
                }
                log.error("Keycloak 400 during update. Body={}", body);
                throw new IllegalStateException("Keycloak rejected update: " + body, bre);
            }

        } catch (Exception ex) {
            log.error("Failed to update Keycloak user (realm={}, id={}): {}", realmName, keycloakUserId, ex.getMessage(), ex);
            throw ex;
        }
    }

    @Override
    public void deleteUser(String userId) {
        Objects.requireNonNull(userId, "userId required");
        String realmName = realm();

        try {
            keycloak.realm(realmName).users().get(userId).remove();
            log.info("Deleted user (id={}) from realm '{}'", userId, realmName);
        } catch (Exception ex) {
            log.error("Failed to delete Keycloak user (realm={}, id={}): {}", realmName, userId, ex.getMessage(), ex);
            throw new IllegalStateException("Failed to delete Keycloak user: " + userId, ex);
        }
    }

    @Override
    public List<UserRepresentation> searchUsers(String search, int first, int max) {
        String realmName = realm();
        List<UserRepresentation> results = keycloak.realm(realmName).users()
                .search(search == null ? "" : search, first, max);
        if (results == null || results.isEmpty()) return Collections.emptyList();
        return results;
    }

    @Override
    public List<UserRepresentation> findByUsername(String username, int first, int max) {
        String realmName = realm();
        List<UserRepresentation> results = keycloak.realm(realmName).users().search(username, first, max);
        if (results == null || results.isEmpty()) return Collections.emptyList();
        return results;
    }

    @Override
    public void setPassword(String ignoredStudio, String userId, String password, boolean temporary) {
        Objects.requireNonNull(userId, "userId required");
        Objects.requireNonNull(password, "password required");
        String realmName = realm();

        try {
            CredentialRepresentation credential = new CredentialRepresentation();
            credential.setType(CredentialRepresentation.PASSWORD);
            credential.setValue(password);
            credential.setTemporary(temporary);

            keycloak.realm(realmName).users().get(userId).resetPassword(credential);
            log.info("Password set for user (id={}) in realm '{}'", userId, realmName);
        } catch (Exception ex) {
            log.error("Failed to set password for user (realm={}, id={}): {}", realmName, userId, ex.getMessage(), ex);
            throw new IllegalStateException("Failed to set password for Keycloak user: " + userId, ex);
        }
    }
}
