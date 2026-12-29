package com.ppossatto.catalog.domain.port.out;

import com.ppossatto.catalog.domain.model.Stock;
import com.ppossatto.catalog.domain.model.StockAdjustment;
import java.util.Optional;
import java.util.UUID;

public interface StockRepository {

    /**
     * Reads the stock and keeps everyone else from changing it until the transaction ends.
     * Empty when the product does not exist or is deleted.
     */
    Optional<Stock> lock(UUID productId);

    void update(UUID productId, Stock stock);

    Optional<AppliedAdjustment> findAdjustment(UUID id);

    /** Throws BusinessRuleException when the id was used at the same moment for another product. */
    void addAdjustment(AppliedAdjustment applied);

    /** @param result the stock after the adjustment */
    record AppliedAdjustment(StockAdjustment adjustment, Stock result) {}
}
