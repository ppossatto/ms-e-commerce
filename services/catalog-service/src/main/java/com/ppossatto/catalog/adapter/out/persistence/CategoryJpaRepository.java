package com.ppossatto.catalog.adapter.out.persistence;

import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

interface CategoryJpaRepository extends JpaRepository<CategoryJpaEntity, UUID> {

    /**
     * Always in the same order, so that two requests never wait for each other. In SQL because the lock of Hibernate
     * (FOR NO KEY UPDATE) lets someone add a product at the same time.
     */
    @Query(nativeQuery = true, value = "SELECT * FROM category WHERE id IN (:ids) ORDER BY id FOR UPDATE")
    List<CategoryJpaEntity> lockAll(Collection<UUID> ids);

    boolean existsByParentId(UUID parentId);
}
