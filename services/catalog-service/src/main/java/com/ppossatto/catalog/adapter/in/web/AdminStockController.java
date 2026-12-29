package com.ppossatto.catalog.adapter.in.web;

import com.ppossatto.catalog.adapter.in.web.api.AdminProductStockApi;
import com.ppossatto.catalog.adapter.in.web.api.model.Stock;
import com.ppossatto.catalog.adapter.in.web.api.model.StockAdjustmentRequest;
import com.ppossatto.catalog.domain.model.StockAdjustment;
import com.ppossatto.catalog.domain.port.in.AdjustStockUseCase;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
class AdminStockController implements AdminProductStockApi {

    private final AdjustStockUseCase adjustStock;
    private final CurrentUser currentUser;

    AdminStockController(AdjustStockUseCase adjustStock, CurrentUser currentUser) {
        this.adjustStock = adjustStock;
        this.currentUser = currentUser;
    }

    @Override
    public ResponseEntity<Stock> adjustProductStock(
            UUID productId, UUID idempotencyKey, StockAdjustmentRequest request) {
        // OpenAPI 3.0 cannot say "any number but 0" in a way that the generator understands
        if (request.delta() == 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "delta cannot be 0");
        }
        var stock = adjustStock.adjust(
                new StockAdjustment(idempotencyKey, productId, request.delta(), request.reason(), currentUser.id()));
        return ResponseEntity.ok(new Stock(stock.onHand(), stock.reserved(), stock.available()));
    }
}
