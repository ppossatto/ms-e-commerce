package com.ppossatto.catalog.config;

import com.ppossatto.catalog.application.CategoryService;
import com.ppossatto.catalog.application.ProductService;
import com.ppossatto.catalog.application.StockService;
import com.ppossatto.catalog.application.StoreService;
import com.ppossatto.catalog.domain.port.out.CategoryRepository;
import com.ppossatto.catalog.domain.port.out.ProductRepository;
import com.ppossatto.catalog.domain.port.out.ShownCategories;
import com.ppossatto.catalog.domain.port.out.StockRepository;
import com.ppossatto.catalog.domain.port.out.StoreProductRepository;
import com.ppossatto.catalog.domain.port.out.Transactions;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class UseCaseConfig {

    @Bean
    CategoryService categoryService(
            CategoryRepository repository, ShownCategories shownCategories, Transactions transactions) {
        return new CategoryService(repository, shownCategories, transactions);
    }

    @Bean
    ProductService productService(
            ProductRepository repository, ShownCategories shownCategories, Transactions transactions) {
        return new ProductService(repository, shownCategories, transactions);
    }

    @Bean
    StoreService storeService(StoreProductRepository repository) {
        return new StoreService(repository);
    }

    @Bean
    StockService stockService(StockRepository repository, Transactions transactions) {
        return new StockService(repository, transactions);
    }
}
