package com.hemanth.order.api;

import com.hemanth.order.domain.CustomerOrder;
import com.hemanth.order.domain.OrderLine;
import com.hemanth.order.domain.OrderStatus;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

public final class OrderDtos {

    private OrderDtos() {
    }

    public record OrderItemRequest(@NotBlank String sku, @Min(1) int quantity) {
    }

    public record PlaceOrderRequest(
            @NotBlank @Email String customerEmail,
            @NotEmpty List<@Valid OrderItemRequest> items) {
    }

    public record OrderLineResponse(String sku, String productName, BigDecimal unitPrice, int quantity,
                                    BigDecimal lineTotal) {

        static OrderLineResponse from(OrderLine line) {
            return new OrderLineResponse(line.getSku(), line.getProductName(), line.getUnitPrice(),
                    line.getQuantity(), line.lineTotal());
        }
    }

    public record OrderResponse(Long id, String customerEmail, OrderStatus status, List<OrderLineResponse> lines,
                                BigDecimal totalAmount, String rejectionReason, LocalDateTime createdAt) {

        public static OrderResponse from(CustomerOrder order) {
            return new OrderResponse(order.getId(), order.getCustomerEmail(), order.getStatus(),
                    order.getLines().stream().map(OrderLineResponse::from).toList(),
                    order.getTotalAmount(), order.getRejectionReason(), order.getCreatedAt());
        }
    }

    public record ErrorResponse(int status, String message) {
    }
}
