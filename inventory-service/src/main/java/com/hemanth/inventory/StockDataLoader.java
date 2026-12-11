package com.hemanth.inventory;

import org.springframework.boot.CommandLineRunner;
import org.springframework.stereotype.Component;

import java.util.List;

/** Starting stock for the sample products (same SKUs as the product service). */
@Component
public class StockDataLoader implements CommandLineRunner {

    private final StockRepository repository;

    public StockDataLoader(StockRepository repository) {
        this.repository = repository;
    }

    @Override
    public void run(String... args) {
        if (repository.count() > 0) {
            return;
        }
        repository.saveAll(List.of(
                new StockItem("LAPTOP-001", 10),
                new StockItem("PHONE-001", 25),
                new StockItem("HEADSET-001", 50),
                new StockItem("BOOK-001", 100),
                new StockItem("MOUSE-001", 3)));
    }
}
