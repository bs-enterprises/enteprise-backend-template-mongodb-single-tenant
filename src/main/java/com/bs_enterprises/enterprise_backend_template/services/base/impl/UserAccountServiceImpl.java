package com.bs_enterprises.enterprise_backend_template.services.base.impl;

import com.bs_enterprises.enterprise_backend_template.constants.MongoDBConstants;
import com.bs_enterprises.enterprise_backend_template.keys.DatabaseKeys;
import com.bs_enterprises.enterprise_backend_template.keys.ExecutionKeys;
import com.bs_enterprises.enterprise_backend_template.models.users.KeycloakUserModel;
import com.bs_enterprises.enterprise_backend_template.models.users.LoadedArtifacts;
import com.bs_enterprises.enterprise_backend_template.models.users.UserSecrets;
import com.bs_enterprises.enterprise_backend_template.repositories.GenericMongoRepository;
import com.bs_enterprises.enterprise_backend_template.services.base.IndexingService;
import com.bs_enterprises.enterprise_backend_template.services.base.KeycloakUserService;
import com.bs_enterprises.enterprise_backend_template.services.base.UserAccountService;
import com.bs_enterprises.enterprise_backend_template.services.base.UserSecretService;
import com.bs_enterprises.enterprise_backend_template.utils.SnowflakeIdGeneratorUtil;
import io.micrometer.common.util.StringUtils;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.stereotype.Component;

import java.security.SecureRandom;
import java.util.*;

@Component
@RequiredArgsConstructor
@Slf4j
public class UserAccountServiceImpl implements UserAccountService {

    private final KeycloakUserService keycloakUserService;
    private final IndexingService indexingService;
    private final UserSecretService userSecretService;
    private final GenericMongoRepository<KeycloakUserModel> keycloakUserRepository;
    private final MongoTemplate mongoTemplate;

    @Override
    public String prepareAndValidateIdentifiers(String userId,
                                                String email,
                                                String phone,
                                                List<String> companyIds,
                                                boolean companyRequired) {
        String id = userId;
        if (id == null || id.isBlank()) {
            id = String.valueOf(SnowflakeIdGeneratorUtil.generateId());
            log.info("Generated id='{}'", id);
        }

        // uid uniqueness
        if (indexingService.isValueExists(mongoTemplate, id, MongoDBConstants.INDEX_UIDS)) {
            log.warn("{} — id='{}'", ExecutionKeys.USER_ID_ALREADY_EXISTS, id);
            throw new IllegalArgumentException(ExecutionKeys.USER_ID_ALREADY_EXISTS);
        }

        // email uniqueness
        if (!StringUtils.isBlank(email)) {
            if (indexingService.isValueExists(mongoTemplate, email, MongoDBConstants.INDEX_EMAILS)) {
                log.warn("{} — email='{}'", ExecutionKeys.EMAIL_ALREADY_EXISTS, email);
                throw new IllegalArgumentException(ExecutionKeys.EMAIL_ALREADY_EXISTS);
            }
        }

        // phone uniqueness
        if (!StringUtils.isBlank(phone)) {
            if (indexingService.isValueExists(mongoTemplate, phone, MongoDBConstants.INDEX_MOBILES)) {
                log.warn("{} — phone='{}'", ExecutionKeys.PHONE_ALREADY_EXISTS, phone);
                throw new IllegalArgumentException(ExecutionKeys.PHONE_ALREADY_EXISTS);
            }
        }

        // validate companies if required or if provided
        if ((companyRequired || (companyIds != null && !companyIds.isEmpty()))
                && !indexingService.existsAllDocumentsByIds(mongoTemplate, companyIds, MongoDBConstants.COLLECTION_COMPANIES)) {
            log.warn("{} — companyIds='{}'", ExecutionKeys.COMPANY_NOT_FOUND, companyIds);
            throw new IllegalArgumentException(ExecutionKeys.COMPANY_NOT_FOUND);
        }

        return id;
    }

    @Override
    public void provisionNewUser(KeycloakUserModel kcUser) {
        Objects.requireNonNull(kcUser, "kcUser required");

        // create in Keycloak
        log.info("Creating user in Keycloak username='{}'", kcUser.getUsername());
        String keycloakUserId = keycloakUserService.createUser(kcUser);
        log.info("Keycloak created id='{}' for local id='{}'", keycloakUserId, kcUser.getId());

        // persist KC model via repository
        keycloakUserRepository.create(kcUser);

        // persist secrets
        UserSecrets secrets = new UserSecrets(kcUser.getId(), keycloakUserId);
        userSecretService.create(secrets);

        // Set a random temporary password — user will be forced to change it on first login
        try {
            String randomPassword = generateRandomPassword();
            setPassword(keycloakUserId, randomPassword);
            log.info("Random password set for user id='{}' — UPDATE_PASSWORD action will be enforced on login", kcUser.getId());
        } catch (Exception e) {
            log.warn("Failed to set random password for user id='{}': {}", kcUser.getId(), e.getMessage());
        }

        // create indices: uid, email, phone
        indexingService.createIndexEntry(mongoTemplate, kcUser.getId(), MongoDBConstants.INDEX_UIDS);
        if (!StringUtils.isBlank(kcUser.getEmail()))
            indexingService.createIndexEntry(mongoTemplate, kcUser.getEmail(), MongoDBConstants.INDEX_EMAILS);
        if (!StringUtils.isBlank(kcUser.getPhone()))
            indexingService.createIndexEntry(mongoTemplate, kcUser.getPhone(), MongoDBConstants.INDEX_MOBILES);
    }

    @Override
    public LoadedArtifacts loadArtifacts(String userId) {
        Objects.requireNonNull(userId);

        UserSecrets secrets = userSecretService.getById(userId);
        if (secrets == null)
            throw new IllegalStateException(DatabaseKeys.RECORD_NOT_FOUND + ": UserSecrets not found for id: " + userId);

        KeycloakUserModel kcUser = keycloakUserRepository.getById(userId);
        if (kcUser == null)
            throw new IllegalStateException(DatabaseKeys.RECORD_NOT_FOUND + ": KeycloakUserModel not found for id: " + userId);

        return new LoadedArtifacts(kcUser, secrets);
    }

    @Override
    public KeycloakUserModel updateUser(String userId,
                                        Map<String, Object> updates,
                                        List<String> allowedKeys) {

        Objects.requireNonNull(userId);
        Objects.requireNonNull(updates);

        // load artifacts
        UserSecrets secrets = userSecretService.getById(userId);
        if (secrets == null) {
            log.info("UserSecrets not found for id='{}'", userId);
            throw new IllegalStateException(DatabaseKeys.RECORD_NOT_FOUND);
        }

        KeycloakUserModel kcUser = keycloakUserRepository.getById(userId);
        if (kcUser == null) {
            log.info("KeycloakUserModel not found for id='{}'", userId);
            throw new IllegalStateException(DatabaseKeys.RECORD_NOT_FOUND);
        }

        // track old unique values
        String oldEmail = kcUser.getEmail();
        String oldPhone = kcUser.getPhone();

        // Prepare kcUpdate map for repository update (findAndModify)
        Map<String, Object> kcUpdates = new HashMap<>();

        for (Map.Entry<String, Object> e : updates.entrySet()) {
            String k = e.getKey();
            Object v = e.getValue();

            switch (k) {
                case "firstName" -> {
                    String newFirst = v == null ? null : String.valueOf(v);
                    if (!Objects.equals(newFirst, kcUser.getFirstName())) {
                        kcUser.setFirstName(newFirst);
                        kcUpdates.put("firstName", newFirst);
                    }
                }

                case "lastName" -> {
                    String newLast = v == null ? null : String.valueOf(v);
                    if (!Objects.equals(newLast, kcUser.getLastName())) {
                        kcUser.setLastName(newLast);
                        kcUpdates.put("lastName", newLast);
                    }
                }

                case "email" -> {
                    String newEmail = v == null ? null : String.valueOf(v).trim();
                    if (!Objects.equals(newEmail, oldEmail)) {
                        kcUser.setEmail(newEmail);
                        kcUpdates.put("email", newEmail);
                    }
                }

                case "phone" -> {
                    String newPhone = v == null ? null : String.valueOf(v).trim();
                    if (!Objects.equals(newPhone, oldPhone)) {
                        kcUser.setPhone(newPhone);
                        kcUpdates.put("phone", newPhone);
                    }
                }

                case "enabled" -> {
                    Boolean newEnabled;
                    if (v instanceof Boolean b) newEnabled = b;
                    else newEnabled = Boolean.valueOf(String.valueOf(v));
                    if (newEnabled != kcUser.isEnabled()) {
                        kcUser.setEnabled(newEnabled);
                        kcUpdates.put("enabled", newEnabled);
                    }
                }

                case "emailVerified" -> {
                    Boolean newEmailVerified;
                    if (v instanceof Boolean b) newEmailVerified = b;
                    else newEmailVerified = Boolean.valueOf(String.valueOf(v));
                    if (newEmailVerified != kcUser.isEmailVerified()) {
                        kcUser.setEmailVerified(newEmailVerified);
                        kcUpdates.put("emailVerified", newEmailVerified);
                    }
                }

                case "companyIds" -> {
                    if (v instanceof Collection<?> collection) {
                        @SuppressWarnings("unchecked")
                        Collection<String> ids = (Collection<String>) collection;
                        if (!ids.isEmpty() && !indexingService.existsAllDocumentsByIds(mongoTemplate, List.copyOf(ids), MongoDBConstants.COLLECTION_COMPANIES)) {
                            log.warn("updateUser — id='{}': some companyIds not found {}", userId, ids);
                            throw new IllegalArgumentException(ExecutionKeys.COMPANY_NOT_FOUND);
                        }
                        kcUpdates.put("companyIds", List.copyOf(ids));
                    } else {
                        log.warn("updateUser — id='{}': companyIds must be a collection, got={}", userId,
                                v == null ? "null" : v.getClass().getName());
                        throw new IllegalStateException(DatabaseKeys.INVALID_UPDATE_PAYLOAD);
                    }
                }

                default -> {
                    log.warn("updateUser — id='{}': ignoring unsupported field '{}'", userId, k);
                }
            }
        }

        // update Keycloak (use stored keycloak id)
        String keycloakUserId = secrets.getKeycloakUserId();
        keycloakUserService.updateUser(keycloakUserId, kcUser);

        // update indices for email/phone
        String newEmail = kcUser.getEmail();
        String newPhone = kcUser.getPhone();

        if (!Objects.equals(oldEmail, newEmail)) {
            if (oldEmail != null && !oldEmail.isBlank())
                indexingService.deleteIndexEntry(mongoTemplate, oldEmail, MongoDBConstants.INDEX_EMAILS);
            if (newEmail != null && !newEmail.isBlank())
                indexingService.createIndexEntry(mongoTemplate, newEmail, MongoDBConstants.INDEX_EMAILS);
        }

        if (!Objects.equals(oldPhone, newPhone)) {
            if (oldPhone != null && !oldPhone.isBlank())
                indexingService.deleteIndexEntry(mongoTemplate, oldPhone, MongoDBConstants.INDEX_MOBILES);
            if (newPhone != null && !newPhone.isBlank())
                indexingService.createIndexEntry(mongoTemplate, newPhone, MongoDBConstants.INDEX_MOBILES);
        }

        // persist changes to KeycloakUserModel via repository update if kcUpdates present
        if (!kcUpdates.isEmpty()) {
            keycloakUserRepository.update(userId, kcUpdates);
        }

        // return fresh model
        return keycloakUserRepository.getById(userId);
    }

    @Override
    public void deleteUser(String userId) {
        Objects.requireNonNull(userId);
        UserSecrets secrets = userSecretService.getById(userId);
        if (secrets == null) {
            log.warn("UserSecrets not found for id='{}'", userId);
            throw new IllegalStateException(ExecutionKeys.USER_NOT_FOUND);
        }
        String keycloakUserId = secrets.getKeycloakUserId();

        // attempt delete in Keycloak
        try {
            keycloakUserService.deleteUser(keycloakUserId);
        } catch (Exception ex) {
            log.error("Failed to delete user in Keycloak for keycloakId={}: {}", keycloakUserId, ex.getMessage(), ex);
            throw new IllegalStateException(DatabaseKeys.DELETE_FAILED);
        }

        // fetch kcUser to know email/phone
        KeycloakUserModel kcUser = null;
        try {
            kcUser = keycloakUserRepository.getById(userId);
        } catch (Exception ignored) { /* may be missing */ }

        // delete indices (guarded)
        try {
            indexingService.deleteIndexEntry(mongoTemplate, userId, MongoDBConstants.INDEX_UIDS);
            if (kcUser != null && kcUser.getEmail() != null)
                indexingService.deleteIndexEntry(mongoTemplate, kcUser.getEmail(), MongoDBConstants.INDEX_EMAILS);
            if (kcUser != null && kcUser.getPhone() != null)
                indexingService.deleteIndexEntry(mongoTemplate, kcUser.getPhone(), MongoDBConstants.INDEX_MOBILES);
        } catch (Exception ex) {
            log.warn("Failed to delete indices for id={}: {}", userId, ex.getMessage(), ex);
        }

        // delete documents via repository (ignore not-found)
        try {
            keycloakUserRepository.delete(userId);
        } catch (Exception ignored) { /* ignore */ }

        userSecretService.delete(userId);
    }

    @Override
    public void setPassword(String keycloakUserId, String password) {
        Objects.requireNonNull(keycloakUserId, "userId is required");
        Objects.requireNonNull(password, "password is required");

        if (password.isBlank()) {
            throw new IllegalArgumentException("Password cannot be blank");
        }

        log.info("Setting password for user id='{}'", keycloakUserId);

        try {
            keycloakUserService.setPassword(null, keycloakUserId, password, true);
            log.info("Password set successfully for user id='{}'", keycloakUserId);
        } catch (Exception e) {
            log.error("Failed to set password for user id='{}': {}", keycloakUserId, e.getMessage(), e);
            throw new IllegalStateException("Failed to set password: " + e.getMessage(), e);
        }
    }

    /**
     * Generates a cryptographically random password.
     */
    private String generateRandomPassword() {
        final String UPPER = "ABCDEFGHIJKLMNOPQRSTUVWXYZ";
        final String LOWER = "abcdefghijklmnopqrstuvwxyz";
        final String DIGITS = "0123456789";
        final String SPECIAL = "!@#$%^&*";

        SecureRandom random = new SecureRandom();
        List<Character> chars = new ArrayList<>();

        for (int i = 0; i < 4; i++) chars.add(UPPER.charAt(random.nextInt(UPPER.length())));
        for (int i = 0; i < 4; i++) chars.add(LOWER.charAt(random.nextInt(LOWER.length())));
        for (int i = 0; i < 3; i++) chars.add(DIGITS.charAt(random.nextInt(DIGITS.length())));
        for (int i = 0; i < 2; i++) chars.add(SPECIAL.charAt(random.nextInt(SPECIAL.length())));

        Collections.shuffle(chars, random);

        StringBuilder password = new StringBuilder(chars.size());
        for (char c : chars) password.append(c);

        log.debug("Random password generated (length={})", password.length());
        return password.toString();
    }
}
