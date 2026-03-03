package com.bs_enterprises.enterprise_backend_template.controllers;

import com.bs_enterprises.enterprise_backend_template.models.responses.ApiResponse;
import com.bs_enterprises.enterprise_backend_template.repositories.BaseCrudService;
import com.bs_enterprises.enterprise_backend_template.services.common.MessageUtils;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;

import java.util.List;
import java.util.Map;

@RequiredArgsConstructor
public abstract class AbstractCrudController<E, C>
        implements BaseCrudController<E, C> {

    protected final BaseCrudService<E> service;
    protected final MessageUtils messageUtils;
    protected final ObjectMapper objectMapper;

    // ---- hooks for child controllers ----
    protected abstract String createdKey();
    protected abstract String updatedKey();
    protected abstract String fetchedKey();
    protected abstract String listedKey();
    protected abstract String deletedKey();
    protected abstract String bulkUpdatedKey();
    protected abstract String bulkDeletedKey();

    protected abstract E createFromCarrier(C carrier);

    // ---------------- CREATE ----------------
    @Override
    public ApiResponse<E> create(C carrier) {
        E created = createFromCarrier(carrier);

        return ApiResponse.success(
                createdKey(),
                messageUtils.getMessageFromCode(createdKey()),
                created
        );
    }

    // ---------------- UPDATE ----------------
    @Override
    public ApiResponse<E> update(String id, Map<String, Object> updates) {
        E updated = service.update(id, updates);

        return ApiResponse.success(
                updatedKey(),
                messageUtils.getMessageFromCode(updatedKey()),
                updated
        );
    }

    // ---------------- GET BY ID ----------------
    @Override
    public ApiResponse<E> getById(String id) {
        E data = service.getById(id);

        return ApiResponse.success(
                fetchedKey(),
                messageUtils.getMessageFromCode(fetchedKey()),
                data
        );
    }

    // ---------------- SEARCH ----------------
    @Override
    public ApiResponse<Page<E>> search(
            Map<String, Object> searchParams,
            int page,
            int size
    ) {
        Page<E> result = service.search(searchParams, page, size);

        return ApiResponse.success(
                listedKey(),
                messageUtils.getMessageFromCode(listedKey()),
                result
        );
    }

    // ---------------- DELETE ----------------
    @Override
    public ApiResponse<Void> delete(String id) {
        service.delete(id);

        return ApiResponse.success(
                deletedKey(),
                messageUtils.getMessageFromCode(deletedKey())
        );
    }

    // ---------------- BULK UPDATE ----------------
    @Override
    public ApiResponse<Long> bulkUpdate(Map<String, Object> request) {
        Map<String, Object> filters = objectMapper.convertValue(
                request.get("filters"),
                new TypeReference<Map<String, Object>>() {}
        );

        Map<String, Object> updates = objectMapper.convertValue(
                request.get("updates"),
                new TypeReference<Map<String, Object>>() {}
        );

        long count = service.bulkUpdateByFilters(filters, updates);

        return ApiResponse.success(
                bulkUpdatedKey(),
                messageUtils.getMessageFromCode(bulkUpdatedKey()),
                count
        );
    }

    // ---------------- BULK DELETE BY IDS ----------------
    @Override
    public ApiResponse<Long> bulkDeleteByIds(List<String> ids) {
        long count = service.bulkDeleteByIds(ids);

        return ApiResponse.success(
                bulkDeletedKey(),
                messageUtils.getMessageFromCode(bulkDeletedKey()),
                count
        );
    }

    // ---------------- BULK DELETE BY FILTERS ----------------
    @Override
    public ApiResponse<Long> bulkDeleteByFilters(
            Map<String, Object> filters
    ) {
        long count = service.bulkDeleteByFilters(filters);

        return ApiResponse.success(
                bulkDeletedKey(),
                messageUtils.getMessageFromCode(bulkDeletedKey()),
                count
        );
    }
}
