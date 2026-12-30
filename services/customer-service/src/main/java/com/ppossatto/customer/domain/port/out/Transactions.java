package com.ppossatto.customer.domain.port.out;

import java.util.function.Supplier;

/** Lets a use case do several changes as one, without knowing Spring. */
public interface Transactions {

    /** Commits when the work ends, and undoes everything when it throws. */
    <T> T run(Supplier<T> work);
}
