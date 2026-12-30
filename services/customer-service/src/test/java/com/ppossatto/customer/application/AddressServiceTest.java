package com.ppossatto.customer.application;

import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.Mockito.never;

import com.ppossatto.customer.domain.model.Address;
import com.ppossatto.customer.domain.model.AddressBook;
import com.ppossatto.customer.domain.model.BusinessRuleException;
import com.ppossatto.customer.domain.model.ConflictException;
import com.ppossatto.customer.domain.model.NotFoundException;
import com.ppossatto.customer.domain.model.SavedAddress;
import com.ppossatto.customer.domain.port.in.UpdateAddressUseCase.UpdateAddressCommand;
import com.ppossatto.customer.domain.port.out.AddressRepository;
import com.ppossatto.customer.domain.port.out.Transactions;
import java.util.List;
import java.util.UUID;
import java.util.function.Supplier;
import java.util.stream.IntStream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

/** The rules. What needs the database is in AddressFlowIT. */
@ExtendWith(MockitoExtension.class)
class AddressServiceTest {

    private static final UUID CARLA = UUID.randomUUID();
    private static final Address ADDRESS =
            new Address("Home", "Carla", "+34600000000", "Mayor 12", null, "28013", "Madrid", "Madrid", "ES");

    @Mock
    AddressRepository repository;

    AddressService service;

    @BeforeEach
    void setUp() {
        service = new AddressService(repository, new Transactions() {
            @Override
            public <T> T run(Supplier<T> work) {
                return work.get();
            }
        });
    }

    @Test
    void theSeventhAddressIsRejected() {
        given(repository.lock(CARLA))
                .willReturn(new AddressBook(IntStream.range(0, 6)
                        .mapToObj(number -> saved(number == 0))
                        .toList()));

        assertThatExceptionOfType(BusinessRuleException.class)
                .isThrownBy(() -> service.add(CARLA, ADDRESS, false))
                .withMessage("You can save 6 addresses. Delete one first.");
        then(repository).should(never()).add(any(), any(), any());
    }

    @Test
    void theNewestOfTheOthersTakesThePlaceOfADeletedDefault() {
        SavedAddress home = saved(true);
        SavedAddress newest = saved(false);
        given(repository.lock(CARLA)).willReturn(new AddressBook(List.of(home, newest, saved(false))));

        service.delete(CARLA, home.id());

        then(repository).should().setDefault(CARLA, newest.id());
        then(repository).should().delete(home.id());
    }

    @Test
    void deletingAnotherAddressKeepsTheDefault() {
        SavedAddress work = saved(false);
        given(repository.lock(CARLA)).willReturn(new AddressBook(List.of(saved(true), work)));

        service.delete(CARLA, work.id());

        then(repository).should(never()).setDefault(any(), any());
    }

    @Test
    void anOldVersionChangesNothing() {
        SavedAddress home = saved(true);
        given(repository.lock(CARLA)).willReturn(new AddressBook(List.of(home)));
        UpdateAddressCommand old = new UpdateAddressCommand(home.id(), ADDRESS, home.version() - 1, false);

        assertThatExceptionOfType(ConflictException.class).isThrownBy(() -> service.update(CARLA, old));
        then(repository).should(never()).update(eq(home.id()), any());
    }

    @Test
    void anAddressOfSomeoneElseDoesNotExist() {
        given(repository.lock(CARLA)).willReturn(new AddressBook(List.of(saved(true))));
        UUID other = UUID.randomUUID();

        assertThatExceptionOfType(NotFoundException.class).isThrownBy(() -> service.setDefault(CARLA, other));
        assertThatExceptionOfType(NotFoundException.class).isThrownBy(() -> service.delete(CARLA, other));
        then(repository).should(never()).delete(any());
        then(repository).should(never()).setDefault(any(), any());
    }

    private static SavedAddress saved(boolean isDefault) {
        return new SavedAddress(UUID.randomUUID(), ADDRESS, isDefault, 3);
    }
}
