package com.ppossatto.catalog.domain.model;

public enum StoreSort {
    /** The best match of the text first. Without text, the same as NEWEST. */
    RELEVANCE,
    NEWEST,
    PRICE_ASC,
    PRICE_DESC,
    /** The best rated first, and the products without reviews at the end. */
    RATING
}
