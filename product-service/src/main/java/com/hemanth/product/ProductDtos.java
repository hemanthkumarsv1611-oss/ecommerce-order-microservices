package com.hemanth.product;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;

/** Request and response shapes of the product API. */
public final class ProductDtos {

    private ProductDtos() {
    }

    public record CreateProductRequest(
            @NotBlank String sku,
            @NotBlank String name,
            String category,
            @NotNull @DecimalMin(value = "0.01") BigDecimal price) {
    }

    public record ProductResponse(String sku, String name, String category, BigDecimal price) {

        static ProductResponse from(Product p) {
            return new ProductResponse(p.getSku(), p.getName(), p.getCategory(), p.getPrice());
        }
    }

    public record ErrorResponse(int status, String message) {
    }
}
