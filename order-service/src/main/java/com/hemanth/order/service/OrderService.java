package com.hemanth.order.service;

import com.hemanth.order.api.OrderDtos.OrderItemRequest;
import com.hemanth.order.api.OrderDtos.PlaceOrderRequest;
import com.hemanth.order.client.InventoryClient;
import com.hemanth.order.client.InventoryClient.StockRequest;
import com.hemanth.order.client.ProductClient;
import com.hemanth.order.client.ProductClient.ProductDto;
import com.hemanth.order.domain.CustomerOrder;
import com.hemanth.order.domain.OrderLine;
import com.hemanth.order.domain.OrderRepository;
import com.hemanth.order.domain.OrderStatus;
import com.hemanth.order.event.OrderEvent;
import feign.FeignException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * Places and cancels orders across three services. There is no single database transaction
 * that covers the product, inventory and order services, so consistency is kept by hand:
 *
 * 1. For each item: look up the product (price, name), then reserve its stock.
 * 2. If any item fails, RELEASE the stock already reserved for earlier items
 *    (a "compensating action", the core idea of the Saga pattern) and save the order as REJECTED.
 * 3. Save the order in a short local transaction, and publish an event to Kafka after commit.
 *
 * Remote calls are deliberately made OUTSIDE the database transaction: holding a database
 * connection open while waiting on the network would waste it and slow everything down.
 */
@Service
public class OrderService {

    private static final Logger log = LoggerFactory.getLogger(OrderService.class);

    private final ProductClient productClient;
    private final InventoryClient inventoryClient;
    private final OrderRepository orderRepository;
    private final ApplicationEventPublisher events;
    private final TransactionTemplate transactionTemplate;

    public OrderService(ProductClient productClient, InventoryClient inventoryClient,
                        OrderRepository orderRepository, ApplicationEventPublisher events,
                        TransactionTemplate transactionTemplate) {
        this.productClient = productClient;
        this.inventoryClient = inventoryClient;
        this.orderRepository = orderRepository;
        this.events = events;
        this.transactionTemplate = transactionTemplate;
    }

    public CustomerOrder placeOrder(PlaceOrderRequest request) {
        List<OrderLine> lines = new ArrayList<>();
        List<StockRequest> reserved = new ArrayList<>();
        String currentSku = null;
        CustomerOrder order;

        try {
            for (OrderItemRequest item : request.items()) {
                currentSku = item.sku();
                ProductDto product = productClient.getProduct(item.sku());
                StockRequest stock = new StockRequest(item.sku(), item.quantity());
                inventoryClient.reserve(stock);
                reserved.add(stock);
                lines.add(new OrderLine(product.sku(), product.name(), product.price(), item.quantity()));
            }
            order = CustomerOrder.confirmed(request.customerEmail(), lines);
        } catch (FeignException.NotFound e) {
            releaseAll(reserved);
            order = CustomerOrder.rejected(request.customerEmail(), "Unknown product: " + currentSku);
        } catch (FeignException.Conflict e) {
            releaseAll(reserved);
            order = CustomerOrder.rejected(request.customerEmail(), "Not enough stock for " + currentSku);
        } catch (FeignException e) {
            // Product or inventory service is down or failing: undo and tell the client to retry later
            releaseAll(reserved);
            log.error("Dependency failure while placing order", e);
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                    "Order could not be processed right now. Please try again.");
        }

        String message = order.getStatus() == OrderStatus.CONFIRMED
                ? "Your order is confirmed. Total: Rs " + order.getTotalAmount()
                : "Sorry, your order could not be placed: " + order.getRejectionReason();
        return saveAndPublish(order, message);
    }

    public CustomerOrder cancel(Long orderId) {
        CustomerOrder order = get(orderId);
        try {
            order.cancel();
        } catch (IllegalStateException e) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, e.getMessage());
        }
        for (OrderLine line : order.getLines()) {
            inventoryClient.release(new StockRequest(line.getSku(), line.getQuantity()));
        }
        return saveAndPublish(order, "Your order #" + orderId + " has been cancelled.");
    }

    public CustomerOrder get(Long orderId) {
        return orderRepository.findById(orderId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Order not found: " + orderId));
    }

    public List<CustomerOrder> forCustomer(String email) {
        return orderRepository.findByCustomerEmailOrderByCreatedAtDesc(email);
    }

    /** Short local transaction: save the order and queue its event (sent to Kafka after commit). */
    private CustomerOrder saveAndPublish(CustomerOrder order, String message) {
        return transactionTemplate.execute(status -> {
            CustomerOrder saved = orderRepository.save(order);
            events.publishEvent(new OrderEvent(saved.getId(), saved.getCustomerEmail(), saved.getStatus().name(),
                    saved.getTotalAmount(), message, LocalDateTime.now()));
            return saved;
        });
    }

    private void releaseAll(List<StockRequest> reserved) {
        for (StockRequest stock : reserved) {
            try {
                inventoryClient.release(stock);
            } catch (FeignException e) {
                // In a real system this would be retried (e.g. via a queue); here we log it
                log.error("Failed to release {} x {}. Stock must be fixed manually.", stock.quantity(), stock.sku(), e);
            }
        }
    }
}
