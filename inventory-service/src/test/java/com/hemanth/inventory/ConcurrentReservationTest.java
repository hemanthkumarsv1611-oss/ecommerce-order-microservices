package com.hemanth.inventory;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.web.server.ResponseStatusException;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 50 buyers try to grab 1 unit each of a product with only 20 in stock, all at the same moment.
 * Exactly 20 must succeed, 30 must be refused, and stock must end at exactly 0, never negative.
 */
@SpringBootTest(properties = {"eureka.client.enabled=false", "spring.datasource.hikari.maximum-pool-size=60"})
class ConcurrentReservationTest {

    @Autowired
    private InventoryService inventoryService;
    @Autowired
    private StockRepository repository;

    @Test
    void stockIsNeverOversold() throws Exception {
        repository.save(new StockItem("FLASH-SALE-1", 20));

        int buyers = 50;
        ExecutorService pool = Executors.newFixedThreadPool(buyers);
        CountDownLatch go = new CountDownLatch(1);
        AtomicInteger reserved = new AtomicInteger();
        AtomicInteger refused = new AtomicInteger();
        List<Future<?>> futures = new ArrayList<>();

        for (int i = 0; i < buyers; i++) {
            futures.add(pool.submit(() -> {
                go.await();
                try {
                    inventoryService.reserve("FLASH-SALE-1", 1);
                    reserved.incrementAndGet();
                } catch (ResponseStatusException e) {
                    refused.incrementAndGet();
                }
                return null;
            }));
        }
        go.countDown();
        for (Future<?> f : futures) {
            f.get(60, TimeUnit.SECONDS);
        }
        pool.shutdown();

        assertThat(reserved.get()).isEqualTo(20);
        assertThat(refused.get()).isEqualTo(30);
        assertThat(inventoryService.get("FLASH-SALE-1").getAvailable()).isZero();
    }
}
