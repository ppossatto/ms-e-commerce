package com.ppossatto.customer.adapter.out.persistence;

import com.ppossatto.customer.domain.model.Address;
import com.ppossatto.customer.domain.model.AddressBook;
import com.ppossatto.customer.domain.model.SavedAddress;
import com.ppossatto.customer.domain.port.out.AddressRepository;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

/**
 * Plain SQL: the lock of the customer already does what JPA would add.
 * Every statement filters by the customer, also when the use case has already checked the owner.
 */
@Component
class AddressPersistenceAdapter implements AddressRepository {

    private final JdbcClient db;

    AddressPersistenceAdapter(JdbcClient db) {
        this.db = db;
    }

    @Override
    public AddressBook find(UUID customerId) {
        return new AddressBook(db.sql("""
                        SELECT a.*, a.id = c.default_address_id AS is_default
                        FROM address a
                        JOIN customer c ON c.id = a.customer_id
                        WHERE a.customer_id = ?
                        ORDER BY is_default DESC, a.created_at DESC, a.id
                        """)
                .param(customerId)
                .query(AddressPersistenceAdapter::toDomain)
                .list());
    }

    /** The row of the customer is what everyone waits for, so it has to exist also before the first address. */
    @Override
    public AddressBook lock(UUID customerId) {
        db.sql("INSERT INTO customer (id) VALUES (?) ON CONFLICT DO NOTHING")
                .param(customerId)
                .update();
        db.sql("SELECT id FROM customer WHERE id = ? FOR UPDATE")
                .param(customerId)
                .query(UUID.class)
                .single();
        return find(customerId);
    }

    @Override
    public void add(UUID customerId, UUID id, Address address) {
        db.sql("""
                        INSERT INTO address (id, customer_id, name, full_name, phone, street, floor_door,
                                             postal_code, city, province, country)
                        VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                        """)
                .params(
                        id,
                        customerId,
                        address.name(),
                        address.fullName(),
                        address.phone(),
                        address.street(),
                        address.floorDoor(),
                        address.postalCode(),
                        address.city(),
                        address.province(),
                        address.country())
                .update();
    }

    @Override
    public void update(UUID customerId, UUID id, Address address) {
        db.sql("""
                        UPDATE address
                        SET name = ?, full_name = ?, phone = ?, street = ?, floor_door = ?, postal_code = ?,
                            city = ?, province = ?, country = ?, version = version + 1
                        WHERE id = ? AND customer_id = ?
                        """)
                .params(
                        address.name(),
                        address.fullName(),
                        address.phone(),
                        address.street(),
                        address.floorDoor(),
                        address.postalCode(),
                        address.city(),
                        address.province(),
                        address.country(),
                        id,
                        customerId)
                .update();
    }

    @Override
    public void delete(UUID customerId, UUID id) {
        db.sql("DELETE FROM address WHERE id = ? AND customer_id = ?")
                .params(id, customerId)
                .update();
    }

    @Override
    public void setDefault(UUID customerId, UUID addressId) {
        db.sql("UPDATE customer SET default_address_id = ? WHERE id = ?")
                .params(addressId, customerId)
                .update();
    }

    private static SavedAddress toDomain(ResultSet row, int number) throws SQLException {
        Address address = new Address(
                row.getString("name"),
                row.getString("full_name"),
                row.getString("phone"),
                row.getString("street"),
                row.getString("floor_door"),
                row.getString("postal_code"),
                row.getString("city"),
                row.getString("province"),
                row.getString("country"));
        return new SavedAddress(
                row.getObject("id", UUID.class), address, row.getBoolean("is_default"), row.getLong("version"));
    }
}
