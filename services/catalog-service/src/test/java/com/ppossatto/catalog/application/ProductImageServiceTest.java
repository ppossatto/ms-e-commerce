package com.ppossatto.catalog.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.BDDMockito.willThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;

import com.ppossatto.catalog.domain.model.BusinessRuleException;
import com.ppossatto.catalog.domain.model.DependencyException;
import com.ppossatto.catalog.domain.model.DependencyException.Kind;
import com.ppossatto.catalog.domain.model.ImageFile;
import com.ppossatto.catalog.domain.model.ImageType;
import com.ppossatto.catalog.domain.model.Money;
import com.ppossatto.catalog.domain.model.NotFoundException;
import com.ppossatto.catalog.domain.model.Product;
import com.ppossatto.catalog.domain.model.ProductDetails;
import com.ppossatto.catalog.domain.model.ProductDetails.Image;
import com.ppossatto.catalog.domain.model.ProductStatus;
import com.ppossatto.catalog.domain.port.out.ImageStorage;
import com.ppossatto.catalog.domain.port.out.ProductImageRepository;
import com.ppossatto.catalog.domain.port.out.ProductRepository;
import com.ppossatto.catalog.domain.port.out.Transactions;
import java.io.ByteArrayInputStream;
import java.util.HexFormat;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;
import java.util.stream.IntStream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class ProductImageServiceTest {

    static final UUID ID = UUID.randomUUID();
    static final ImageFile PNG = file("89504e470d0a1a0a0000000d");

    @Mock
    ProductRepository products;

    @Mock
    ProductImageRepository images;

    @Mock
    ImageStorage storage;

    @Spy
    Transactions transactions = new NoTransactions();

    ProductImageService service;

    @BeforeEach
    void setUp() {
        service = new ProductImageService(products, images, storage, transactions);
    }

    @Test
    void storesTheFileBeforeTheTransactionAndAddsItAtTheEnd() {
        givenAProduct(ProductStatus.DRAFT, 2);

        Image added = service.add(ID, PNG);

        assertThat(added.position()).isEqualTo(2);
        assertThat(added.objectKey()).isEqualTo("products/" + ID + "/" + added.id() + ".png");
        InOrder order = inOrder(storage, transactions, images);
        order.verify(storage).store(added.objectKey(), ImageType.PNG, PNG);
        order.verify(transactions).run(any());
        order.verify(images).add(ID, added, ImageType.PNG, PNG.size());
        then(storage).should(never()).delete(any());
    }

    @Test
    void rejectsAnotherKindOfFile() {
        assertThatThrownBy(() -> service.add(ID, file("474946383961"))).isInstanceOf(BusinessRuleException.class);

        then(storage).shouldHaveNoInteractions();
    }

    @Test
    void rejectsTheSixthImageWithoutStoringIt() {
        given(products.findDetails(ID)).willReturn(Optional.of(details(5)));

        assertThatThrownBy(() -> service.add(ID, PNG)).isInstanceOf(BusinessRuleException.class);

        then(storage).shouldHaveNoInteractions();
    }

    @Test
    void anotherUploadCanTakeTheLastPlaceMeanwhile() {
        given(products.findDetails(ID)).willReturn(Optional.of(details(4)));
        given(products.lock(ID)).willReturn(Optional.of(product(ProductStatus.DRAFT)));
        given(images.findAll(ID)).willReturn(images(5));

        assertThatThrownBy(() -> service.add(ID, PNG)).isInstanceOf(BusinessRuleException.class);

        then(images).should(never()).add(any(), any(), any(), anyLong());
        then(storage).should().delete(any());
    }

    @Test
    void deletesTheFileWhenTheDatabaseFails() {
        givenAProduct(ProductStatus.DRAFT, 0);
        willThrow(new IllegalStateException("database")).given(images).add(any(), any(), any(), anyLong());

        assertThatThrownBy(() -> service.add(ID, PNG)).hasMessage("database");

        then(storage).should().delete(any());
    }

    @Test
    void addsNothingWhenTheStorageFails() {
        given(products.findDetails(ID)).willReturn(Optional.of(details(0)));
        willThrow(new DependencyException("storage", Kind.UNAVAILABLE, null))
                .given(storage)
                .store(any(), any(), any());

        assertThatThrownBy(() -> service.add(ID, PNG)).isInstanceOf(DependencyException.class);

        then(transactions).shouldHaveNoInteractions();
    }

    @Test
    void deletesTheFileAfterTheCommit() {
        givenAProduct(ProductStatus.ACTIVE, 2);
        Image main = images.findAll(ID).getFirst();

        service.delete(ID, main.id());

        InOrder order = inOrder(images, storage);
        order.verify(images).delete(ID, main);
        order.verify(storage).delete(main.objectKey());
    }

    @Test
    void anActiveProductKeepsItsLastImage() {
        givenAProduct(ProductStatus.ACTIVE, 1);
        UUID last = images.findAll(ID).getFirst().id();

        assertThatThrownBy(() -> service.delete(ID, last)).isInstanceOf(BusinessRuleException.class);

        then(images).should(never()).delete(any(), any());
        then(storage).shouldHaveNoInteractions();
    }

    @Test
    void aDraftCanLoseItsLastImage() {
        givenAProduct(ProductStatus.DRAFT, 1);
        Image last = images.findAll(ID).getFirst();

        service.delete(ID, last.id());

        then(images).should().delete(ID, last);
    }

    @Test
    void theProductAndTheImageHaveToExist() {
        assertThatThrownBy(() -> service.add(ID, PNG)).isInstanceOf(NotFoundException.class);
        assertThatThrownBy(() -> service.delete(ID, UUID.randomUUID())).isInstanceOf(NotFoundException.class);

        given(products.lock(ID)).willReturn(Optional.of(product(ProductStatus.DRAFT)));
        given(images.findAll(ID)).willReturn(images(1));
        assertThatThrownBy(() -> service.delete(ID, UUID.randomUUID())).isInstanceOf(NotFoundException.class);

        then(storage).shouldHaveNoInteractions();
    }

    private void givenAProduct(ProductStatus status, int imageCount) {
        // The deletion does not read the details
        lenient().when(products.findDetails(ID)).thenReturn(Optional.of(details(imageCount)));
        given(products.lock(ID)).willReturn(Optional.of(product(status)));
        given(images.findAll(ID)).willReturn(images(imageCount));
    }

    private static ProductDetails details(int imageCount) {
        return new ProductDetails(product(ProductStatus.DRAFT), null, null, images(imageCount));
    }

    private static List<Image> images(int count) {
        return IntStream.range(0, count)
                .mapToObj(position -> new Image(UUID.randomUUID(), "products/" + position + ".png", position))
                .toList();
    }

    private static Product product(ProductStatus status) {
        return new Product(
                ID, Product.HOUSE_SELLER, UUID.randomUUID(), "SKU-1", "Mug", "", new Money(999, "EUR"), status, 0);
    }

    private static ImageFile file(String content) {
        byte[] bytes = HexFormat.of().parseHex(content);
        return new ImageFile(bytes.length, () -> new ByteArrayInputStream(bytes));
    }

    /** Not a lambda: the method of the interface is generic. */
    static class NoTransactions implements Transactions {

        @Override
        public <T> T run(Supplier<T> work) {
            return work.get();
        }
    }
}
