package com.ppossatto.customer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;

import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.annotation.Transactional;

/** The rules that the database keeps by itself, on a real Postgres with the migrations applied. */
@SpringBootTest
@Transactional // every test is rolled back
@Import(TestcontainersConfiguration.class)
class CustomerSchemaIT {

    private static final UUID CARLA = UUID.randomUUID();
    private static final UUID SAM = UUID.randomUUID();

    @Autowired
    JdbcClient db;

    @BeforeEach
    void createCustomers() {
        db.sql("INSERT INTO customer (id) VALUES (?), (?)").params(CARLA, SAM).update();
    }

    @Test
    void anAddressOfTheCustomerCanBeTheDefault() {
        UUID home = createAddress(CARLA);

        setDefault(CARLA, home);

        assertThat(db.sql("SELECT default_address_id FROM customer WHERE id = ?")
                        .param(CARLA)
                        .query(UUID.class)
                        .single())
                .isEqualTo(home);
    }

    @Test
    void anAddressOfSomeoneElseCannotBeTheDefault() {
        UUID home = createAddress(CARLA);

        assertRejected("fk_customer_default_address", () -> setDefault(SAM, home));
    }

    @Test
    void theDefaultAddressCannotDisappear() {
        setDefault(CARLA, createAddress(CARLA));

        assertRejected(
                "fk_customer_default_address",
                () -> db.sql("DELETE FROM address").update());
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', textBlock = """
            ck_address_phone   | UPDATE address SET phone = '+34 600 000 000'
            ck_address_phone   | UPDATE address SET phone = '600000000'
            ck_address_country | UPDATE address SET country = 'es'
            """)
    void rejectsInvalidValues(String constraint, String update) {
        createAddress(CARLA);

        assertRejected(constraint, () -> db.sql(update).update());
    }

    private UUID createAddress(UUID customer) {
        UUID id = UUID.randomUUID();
        db.sql("""
                   INSERT INTO address (id, customer_id, name, full_name, phone, street, postal_code, city, province, country)
                   VALUES (?, ?, 'Home', 'Carla Customer', '+34600000000', 'Calle Mayor 12', '28013', 'Madrid', 'Madrid', 'ES')
                   """).params(id, customer).update();
        return id;
    }

    private void setDefault(UUID customer, UUID address) {
        db.sql("UPDATE customer SET default_address_id = ? WHERE id = ?")
                .params(address, customer)
                .update();
    }

    private static void assertRejected(String constraint, Runnable change) {
        assertThatExceptionOfType(DataIntegrityViolationException.class)
                .isThrownBy(change::run)
                .withMessageContaining(constraint);
    }
}
