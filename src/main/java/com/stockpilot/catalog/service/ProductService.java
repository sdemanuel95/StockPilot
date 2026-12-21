package com.stockpilot.catalog.service;

import com.stockpilot.catalog.domain.Product;
import com.stockpilot.catalog.repository.ProductRepository;
import com.stockpilot.catalog.web.CreateProductRequest;
import com.stockpilot.catalog.web.UpdateProductRequest;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Service
public class ProductService {

    private final ProductRepository productRepository;

    public ProductService(ProductRepository productRepository) {
        this.productRepository = productRepository;
    }

    @Transactional
    public Product create(CreateProductRequest request) {
        String normalizedSku = request.sku().trim().toUpperCase();
        if (productRepository.existsBySkuIgnoreCase(normalizedSku)) {
            throw new DuplicateSkuException(normalizedSku);
        }
        Product product = Product.create(
                request.sku(),
                request.name(),
                request.description(),
                request.unitPrice()
        );
        return productRepository.save(product);
    }

    @Transactional(readOnly = true)
    public Product getById(UUID id) {
        return productRepository.findById(id)
                .orElseThrow(() -> new ProductNotFoundException(id.toString()));
    }

    @Transactional(readOnly = true)
    public Page<Product> list(Pageable pageable) {
        return productRepository.findAll(pageable);
    }

    @Transactional
    public Product update(UUID id, UpdateProductRequest request) {
        Product product = getById(id);
        String normalizedSku = request.sku().trim().toUpperCase();
        if (productRepository.existsBySkuIgnoreCaseAndIdNot(normalizedSku, id)) {
            throw new DuplicateSkuException(normalizedSku);
        }
        product.update(
                request.sku(),
                request.name(),
                request.description(),
                request.unitPrice(),
                request.status()
        );
        return productRepository.save(product);
    }

    @Transactional
    public void delete(UUID id) {
        Product product = getById(id);
        productRepository.delete(product);
    }
}
