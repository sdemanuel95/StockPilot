package com.stockpilot.order.service;

import com.stockpilot.catalog.domain.Product;
import com.stockpilot.catalog.domain.ProductStatus;
import com.stockpilot.catalog.repository.ProductRepository;
import com.stockpilot.catalog.service.ProductNotFoundException;
import com.stockpilot.customer.domain.Customer;
import com.stockpilot.customer.domain.CustomerStatus;
import com.stockpilot.customer.repository.CustomerRepository;
import com.stockpilot.customer.service.CustomerNotFoundException;
import com.stockpilot.inventory.service.InsufficientStockException;
import com.stockpilot.inventory.service.InventoryService;
import com.stockpilot.order.domain.Order;
import com.stockpilot.order.domain.OrderItem;
import com.stockpilot.order.domain.OrderStatus;
import com.stockpilot.order.repository.OrderRepository;
import com.stockpilot.order.web.CreateOrderItemRequest;
import com.stockpilot.order.web.CreateOrderRequest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class OrderServiceTest {

    @Mock
    private OrderRepository orderRepository;

    @Mock
    private CustomerRepository customerRepository;

    @Mock
    private ProductRepository productRepository;

    @Mock
    private InventoryService inventoryService;

    private OrderService service;

    @BeforeEach
    void setUp() {
        service = new OrderService(orderRepository, customerRepository, productRepository, inventoryService);
    }

    @Test
    void createBuildsOrderSnapshotsAndReservesStock() {
        UUID customerId = UUID.randomUUID();
        UUID productId = UUID.randomUUID();
        Instant now = Instant.now();
        Customer customer = new Customer(customerId, "Acme", "buyer@acme.com", null, CustomerStatus.ACTIVE, now, now);
        Product product = new Product(productId, "SKU-1", "Widget", null, new BigDecimal("10.00"), ProductStatus.ACTIVE, now, now);
        when(customerRepository.findById(customerId)).thenReturn(Optional.of(customer));
        when(productRepository.findById(productId)).thenReturn(Optional.of(product));
        when(orderRepository.save(any(Order.class))).thenAnswer(inv -> inv.getArgument(0));

        Order result = service.create(new CreateOrderRequest(customerId,
                List.of(new CreateOrderItemRequest(productId, 3))));

        assertThat(result.getStatus()).isEqualTo(OrderStatus.CREATED);
        assertThat(result.getCustomerId()).isEqualTo(customerId);
        assertThat(result.getIdempotencyKey()).isNull();
        assertThat(result.getTotalAmount()).isEqualByComparingTo("30.00");
        assertThat(result.getItems()).singleElement().satisfies(item -> {
            assertThat(item.getProductSku()).isEqualTo("SKU-1");
            assertThat(item.getProductName()).isEqualTo("Widget");
            assertThat(item.getUnitPrice()).isEqualByComparingTo("10.00");
            assertThat(item.getQuantity()).isEqualTo(3);
            assertThat(item.getLineTotal()).isEqualByComparingTo("30.00");
        });
        verify(inventoryService).reserve(productId, 3, result.getId());
        verify(orderRepository).save(any(Order.class));
    }

    @Test
    void createWithIdempotencyKeyReplaysExistingOrder() {
        UUID customerId = UUID.randomUUID();
        Order existing = Order.create(customerId, "key-1");
        when(orderRepository.findByIdempotencyKey("key-1")).thenReturn(Optional.of(existing));

        Order result = service.create(new CreateOrderRequest(customerId,
                List.of(new CreateOrderItemRequest(UUID.randomUUID(), 1))), " key-1 ");

        assertThat(result).isSameAs(existing);
        verifyNoInteractions(customerRepository, productRepository, inventoryService);
        verify(orderRepository, never()).save(any());
    }

    @Test
    void createStoresIdempotencyKeyOnNewOrder() {
        UUID customerId = UUID.randomUUID();
        UUID productId = UUID.randomUUID();
        Instant now = Instant.now();
        when(customerRepository.findById(customerId))
                .thenReturn(Optional.of(new Customer(customerId, "Acme", "buyer@acme.com", null, CustomerStatus.ACTIVE, now, now)));
        when(productRepository.findById(productId))
                .thenReturn(Optional.of(new Product(productId, "SKU-1", "Widget", null, new BigDecimal("10.00"), ProductStatus.ACTIVE, now, now)));
        when(orderRepository.findByIdempotencyKey("key-2")).thenReturn(Optional.empty());
        when(orderRepository.saveAndFlush(any(Order.class))).thenAnswer(inv -> inv.getArgument(0));

        Order result = service.create(new CreateOrderRequest(customerId,
                List.of(new CreateOrderItemRequest(productId, 1))), "key-2");

        assertThat(result.getIdempotencyKey()).isEqualTo("key-2");
        verify(inventoryService).reserve(productId, 1, result.getId());
    }

    @Test
    void createRejectsTooLongIdempotencyKey() {
        assertThatThrownBy(() -> service.create(
                new CreateOrderRequest(UUID.randomUUID(), List.of(new CreateOrderItemRequest(UUID.randomUUID(), 1))),
                "K".repeat(101)))
                .isInstanceOf(InvalidOrderException.class)
                .hasMessageContaining("Idempotency-Key");
        verifyNoInteractions(orderRepository, inventoryService);
    }

    @Test
    void createDoesNotReserveWhenAnyItemCannotBeReserved() {
        UUID customerId = UUID.randomUUID();
        UUID firstProduct = UUID.fromString("00000000-0000-0000-0000-000000000001");
        UUID secondProduct = UUID.fromString("00000000-0000-0000-0000-000000000002");
        Instant now = Instant.now();
        when(customerRepository.findById(customerId))
                .thenReturn(Optional.of(new Customer(customerId, "Acme", "buyer@acme.com", null, CustomerStatus.ACTIVE, now, now)));
        when(productRepository.findById(firstProduct))
                .thenReturn(Optional.of(new Product(firstProduct, "SKU-1", "Widget", null, new BigDecimal("10.00"), ProductStatus.ACTIVE, now, now)));
        when(productRepository.findById(secondProduct))
                .thenReturn(Optional.of(new Product(secondProduct, "SKU-2", "Bolt", null, new BigDecimal("5.00"), ProductStatus.ACTIVE, now, now)));
        org.mockito.Mockito.doAnswer(inv -> {
            if (secondProduct.equals(inv.getArgument(0))) {
                throw new InsufficientStockException(secondProduct.toString());
            }
            return null;
        }).when(inventoryService).reserve(any(), anyLong(), any());

        assertThatThrownBy(() -> service.create(new CreateOrderRequest(customerId, List.of(
                new CreateOrderItemRequest(firstProduct, 2),
                new CreateOrderItemRequest(secondProduct, 5)))))
                .isInstanceOf(InsufficientStockException.class);

        verify(inventoryService).reserve(eq(firstProduct), eq(2L), any());
        verify(orderRepository, never()).save(any());
    }

    @Test
    void createRejectsUnknownCustomer() {
        UUID customerId = UUID.randomUUID();
        when(customerRepository.findById(customerId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.create(new CreateOrderRequest(customerId,
                List.of(new CreateOrderItemRequest(UUID.randomUUID(), 1)))))
                .isInstanceOf(CustomerNotFoundException.class);

        verify(orderRepository, never()).save(any());
        verifyNoInteractions(inventoryService);
    }

    @Test
    void createRejectsInactiveCustomer() {
        UUID customerId = UUID.randomUUID();
        Instant now = Instant.now();
        Customer customer = new Customer(customerId, "Acme", "buyer@acme.com", null, CustomerStatus.INACTIVE, now, now);
        when(customerRepository.findById(customerId)).thenReturn(Optional.of(customer));

        assertThatThrownBy(() -> service.create(new CreateOrderRequest(customerId,
                List.of(new CreateOrderItemRequest(UUID.randomUUID(), 1)))))
                .isInstanceOf(CustomerNotActiveException.class);

        verify(orderRepository, never()).save(any());
        verifyNoInteractions(inventoryService);
    }

    @Test
    void createRejectsDuplicateProducts() {
        UUID customerId = UUID.randomUUID();
        UUID productId = UUID.randomUUID();
        Instant now = Instant.now();
        Customer customer = new Customer(customerId, "Acme", "buyer@acme.com", null, CustomerStatus.ACTIVE, now, now);
        when(customerRepository.findById(customerId)).thenReturn(Optional.of(customer));

        List<CreateOrderItemRequest> items = List.of(
                new CreateOrderItemRequest(productId, 1),
                new CreateOrderItemRequest(productId, 2)
        );
        assertThatThrownBy(() -> service.create(new CreateOrderRequest(customerId, items)))
                .isInstanceOf(InvalidOrderException.class)
                .hasMessageContaining("Duplicate product");

        verify(productRepository, never()).findById(any());
        verify(orderRepository, never()).save(any());
        verifyNoInteractions(inventoryService);
    }

    @Test
    void createRejectsInactiveProduct() {
        UUID customerId = UUID.randomUUID();
        UUID productId = UUID.randomUUID();
        Instant now = Instant.now();
        Customer customer = new Customer(customerId, "Acme", "buyer@acme.com", null, CustomerStatus.ACTIVE, now, now);
        Product product = new Product(productId, "SKU-1", "Widget", null, new BigDecimal("10.00"), ProductStatus.INACTIVE, now, now);
        when(customerRepository.findById(customerId)).thenReturn(Optional.of(customer));
        when(productRepository.findById(productId)).thenReturn(Optional.of(product));

        assertThatThrownBy(() -> service.create(new CreateOrderRequest(customerId,
                List.of(new CreateOrderItemRequest(productId, 1)))))
                .isInstanceOf(InvalidOrderException.class)
                .hasMessageContaining("not active");

        verify(orderRepository, never()).save(any());
        verifyNoInteractions(inventoryService);
    }

    @Test
    void createRejectsUnknownProduct() {
        UUID customerId = UUID.randomUUID();
        UUID productId = UUID.randomUUID();
        Instant now = Instant.now();
        Customer customer = new Customer(customerId, "Acme", "buyer@acme.com", null, CustomerStatus.ACTIVE, now, now);
        when(customerRepository.findById(customerId)).thenReturn(Optional.of(customer));
        when(productRepository.findById(productId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.create(new CreateOrderRequest(customerId,
                List.of(new CreateOrderItemRequest(productId, 1)))))
                .isInstanceOf(ProductNotFoundException.class);

        verify(orderRepository, never()).save(any());
        verifyNoInteractions(inventoryService);
    }

    @Test
    void confirmConsumesReservationsForAllItems() {
        UUID firstProduct = UUID.fromString("00000000-0000-0000-0000-000000000001");
        UUID secondProduct = UUID.fromString("00000000-0000-0000-0000-000000000002");
        Order order = Order.create(UUID.randomUUID());
        order.addItem(OrderItem.create(firstProduct, "SKU-1", "Widget", new BigDecimal("10.00"), 2));
        order.addItem(OrderItem.create(secondProduct, "SKU-2", "Bolt", new BigDecimal("5.00"), 1));
        when(orderRepository.findById(order.getId())).thenReturn(Optional.of(order));
        when(orderRepository.save(any(Order.class))).thenAnswer(inv -> inv.getArgument(0));

        Order result = service.confirm(order.getId());

        assertThat(result.getStatus()).isEqualTo(OrderStatus.CONFIRMED);
        verify(inventoryService).consumeReservation(firstProduct, 2, order.getId());
        verify(inventoryService).consumeReservation(secondProduct, 1, order.getId());
    }

    @Test
    void confirmDoesNotConsumeAnyReservationWhenAnyItemFails() {
        UUID firstProduct = UUID.fromString("00000000-0000-0000-0000-000000000001");
        UUID secondProduct = UUID.fromString("00000000-0000-0000-0000-000000000002");
        Order order = Order.create(UUID.randomUUID());
        order.addItem(OrderItem.create(firstProduct, "SKU-1", "Widget", new BigDecimal("10.00"), 2));
        order.addItem(OrderItem.create(secondProduct, "SKU-2", "Bolt", new BigDecimal("5.00"), 5));
        when(orderRepository.findById(order.getId())).thenReturn(Optional.of(order));
        org.mockito.Mockito.doAnswer(inv -> {
            if (secondProduct.equals(inv.getArgument(0))) {
                throw new InsufficientStockException(secondProduct.toString());
            }
            return null;
        }).when(inventoryService).consumeReservation(any(), anyLong(), any());

        assertThatThrownBy(() -> service.confirm(order.getId()))
                .isInstanceOf(InsufficientStockException.class);

        verify(inventoryService).consumeReservation(firstProduct, 2, order.getId());
        verify(orderRepository, never()).save(any());
    }

    @Test
    void confirmRejectsAlreadyConfirmedOrder() {
        UUID orderId = UUID.randomUUID();
        Order order = Order.create(UUID.randomUUID());
        order.addItem(OrderItem.create(UUID.randomUUID(), "SKU-1", "Widget", new BigDecimal("10.00"), 1));
        order.confirm();
        when(orderRepository.findById(orderId)).thenReturn(Optional.of(order));

        assertThatThrownBy(() -> service.confirm(orderId))
                .isInstanceOf(InvalidOrderStateException.class);

        verifyNoInteractions(inventoryService);
    }

    @Test
    void cancelDraftOrderReleasesReservations() {
        UUID productId = UUID.randomUUID();
        Order order = Order.create(UUID.randomUUID());
        order.addItem(OrderItem.create(productId, "SKU-1", "Widget", new BigDecimal("10.00"), 3));
        when(orderRepository.findById(order.getId())).thenReturn(Optional.of(order));
        when(orderRepository.save(any(Order.class))).thenAnswer(inv -> inv.getArgument(0));

        Order result = service.cancel(order.getId());

        assertThat(result.getStatus()).isEqualTo(OrderStatus.CANCELLED);
        verify(inventoryService).releaseReservation(productId, 3, order.getId());
    }

    @Test
    void cancelConfirmedOrderDoesNotChangeInventory() {
        UUID orderId = UUID.randomUUID();
        UUID productId = UUID.randomUUID();
        Order order = Order.create(UUID.randomUUID());
        order.addItem(OrderItem.create(productId, "SKU-1", "Widget", new BigDecimal("10.00"), 3));
        order.confirm();
        when(orderRepository.findById(orderId)).thenReturn(Optional.of(order));
        when(orderRepository.save(any(Order.class))).thenAnswer(inv -> inv.getArgument(0));

        Order result = service.cancel(orderId);

        assertThat(result.getStatus()).isEqualTo(OrderStatus.CANCELLED);
        verifyNoInteractions(inventoryService);
    }

    @Test
    void cancelRejectsCancelledOrder() {
        UUID orderId = UUID.randomUUID();
        Order order = Order.create(UUID.randomUUID());
        order.cancel();
        when(orderRepository.findById(orderId)).thenReturn(Optional.of(order));

        assertThatThrownBy(() -> service.cancel(orderId))
                .isInstanceOf(InvalidOrderStateException.class);

        verifyNoInteractions(inventoryService);
    }
}
