package com.ppossatto.catalog.adapter.out.persistence;

import com.ppossatto.catalog.domain.model.Stock;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.util.UUID;

@Entity
@Table(name = "stock")
class StockJpaEntity {

    @Id
    private UUID productId;

    private int onHand;
    private int reserved;

    /** Null until it is saved: this is how Spring Data knows that the stock is new. */
    @Version
    private Long version;

    protected StockJpaEntity() {}

    StockJpaEntity(UUID productId, int onHand) {
        this.productId = productId;
        this.onHand = onHand;
    }

    UUID getProductId() {
        return productId;
    }

    void change(Stock stock) {
        this.onHand = stock.onHand();
        this.reserved = stock.reserved();
    }

    Stock toDomain() {
        return new Stock(onHand, reserved);
    }
}
