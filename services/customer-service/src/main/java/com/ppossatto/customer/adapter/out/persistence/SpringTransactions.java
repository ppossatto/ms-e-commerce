package com.ppossatto.customer.adapter.out.persistence;

import com.ppossatto.customer.domain.port.out.Transactions;
import java.util.function.Supplier;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
class SpringTransactions implements Transactions {

    @Override
    @Transactional
    public <T> T run(Supplier<T> work) {
        return work.get();
    }
}
