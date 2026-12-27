package com.stockpilot.inventory.service;

import com.stockpilot.catalog.service.ProductNotFoundException;
import com.stockpilot.catalog.service.ProductService;
import com.stockpilot.inventory.domain.InventoryBalance;
import com.stockpilot.inventory.domain.InventoryMovement;
import com.stockpilot.inventory.domain.MovementType;
import com.stockpilot.inventory.repository.InventoryBalanceRepository;
import com.stockpilot.inventory.repository.InventoryMovementRepository;
import com.stockpilot.inventory.web.AdjustmentRequest;
import com.stockpilot.inventory.web.InitializeInventoryRequest;
import com.stockpilot.inventory.web.ReceiptRequest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Service
public class InventoryService {

    private static final int MAX_PAGE_SIZE = 100;

    private final InventoryBalanceRepository balanceRepository;
    private final InventoryMovementRepository movementRepository;
    private final ProductService productService;

    public InventoryService(InventoryBalanceRepository balanceRepository,
                            InventoryMovementRepository movementRepository,
                            ProductService productService) {
        this.balanceRepository = balanceRepository;
        this.movementRepository = movementRepository;
        this.productService = productService;
    }

    @Transactional
    public InventoryBalance initialize(UUID productId, InitializeInventoryRequest request) {
        ensureProductExists(productId);
        if (balanceRepository.existsByProductId(productId)) {
            throw new InventoryAlreadyInitializedException(productId.toString());
        }
        long qty = request.initialQuantity();
        InventoryBalance balance = InventoryBalance.initialize(productId, qty);
        try {
            balance = balanceRepository.saveAndFlush(balance);
        } catch (DataIntegrityViolationException ex) {
            if (isBalanceUniqueViolation(ex)) {
                throw new InventoryAlreadyInitializedException(productId.toString());
            }
            throw ex;
        }
        movementRepository.save(InventoryMovement.of(productId, MovementType.INITIALIZATION, qty, 0L, qty,
                0L, 0L, request.reason(), null));
        return balance;
    }

    @Transactional
    public InventoryBalance receive(UUID productId, ReceiptRequest request) {
        ensureProductExists(productId);
        InventoryBalance balance = lockedBalance(productId);
        long previous = balance.getQuantity();
        long reserved = balance.getReservedQuantity();
        long qty = request.quantity();
        balance.increase(qty);
        balanceRepository.save(balance);
        movementRepository.save(InventoryMovement.of(productId, MovementType.RECEIPT, qty, previous,
                balance.getQuantity(), reserved, reserved, request.reason(), request.reference()));
        return balance;
    }

    @Transactional
    public InventoryBalance adjust(UUID productId, AdjustmentRequest request) {
        ensureProductExists(productId);
        InventoryBalance balance = lockedBalance(productId);
        long previous = balance.getQuantity();
        long reserved = balance.getReservedQuantity();
        long qty = request.quantity();
        if (request.type() == AdjustmentRequest.AdjustmentType.DECREASE) {
            if (balance.getAvailableQuantity() < qty) {
                throw new InsufficientStockException(productId.toString());
            }
            balance.decrease(qty);
        } else {
            balance.increase(qty);
        }
        balanceRepository.save(balance);
        movementRepository.save(InventoryMovement.of(productId, request.toMovementType(), qty, previous,
                balance.getQuantity(), reserved, reserved, request.reason(), null));
        return balance;
    }

    /** Holds stock for an order without changing physical quantity. */
    @Transactional
    public InventoryBalance reserve(UUID productId, long quantity, UUID orderId) {
        ensureProductExists(productId);
        InventoryBalance balance = lockedBalance(productId);
        long physical = balance.getQuantity();
        long previousReserved = balance.getReservedQuantity();
        if (balance.getAvailableQuantity() < quantity) {
            throw new InsufficientStockException(productId.toString());
        }
        balance.reserve(quantity);
        balanceRepository.save(balance);
        movementRepository.save(InventoryMovement.of(productId, MovementType.RESERVATION, quantity,
                physical, physical, previousReserved, balance.getReservedQuantity(),
                "Order reserved: " + orderId, orderId.toString()));
        return balance;
    }

    /** Converts an order's hold into a physical stock deduction on confirmation. */
    @Transactional
    public InventoryBalance consumeReservation(UUID productId, long quantity, UUID orderId) {
        ensureProductExists(productId);
        InventoryBalance balance = lockedBalance(productId);
        long physical = balance.getQuantity();
        long previousReserved = balance.getReservedQuantity();
        if (previousReserved < quantity) {
            throw new InvalidReservationException(productId.toString());
        }
        balance.consumeReservation(quantity);
        balanceRepository.save(balance);
        movementRepository.save(InventoryMovement.of(productId, MovementType.RESERVATION_CONSUME, quantity,
                physical, balance.getQuantity(), previousReserved, balance.getReservedQuantity(),
                "Order confirmed: " + orderId, orderId.toString()));
        return balance;
    }

    /** Releases an order's hold without changing physical quantity. */
    @Transactional
    public InventoryBalance releaseReservation(UUID productId, long quantity, UUID orderId) {
        ensureProductExists(productId);
        InventoryBalance balance = lockedBalance(productId);
        long physical = balance.getQuantity();
        long previousReserved = balance.getReservedQuantity();
        if (previousReserved < quantity) {
            throw new InvalidReservationException(productId.toString());
        }
        balance.releaseReservation(quantity);
        balanceRepository.save(balance);
        movementRepository.save(InventoryMovement.of(productId, MovementType.RESERVATION_RELEASE, quantity,
                physical, physical, previousReserved, balance.getReservedQuantity(),
                "Order cancelled: " + orderId, orderId.toString()));
        return balance;
    }

    @Transactional(readOnly = true)
    public InventoryBalance getBalance(UUID productId) {
        ensureProductExists(productId);
        return balanceRepository.findByProductId(productId)
                .orElseThrow(() -> new InventoryNotInitializedException(productId.toString()));
    }

    @Transactional(readOnly = true)
    public Page<InventoryMovement> getMovements(UUID productId, Pageable pageable) {
        ensureProductExists(productId);
        if (!balanceRepository.existsByProductId(productId)) {
            throw new InventoryNotInitializedException(productId.toString());
        }
        Pageable effective = effectiveMovementsPageable(pageable);
        return movementRepository.findByProductId(productId, effective);
    }

    private InventoryBalance lockedBalance(UUID productId) {
        return balanceRepository.findByProductIdForUpdate(productId)
                .orElseThrow(() -> new InventoryNotInitializedException(productId.toString()));
    }

    private Pageable effectiveMovementsPageable(Pageable pageable) {
        int size = Math.min(pageable.getPageSize(), MAX_PAGE_SIZE);
        Sort sort = pageable.getSort().isSorted() ? pageable.getSort() : Sort.by(Sort.Direction.DESC, "createdAt");
        return PageRequest.of(pageable.getPageNumber(), size, sort);
    }

    private void ensureProductExists(UUID productId) {
        if (!productService.existsById(productId)) {
            throw new ProductNotFoundException(productId.toString());
        }
    }

    private boolean isBalanceUniqueViolation(DataIntegrityViolationException ex) {
        Throwable current = ex;
        while (current != null) {
            String message = current.getMessage();
            if (message != null) {
                String lower = message.toLowerCase();
                if (lower.contains("uk_inventory_balance_product_id") || (lower.contains("inventory_balance") && lower.contains("unique"))) {
                    return true;
                }
            }
            current = current.getCause();
        }
        return false;
    }
}
