package com.hemanth.inventory;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

@RestController
@RequestMapping("/api/inventory")
public class InventoryController {

    public record StockRequest(@NotBlank String sku, @Min(1) int quantity) {
    }

    public record StockResponse(String sku, int available) {

        static StockResponse from(StockItem item) {
            return new StockResponse(item.getSku(), item.getAvailable());
        }
    }

    public record ErrorResponse(int status, String message) {
    }

    private final InventoryService inventoryService;
    private final StockRepository repository;

    public InventoryController(InventoryService inventoryService, StockRepository repository) {
        this.inventoryService = inventoryService;
        this.repository = repository;
    }

    @GetMapping
    public List<StockResponse> all() {
        return repository.findAll().stream().map(StockResponse::from).toList();
    }

    @GetMapping("/{sku}")
    public StockResponse get(@PathVariable String sku) {
        return StockResponse.from(inventoryService.get(sku));
    }

    /** 200 = reserved, 409 = not enough stock, 404 = unknown SKU. */
    @PostMapping("/reserve")
    public StockResponse reserve(@Valid @RequestBody StockRequest request) {
        inventoryService.reserve(request.sku(), request.quantity());
        return StockResponse.from(inventoryService.get(request.sku()));
    }

    /** Gives stock back, for example when an order is cancelled or fails half-way. */
    @PostMapping("/release")
    public StockResponse release(@Valid @RequestBody StockRequest request) {
        inventoryService.release(request.sku(), request.quantity());
        return StockResponse.from(inventoryService.get(request.sku()));
    }

    @ExceptionHandler(ResponseStatusException.class)
    public ResponseEntity<ErrorResponse> handle(ResponseStatusException ex) {
        return ResponseEntity.status(ex.getStatusCode())
                .body(new ErrorResponse(ex.getStatusCode().value(), ex.getReason()));
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ErrorResponse> handleValidation(MethodArgumentNotValidException ex) {
        return ResponseEntity.badRequest().body(new ErrorResponse(400, "sku is required and quantity must be at least 1"));
    }
}
