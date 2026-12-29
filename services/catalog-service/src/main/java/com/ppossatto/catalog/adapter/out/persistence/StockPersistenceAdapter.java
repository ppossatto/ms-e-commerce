package com.ppossatto.catalog.adapter.out.persistence;

import static java.util.stream.Collectors.toMap;

import com.ppossatto.catalog.domain.model.BusinessRuleException;
import com.ppossatto.catalog.domain.model.Stock;
import com.ppossatto.catalog.domain.model.StockAdjustment;
import com.ppossatto.catalog.domain.port.out.StockRepository;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

@Component
class StockPersistenceAdapter implements StockRepository {

    private final StockJpaRepository jpa;
    private final JdbcClient db;

    StockPersistenceAdapter(StockJpaRepository jpa, JdbcClient db) {
        this.jpa = jpa;
        this.db = db;
    }

    @Override
    public Optional<Stock> lock(UUID productId) {
        return jpa.lock(productId).map(StockJpaEntity::toDomain);
    }

    @Override
    public Map<UUID, Stock> lockForSale(Set<UUID> productIds) {
        return byProduct(jpa.lockForSale(productIds));
    }

    @Override
    public Map<UUID, Stock> lockAll(Set<UUID> productIds) {
        return byProduct(jpa.lockAll(productIds));
    }

    @Override
    public Map<UUID, Stock> findForSale(Set<UUID> productIds) {
        return byProduct(jpa.findForSale(productIds));
    }

    private static Map<UUID, Stock> byProduct(List<StockJpaEntity> stocks) {
        return stocks.stream().collect(toMap(StockJpaEntity::getProductId, StockJpaEntity::toDomain));
    }

    @Override
    public void update(UUID productId, Stock stock) {
        StockJpaEntity entity = jpa.findById(productId).orElseThrow();
        entity.change(stock);
        jpa.saveAndFlush(entity);
    }

    @Override
    public Optional<AppliedAdjustment> findAdjustment(UUID id) {
        return db.sql("SELECT * FROM stock_adjustment WHERE id = ?")
                .param(id)
                .query((row, number) -> new AppliedAdjustment(
                        new StockAdjustment(
                                id,
                                row.getObject("product_id", UUID.class),
                                row.getInt("delta"),
                                row.getString("reason"),
                                row.getObject("adjusted_by", UUID.class)),
                        new Stock(row.getInt("on_hand"), row.getInt("reserved"))))
                .optional();
    }

    @Override
    public void addAdjustment(AppliedAdjustment applied) {
        StockAdjustment adjustment = applied.adjustment();
        try {
            db.sql("""
                       INSERT INTO stock_adjustment (id, product_id, delta, reason, adjusted_by, on_hand, reserved)
                       VALUES (?, ?, ?, ?, ?, ?, ?)
                       """)
                    .params(
                            adjustment.id(),
                            adjustment.productId(),
                            adjustment.delta(),
                            adjustment.reason(),
                            adjustment.adjustedBy(),
                            applied.result().onHand(),
                            applied.result().reserved())
                    .update();
        } catch (DuplicateKeyException e) {
            throw new BusinessRuleException("This Idempotency-Key belongs to another adjustment");
        }
    }
}
