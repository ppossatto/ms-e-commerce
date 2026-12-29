package com.ppossatto.catalog.adapter.out.persistence;

import java.util.Collection;
import java.util.List;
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

    /** Always in the same order, so that two orders with the same products never wait for each other. */
    @Query(nativeQuery = true, value = """
            SELECT s.* FROM stock s JOIN product p ON p.id = s.product_id
            WHERE s.product_id IN (:productIds) AND p.status = 'ACTIVE' AND p.deleted_at IS NULL
            ORDER BY s.product_id
            FOR UPDATE OF s
            """)
    List<StockJpaEntity> lockForSale(Collection<UUID> productIds);

    @Query(
            nativeQuery = true,
            value = "SELECT * FROM stock WHERE product_id IN (:productIds) ORDER BY product_id FOR UPDATE")
    List<StockJpaEntity> lockAll(Collection<UUID> productIds);

    @Query(nativeQuery = true, value = """
            SELECT s.* FROM stock s JOIN product p ON p.id = s.product_id
            WHERE s.product_id IN (:productIds) AND p.status = 'ACTIVE' AND p.deleted_at IS NULL
            """)
    List<StockJpaEntity> findForSale(Collection<UUID> productIds);
}
