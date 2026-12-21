package com.stockpilot.catalog.service;

import com.stockpilot.catalog.domain.Product;
import com.stockpilot.catalog.domain.ProductStatus;
import com.stockpilot.catalog.repository.ProductRepository;
import com.stockpilot.catalog.web.CreateProductRequest;
import com.stockpilot.catalog.web.UpdateProductRequest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;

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
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ProductServiceTest {

    @Mock
    private ProductRepository productRepository;

    private ProductService productService;

    @BeforeEach
    void setUp() {
        productService = new ProductService(productRepository);
    }

    @Test
    void createNormalizesSkuAndPersistsProduct() {
        CreateProductRequest request = new CreateProductRequest("  abc-123  ", "  Widget  ", "  A widget  ", new BigDecimal("10.50"));
        when(productRepository.existsBySkuIgnoreCase("ABC-123")).thenReturn(false);
        when(productRepository.save(any(Product.class))).thenAnswer(invocation -> invocation.getArgument(0));

        Product result = productService.create(request);

        ArgumentCaptor<Product> captor = ArgumentCaptor.forClass(Product.class);
        verify(productRepository).save(captor.capture());
        Product saved = captor.getValue();

        assertThat(saved.getSku()).isEqualTo("ABC-123");
        assertThat(saved.getName()).isEqualTo("Widget");
        assertThat(saved.getDescription()).isEqualTo("A widget");
        assertThat(saved.getStatus()).isEqualTo(ProductStatus.ACTIVE);
        assertThat(result.getId()).isNotNull();
    }

    @Test
    void createRejectsDuplicateSku() {
        CreateProductRequest request = new CreateProductRequest("ABC-123", "Widget", null, new BigDecimal("10.00"));
        when(productRepository.existsBySkuIgnoreCase("ABC-123")).thenReturn(true);

        assertThatThrownBy(() -> productService.create(request))
                .isInstanceOf(DuplicateSkuException.class)
                .hasMessageContaining("ABC-123");

        verify(productRepository, never()).save(any());
    }

    @Test
    void updateRejectsSkuUsedByAnotherProduct() {
        UUID id = UUID.randomUUID();
        Product existing = new Product(id, "OLD-1", "Old", null, new BigDecimal("5.00"), ProductStatus.ACTIVE, Instant.now(), Instant.now());
        UpdateProductRequest request = new UpdateProductRequest("ABC-123", "Name", "Desc", new BigDecimal("9.99"), ProductStatus.ACTIVE);

        when(productRepository.findById(id)).thenReturn(Optional.of(existing));
        when(productRepository.existsBySkuIgnoreCaseAndIdNot("ABC-123", id)).thenReturn(true);

        assertThatThrownBy(() -> productService.update(id, request))
                .isInstanceOf(DuplicateSkuException.class);

        verify(productRepository, never()).save(any());
    }

    @Test
    void getByIdThrowsWhenMissing() {
        UUID id = UUID.randomUUID();
        when(productRepository.findById(id)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> productService.getById(id))
                .isInstanceOf(ProductNotFoundException.class)
                .hasMessageContaining(id.toString());
    }

    @Test
    void listDelegatesToRepository() {
        PageRequest pageable = PageRequest.of(0, 20);
        Page<Product> page = new PageImpl<>(List.of());
        when(productRepository.findAll(pageable)).thenReturn(page);

        Page<Product> result = productService.list(pageable);

        assertThat(result).isSameAs(page);
        verify(productRepository).findAll(pageable);
    }
}
