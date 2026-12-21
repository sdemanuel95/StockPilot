package com.stockpilot.inventory.service;

import com.stockpilot.catalog.repository.ProductRepository;
import com.stockpilot.catalog.service.ProductNotFoundException;
import com.stockpilot.inventory.domain.InventoryStock;
import com.stockpilot.inventory.repository.InventoryStockRepository;
import com.stockpilot.inventory.web.AdjustStockRequest;
import com.stockpilot.inventory.web.InitializeStockRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Service
public class InventoryStockService {

    private final InventoryStockRepository inventoryStockRepository;
    private final ProductRepository productRepository;

    public InventoryStockService(InventoryStockRepository inventoryStockRepository, ProductRepository productRepository) {
        this.inventoryStockRepository = inventoryStockRepository;
        this.productRepository = productRepository;
    }

    @Transactional
    public InventoryStock initialize(InitializeStockRequest request) {
        UUID productId = request.productId();
        if (!productRepository.existsById(productId)) {
            throw new ProductNotFoundException(productId.toString());
        }
        if (inventoryStockRepository.existsByProductId(productId)) {
            throw new InventoryStockAlreadyExistsException(productId.toString());
        }
        InventoryStock stock = InventoryStock.initialize(productId, request.initialQuantity());
        return inventoryStockRepository.save(stock);
    }

    @Transactional(readOnly = true)
    public InventoryStock getByProductId(UUID productId) {
        return inventoryStockRepository.findByProductId(productId)
                .orElseThrow(() -> new InventoryStockNotFoundException(productId.toString()));
    }

    @Transactional
    public InventoryStock adjust(UUID productId, AdjustStockRequest request) {
        InventoryStock stock = getByProductId(productId);
        try {
            stock.adjust(request.delta());
        } catch (IllegalArgumentException ex) {
            throw new InsufficientStockException(productId.toString());
        }
        return inventoryStockRepository.save(stock);
    }
}
