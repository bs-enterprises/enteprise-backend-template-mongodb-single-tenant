package com.bs_enterprises.enterprise_backend_template.repositories;

import com.bs_enterprises.enterprise_backend_template.repositories.impl.BaseMongoRepository;
import com.bs_enterprises.enterprise_backend_template.services.base.IndexingService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.mongodb.core.MongoTemplate;

/**
 * Generic concrete repository — supply entityClass + collectionName at construction time.
 */
@Slf4j
public class GenericMongoRepository<T> extends BaseMongoRepository<T> {

    private final Class<T> entityClass;
    private final String collectionName;

    public GenericMongoRepository(
            Class<T> entityClass,
            String collectionName,
            MongoTemplate mongoTemplate,
            IndexingService indexingService
    ) {
        super(mongoTemplate, indexingService);
        this.entityClass = entityClass;
        this.collectionName = collectionName;
    }

    @Override
    protected Class<T> getEntityClass() {
        log.debug("getEntityClass called — returning {}, for collection: {}", entityClass, collectionName);
        return entityClass;
    }

    @Override
    protected String getCollectionName() {
        return collectionName;
    }
}
