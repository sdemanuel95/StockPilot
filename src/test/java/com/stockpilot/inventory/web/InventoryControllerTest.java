package com.stockpilot.inventory.web;

import com.stockpilot.infrastructure.web.GlobalExceptionHandler;
import com.stockpilot.inventory.domain.InventoryBalance;
import com.stockpilot.inventory.domain.InventoryMovement;
import com.stockpilot.inventory.domain.MovementType;
import com.stockpilot.inventory.service.InventoryService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(InventoryController.class)
@Import(GlobalExceptionHandler.class)
class InventoryControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private InventoryService inventoryService;

    @Test
    void getBalanceIncludesReservedAndAvailableQuantities() throws Exception {
        UUID productId = UUID.randomUUID();
        Instant now = Instant.now();
        InventoryBalance balance = new InventoryBalance(UUID.randomUUID(), productId, 10, 3, now, now);
        when(inventoryService.getBalance(productId)).thenReturn(balance);

        mockMvc.perform(get("/api/v1/inventory/products/{productId}", productId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.quantity").value(10))
                .andExpect(jsonPath("$.reservedQuantity").value(3))
                .andExpect(jsonPath("$.availableQuantity").value(7));
    }

    @Test
    void getMovementsIncludesReservedTransition() throws Exception {
        UUID productId = UUID.randomUUID();
        Instant now = Instant.now();
        InventoryMovement movement = InventoryMovement.of(productId, MovementType.RESERVATION, 3,
                10, 10, 0, 3, "Order reserved", "order-1");
        when(inventoryService.getMovements(eq(productId), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(movement)));

        mockMvc.perform(get("/api/v1/inventory/products/{productId}/movements", productId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].movementType").value("RESERVATION"))
                .andExpect(jsonPath("$.content[0].previousReserved").value(0))
                .andExpect(jsonPath("$.content[0].newReserved").value(3))
                .andExpect(jsonPath("$.content[0].previousBalance").value(10))
                .andExpect(jsonPath("$.content[0].newBalance").value(10));
    }

}
