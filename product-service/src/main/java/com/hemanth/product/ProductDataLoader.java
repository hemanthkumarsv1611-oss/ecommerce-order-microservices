package com.hemanth.product;

import org.springframework.boot.CommandLineRunner;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.List;

/** Sample catalogue. The same SKUs are stocked by the inventory service. */
@Component
public class ProductDataLoader implements CommandLineRunner {

    private final ProductRepository repository;

    public ProductDataLoader(ProductRepository repository) {
        this.repository = repository;
    }

    @Override
    public void run(String... args) {
        if (repository.count() > 0) {
            return;
        }
        repository.saveAll(List.of(
                new Product("LAPTOP-001", "14-inch Laptop", "Electronics", new BigDecimal("54999.00")),
                new Product("PHONE-001", "5G Smartphone", "Electronics", new BigDecimal("18999.00")),
                new Product("HEADSET-001", "Wireless Headset", "Accessories", new BigDecimal("2499.00")),
                new Product("BOOK-001", "Clean Code (paperback)", "Books", new BigDecimal("599.00")),
                new Product("MOUSE-001", "Ergonomic Mouse", "Accessories", new BigDecimal("899.00"))));
    }
}
