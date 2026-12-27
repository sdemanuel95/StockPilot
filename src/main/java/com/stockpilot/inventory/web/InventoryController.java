package com.stockpilot.inventory.web;

import com.stockpilot.infrastructure.web.ApiErrorResponse;
import com.stockpilot.inventory.domain.InventoryBalance;
import com.stockpilot.inventory.service.InventoryService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.ResponseEntity;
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
@Tag(name = "Inventory")
@ApiResponses({
        @ApiResponse(responseCode = "400", description = "Invalid request or validation error",
                content = @Content(schema = @Schema(implementation = ApiErrorResponse.class))),
        @ApiResponse(responseCode = "404", description = "Product or inventory not initialized",
                content = @Content(schema = @Schema(implementation = ApiErrorResponse.class))),
        @ApiResponse(responseCode = "409", description = "Already initialized, insufficient stock or invalid reservation",
                content = @Content(schema = @Schema(implementation = ApiErrorResponse.class)))
})
public class InventoryController {

    private final InventoryService inventoryService;

    public InventoryController(InventoryService inventoryService) {
        this.inventoryService = inventoryService;
    }

    @Operation(summary = "Initialize inventory", description = "Creates the balance and one INITIALIZATION movement; allowed once per product")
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

    @Operation(summary = "Get movement history", description = "Paged append-only audit trail, newest first by default")
    @GetMapping("/products/{productId}/movements")
    public ResponseEntity<PagedModel<InventoryMovementResponse>> getMovements(
            @PathVariable UUID productId,
            @PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable) {
        Page<InventoryMovementResponse> page = inventoryService.getMovements(productId, pageable)
                .map(InventoryMovementResponse::from);
        return ResponseEntity.ok(new PagedModel<>(page));
    }
}
