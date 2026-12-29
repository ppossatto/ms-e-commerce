package com.ppossatto.catalog.domain.model;

import java.text.Normalizer;
import java.util.Locale;
import java.util.Objects;
import java.util.UUID;

/**
 * A category of the store, in two levels at most (ADR 0002).
 *
 * @param parentId null in the first level
 * @param description null when it has none
 */
public record Category(
        UUID id, UUID parentId, String name, String slug, String description, CategoryStatus status, long version) {

    public Category {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(status, "status");
        Objects.requireNonNull(slug, "slug");
        name = name.strip();
        description = description == null || description.isBlank() ? null : description.strip();
    }

    /** Without a slug, it is made from the name. */
    public static Category create(UUID parentId, String name, String slug, String description, CategoryStatus status) {
        return new Category(
                UUID.randomUUID(), parentId, name, slug == null ? slugFrom(name) : slug, description, status, 0);
    }

    /** @param parent the category with {@link #parentId()}, or null when it does not exist */
    public void checkParent(Category parent) {
        if (parentId == null) {
            return;
        }
        if (parentId.equals(id)) {
            throw new BusinessRuleException("A category cannot be its own parent");
        }
        if (parent == null) {
            throw new BusinessRuleException("The parent category does not exist");
        }
        if (parent.parentId() != null) {
            throw new BusinessRuleException("A subcategory cannot have subcategories");
        }
    }

    /** "Áudio &amp; Vídeo" becomes "audio-video". */
    private static String slugFrom(String name) {
        String slug = Normalizer.normalize(name, Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "") // the accents, now apart from their letters
                .toLowerCase(Locale.ROOT)
                .replaceAll("[^a-z0-9]+", "-")
                .replaceAll("(^-)|(-$)", "");
        if (slug.isEmpty()) {
            throw new BusinessRuleException("No slug can be made from this name. Send one.");
        }
        return slug;
    }
}
