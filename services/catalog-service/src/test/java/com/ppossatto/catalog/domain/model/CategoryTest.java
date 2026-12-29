package com.ppossatto.catalog.domain.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

class CategoryTest {

    @ParameterizedTest
    @CsvSource({"Headphones, headphones", "Áudio & Vídeo, audio-video", "'  TV, 4K / 8K!  ', tv-4k-8k", "Niños, ninos"})
    void makesTheSlugFromTheName(String name, String slug) {
        assertThat(category(null, name, null).slug()).isEqualTo(slug);
    }

    @Test
    void keepsTheSlugOfTheAdmin() {
        assertThat(category(null, "Headphones", "sound").slug()).isEqualTo("sound");
    }

    @ParameterizedTest
    @ValueSource(strings = {"&&&", "音楽"})
    void asksForASlugWhenTheNameHasNothingToUse(String name) {
        assertThatThrownBy(() -> category(null, name, null)).isInstanceOf(BusinessRuleException.class);
    }

    @Test
    void cleansTheTexts() {
        Category category = Category.create(null, " Audio ", null, "  ", CategoryStatus.ACTIVE);

        assertThat(category.name()).isEqualTo("Audio");
        assertThat(category.description()).isNull();
    }

    @Test
    void acceptsAParentOfTheFirstLevel() {
        Category parent = category(null, "Electronics", null);

        assertThatCode(() -> category(parent.id(), "Audio", null).checkParent(parent))
                .doesNotThrowAnyException();
    }

    @Test
    void rejectsAThirdLevel() {
        Category second = category(UUID.randomUUID(), "Audio", null);

        assertThatThrownBy(() -> category(second.id(), "Headphones", null).checkParent(second))
                .isInstanceOf(BusinessRuleException.class);
    }

    @Test
    void rejectsAParentThatDoesNotExist() {
        assertThatThrownBy(() -> category(UUID.randomUUID(), "Audio", null).checkParent(null))
                .isInstanceOf(BusinessRuleException.class);
    }

    @Test
    void rejectsItselfAsParent() {
        UUID id = UUID.randomUUID();
        Category category = new Category(id, id, "Audio", "audio", null, CategoryStatus.ACTIVE, 0);

        assertThatThrownBy(() -> category.checkParent(category)).isInstanceOf(BusinessRuleException.class);
    }

    private static Category category(UUID parentId, String name, String slug) {
        return Category.create(parentId, name, slug, null, CategoryStatus.ACTIVE);
    }
}
