package com.stockpilot.order.service;

import com.stockpilot.catalog.domain.Product;
import com.stockpilot.catalog.domain.ProductStatus;
import com.stockpilot.catalog.repository.ProductRepository;
import com.stockpilot.catalog.service.ProductNotFoundException;
import com.stockpilot.customer.domain.Customer;
import com.stockpilot.customer.domain.CustomerStatus;
import com.stockpilot.customer.repository.CustomerRepository;
import com.stockpilot.customer.service.CustomerNotFoundException;
import com.stockpilot.inventory.domain.InventoryBalance;
import com.stockpilot.inventory.domain.InventoryMovement;
import com.stockpilot.inventory.repository.InventoryBalanceRepository;
import com.stockpilot.inventory.repository.InventoryMovementRepository;
import com.stockpilot.inventory.service.InsufficientStockException;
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
    private InventoryBalanceRepository inventoryBalanceRepository;

    @Mock
    private InventoryMovementRepository inventoryMovementRepository;

    private OrderService service;

    @BeforeEach
    void setUp() {
        service = new OrderService(orderRepository, customerRepository, productRepository, inventoryBalanceRepository, inventoryMovementRepository);
    }

    @Test
    void createBuildsOrderWithProductSnapshotsAndTotal() {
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
        assertThat(result.getTotalAmount()).isEqualByComparingTo("30.00");
        assertThat(result.getItems()).singleElement().satisfies(item -> {
            assertThat(item.getProductSku()).isEqualTo("SKU-1");
            assertThat(item.getProductName()).isEqualTo("Widget");
            assertThat(item.getUnitPrice()).isEqualByComparingTo("10.00");
            assertThat(item.getQuantity()).isEqualTo(3);
            assertThat(item.getLineTotal()).isEqualByComparingTo("30.00");
        });
        verify(orderRepository).save(any(Order.class));
    }

    @Test
    void createRejectsUnknownCustomer() {
        UUID customerId = UUID.randomUUID();
        when(customerRepository.findById(customerId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.create(new CreateOrderRequest(customerId,
                List.of(new CreateOrderItemRequest(UUID.randomUUID(), 1)))))
                .isInstanceOf(CustomerNotFoundException.class);

        verify(orderRepository, never()).save(any());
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
    }

    @Test
    void confirmDeductsStockForAllItems() {
        UUID orderId = UUID.randomUUID();
        UUID customerId = UUID.randomUUID();
        UUID firstProduct = UUID.randomUUID();
        UUID secondProduct = UUID.randomUUID();
        Order order = Order.create(customerId);
        order.addItem(OrderItem.create(firstProduct, "SKU-1", "Widget", new BigDecimal("10.00"), 2));
        order.addItem(OrderItem.create(secondProduct, "SKU-2", "Bolt", new BigDecimal("5.00"), 1));
        InventoryBalance firstBalance = new InventoryBalance(UUID.randomUUID(), firstProduct, 10, Instant.now(), Instant.now());
        InventoryBalance secondBalance = new InventoryBalance(UUID.randomUUID(), secondProduct, 3, Instant.now(), Instant.now());
        when(orderRepository.findById(orderId)).thenReturn(Optional.of(order));
        org.mockito.Mockito.lenient().when(inventoryBalanceRepository.findByProductIdForUpdate(firstProduct)).thenReturn(Optional.of(firstBalance));
        org.mockito.Mockito.lenient().when(inventoryBalanceRepository.findByProductIdForUpdate(secondProduct)).thenReturn(Optional.of(secondBalance));
        when(orderRepository.save(any(Order.class))).thenAnswer(inv -> inv.getArgument(0));

        Order result = service.confirm(orderId);

        assertThat(result.getStatus()).isEqualTo(OrderStatus.CONFIRMED);
        assertThat(firstBalance.getQuantity()).isEqualTo(8);
        assertThat(secondBalance.getQuantity()).isEqualTo(2);
        verify(inventoryBalanceRepository).save(firstBalance);
        verify(inventoryBalanceRepository).save(secondBalance);
        verify(inventoryMovementRepository, org.mockito.Mockito.times(2)).save(any(InventoryMovement.class));
    }

    @Test
    void confirmDoesNotMutateStockWhenAnyItemHasInsufficientStock() {
        UUID orderId = UUID.randomUUID();
        UUID firstProduct = UUID.randomUUID();
        UUID secondProduct = UUID.randomUUID();
        Order order = Order.create(UUID.randomUUID());
        order.addItem(OrderItem.create(firstProduct, "SKU-1", "Widget", new BigDecimal("10.00"), 2));
        order.addItem(OrderItem.create(secondProduct, "SKU-2", "Bolt", new BigDecimal("5.00"), 5));
        InventoryBalance firstBalance = new InventoryBalance(UUID.randomUUID(), firstProduct, 10, Instant.now(), Instant.now());
        InventoryBalance secondBalance = new InventoryBalance(UUID.randomUUID(), secondProduct, 1, Instant.now(), Instant.now());
        when(orderRepository.findById(orderId)).thenReturn(Optional.of(order));
        org.mockito.Mockito.lenient().when(inventoryBalanceRepository.findByProductIdForUpdate(firstProduct)).thenReturn(Optional.of(firstBalance));
        org.mockito.Mockito.lenient().when(inventoryBalanceRepository.findByProductIdForUpdate(secondProduct)).thenReturn(Optional.of(secondBalance));

        assertThatThrownBy(() -> service.confirm(orderId))
                .isInstanceOf(InsufficientStockException.class);

        assertThat(firstBalance.getQuantity()).isEqualTo(10);
        assertThat(secondBalance.getQuantity()).isEqualTo(1);
        verify(inventoryBalanceRepository, never()).save(any());
        verify(inventoryMovementRepository, never()).save(any());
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

        verifyNoInteractions(inventoryBalanceRepository);
        verifyNoInteractions(inventoryMovementRepository);
    }

    @Test
    void cancelRestoresStockForConfirmedOrder() {
        UUID orderId = UUID.randomUUID();
        UUID productId = UUID.randomUUID();
        Order order = Order.create(UUID.randomUUID());
        order.addItem(OrderItem.create(productId, "SKU-1", "Widget", new BigDecimal("10.00"), 3));
        order.confirm();
        InventoryBalance balance = new InventoryBalance(UUID.randomUUID(), productId, 7, Instant.now(), Instant.now());
        when(orderRepository.findById(orderId)).thenReturn(Optional.of(order));
        when(inventoryBalanceRepository.findByProductIdForUpdate(productId)).thenReturn(Optional.of(balance));
        when(orderRepository.save(any(Order.class))).thenAnswer(inv -> inv.getArgument(0));

        Order result = service.cancel(orderId);

        assertThat(result.getStatus()).isEqualTo(OrderStatus.CANCELLED);
        assertThat(balance.getQuantity()).isEqualTo(10);
        verify(inventoryBalanceRepository).save(balance);
        verify(inventoryMovementRepository).save(any(InventoryMovement.class));
    }

    @Test
    void cancelDraftOrderDoesNotTouchStock() {
        UUID orderId = UUID.randomUUID();
        Order order = Order.create(UUID.randomUUID());
        order.addItem(OrderItem.create(UUID.randomUUID(), "SKU-1", "Widget", new BigDecimal("10.00"), 1));
        when(orderRepository.findById(orderId)).thenReturn(Optional.of(order));
        when(orderRepository.save(any(Order.class))).thenAnswer(inv -> inv.getArgument(0));

        Order result = service.cancel(orderId);

        assertThat(result.getStatus()).isEqualTo(OrderStatus.CANCELLED);
        verifyNoInteractions(inventoryBalanceRepository);
        verifyNoInteractions(inventoryMovementRepository);
    }

    @Test
    void cancelRejectsCancelledOrder() {
        UUID orderId = UUID.randomUUID();
        Order order = Order.create(UUID.randomUUID());
        order.cancel();
        when(orderRepository.findById(orderId)).thenReturn(Optional.of(order));

        assertThatThrownBy(() -> service.cancel(orderId))
                .isInstanceOf(InvalidOrderStateException.class);

        verifyNoInteractions(inventoryBalanceRepository);
        verifyNoInteractions(inventoryMovementRepository);
    }
}
