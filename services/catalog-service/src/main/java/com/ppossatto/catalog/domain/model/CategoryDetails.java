package com.ppossatto.catalog.domain.model;

/**
 * What the admin sees of a category.
 *
 * @param parent null in the first level
 * @param productCount products of any status in this category, without the ones of its subcategories
 */
public record CategoryDetails(Category category, Parent parent, long productCount) {

    public record Parent(String name, String slug) {}
}
