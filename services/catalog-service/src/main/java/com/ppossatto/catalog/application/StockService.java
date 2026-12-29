package com.ppossatto.catalog.application;

import com.ppossatto.catalog.domain.model.BusinessRuleException;
import com.ppossatto.catalog.domain.model.NotFoundException;
import com.ppossatto.catalog.domain.model.Stock;
import com.ppossatto.catalog.domain.model.StockAdjustment;
import com.ppossatto.catalog.domain.port.in.AdjustStockUseCase;
import com.ppossatto.catalog.domain.port.out.StockRepository;
import com.ppossatto.catalog.domain.port.out.StockRepository.AppliedAdjustment;
import com.ppossatto.catalog.domain.port.out.Transactions;
import java.util.Optional;

public class StockService implements AdjustStockUseCase {

    private final StockRepository repository;
    private final Transactions transactions;

    public StockService(StockRepository repository, Transactions transactions) {
        this.repository = repository;
        this.transactions = transactions;
    }

    @Override
    public Stock adjust(StockAdjustment adjustment) {
        return transactions.run(() -> {
            // The lock comes first: a request repeated at the same time waits here, and then finds the first one
            Stock stock = repository
                    .lock(adjustment.productId())
                    .orElseThrow(() -> new NotFoundException("Product not found"));
            Optional<AppliedAdjustment> first = repository.findAdjustment(adjustment.id());
            if (first.isPresent()) {
                return firstResult(first.get(), adjustment);
            }
            Stock result = stock.adjust(adjustment.delta());
            repository.update(adjustment.productId(), result);
            repository.addAdjustment(new AppliedAdjustment(adjustment, result));
            return result;
        });
    }

    private static Stock firstResult(AppliedAdjustment first, StockAdjustment adjustment) {
        if (!adjustment.repeats(first.adjustment())) {
            throw new BusinessRuleException("This Idempotency-Key belongs to another adjustment");
        }
        return first.result();
    }
}
