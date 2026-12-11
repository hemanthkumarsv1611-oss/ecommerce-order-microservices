package com.hemanth.order.client;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;

import java.math.BigDecimal;

/**
 * Calls the product service. "product-service" is a name, not a host: Feign asks Eureka where
 * that service is running and load-balances between its instances.
 * A 404 from the product service arrives here as FeignException.NotFound.
 */
@FeignClient(name = "product-service")
public interface ProductClient {

    record ProductDto(String sku, String name, String category, BigDecimal price) {
    }

    @GetMapping("/api/products/{sku}")
    ProductDto getProduct(@PathVariable("sku") String sku);
}
