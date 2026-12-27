package com.stockpilot.catalog.web;

import com.stockpilot.catalog.domain.Product;
import com.stockpilot.catalog.domain.ProductStatus;
import com.stockpilot.catalog.service.ProductService;
import com.stockpilot.infrastructure.web.ApiErrorResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.data.web.PagedModel;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.util.UriComponentsBuilder;

import java.net.URI;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/products")
@Tag(name = "Catalog")
@ApiResponses({
        @ApiResponse(responseCode = "400", description = "Invalid request or validation error",
                content = @Content(schema = @Schema(implementation = ApiErrorResponse.class))),
        @ApiResponse(responseCode = "404", description = "Product not found",
                content = @Content(schema = @Schema(implementation = ApiErrorResponse.class))),
        @ApiResponse(responseCode = "409", description = "Duplicate SKU",
                content = @Content(schema = @Schema(implementation = ApiErrorResponse.class)))
})
public class ProductController {

    private final ProductService productService;

    public ProductController(ProductService productService) {
        this.productService = productService;
    }

    @PostMapping
    public ResponseEntity<ProductResponse> create(@Valid @RequestBody CreateProductRequest request,
                                                 UriComponentsBuilder uriBuilder) {
        Product created = productService.create(request);
        URI location = uriBuilder.path("/api/v1/products/{id}").buildAndExpand(created.getId()).toUri();
        return ResponseEntity.created(location).body(ProductResponse.from(created));
    }

    @GetMapping("/{id}")
    public ResponseEntity<ProductResponse> getById(@PathVariable UUID id) {
        return ResponseEntity.ok(ProductResponse.from(productService.getById(id)));
    }

    @GetMapping
    public ResponseEntity<PagedModel<ProductResponse>> list(@RequestParam(required = false) String sku,
                                                            @RequestParam(required = false) String name,
                                                            @RequestParam(required = false) ProductStatus status,
                                                            @PageableDefault(size = 20, sort = "name") Pageable pageable) {
        Page<ProductResponse> response = productService.list(sku, name, status, pageable).map(ProductResponse::from);
        return ResponseEntity.ok(new PagedModel<>(response));
    }

    @PutMapping("/{id}")
    public ResponseEntity<ProductResponse> update(@PathVariable UUID id,
                                                  @Valid @RequestBody UpdateProductRequest request) {
        Product updated = productService.update(id, request);
        return ResponseEntity.ok(ProductResponse.from(updated));
    }

    @Operation(summary = "Change product status", description = "Activate or deactivate a product without deleting it")
    @PatchMapping("/{id}/status")
    public ResponseEntity<ProductResponse> changeStatus(@PathVariable UUID id,
                                                        @Valid @RequestBody ChangeProductStatusRequest request) {
        Product updated = productService.changeStatus(id, request);
        return ResponseEntity.ok(ProductResponse.from(updated));
    }
}
