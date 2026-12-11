package com.hemanth.inventory;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class InventoryService {

    private final StockRepository repository;

    public InventoryService(StockRepository repository) {
        this.repository = repository;
    }

    @Transactional(readOnly = true)
    public StockItem get(String sku) {
        return repository.findById(sku)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "No stock record for " + sku));
    }

    @Transactional
    public void reserve(String sku, int quantity) {
        if (repository.reserve(sku, quantity) == 0) {
            if (!repository.existsById(sku)) {
                throw new ResponseStatusException(HttpStatus.NOT_FOUND, "No stock record for " + sku);
            }
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Not enough stock for " + sku);
        }
    }

    @Transactional
    public void release(String sku, int quantity) {
        if (repository.release(sku, quantity) == 0) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "No stock record for " + sku);
        }
    }
}
