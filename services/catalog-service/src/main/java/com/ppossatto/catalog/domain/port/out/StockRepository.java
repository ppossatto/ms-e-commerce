package com.ppossatto.catalog.domain.port.out;

import com.ppossatto.catalog.domain.model.Stock;
import com.ppossatto.catalog.domain.model.StockAdjustment;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

public interface StockRepository {

    /**
     * Reads the stock and keeps everyone else from changing it until the transaction ends.
     * Empty when the product does not exist or is deleted.
     */
    Optional<Stock> lock(UUID productId);

    /** The same for several products. Only the ones that the store sells now: the others are left out. */
    Map<UUID, Stock> lockForSale(Set<UUID> productIds);

    /** The same for several products, also the ones that the store does not sell any more. */
    Map<UUID, Stock> lockAll(Set<UUID> productIds);

    /** Without a lock. Only the products that the store sells now. */
    Map<UUID, Stock> findForSale(Set<UUID> productIds);

    /** Only for a stock that this transaction locked. */
    void update(UUID productId, Stock stock);

    Optional<AppliedAdjustment> findAdjustment(UUID id);

    /** Throws BusinessRuleException when the id was used at the same moment for another product. */
    void addAdjustment(AppliedAdjustment applied);

    /** @param result the stock after the adjustment */
    record AppliedAdjustment(StockAdjustment adjustment, Stock result) {}
}
