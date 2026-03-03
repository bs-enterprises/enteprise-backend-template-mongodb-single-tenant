package com.bs_enterprises.enterprise_backend_template.repositories.impl;

import com.bs_enterprises.enterprise_backend_template.constants.MongoDBConstants;
import com.bs_enterprises.enterprise_backend_template.keys.DatabaseKeys;
import com.bs_enterprises.enterprise_backend_template.repositories.BaseMongoRepositoryContract;
import com.bs_enterprises.enterprise_backend_template.services.base.IndexingService;
import com.bs_enterprises.enterprise_backend_template.utils.QueryBuilderUtil;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.mongodb.core.FindAndModifyOptions;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.util.CollectionUtils;

import java.util.List;
import java.util.Map;

@RequiredArgsConstructor
@Slf4j
public abstract class BaseMongoRepository<T> implements BaseMongoRepositoryContract<T> {

    protected final MongoTemplate mongoTemplate;
    protected final IndexingService indexingService;

    /**
     * Concrete repo must provide entity class and collection name.
     */
    protected abstract Class<T> getEntityClass();

    protected abstract String getCollectionName();

    @Override
    public T create(T entity) {
        log.info("create called — entity='{}'", getEntityClass().getSimpleName());
        try {
            @SuppressWarnings("unchecked")
            T saved = mongoTemplate.insert(entity, getCollectionName());
            log.info("create completed — entity='{}'", getEntityClass().getSimpleName());
            return saved;
        } catch (Exception ex) {
            log.error("create failed — entity='{}', error={}",
                    getEntityClass().getSimpleName(), ex.getMessage(), ex);
            throw new IllegalStateException(DatabaseKeys.CREATION_FAILED);
        }
    }

    @Override
    public T create(T entity, String collectionName) {
        log.info("create called — entity='{}', collection='{}'", getEntityClass().getSimpleName(), collectionName);
        try {
            @SuppressWarnings("unchecked")
            T saved = mongoTemplate.insert(entity, collectionName);
            log.info("create completed — entity='{}', collection='{}'", getEntityClass().getSimpleName(), collectionName);
            return saved;
        } catch (Exception ex) {
            log.error("create failed — entity='{}', collection='{}', error={}",
                    getEntityClass().getSimpleName(), collectionName, ex.getMessage(), ex);
            throw new IllegalStateException(DatabaseKeys.CREATION_FAILED);
        }
    }

    @Override
    public T update(
            String id,
            Map<String, Object> updates
    ) {
        log.info(
                "update called — id='{}', entity='{}', fields={}",
                id,
                getEntityClass().getSimpleName(),
                updates == null ? "{}" : updates.keySet()
        );

        if (updates == null || updates.isEmpty()) {
            throw new IllegalStateException(DatabaseKeys.INVALID_UPDATE_PAYLOAD);
        }

        if (!indexingService.existsDocumentById(
                mongoTemplate,
                id,
                getCollectionName()
        )) {
            log.warn(
                    "update — id='{}': not found in collection='{}'",
                    id, getCollectionName()
            );
            throw new IllegalStateException(DatabaseKeys.RECORD_NOT_FOUND);
        }

        Query query = new Query(Criteria.where(MongoDBConstants.FIELD_ID).is(id));
        Update update = new Update();
        updates.forEach((key, value) -> {
            if (value == null) {
                update.unset(key);
            } else {
                update.set(key, value);
            }
        });

        try {
            FindAndModifyOptions options =
                    new FindAndModifyOptions().returnNew(true).upsert(false);

            T updated = mongoTemplate.findAndModify(
                    query,
                    update,
                    options,
                    getEntityClass(),
                    getCollectionName()
            );

            if (updated == null) {
                log.error(
                        "update — id='{}': findAndModify returned null for collection='{}'",
                        id, getCollectionName()
                );
                throw new IllegalStateException(DatabaseKeys.UPDATE_FAILED);
            }

            log.info(
                    "update completed — id='{}', entity='{}'",
                    id, getEntityClass().getSimpleName()
            );

            return updated;

        } catch (Exception ex) {
            log.error(
                    "update failed — id='{}', entity='{}', error={}",
                    id,
                    getEntityClass().getSimpleName(),
                    ex.getMessage(),
                    ex
            );
            throw new IllegalStateException(DatabaseKeys.UPDATE_FAILED);
        }
    }

    @Override
    public long bulkUpdateByFilters(
            Map<String, Object> filters,
            Map<String, Object> updates
    ) {
        log.info(
                "bulkUpdateByFilters called — entity='{}', filterKeys={}, updateKeys={}",
                getEntityClass().getSimpleName(),
                (filters == null ? "{}" : filters.keySet()),
                (updates == null ? "{}" : updates.keySet())
        );

        if (filters == null || filters.isEmpty()) {
            throw new IllegalStateException(DatabaseKeys.INVALID_QUERY_PARAMETERS);
        }

        if (updates == null || updates.isEmpty()) {
            throw new IllegalStateException(DatabaseKeys.INVALID_UPDATE_PAYLOAD);
        }

        Query query = QueryBuilderUtil.buildQuery(filters);
        Update update = new Update();
        updates.forEach(update::set);

        try {
            var result =
                    mongoTemplate.updateMulti(
                            query,
                            update,
                            getEntityClass(),
                            getCollectionName()
                    );

            long modified = result.getModifiedCount();

            log.info(
                    "bulkUpdateByFilters completed — collection='{}', modifiedCount={}",
                    getCollectionName(),
                    modified
            );

            return modified;

        } catch (Exception ex) {
            log.error(
                    "bulkUpdateByFilters failed — collection='{}', error={}",
                    getCollectionName(),
                    ex.getMessage(),
                    ex
            );
            throw new IllegalStateException(DatabaseKeys.UPDATE_FAILED);
        }
    }

    @Override
    public void delete(String id) {
        log.info("delete called — id='{}', entity='{}'", id, getEntityClass().getSimpleName());
        try {
            Query query = new Query(Criteria.where(MongoDBConstants.FIELD_ID).is(id));
            var result = mongoTemplate.remove(query, getEntityClass(), getCollectionName());

            if (result.getDeletedCount() == 0) {
                log.warn("delete — id='{}': not found in collection='{}'", id, getCollectionName());
            }

            log.info("delete completed — id='{}', entity='{}'",
                    id, getEntityClass().getSimpleName());
        } catch (Exception ex) {
            log.error("delete failed — id='{}', entity='{}', error={}",
                    id, getEntityClass().getSimpleName(), ex.getMessage(), ex);
            throw new IllegalStateException(DatabaseKeys.DELETE_FAILED);
        }
    }

    @Override
    public T getById(String id) {
        log.info("getById called — id='{}', entity='{}'", id, getEntityClass().getSimpleName());
        T found = mongoTemplate.findById(id, getEntityClass(), getCollectionName());
        log.info("getById completed — id='{}', entity='{}'", id, getEntityClass().getSimpleName());
        return found;
    }

    /**
     * Generic search using QueryBuilderUtil.buildQuery(searchParams).
     */
    @Override
    public Page<T> search(Map<String, Object> searchParams, int page, int size) {

        int safePage = Math.max(0, page);
        int safeSize = Math.min(Math.max(1, size), 100);

        log.info(
                "search called — page={}, size={}, params={}",
                safePage,
                safeSize,
                CollectionUtils.isEmpty(searchParams) ? "{}" : searchParams.keySet()
        );

        try {
            Query query = QueryBuilderUtil.buildQuery(searchParams);

            long total = mongoTemplate.count(query, getEntityClass(), getCollectionName());

            Pageable pageable = PageRequest.of(safePage, safeSize);
            query.with(pageable);

            List<T> items =
                    mongoTemplate.find(query, getEntityClass(), getCollectionName());

            log.info(
                    "search completed — totalMatches={}, returned={}, page={}, size={}",
                    total,
                    items.size(),
                    safePage,
                    safeSize
            );

            return new PageImpl<>(items, pageable, total);

        } catch (Exception ex) {
            log.error(
                    "search failed — error={}",
                    ex.getMessage(),
                    ex
            );
            throw new IllegalStateException(DatabaseKeys.INVALID_QUERY_PARAMETERS);
        }
    }

    @Override
    public long bulkDeleteByIds(List<String> ids) {
        log.info("bulkDeleteByIds called — entity='{}', idsCount={}",
                getEntityClass().getSimpleName(), (ids == null ? 0 : ids.size()));

        if (CollectionUtils.isEmpty(ids)) {
            log.warn("bulkDeleteByIds — empty ids provided for collection='{}'", getCollectionName());
            return 0L;
        }

        try {
            Query query = new Query(Criteria.where(MongoDBConstants.FIELD_ID).in(ids));
            var result = mongoTemplate.remove(query, getEntityClass(), getCollectionName());
            long deleted = result.getDeletedCount();

            log.info("bulkDeleteByIds completed — collection='{}', requested={}, deleted={}",
                    getCollectionName(), ids.size(), deleted);
            return deleted;
        } catch (Exception ex) {
            log.error("bulkDeleteByIds failed — collection='{}', error={}",
                    getCollectionName(), ex.getMessage(), ex);
            throw new IllegalStateException(DatabaseKeys.DELETE_FAILED);
        }
    }

    @Override
    public long bulkDeleteByFilters(Map<String, Object> filters) {
        log.info("bulkDeleteByFilters called — entity='{}', filterKeys={}",
                getEntityClass().getSimpleName(), CollectionUtils.isEmpty(filters) ? "{}" : filters.keySet());

        if (CollectionUtils.isEmpty(filters)) {
            log.warn("bulkDeleteByFilters — empty filters provided for collection='{}'", getCollectionName());
            throw new IllegalStateException(DatabaseKeys.INVALID_QUERY_PARAMETERS);
        }

        try {
            Query query = QueryBuilderUtil.buildQuery(filters);
            var result = mongoTemplate.remove(query, getEntityClass(), getCollectionName());
            long deleted = result.getDeletedCount();

            log.info("bulkDeleteByFilters completed — collection='{}', deleted={}",
                    getCollectionName(), deleted);
            return deleted;
        } catch (Exception ex) {
            log.error("bulkDeleteByFilters failed — collection='{}', error={}",
                    getCollectionName(), ex.getMessage(), ex);
            throw new IllegalStateException(DatabaseKeys.DELETE_FAILED);
        }
    }

    @Override
    public long countByFilters(Map<String, Object> filters) {
        log.info(
                "countByFilters called — collection='{}', filters={}",
                getCollectionName(),
                CollectionUtils.isEmpty(filters) ? "{}" : filters.keySet()
        );

        if (CollectionUtils.isEmpty(filters)) {
            log.warn("countByFilters — empty filters provided for collection='{}'", getCollectionName());
        }

        try {
            Query query = QueryBuilderUtil.buildQuery(filters);
            long count = mongoTemplate.count(query, getEntityClass(), getCollectionName());

            log.info(
                    "countByFilters completed — collection='{}', count={}",
                    getCollectionName(),
                    count
            );
            return count;
        } catch (Exception ex) {
            log.error(
                    "countByFilters failed — collection='{}', error={}",
                    getCollectionName(),
                    ex.getMessage(),
                    ex
            );
            throw new IllegalStateException(DatabaseKeys.COUNT_FAILED);
        }
    }

}
