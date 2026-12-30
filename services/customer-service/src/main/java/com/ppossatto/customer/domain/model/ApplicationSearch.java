package com.ppossatto.customer.domain.model;

/**
 * What the admin looks for. The text and the status can be null.
 *
 * @param text part of the store name or the NIF
 * @param page from 0
 */
public record ApplicationSearch(String text, ApplicationStatus status, int page, int size) {}
