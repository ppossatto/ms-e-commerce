package com.ppossatto.catalog.config;

import com.ppossatto.catalog.application.CategoryService;
import com.ppossatto.catalog.application.ProductImageService;
import com.ppossatto.catalog.application.ProductService;
import com.ppossatto.catalog.application.ReservationService;
import com.ppossatto.catalog.application.StockService;
import com.ppossatto.catalog.application.StoreService;
import com.ppossatto.catalog.domain.port.out.CategoryRepository;
import com.ppossatto.catalog.domain.port.out.ImageStorage;
import com.ppossatto.catalog.domain.port.out.ProductImageRepository;
import com.ppossatto.catalog.domain.port.out.ProductRepository;
import com.ppossatto.catalog.domain.port.out.ReservationRepository;
import com.ppossatto.catalog.domain.port.out.ShownCategories;
import com.ppossatto.catalog.domain.port.out.StockRepository;
import com.ppossatto.catalog.domain.port.out.StoreProductRepository;
import com.ppossatto.catalog.domain.port.out.Transactions;
import java.time.Clock;
import java.time.Duration;
import org.springframework.beans.factory.annotation.Value;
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
    ProductImageService productImageService(
            ProductRepository products,
            ProductImageRepository images,
            ImageStorage storage,
            Transactions transactions) {
        return new ProductImageService(products, images, storage, transactions);
    }

    @Bean
    StoreService storeService(StoreProductRepository repository) {
        return new StoreService(repository);
    }

    @Bean
    StockService stockService(StockRepository repository, Transactions transactions) {
        return new StockService(repository, transactions);
    }

    @Bean
    ReservationService reservationService(
            StockRepository stocks,
            ReservationRepository reservations,
            Transactions transactions,
            @Value("${app.stock.reservation-time}") Duration reservationTime,
            @Value("${app.stock.release-grace}") Duration grace) {
        return new ReservationService(
                stocks,
                reservations,
                transactions,
                Clock.systemUTC(),
                new ReservationService.Times(reservationTime, grace));
    }
}
