package com.stockpilot.catalog.web;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.stockpilot.catalog.domain.Product;
import com.stockpilot.catalog.domain.ProductStatus;
import com.stockpilot.catalog.service.DuplicateSkuException;
import com.stockpilot.catalog.service.ProductNotFoundException;
import com.stockpilot.catalog.service.ProductService;
import com.stockpilot.infrastructure.web.GlobalExceptionHandler;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(ProductController.class)
@Import(GlobalExceptionHandler.class)
class ProductControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @MockBean
    private ProductService productService;

    @Test
    void createReturnsCreatedProduct() throws Exception {
        UUID id = UUID.randomUUID();
        Instant now = Instant.now();
        Product product = new Product(id, "SKU-1", "Widget", "Desc", new BigDecimal("10.00"), ProductStatus.ACTIVE, now, now);
        when(productService.create(any(CreateProductRequest.class))).thenReturn(product);

        CreateProductRequest request = new CreateProductRequest("SKU-1", "Widget", "Desc", new BigDecimal("10.00"));

        mockMvc.perform(post("/api/v1/products")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", "http://localhost/api/v1/products/" + id))
                .andExpect(jsonPath("$.id").value(id.toString()))
                .andExpect(jsonPath("$.sku").value("SKU-1"))
                .andExpect(jsonPath("$.status").value("ACTIVE"));
    }

    @Test
    void createReturnsValidationErrorForInvalidPayload() throws Exception {
        String invalidJson = """
                {"sku":"","name":"","unitPrice":0}
                """;

        mockMvc.perform(post("/api/v1/products")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(invalidJson))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.details").isArray());
    }

    @Test
    void getByIdReturnsNotFoundWhenMissing() throws Exception {
        UUID id = UUID.randomUUID();
        when(productService.getById(id)).thenThrow(new ProductNotFoundException(id.toString()));

        mockMvc.perform(get("/api/v1/products/{id}", id))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("PRODUCT_NOT_FOUND"))
                .andExpect(jsonPath("$.path").value("/api/v1/products/" + id));
    }

    @Test
    void createReturnsConflictOnDuplicateSku() throws Exception {
        when(productService.create(any(CreateProductRequest.class))).thenThrow(new DuplicateSkuException("SKU-1"));
        CreateProductRequest request = new CreateProductRequest("SKU-1", "Widget", null, new BigDecimal("10.00"));

        mockMvc.perform(post("/api/v1/products")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("DUPLICATE_SKU"));
    }

    @Test
    void listReturnsPagedProducts() throws Exception {
        UUID id = UUID.randomUUID();
        Instant now = Instant.now();
        Product product = new Product(id, "SKU-1", "Widget", null, new BigDecimal("10.00"), ProductStatus.ACTIVE, now, now);
        Page<Product> page = new PageImpl<>(List.of(product));
        when(productService.list(isNull(), isNull(), isNull(), any(Pageable.class))).thenReturn(page);

        mockMvc.perform(get("/api/v1/products"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].id").value(id.toString()))
                .andExpect(jsonPath("$.content[0].sku").value("SKU-1"))
                .andExpect(jsonPath("$.page.size").exists())
                .andExpect(jsonPath("$.page.totalElements").value(1));
    }

    @Test
    void listPassesFiltersToService() throws Exception {
        Page<Product> page = new PageImpl<>(List.of());
        when(productService.list(eq("SKU-1"), eq("Wid"), eq(ProductStatus.ACTIVE), any(Pageable.class))).thenReturn(page);

        mockMvc.perform(get("/api/v1/products")
                        .param("sku", "SKU-1")
                        .param("name", "Wid")
                        .param("status", "ACTIVE"))
                .andExpect(status().isOk());

        verify(productService).list(eq("SKU-1"), eq("Wid"), eq(ProductStatus.ACTIVE), any(Pageable.class));
    }

    @Test
    void updateReturnsUpdatedProduct() throws Exception {
        UUID id = UUID.randomUUID();
        Instant now = Instant.now();
        Product product = new Product(id, "SKU-1", "New Name", "New desc", new BigDecimal("12.00"), ProductStatus.ACTIVE, now, now);
        when(productService.update(eq(id), any(UpdateProductRequest.class))).thenReturn(product);

        mockMvc.perform(put("/api/v1/products/{id}", id)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"New Name","description":"New desc","unitPrice":12.00}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(id.toString()))
                .andExpect(jsonPath("$.name").value("New Name"))
                .andExpect(jsonPath("$.unitPrice").value(12.00));
    }

    @Test
    void updateRejectsZeroPrice() throws Exception {
        UUID id = UUID.randomUUID();

        mockMvc.perform(put("/api/v1/products/{id}", id)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"Name","description":"Desc","unitPrice":0}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
    }

    @Test
    void changeStatusReturnsUpdatedProduct() throws Exception {
        UUID id = UUID.randomUUID();
        Instant now = Instant.now();
        Product product = new Product(id, "SKU-1", "Widget", null, new BigDecimal("10.00"), ProductStatus.INACTIVE, now, now);
        when(productService.changeStatus(eq(id), any(ChangeProductStatusRequest.class))).thenReturn(product);

        mockMvc.perform(patch("/api/v1/products/{id}/status", id)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"status":"INACTIVE"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("INACTIVE"));
    }

    @Test
    void changeStatusRejectsInvalidStatus() throws Exception {
        UUID id = UUID.randomUUID();

        mockMvc.perform(patch("/api/v1/products/{id}/status", id)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"status":"DISABLED"}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("BAD_REQUEST"));
    }
}
