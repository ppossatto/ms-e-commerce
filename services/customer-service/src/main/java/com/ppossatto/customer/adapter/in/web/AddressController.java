package com.ppossatto.customer.adapter.in.web;

import com.ppossatto.customer.adapter.in.web.api.AddressesApi;
import com.ppossatto.customer.adapter.in.web.api.model.Address;
import com.ppossatto.customer.adapter.in.web.api.model.AddressList;
import com.ppossatto.customer.adapter.in.web.api.model.CreateAddressRequest;
import com.ppossatto.customer.adapter.in.web.api.model.UpdateAddressRequest;
import com.ppossatto.customer.domain.model.SavedAddress;
import com.ppossatto.customer.domain.port.in.AddAddressUseCase;
import com.ppossatto.customer.domain.port.in.DeleteAddressUseCase;
import com.ppossatto.customer.domain.port.in.ListAddressesUseCase;
import com.ppossatto.customer.domain.port.in.SetDefaultAddressUseCase;
import com.ppossatto.customer.domain.port.in.UpdateAddressUseCase;
import com.ppossatto.customer.domain.port.in.UpdateAddressUseCase.UpdateAddressCommand;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;

@RestController
class AddressController implements AddressesApi {

    private final ListAddressesUseCase listAddresses;
    private final AddAddressUseCase addAddress;
    private final UpdateAddressUseCase updateAddress;
    private final DeleteAddressUseCase deleteAddress;
    private final SetDefaultAddressUseCase setDefaultAddress;
    private final CurrentUser currentUser;

    AddressController(
            ListAddressesUseCase listAddresses,
            AddAddressUseCase addAddress,
            UpdateAddressUseCase updateAddress,
            DeleteAddressUseCase deleteAddress,
            SetDefaultAddressUseCase setDefaultAddress,
            CurrentUser currentUser) {
        this.listAddresses = listAddresses;
        this.addAddress = addAddress;
        this.updateAddress = updateAddress;
        this.deleteAddress = deleteAddress;
        this.setDefaultAddress = setDefaultAddress;
        this.currentUser = currentUser;
    }

    @Override
    public ResponseEntity<AddressList> listAddresses() {
        return ResponseEntity.ok(new AddressList(listAddresses.list(currentUser.id()).addresses().stream()
                .map(AddressController::toResponse)
                .toList()));
    }

    /** No Location: there is no operation to read only one address. */
    @Override
    public ResponseEntity<Address> createAddress(CreateAddressRequest request) {
        var address = new com.ppossatto.customer.domain.model.Address(
                request.name(),
                request.fullName(),
                request.phone(),
                request.street(),
                request.floorDoor(),
                request.postalCode(),
                request.city(),
                request.province(),
                request.country());
        SavedAddress saved = addAddress.add(currentUser.id(), address, request.makeDefault());
        return ResponseEntity.status(HttpStatus.CREATED).body(toResponse(saved));
    }

    @Override
    public ResponseEntity<Address> updateAddress(UUID addressId, UpdateAddressRequest request) {
        var address = new com.ppossatto.customer.domain.model.Address(
                request.name(),
                request.fullName(),
                request.phone(),
                request.street(),
                request.floorDoor(),
                request.postalCode(),
                request.city(),
                request.province(),
                request.country());
        SavedAddress saved = updateAddress.update(
                currentUser.id(),
                new UpdateAddressCommand(addressId, address, request.version(), request.makeDefault()));
        return ResponseEntity.ok(toResponse(saved));
    }

    @Override
    public ResponseEntity<Void> deleteAddress(UUID addressId) {
        deleteAddress.delete(currentUser.id(), addressId);
        return ResponseEntity.noContent().build();
    }

    @Override
    public ResponseEntity<Void> setDefaultAddress(UUID addressId) {
        setDefaultAddress.setDefault(currentUser.id(), addressId);
        return ResponseEntity.noContent().build();
    }

    private static Address toResponse(SavedAddress saved) {
        var address = saved.address();
        return new Address(
                saved.id(),
                address.name(),
                address.fullName(),
                address.phone(),
                address.street(),
                address.floorDoor(),
                address.postalCode(),
                address.city(),
                address.province(),
                address.country(),
                saved.isDefault(),
                saved.version());
    }
}
