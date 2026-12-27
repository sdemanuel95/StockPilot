package com.stockpilot.order.web;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.stockpilot.infrastructure.web.GlobalExceptionHandler;
import com.stockpilot.inventory.service.InsufficientStockException;
import com.stockpilot.order.domain.Order;
import com.stockpilot.order.domain.OrderItem;
import com.stockpilot.order.domain.OrderStatus;
import com.stockpilot.order.service.InvalidOrderStateException;
import com.stockpilot.order.service.OrderNotFoundException;
import com.stockpilot.order.service.OrderService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.nullable;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(OrderController.class)
@Import(GlobalExceptionHandler.class)
class OrderControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @MockBean
    private OrderService orderService;

    @Test
    void createReturnsCreatedOrder() throws Exception {
        UUID customerId = UUID.randomUUID();
        UUID productId = UUID.randomUUID();
        Order order = sampleOrder(customerId, productId);
        when(orderService.create(any(CreateOrderRequest.class), nullable(String.class))).thenReturn(order);

        CreateOrderRequest request = new CreateOrderRequest(customerId,
                List.of(new CreateOrderItemRequest(productId, 2)));
        mockMvc.perform(post("/api/v1/orders")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", "http://localhost/api/v1/orders/" + order.getId()))
                .andExpect(jsonPath("$.status").value("CREATED"))
                .andExpect(jsonPath("$.totalAmount").value(20.00))
                .andExpect(jsonPath("$.items[0].productSku").value("SKU-1"));
    }

    @Test
    void createForwardsIdempotencyKey() throws Exception {
        UUID customerId = UUID.randomUUID();
        UUID productId = UUID.randomUUID();
        Order order = sampleOrder(customerId, productId);
        when(orderService.create(any(CreateOrderRequest.class), eq("idem-123"))).thenReturn(order);

        CreateOrderRequest request = new CreateOrderRequest(customerId,
                List.of(new CreateOrderItemRequest(productId, 2)));
        mockMvc.perform(post("/api/v1/orders")
                        .header("Idempotency-Key", "idem-123")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(order.getId().toString()));

        verify(orderService).create(any(CreateOrderRequest.class), eq("idem-123"));
    }

    @Test
    void createReturnsValidationError() throws Exception {
        mockMvc.perform(post("/api/v1/orders")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"customerId\":\"" + UUID.randomUUID() + "\",\"items\":[]}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
    }

    @Test
    void getReturnsNotFound() throws Exception {
        UUID id = UUID.randomUUID();
        when(orderService.getById(id)).thenThrow(new OrderNotFoundException(id.toString()));

        mockMvc.perform(get("/api/v1/orders/{id}", id))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("ORDER_NOT_FOUND"));
    }

    @Test
    void listReturnsPagedOrders() throws Exception {
        Order order = sampleOrder(UUID.randomUUID(), UUID.randomUUID());
        when(orderService.list(any(Pageable.class))).thenReturn(new PageImpl<>(List.of(order)));

        mockMvc.perform(get("/api/v1/orders"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].status").value("CREATED"))
                .andExpect(jsonPath("$.page.totalElements").value(1));
    }

    @Test
    void confirmReturnsConflictOnInsufficientStock() throws Exception {
        UUID id = UUID.randomUUID();
        when(orderService.confirm(id)).thenThrow(new InsufficientStockException(UUID.randomUUID().toString()));

        mockMvc.perform(post("/api/v1/orders/{id}/confirm", id))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("INSUFFICIENT_STOCK"));
    }

    @Test
    void cancelReturnsConflictOnInvalidState() throws Exception {
        UUID id = UUID.randomUUID();
        when(orderService.cancel(id)).thenThrow(new InvalidOrderStateException(id.toString(), OrderStatus.CANCELLED));

        mockMvc.perform(post("/api/v1/orders/{id}/cancel", id))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("INVALID_ORDER_STATE"));
    }

    private Order sampleOrder(UUID customerId, UUID productId) {
        Order order = Order.create(customerId);
        order.addItem(OrderItem.create(productId, "SKU-1", "Widget", new BigDecimal("10.00"), 2));
        return order;
    }
}
