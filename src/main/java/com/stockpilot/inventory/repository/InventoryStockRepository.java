package com.stockpilot.inventory.repository;

import com.stockpilot.inventory.domain.InventoryStock;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface InventoryStockRepository extends JpaRepository<InventoryStock, UUID> {

    Optional<InventoryStock> findByProductId(UUID productId);

    boolean existsByProductId(UUID productId);
}
