package com.stockpilot.inventory.web;

import com.stockpilot.infrastructure.web.ApiErrorResponse;
import com.stockpilot.inventory.domain.InventoryBalance;
import com.stockpilot.inventory.service.InventoryStockService;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.util.UriComponentsBuilder;

import java.net.URI;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/inventory/stocks")
@Tag(name = "Inventory (Legacy)")
@ApiResponses({
        @ApiResponse(responseCode = "400", description = "Invalid request or validation error",
                content = @Content(schema = @Schema(implementation = ApiErrorResponse.class))),
        @ApiResponse(responseCode = "404", description = "Product or stock not found",
                content = @Content(schema = @Schema(implementation = ApiErrorResponse.class))),
        @ApiResponse(responseCode = "409", description = "Already initialized or insufficient stock",
                content = @Content(schema = @Schema(implementation = ApiErrorResponse.class)))
})
public class InventoryStockController {

    private final InventoryStockService inventoryStockService;

    public InventoryStockController(InventoryStockService inventoryStockService) {
        this.inventoryStockService = inventoryStockService;
    }

    @PostMapping
    public ResponseEntity<InventoryStockResponse> initialize(@Valid @RequestBody InitializeStockRequest request,
                                                             UriComponentsBuilder uriBuilder) {
        InventoryBalance created = inventoryStockService.initialize(request);
        URI location = uriBuilder.path("/api/v1/inventory/stocks/{productId}")
                .buildAndExpand(created.getProductId()).toUri();
        return ResponseEntity.created(location).body(InventoryStockResponse.from(created));
    }

    @GetMapping("/{productId}")
    public ResponseEntity<InventoryStockResponse> getByProductId(@PathVariable UUID productId) {
        return ResponseEntity.ok(InventoryStockResponse.from(inventoryStockService.getByProductId(productId)));
    }

    @PostMapping("/{productId}/adjustments")
    public ResponseEntity<InventoryStockResponse> adjust(@PathVariable UUID productId,
                                                         @Valid @RequestBody AdjustStockRequest request) {
        InventoryBalance updated = inventoryStockService.adjust(productId, request);
        return ResponseEntity.ok(InventoryStockResponse.from(updated));
    }
}
