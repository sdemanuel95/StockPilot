package com.stockpilot.catalog.service;

import com.stockpilot.catalog.domain.Product;
import com.stockpilot.catalog.domain.ProductStatus;
import com.stockpilot.catalog.repository.ProductRepository;
import com.stockpilot.catalog.web.ChangeProductStatusRequest;
import com.stockpilot.catalog.web.CreateProductRequest;
import com.stockpilot.catalog.web.UpdateProductRequest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.jpa.domain.Specification;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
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
        when(productRepository.saveAndFlush(any(Product.class))).thenAnswer(invocation -> invocation.getArgument(0));

        Product result = productService.create(request);

        ArgumentCaptor<Product> captor = ArgumentCaptor.forClass(Product.class);
        verify(productRepository).saveAndFlush(captor.capture());
        Product saved = captor.getValue();

        assertThat(saved.getSku()).isEqualTo("ABC-123");
        assertThat(saved.getName()).isEqualTo("Widget");
        assertThat(saved.getDescription()).isEqualTo("A widget");
        assertThat(saved.getStatus()).isEqualTo(ProductStatus.ACTIVE);
        assertThat(result.getId()).isNotNull();
    }

    @Test
    void createRejectsDuplicateSkuFromPrecheck() {
        CreateProductRequest request = new CreateProductRequest("ABC-123", "Widget", null, new BigDecimal("10.00"));
        when(productRepository.existsBySkuIgnoreCase("ABC-123")).thenReturn(true);

        assertThatThrownBy(() -> productService.create(request))
                .isInstanceOf(DuplicateSkuException.class)
                .hasMessageContaining("ABC-123");

        verify(productRepository, never()).saveAndFlush(any());
    }

    @Test
    void createTranslatesDatabaseUniqueViolationToDuplicateSku() {
        CreateProductRequest request = new CreateProductRequest("ABC-123", "Widget", null, new BigDecimal("10.00"));
        when(productRepository.existsBySkuIgnoreCase("ABC-123")).thenReturn(false);
        when(productRepository.saveAndFlush(any(Product.class)))
                .thenThrow(new DataIntegrityViolationException("could not execute statement; constraint [uk_catalog_product_sku]"));

        assertThatThrownBy(() -> productService.create(request))
                .isInstanceOf(DuplicateSkuException.class)
                .hasMessageContaining("ABC-123");
    }

    @Test
    void updateChangesEditableFieldsOnly() {
        UUID id = UUID.randomUUID();
        Product existing = new Product(id, "SKU-1", "Old", "Old desc", new BigDecimal("5.00"), ProductStatus.ACTIVE, Instant.now(), Instant.now());
        UpdateProductRequest request = new UpdateProductRequest("  New Name  ", "  New desc  ", new BigDecimal("9.99"));

        when(productRepository.findById(id)).thenReturn(Optional.of(existing));
        when(productRepository.save(any(Product.class))).thenAnswer(invocation -> invocation.getArgument(0));

        Product result = productService.update(id, request);

        assertThat(result.getSku()).isEqualTo("SKU-1");
        assertThat(result.getName()).isEqualTo("New Name");
        assertThat(result.getDescription()).isEqualTo("New desc");
        assertThat(result.getUnitPrice()).isEqualByComparingTo("9.99");
        assertThat(result.getStatus()).isEqualTo(ProductStatus.ACTIVE);
    }

    @Test
    void updateThrowsWhenMissing() {
        UUID id = UUID.randomUUID();
        when(productRepository.findById(id)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> productService.update(id, new UpdateProductRequest("Name", null, new BigDecimal("1.00"))))
                .isInstanceOf(ProductNotFoundException.class)
                .hasMessageContaining(id.toString());
    }

    @Test
    void changeStatusUpdatesStatus() {
        UUID id = UUID.randomUUID();
        Product existing = new Product(id, "SKU-1", "Old", null, new BigDecimal("5.00"), ProductStatus.ACTIVE, Instant.now(), Instant.now());
        when(productRepository.findById(id)).thenReturn(Optional.of(existing));
        when(productRepository.save(any(Product.class))).thenAnswer(invocation -> invocation.getArgument(0));

        Product result = productService.changeStatus(id, new ChangeProductStatusRequest(ProductStatus.INACTIVE));

        assertThat(result.getStatus()).isEqualTo(ProductStatus.INACTIVE);
        assertThat(result.getSku()).isEqualTo("SKU-1");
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
    void listDelegatesToRepositoryWithSpecification() {
        PageRequest pageable = PageRequest.of(0, 20);
        Page<Product> page = new PageImpl<>(List.of());
        when(productRepository.findAll(any(Specification.class), eq(pageable))).thenReturn(page);

        Page<Product> result = productService.list("SKU-1", "Wid", ProductStatus.ACTIVE, pageable);

        assertThat(result).isSameAs(page);
        verify(productRepository).findAll(any(Specification.class), eq(pageable));
    }

    @Test
    void listClampsPageSizeToMaximum() {
        PageRequest pageable = PageRequest.of(0, 500);
        Page<Product> page = new PageImpl<>(List.of());
        when(productRepository.findAll(any(Specification.class), any(PageRequest.class))).thenReturn(page);

        productService.list(null, null, null, pageable);

        ArgumentCaptor<PageRequest> captor = ArgumentCaptor.forClass(PageRequest.class);
        verify(productRepository).findAll(any(Specification.class), captor.capture());
        assertThat(captor.getValue().getPageSize()).isEqualTo(100);
    }
}
