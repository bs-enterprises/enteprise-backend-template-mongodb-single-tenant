package com.bs_enterprises.enterprise_backend_template.services.base;

import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public interface IndexingService {

    void createIndexEntry(MongoTemplate mongoTemplate, String value, String collectionName);

    boolean isValueExists(MongoTemplate mongoTemplate, String value, String collectionName);

    void deleteIndexEntry(MongoTemplate mongoTemplate, String value, String collectionName);

    long countDocumentsInCollection(MongoTemplate mongoTemplate, String collectionName);

    boolean existsDocumentById(MongoTemplate mongoTemplate, String id, String collectionName);

    boolean existsAllDocumentsByIds(
            MongoTemplate mongoTemplate,
            List<String> ids,
            String collectionName
    );
}
