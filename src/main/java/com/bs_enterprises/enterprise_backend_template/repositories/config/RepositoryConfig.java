package com.bs_enterprises.enterprise_backend_template.repositories.config;

import com.bs_enterprises.enterprise_backend_template.constants.MongoDBConstants;
import com.bs_enterprises.enterprise_backend_template.models.users.KeycloakUserModel;
import com.bs_enterprises.enterprise_backend_template.models.users.UserSecrets;
import com.bs_enterprises.enterprise_backend_template.repositories.GenericMongoRepository;
import com.bs_enterprises.enterprise_backend_template.services.base.IndexingService;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.mongodb.core.MongoTemplate;

@Configuration
public class RepositoryConfig {

    @Bean("keycloakUserRepository")
    public GenericMongoRepository<KeycloakUserModel> keycloakUserRepository(
            MongoTemplate mongoTemplate,
            IndexingService indexingService
    ) {
        return new GenericMongoRepository<>(
                KeycloakUserModel.class,
                MongoDBConstants.COLLECTION_USERS,
                mongoTemplate,
                indexingService
        );
    }

    @Bean("userSecretsRepository")
    public GenericMongoRepository<UserSecrets> userSecretsRepository(
            MongoTemplate mongoTemplate,
            IndexingService indexingService
    ) {
        return new GenericMongoRepository<>(
                UserSecrets.class,
                MongoDBConstants.COLLECTION_USER_SECRETS,
                mongoTemplate,
                indexingService
        );
    }

}
