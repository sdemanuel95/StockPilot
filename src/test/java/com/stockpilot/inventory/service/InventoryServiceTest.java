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
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class InventoryServiceTest {

    @Mock
    private InventoryBalanceRepository balanceRepository;
    @Mock
    private InventoryMovementRepository movementRepository;
    @Mock
    private ProductService productService;

    private InventoryService service;

    @BeforeEach
    void setUp() {
        service = new InventoryService(balanceRepository, movementRepository, productService);
    }

    @Test
    void initializeCreatesBalanceAndMovement() {
        UUID productId = UUID.randomUUID();
        when(productService.existsById(productId)).thenReturn(true);
        when(balanceRepository.existsByProductId(productId)).thenReturn(false);
        when(balanceRepository.saveAndFlush(any(InventoryBalance.class))).thenAnswer(inv -> inv.getArgument(0));

        InventoryBalance result = service.initialize(productId, new InitializeInventoryRequest(100L, "Initial"));

        assertThat(result.getProductId()).isEqualTo(productId);
        assertThat(result.getQuantity()).isEqualTo(100L);
        ArgumentCaptor<InventoryMovement> captor = ArgumentCaptor.forClass(InventoryMovement.class);
        verify(movementRepository).save(captor.capture());
        InventoryMovement movement = captor.getValue();
        assertThat(movement.getMovementType()).isEqualTo(MovementType.INITIALIZATION);
        assertThat(movement.getQuantity()).isEqualTo(100L);
        assertThat(movement.getPreviousBalance()).isEqualTo(0L);
        assertThat(movement.getNewBalance()).isEqualTo(100L);
        assertThat(movement.getReason()).isEqualTo("Initial");
    }

    @Test
    void initializeRejectsMissingProduct() {
        UUID productId = UUID.randomUUID();
        when(productService.existsById(productId)).thenReturn(false);

        assertThatThrownBy(() -> service.initialize(productId, new InitializeInventoryRequest(1L, null)))
                .isInstanceOf(ProductNotFoundException.class);
        verify(balanceRepository, never()).saveAndFlush(any());
        verify(movementRepository, never()).save(any());
    }

    @Test
    void initializeRejectsDuplicate() {
        UUID productId = UUID.randomUUID();
        when(productService.existsById(productId)).thenReturn(true);
        when(balanceRepository.existsByProductId(productId)).thenReturn(true);

        assertThatThrownBy(() -> service.initialize(productId, new InitializeInventoryRequest(1L, null)))
                .isInstanceOf(InventoryAlreadyInitializedException.class);
    }

    @Test
    void initializeTranslatesUniqueConstraintRace() {
        UUID productId = UUID.randomUUID();
        when(productService.existsById(productId)).thenReturn(true);
        when(balanceRepository.existsByProductId(productId)).thenReturn(false);
        when(balanceRepository.saveAndFlush(any(InventoryBalance.class)))
                .thenThrow(new DataIntegrityViolationException("uk_inventory_balance_product_id"));

        assertThatThrownBy(() -> service.initialize(productId, new InitializeInventoryRequest(1L, null)))
                .isInstanceOf(InventoryAlreadyInitializedException.class);
        verify(movementRepository, never()).save(any());
    }

    @Test
    void receiveIncreasesBalanceAndRecordsMovement() {
        UUID productId = UUID.randomUUID();
        InventoryBalance balance = new InventoryBalance(UUID.randomUUID(), productId, 10, Instant.now(), Instant.now());
        when(productService.existsById(productId)).thenReturn(true);
        when(balanceRepository.findByProductIdForUpdate(productId)).thenReturn(Optional.of(balance));

        InventoryBalance result = service.receive(productId, new ReceiptRequest(5L, "PO-1", "Supplier"));

        assertThat(result.getQuantity()).isEqualTo(15L);
        ArgumentCaptor<InventoryMovement> captor = ArgumentCaptor.forClass(InventoryMovement.class);
        verify(movementRepository).save(captor.capture());
        InventoryMovement movement = captor.getValue();
        assertThat(movement.getMovementType()).isEqualTo(MovementType.RECEIPT);
        assertThat(movement.getQuantity()).isEqualTo(5L);
        assertThat(movement.getPreviousBalance()).isEqualTo(10L);
        assertThat(movement.getNewBalance()).isEqualTo(15L);
        assertThat(movement.getReference()).isEqualTo("PO-1");
    }

    @Test
    void receiveRejectsWhenNotInitialized() {
        UUID productId = UUID.randomUUID();
        when(productService.existsById(productId)).thenReturn(true);
        when(balanceRepository.findByProductIdForUpdate(productId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.receive(productId, new ReceiptRequest(5L, null, null)))
                .isInstanceOf(InventoryNotInitializedException.class);
    }

    @Test
    void adjustDecreaseRejectsInsufficientStock() {
        UUID productId = UUID.randomUUID();
        InventoryBalance balance = new InventoryBalance(UUID.randomUUID(), productId, 3, Instant.now(), Instant.now());
        when(productService.existsById(productId)).thenReturn(true);
        when(balanceRepository.findByProductIdForUpdate(productId)).thenReturn(Optional.of(balance));

        assertThatThrownBy(() -> service.adjust(productId, new AdjustmentRequest(AdjustmentRequest.AdjustmentType.DECREASE, 5L, "Broken")))
                .isInstanceOf(InsufficientStockException.class);
        assertThat(balance.getQuantity()).isEqualTo(3L);
        verify(movementRepository, never()).save(any());
        verify(balanceRepository, never()).save(any());
    }

    @Test
    void adjustIncreaseRecordsMovement() {
        UUID productId = UUID.randomUUID();
        InventoryBalance balance = new InventoryBalance(UUID.randomUUID(), productId, 3, Instant.now(), Instant.now());
        when(productService.existsById(productId)).thenReturn(true);
        when(balanceRepository.findByProductIdForUpdate(productId)).thenReturn(Optional.of(balance));

        InventoryBalance result = service.adjust(productId, new AdjustmentRequest(AdjustmentRequest.AdjustmentType.INCREASE, 4L, "Found"));

        assertThat(result.getQuantity()).isEqualTo(7L);
        ArgumentCaptor<InventoryMovement> captor = ArgumentCaptor.forClass(InventoryMovement.class);
        verify(movementRepository).save(captor.capture());
        assertThat(captor.getValue().getMovementType()).isEqualTo(MovementType.ADJUSTMENT_INCREASE);
        assertThat(captor.getValue().getPreviousBalance()).isEqualTo(3L);
        assertThat(captor.getValue().getNewBalance()).isEqualTo(7L);
    }

    @Test
    void adjustDecreaseRecordsMovement() {
        UUID productId = UUID.randomUUID();
        InventoryBalance balance = new InventoryBalance(UUID.randomUUID(), productId, 10, Instant.now(), Instant.now());
        when(productService.existsById(productId)).thenReturn(true);
        when(balanceRepository.findByProductIdForUpdate(productId)).thenReturn(Optional.of(balance));

        InventoryBalance result = service.adjust(productId, new AdjustmentRequest(AdjustmentRequest.AdjustmentType.DECREASE, 4L, "Damaged"));

        assertThat(result.getQuantity()).isEqualTo(6L);
        ArgumentCaptor<InventoryMovement> captor = ArgumentCaptor.forClass(InventoryMovement.class);
        verify(movementRepository).save(captor.capture());
        assertThat(captor.getValue().getMovementType()).isEqualTo(MovementType.ADJUSTMENT_DECREASE);
        assertThat(captor.getValue().getNewBalance()).isEqualTo(6L);
    }

    @Test
    void reserveIncreasesReservedAndRecordsMovement() {
        UUID productId = UUID.randomUUID();
        UUID orderId = UUID.randomUUID();
        Instant now = Instant.now();
        InventoryBalance balance = new InventoryBalance(UUID.randomUUID(), productId, 10, 2, now, now);
        when(productService.existsById(productId)).thenReturn(true);
        when(balanceRepository.findByProductIdForUpdate(productId)).thenReturn(Optional.of(balance));

        InventoryBalance result = service.reserve(productId, 5, orderId);

        assertThat(result.getQuantity()).isEqualTo(10L);
        assertThat(result.getReservedQuantity()).isEqualTo(7L);
        assertThat(result.getAvailableQuantity()).isEqualTo(3L);
        ArgumentCaptor<InventoryMovement> captor = ArgumentCaptor.forClass(InventoryMovement.class);
        verify(movementRepository).save(captor.capture());
        assertThat(captor.getValue().getMovementType()).isEqualTo(MovementType.RESERVATION);
        assertThat(captor.getValue().getPreviousBalance()).isEqualTo(10L);
        assertThat(captor.getValue().getNewBalance()).isEqualTo(10L);
        assertThat(captor.getValue().getPreviousReserved()).isEqualTo(2L);
        assertThat(captor.getValue().getNewReserved()).isEqualTo(7L);
        assertThat(captor.getValue().getReference()).isEqualTo(orderId.toString());
    }

    @Test
    void reserveRejectsWhenAvailableIsInsufficient() {
        UUID productId = UUID.randomUUID();
        Instant now = Instant.now();
        InventoryBalance balance = new InventoryBalance(UUID.randomUUID(), productId, 10, 8, now, now);
        when(productService.existsById(productId)).thenReturn(true);
        when(balanceRepository.findByProductIdForUpdate(productId)).thenReturn(Optional.of(balance));

        assertThatThrownBy(() -> service.reserve(productId, 3, UUID.randomUUID()))
                .isInstanceOf(InsufficientStockException.class);
        assertThat(balance.getReservedQuantity()).isEqualTo(8L);
        verify(balanceRepository, never()).save(any());
        verify(movementRepository, never()).save(any());
    }

    @Test
    void consumeReservationReducesPhysicalAndReserved() {
        UUID productId = UUID.randomUUID();
        UUID orderId = UUID.randomUUID();
        Instant now = Instant.now();
        InventoryBalance balance = new InventoryBalance(UUID.randomUUID(), productId, 10, 5, now, now);
        when(productService.existsById(productId)).thenReturn(true);
        when(balanceRepository.findByProductIdForUpdate(productId)).thenReturn(Optional.of(balance));

        InventoryBalance result = service.consumeReservation(productId, 5, orderId);

        assertThat(result.getQuantity()).isEqualTo(5L);
        assertThat(result.getReservedQuantity()).isEqualTo(0L);
        assertThat(result.getAvailableQuantity()).isEqualTo(5L);
        ArgumentCaptor<InventoryMovement> captor = ArgumentCaptor.forClass(InventoryMovement.class);
        verify(movementRepository).save(captor.capture());
        assertThat(captor.getValue().getMovementType()).isEqualTo(MovementType.RESERVATION_CONSUME);
        assertThat(captor.getValue().getPreviousBalance()).isEqualTo(10L);
        assertThat(captor.getValue().getNewBalance()).isEqualTo(5L);
        assertThat(captor.getValue().getPreviousReserved()).isEqualTo(5L);
        assertThat(captor.getValue().getNewReserved()).isEqualTo(0L);
    }

    @Test
    void consumeReservationRejectsMissingHold() {
        UUID productId = UUID.randomUUID();
        Instant now = Instant.now();
        InventoryBalance balance = new InventoryBalance(UUID.randomUUID(), productId, 10, 2, now, now);
        when(productService.existsById(productId)).thenReturn(true);
        when(balanceRepository.findByProductIdForUpdate(productId)).thenReturn(Optional.of(balance));

        assertThatThrownBy(() -> service.consumeReservation(productId, 5, UUID.randomUUID()))
                .isInstanceOf(InvalidReservationException.class);
        verify(movementRepository, never()).save(any());
    }

    @Test
    void releaseReservationReducesReservedOnly() {
        UUID productId = UUID.randomUUID();
        UUID orderId = UUID.randomUUID();
        Instant now = Instant.now();
        InventoryBalance balance = new InventoryBalance(UUID.randomUUID(), productId, 10, 5, now, now);
        when(productService.existsById(productId)).thenReturn(true);
        when(balanceRepository.findByProductIdForUpdate(productId)).thenReturn(Optional.of(balance));

        InventoryBalance result = service.releaseReservation(productId, 5, orderId);

        assertThat(result.getQuantity()).isEqualTo(10L);
        assertThat(result.getReservedQuantity()).isEqualTo(0L);
        assertThat(result.getAvailableQuantity()).isEqualTo(10L);
        ArgumentCaptor<InventoryMovement> captor = ArgumentCaptor.forClass(InventoryMovement.class);
        verify(movementRepository).save(captor.capture());
        assertThat(captor.getValue().getMovementType()).isEqualTo(MovementType.RESERVATION_RELEASE);
        assertThat(captor.getValue().getPreviousReserved()).isEqualTo(5L);
        assertThat(captor.getValue().getNewReserved()).isEqualTo(0L);
    }

    @Test
    void releaseReservationRejectsMissingHold() {
        UUID productId = UUID.randomUUID();
        Instant now = Instant.now();
        InventoryBalance balance = new InventoryBalance(UUID.randomUUID(), productId, 10, 2, now, now);
        when(productService.existsById(productId)).thenReturn(true);
        when(balanceRepository.findByProductIdForUpdate(productId)).thenReturn(Optional.of(balance));

        assertThatThrownBy(() -> service.releaseReservation(productId, 5, UUID.randomUUID()))
                .isInstanceOf(InvalidReservationException.class);
        verify(movementRepository, never()).save(any());
    }

    @Test
    void getBalanceRejectsMissingProduct() {
        UUID productId = UUID.randomUUID();
        when(productService.existsById(productId)).thenReturn(false);

        assertThatThrownBy(() -> service.getBalance(productId))
                .isInstanceOf(ProductNotFoundException.class);
    }

    @Test
    void getMovementsRejectsUninitializedInventory() {
        UUID productId = UUID.randomUUID();
        when(productService.existsById(productId)).thenReturn(true);
        when(balanceRepository.existsByProductId(productId)).thenReturn(false);

        assertThatThrownBy(() -> service.getMovements(productId, org.springframework.data.domain.PageRequest.of(0, 20)))
                .isInstanceOf(InventoryNotInitializedException.class);
        verify(movementRepository, never()).findByProductId(any(), any());
    }
}
