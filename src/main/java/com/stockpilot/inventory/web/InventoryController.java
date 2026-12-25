package com.stockpilot.inventory.web;

import com.stockpilot.catalog.service.ProductNotFoundException;
import com.stockpilot.catalog.service.ProductService;
import com.stockpilot.inventory.domain.InventoryBalance;
import com.stockpilot.inventory.domain.InventoryMovement;
import com.stockpilot.inventory.repository.InventoryBalanceRepository;
import com.stockpilot.inventory.repository.InventoryMovementRepository;
import com.stockpilot.inventory.service.InsufficientStockException;
import com.stockpilot.inventory.service.InventoryAlreadyInitializedException;
import com.stockpilot.inventory.service.InventoryNotInitializedException;
import com.stockpilot.inventory.service.InventoryService;
import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.util.UriComponentsBuilder;
import org.springframework.data.web.PageableDefault;
import org.springframework.data.web.PagedModel;

import java.net.URI;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/inventory")
public class InventoryController {

    private final InventoryService inventoryService;

    public InventoryController(InventoryService inventoryService) {
        this.inventoryService = inventoryService;
    }

    @PostMapping("/products/{productId}/initialize")
    public ResponseEntity<InventoryBalanceResponse> initialize(@PathVariable UUID productId,
                                                               @Valid @RequestBody InitializeInventoryRequest request,
                                                               UriComponentsBuilder uriBuilder) {
        InventoryBalance balance = inventoryService.initialize(productId, request);
        URI location = uriBuilder.path("/api/v1/inventory/products/{productId}").buildAndExpand(productId).toUri();
        return ResponseEntity.created(location).body(InventoryBalanceResponse.from(balance));
    }

    @PostMapping("/products/{productId}/receipts")
    public ResponseEntity<InventoryBalanceResponse> receive(@PathVariable UUID productId,
                                                            @Valid @RequestBody ReceiptRequest request) {
        InventoryBalance balance = inventoryService.receive(productId, request);
        return ResponseEntity.status(201).body(InventoryBalanceResponse.from(balance));
    }

    @PostMapping("/products/{productId}/adjustments")
    public ResponseEntity<InventoryBalanceResponse> adjust(@PathVariable UUID productId,
                                                           @Valid @RequestBody AdjustmentRequest request) {
        InventoryBalance balance = inventoryService.adjust(productId, request);
        return ResponseEntity.status(201).body(InventoryBalanceResponse.from(balance));
    }

    @GetMapping("/products/{productId}")
    public ResponseEntity<InventoryBalanceResponse> getBalance(@PathVariable UUID productId) {
        return ResponseEntity.ok(InventoryBalanceResponse.from(inventoryService.getBalance(productId)));
    }

    @GetMapping("/products/{productId}/movements")
    public ResponseEntity<PagedModel<InventoryMovementResponse>> getMovements(
            @PathVariable UUID productId,
            @PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable) {
        Page<InventoryMovementResponse> page = inventoryService.getMovements(productId, pageable)
                .map(InventoryMovementResponse::from);
        return ResponseEntity.ok(new PagedModel<>(page));
    }
}
