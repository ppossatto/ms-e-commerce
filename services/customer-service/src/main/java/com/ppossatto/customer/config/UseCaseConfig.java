package com.ppossatto.customer.config;

import com.ppossatto.customer.application.AddressService;
import com.ppossatto.customer.application.SellerApplicationService;
import com.ppossatto.customer.domain.port.out.AddressRepository;
import com.ppossatto.customer.domain.port.out.DocumentStorage;
import com.ppossatto.customer.domain.port.out.SellerApplicationRepository;
import com.ppossatto.customer.domain.port.out.Transactions;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class UseCaseConfig {

    @Bean
    AddressService addressService(AddressRepository repository, Transactions transactions) {
        return new AddressService(repository, transactions);
    }

    @Bean
    SellerApplicationService sellerApplicationService(
            SellerApplicationRepository repository, DocumentStorage storage, Transactions transactions) {
        return new SellerApplicationService(repository, storage, transactions);
    }
}
