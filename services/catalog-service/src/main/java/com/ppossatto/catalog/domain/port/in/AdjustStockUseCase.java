package com.ppossatto.catalog.domain.port.in;

import com.ppossatto.catalog.domain.model.Stock;
import com.ppossatto.catalog.domain.model.StockAdjustment;

public interface AdjustStockUseCase {

    /** Returns the stock after the adjustment. A repeated id changes nothing and returns the first result. */
    Stock adjust(StockAdjustment adjustment);
}
