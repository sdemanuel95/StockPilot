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
import com.stockpilot.inventory.domain.MovementType;
import com.stockpilot.inventory.repository.InventoryBalanceRepository;
import com.stockpilot.inventory.repository.InventoryMovementRepository;
import com.stockpilot.inventory.service.InsufficientStockException;
import com.stockpilot.inventory.service.InventoryNotInitializedException;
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
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

@Service
public class OrderService {

    private final OrderRepository orderRepository;
    private final CustomerRepository customerRepository;
    private final ProductRepository productRepository;
    private final InventoryBalanceRepository inventoryBalanceRepository;
    private final InventoryMovementRepository inventoryMovementRepository;

    public OrderService(OrderRepository orderRepository, CustomerRepository customerRepository,
                        ProductRepository productRepository, InventoryBalanceRepository inventoryBalanceRepository,
                        InventoryMovementRepository inventoryMovementRepository) {
        this.orderRepository = orderRepository;
        this.customerRepository = customerRepository;
        this.productRepository = productRepository;
        this.inventoryBalanceRepository = inventoryBalanceRepository;
        this.inventoryMovementRepository = inventoryMovementRepository;
    }

    @Transactional
    public Order create(CreateOrderRequest request) {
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

        Order order = Order.create(customerId);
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
        return orderRepository.save(order);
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

        List<OrderItem> items = order.getItems().stream()
                .sorted(Comparator.comparing(OrderItem::getProductId))
                .toList();

        Map<UUID, InventoryBalance> balanceByProduct = new HashMap<>();
        for (OrderItem item : items) {
            InventoryBalance balance = inventoryBalanceRepository.findByProductIdForUpdate(item.getProductId())
                    .orElseThrow(() -> new InventoryNotInitializedException(item.getProductId().toString()));
            if (balance.getQuantity() < item.getQuantity()) {
                throw new InsufficientStockException(item.getProductId().toString());
            }
            balanceByProduct.put(item.getProductId(), balance);
        }

        for (OrderItem item : items) {
            InventoryBalance balance = balanceByProduct.get(item.getProductId());
            long previous = balance.getQuantity();
            balance.decrease(item.getQuantity());
            inventoryBalanceRepository.save(balance);
            inventoryMovementRepository.save(InventoryMovement.of(
                    item.getProductId(),
                    MovementType.ADJUSTMENT_DECREASE,
                    item.getQuantity(),
                    previous,
                    balance.getQuantity(),
                    "Order confirmed: " + order.getId(),
                    order.getId().toString()
            ));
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

        if (order.getStatus() == OrderStatus.CONFIRMED) {
            List<OrderItem> items = order.getItems().stream()
                    .sorted(Comparator.comparing(OrderItem::getProductId))
                    .toList();
            for (OrderItem item : items) {
                InventoryBalance balance = inventoryBalanceRepository.findByProductIdForUpdate(item.getProductId())
                        .orElseThrow(() -> new InventoryNotInitializedException(item.getProductId().toString()));
                long previous = balance.getQuantity();
                balance.increase(item.getQuantity());
                inventoryBalanceRepository.save(balance);
                inventoryMovementRepository.save(InventoryMovement.of(
                        item.getProductId(),
                        MovementType.ADJUSTMENT_INCREASE,
                        item.getQuantity(),
                        previous,
                        balance.getQuantity(),
                        "Order cancelled: " + order.getId(),
                        order.getId().toString()
                ));
            }
        }
        order.cancel();
        return orderRepository.save(order);
    }
}
