package com.stockpilot.order.service;

import com.stockpilot.catalog.domain.Product;
import com.stockpilot.catalog.domain.ProductStatus;
import com.stockpilot.catalog.repository.ProductRepository;
import com.stockpilot.catalog.service.ProductNotFoundException;
import com.stockpilot.customer.domain.Customer;
import com.stockpilot.customer.domain.CustomerStatus;
import com.stockpilot.customer.repository.CustomerRepository;
import com.stockpilot.customer.service.CustomerNotFoundException;
import com.stockpilot.inventory.domain.InventoryStock;
import com.stockpilot.inventory.repository.InventoryStockRepository;
import com.stockpilot.inventory.service.InsufficientStockException;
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
    private final InventoryStockRepository inventoryStockRepository;

    public OrderService(OrderRepository orderRepository, CustomerRepository customerRepository,
                        ProductRepository productRepository, InventoryStockRepository inventoryStockRepository) {
        this.orderRepository = orderRepository;
        this.customerRepository = customerRepository;
        this.productRepository = productRepository;
        this.inventoryStockRepository = inventoryStockRepository;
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

        Map<UUID, InventoryStock> stockByProduct = new HashMap<>();
        for (OrderItem item : order.getItems()) {
            InventoryStock stock = inventoryStockRepository.findByProductId(item.getProductId())
                    .orElseThrow(() -> new InsufficientStockException(item.getProductId().toString()));
            if (stock.getQuantityOnHand() < item.getQuantity()) {
                throw new InsufficientStockException(item.getProductId().toString());
            }
            stockByProduct.put(item.getProductId(), stock);
        }

        for (OrderItem item : order.getItems()) {
            InventoryStock stock = stockByProduct.get(item.getProductId());
            stock.adjust(-item.getQuantity());
            inventoryStockRepository.save(stock);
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
            for (OrderItem item : order.getItems()) {
                InventoryStock stock = inventoryStockRepository.findByProductId(item.getProductId())
                        .orElseGet(() -> InventoryStock.initialize(item.getProductId(), 0));
                stock.adjust(item.getQuantity());
                inventoryStockRepository.save(stock);
            }
        }
        order.cancel();
        return orderRepository.save(order);
    }
}
