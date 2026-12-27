package com.stockpilot.order.service;

import com.stockpilot.catalog.domain.Product;
import com.stockpilot.catalog.domain.ProductStatus;
import com.stockpilot.catalog.repository.ProductRepository;
import com.stockpilot.catalog.service.ProductNotFoundException;
import com.stockpilot.customer.domain.Customer;
import com.stockpilot.customer.domain.CustomerStatus;
import com.stockpilot.customer.repository.CustomerRepository;
import com.stockpilot.customer.service.CustomerNotFoundException;
import com.stockpilot.inventory.service.InventoryService;
import com.stockpilot.order.domain.Order;
import com.stockpilot.order.domain.OrderItem;
import com.stockpilot.order.domain.OrderStatus;
import com.stockpilot.order.repository.OrderRepository;
import com.stockpilot.order.web.CreateOrderItemRequest;
import com.stockpilot.order.web.CreateOrderRequest;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

@Service
public class OrderService {

    private static final int MAX_IDEMPOTENCY_KEY_LENGTH = 100;

    private final OrderRepository orderRepository;
    private final CustomerRepository customerRepository;
    private final ProductRepository productRepository;
    private final InventoryService inventoryService;

    public OrderService(OrderRepository orderRepository, CustomerRepository customerRepository,
                        ProductRepository productRepository, InventoryService inventoryService) {
        this.orderRepository = orderRepository;
        this.customerRepository = customerRepository;
        this.productRepository = productRepository;
        this.inventoryService = inventoryService;
    }

    @Transactional
    public Order create(CreateOrderRequest request) {
        return create(request, null);
    }

    @Transactional
    public Order create(CreateOrderRequest request, String idempotencyKey) {
        String key = normalizeIdempotencyKey(idempotencyKey);
        if (key != null) {
            if (key.length() > MAX_IDEMPOTENCY_KEY_LENGTH) {
                throw new InvalidOrderException("Idempotency-Key must not exceed " + MAX_IDEMPOTENCY_KEY_LENGTH + " characters");
            }
            var existing = orderRepository.findByIdempotencyKey(key);
            if (existing.isPresent()) {
                return existing.get();
            }
        }

        UUID customerId = request.customerId();
        Customer customer = customerRepository.findById(customerId)
                .orElseThrow(() -> new CustomerNotFoundException(customerId.toString()));
        if (customer.getStatus() != CustomerStatus.ACTIVE) {
            throw new CustomerNotActiveException(customerId.toString());
        }

        List<CreateOrderItemRequest> itemRequests = request.items();
        Set<UUID> distinctProducts = new HashSet<>();
        for (CreateOrderItemRequest item : itemRequests) {
            if (!distinctProducts.add(item.productId())) {
                throw new InvalidOrderException("Duplicate product in order items: " + item.productId());
            }
        }

        Order order = Order.create(customerId, key);
        for (CreateOrderItemRequest itemRequest : itemRequests) {
            Product product = productRepository.findById(itemRequest.productId())
                    .orElseThrow(() -> new ProductNotFoundException(itemRequest.productId().toString()));
            if (product.getStatus() != ProductStatus.ACTIVE) {
                throw new InvalidOrderException("Product is not active: " + itemRequest.productId());
            }
            order.addItem(OrderItem.create(
                    product.getId(),
                    product.getSku(),
                    product.getName(),
                    product.getUnitPrice(),
                    itemRequest.quantity()
            ));
        }

        // Hold stock within the same transaction; any failure rolls back all earlier reservations.
        for (OrderItem item : sortedItems(order)) {
            inventoryService.reserve(item.getProductId(), item.getQuantity(), order.getId());
        }
        return key != null ? orderRepository.saveAndFlush(order) : orderRepository.save(order);
    }

    @Transactional(readOnly = true)
    public Order getById(UUID id) {
        return orderRepository.findById(id)
                .orElseThrow(() -> new OrderNotFoundException(id.toString()));
    }

    @Transactional(readOnly = true)
    public Page<Order> list(Pageable pageable) {
        return orderRepository.findAll(pageable);
    }

    @Transactional
    public Order confirm(UUID id) {
        Order order = getById(id);
        if (!order.canConfirm()) {
            throw new InvalidOrderStateException(id.toString(), order.getStatus());
        }

        for (OrderItem item : sortedItems(order)) {
            inventoryService.consumeReservation(item.getProductId(), item.getQuantity(), order.getId());
        }
        order.confirm();
        return orderRepository.save(order);
    }

    @Transactional
    public Order cancel(UUID id) {
        Order order = getById(id);
        if (!order.canCancel()) {
            throw new InvalidOrderStateException(id.toString(), order.getStatus());
        }

        if (order.getStatus() == OrderStatus.CREATED) {
            for (OrderItem item : sortedItems(order)) {
                inventoryService.releaseReservation(item.getProductId(), item.getQuantity(), order.getId());
            }
        }
        // Confirmed orders already consumed their reservation; returning stock is a separate returns flow.
        order.cancel();
        return orderRepository.save(order);
    }

    private List<OrderItem> sortedItems(Order order) {
        return order.getItems().stream()
                .sorted(Comparator.comparing(OrderItem::getProductId))
                .toList();
    }

    private String normalizeIdempotencyKey(String key) {
        if (key == null) {
            return null;
        }
        String trimmed = key.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
