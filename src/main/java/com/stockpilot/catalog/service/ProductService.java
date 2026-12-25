package com.stockpilot.catalog.service;

import com.stockpilot.catalog.domain.Product;
import com.stockpilot.catalog.domain.ProductStatus;
import com.stockpilot.catalog.repository.ProductRepository;
import com.stockpilot.catalog.web.ChangeProductStatusRequest;
import com.stockpilot.catalog.web.CreateProductRequest;
import com.stockpilot.catalog.web.UpdateProductRequest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Locale;
import java.util.UUID;

@Service
public class ProductService {

    private static final int MAX_PAGE_SIZE = 100;

    private final ProductRepository productRepository;

    public ProductService(ProductRepository productRepository) {
        this.productRepository = productRepository;
    }

    @Transactional
    public Product create(CreateProductRequest request) {
        String normalizedSku = request.sku().trim().toUpperCase(Locale.ROOT);
        if (productRepository.existsBySkuIgnoreCase(normalizedSku)) {
            throw new DuplicateSkuException(normalizedSku);
        }
        Product product = Product.create(
                request.sku(),
                request.name(),
                request.description(),
                request.unitPrice()
        );
        try {
            return productRepository.saveAndFlush(product);
        } catch (DataIntegrityViolationException ex) {
            if (isSkuUniqueViolation(ex)) {
                throw new DuplicateSkuException(normalizedSku);
            }
            throw ex;
        }
    }

    @Transactional(readOnly = true)
    public Product getById(UUID id) {
        return productRepository.findById(id)
                .orElseThrow(() -> new ProductNotFoundException(id.toString()));
    }

    @Transactional(readOnly = true)
    public boolean existsById(UUID id) {
        return productRepository.existsById(id);
    }

    @Transactional(readOnly = true)
    public Page<Product> list(String sku, String name, ProductStatus status, Pageable pageable) {
        Pageable effectivePageable = clampPageSize(pageable);
        Specification<Product> spec = Specification.where(hasSku(sku))
                .and(hasName(name))
                .and(hasStatus(status));
        return productRepository.findAll(spec, effectivePageable);
    }

    @Transactional
    public Product update(UUID id, UpdateProductRequest request) {
        Product product = getById(id);
        product.update(
                request.name(),
                request.description(),
                request.unitPrice()
        );
        return productRepository.save(product);
    }

    @Transactional
    public Product changeStatus(UUID id, ChangeProductStatusRequest request) {
        Product product = getById(id);
        product.changeStatus(request.status());
        return productRepository.save(product);
    }

    private Pageable clampPageSize(Pageable pageable) {
        if (pageable.getPageSize() > MAX_PAGE_SIZE) {
            return org.springframework.data.domain.PageRequest.of(
                    pageable.getPageNumber(), MAX_PAGE_SIZE, pageable.getSort());
        }
        return pageable;
    }

    private Specification<Product> hasSku(String sku) {
        if (sku == null || sku.isBlank()) {
            return null;
        }
        String normalized = sku.trim().toUpperCase(Locale.ROOT);
        return (root, query, cb) -> cb.equal(cb.upper(root.get("sku")), normalized);
    }

    private Specification<Product> hasName(String name) {
        if (name == null || name.isBlank()) {
            return null;
        }
        String pattern = "%" + name.trim().toLowerCase(Locale.ROOT) + "%";
        return (root, query, cb) -> cb.like(cb.lower(root.get("name")), pattern);
    }

    private Specification<Product> hasStatus(ProductStatus status) {
        if (status == null) {
            return null;
        }
        return (root, query, cb) -> cb.equal(root.get("status"), status);
    }

    private boolean isSkuUniqueViolation(DataIntegrityViolationException ex) {
        Throwable current = ex;
        while (current != null) {
            String message = current.getMessage();
            if (message != null) {
                String lower = message.toLowerCase(Locale.ROOT);
                if (lower.contains("uk_catalog_product_sku")
                        || (lower.contains("catalog_product") && lower.contains("sku") && lower.contains("unique"))) {
                    return true;
                }
            }
            current = current.getCause();
        }
        return false;
    }
}
