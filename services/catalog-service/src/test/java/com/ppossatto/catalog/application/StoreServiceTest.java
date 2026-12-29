package com.ppossatto.catalog.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.BDDMockito.given;

import com.ppossatto.catalog.domain.model.NotFoundException;
import com.ppossatto.catalog.domain.model.StoreProduct;
import com.ppossatto.catalog.domain.port.out.StoreProductRepository;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class StoreServiceTest {

    static final UUID ID = UUID.randomUUID();

    @Mock
    StoreProductRepository repository;

    @InjectMocks
    StoreService service;

    @Test
    void findsAProduct() {
        StoreProduct product = new StoreProduct(ID, "Mug", "", null, null, List.of(), true, null, 0);
        given(repository.find(ID)).willReturn(Optional.of(product));

        assertThat(service.find(ID)).isSameAs(product);
    }

    @Test
    void anUnknownProductIsNotFound() {
        given(repository.find(ID)).willReturn(Optional.empty());

        assertThatThrownBy(() -> service.find(ID)).isInstanceOf(NotFoundException.class);
    }
}
