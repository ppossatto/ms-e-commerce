package com.ppossatto.customer.application;

import com.ppossatto.customer.domain.model.Address;
import com.ppossatto.customer.domain.model.AddressBook;
import com.ppossatto.customer.domain.model.ConflictException;
import com.ppossatto.customer.domain.model.SavedAddress;
import com.ppossatto.customer.domain.port.in.AddAddressUseCase;
import com.ppossatto.customer.domain.port.in.DeleteAddressUseCase;
import com.ppossatto.customer.domain.port.in.ListAddressesUseCase;
import com.ppossatto.customer.domain.port.in.SetDefaultAddressUseCase;
import com.ppossatto.customer.domain.port.in.UpdateAddressUseCase;
import com.ppossatto.customer.domain.port.out.AddressRepository;
import com.ppossatto.customer.domain.port.out.Transactions;
import java.util.UUID;

/** Every change locks the addresses of the customer first: the limit and the default look at all of them. */
public class AddressService
        implements ListAddressesUseCase,
                AddAddressUseCase,
                UpdateAddressUseCase,
                DeleteAddressUseCase,
                SetDefaultAddressUseCase {

    private final AddressRepository repository;
    private final Transactions transactions;

    public AddressService(AddressRepository repository, Transactions transactions) {
        this.repository = repository;
        this.transactions = transactions;
    }

    @Override
    public AddressBook list(UUID customerId) {
        return repository.find(customerId);
    }

    @Override
    public SavedAddress add(UUID customerId, Address address, boolean makeDefault) {
        address.checkDelivery();
        return transactions.run(() -> {
            AddressBook book = repository.lock(customerId);
            book.checkSpace();
            UUID id = UUID.randomUUID();
            repository.add(customerId, id, address);
            if (makeDefault || book.isEmpty()) {
                repository.setDefault(customerId, id);
            }
            return repository.find(customerId).get(id);
        });
    }

    @Override
    public SavedAddress update(UUID customerId, UpdateAddressCommand command) {
        command.address().checkDelivery();
        return transactions.run(() -> {
            SavedAddress current = repository.lock(customerId).get(command.id());
            if (current.version() != command.version()) {
                throw new ConflictException("The address was changed in another place. Read it again.");
            }
            repository.update(customerId, command.id(), command.address());
            if (command.makeDefault()) {
                repository.setDefault(customerId, command.id());
            }
            return repository.find(customerId).get(command.id());
        });
    }

    @Override
    public void delete(UUID customerId, UUID addressId) {
        transactions.run(() -> {
            AddressBook book = repository.lock(customerId);
            if (book.get(addressId).isDefault()) {
                repository.setDefault(customerId, book.defaultWithout(addressId));
            }
            repository.delete(customerId, addressId);
            return null;
        });
    }

    @Override
    public void setDefault(UUID customerId, UUID addressId) {
        transactions.run(() -> {
            repository.lock(customerId).get(addressId);
            repository.setDefault(customerId, addressId);
            return null;
        });
    }
}
