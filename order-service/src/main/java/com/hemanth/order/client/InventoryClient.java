package com.hemanth.order.client;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;

/**
 * Calls the inventory service. A 409 (not enough stock) arrives as FeignException.Conflict.
 */
@FeignClient(name = "inventory-service")
public interface InventoryClient {

    record StockRequest(String sku, int quantity) {
    }

    @PostMapping("/api/inventory/reserve")
    void reserve(@RequestBody StockRequest request);

    @PostMapping("/api/inventory/release")
    void release(@RequestBody StockRequest request);
}
