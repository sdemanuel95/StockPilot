package com.stockpilot.inventory.web;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.stockpilot.inventory.domain.InventoryBalance;
import com.stockpilot.inventory.service.InsufficientStockException;
import com.stockpilot.inventory.service.InventoryStockAlreadyExistsException;
import com.stockpilot.inventory.service.InventoryStockNotFoundException;
import com.stockpilot.inventory.service.InventoryStockService;
import com.stockpilot.infrastructure.web.GlobalExceptionHandler;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(InventoryStockController.class)
@Import(GlobalExceptionHandler.class)
class InventoryStockControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @MockBean
    private InventoryStockService inventoryStockService;

    @Test
    void initializeReturnsCreatedStock() throws Exception {
        UUID productId = UUID.randomUUID();
        InventoryBalance balance = new InventoryBalance(UUID.randomUUID(), productId, 10, Instant.now(), Instant.now());
        when(inventoryStockService.initialize(any(InitializeStockRequest.class))).thenReturn(balance);

        mockMvc.perform(post("/api/v1/inventory/stocks")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new InitializeStockRequest(productId, 10))))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", "http://localhost/api/v1/inventory/stocks/" + productId))
                .andExpect(jsonPath("$.productId").value(productId.toString()))
                .andExpect(jsonPath("$.quantityOnHand").value(10));
    }

    @Test
    void initializeReturnsLegacyConflictCodeWhenDuplicate() throws Exception {
        UUID productId = UUID.randomUUID();
        when(inventoryStockService.initialize(any(InitializeStockRequest.class)))
                .thenThrow(new InventoryStockAlreadyExistsException(productId.toString()));

        mockMvc.perform(post("/api/v1/inventory/stocks")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new InitializeStockRequest(productId, 10))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("INVENTORY_STOCK_ALREADY_EXISTS"));
    }

    @Test
    void getReturnsNotFoundWhenMissing() throws Exception {
        UUID productId = UUID.randomUUID();
        when(inventoryStockService.getByProductId(productId)).thenThrow(new InventoryStockNotFoundException(productId.toString()));

        mockMvc.perform(get("/api/v1/inventory/stocks/{productId}", productId))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("INVENTORY_STOCK_NOT_FOUND"));
    }

    @Test
    void adjustReturnsConflictOnInsufficientStock() throws Exception {
        UUID productId = UUID.randomUUID();
        when(inventoryStockService.adjust(eq(productId), any(AdjustStockRequest.class)))
                .thenThrow(new InsufficientStockException(productId.toString()));

        mockMvc.perform(post("/api/v1/inventory/stocks/{productId}/adjustments", productId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"delta\":-5,\"reason\":\"sale\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("INSUFFICIENT_STOCK"));
    }
}
