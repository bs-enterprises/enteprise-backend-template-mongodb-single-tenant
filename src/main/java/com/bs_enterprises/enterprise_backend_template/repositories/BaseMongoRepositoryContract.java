package com.bs_enterprises.enterprise_backend_template.repositories;

import org.springframework.data.domain.Page;

import java.util.List;
import java.util.Map;

public interface BaseMongoRepositoryContract<T> {

    T create(T entity);

    T create(T entity, String collectionName);

    T update(String id, Map<String, Object> updates);

    long bulkUpdateByFilters(
            Map<String, Object> filters,
            Map<String, Object> updates
    );

    void delete(String id);

    T getById(String id);

    Page<T> search(Map<String, Object> searchParams, int page, int size);

    long bulkDeleteByIds(List<String> ids);

    long bulkDeleteByFilters(Map<String, Object> filters);

    long countByFilters(Map<String, Object> filters);
}
