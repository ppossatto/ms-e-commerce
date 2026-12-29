package com.ppossatto.catalog.config;

import com.ppossatto.catalog.application.CategoryService;
import com.ppossatto.catalog.domain.port.out.CategoryRepository;
import com.ppossatto.catalog.domain.port.out.ShownCategories;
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
}
