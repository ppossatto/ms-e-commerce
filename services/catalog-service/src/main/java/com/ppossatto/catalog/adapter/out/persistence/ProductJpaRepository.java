package com.ppossatto.catalog.adapter.out.persistence;

import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

interface ProductJpaRepository extends JpaRepository<ProductJpaEntity, UUID> {

    @Query(nativeQuery = true, value = "SELECT * FROM product WHERE id = :id AND deleted_at IS NULL FOR UPDATE")
    Optional<ProductJpaEntity> lock(UUID id);
}
