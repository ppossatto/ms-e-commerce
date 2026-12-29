package com.ppossatto.catalog.adapter.out.persistence;

import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

interface StockJpaRepository extends JpaRepository<StockJpaEntity, UUID> {

    /** Only the row of the stock: someone can edit the product at the same time. */
    @Query(nativeQuery = true, value = """
            SELECT s.* FROM stock s JOIN product p ON p.id = s.product_id
            WHERE s.product_id = :productId AND p.deleted_at IS NULL
            FOR UPDATE OF s
            """)
    Optional<StockJpaEntity> lock(UUID productId);
}
