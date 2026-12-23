package com.fulfilliq.service;

import com.fulfilliq.dto.ProductRequest;
import com.fulfilliq.dto.ProductResponse;
import com.fulfilliq.entity.Product;
import com.fulfilliq.exception.DuplicateResourceException;
import com.fulfilliq.exception.ResourceNotFoundException;
import com.fulfilliq.repository.ProductRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
public class ProductService {

    private final ProductRepository productRepository;
    private final AuditService auditService;

    public ProductService(ProductRepository productRepository, AuditService auditService) {
        this.productRepository = productRepository;
        this.auditService = auditService;
    }

    @Transactional
    public ProductResponse createProduct(ProductRequest request) {
        String normalizedSku = request.sku().trim().toUpperCase();
        if (productRepository.existsBySkuIgnoreCase(normalizedSku)) {
            throw new DuplicateResourceException("Product with SKU '" + normalizedSku + "' already exists");
        }

        Product product = new Product(
                normalizedSku,
                request.name().trim(),
                request.description() == null ? null : request.description().trim(),
                request.unitPrice(),
                request.active() == null || request.active()
        );
        applyExtendedFields(product, request);

        Product saved = productRepository.save(product);
        auditService.record("PRODUCT_CREATED", "PRODUCT", saved.getId(),
                "Created product " + saved.getSku() + " (" + saved.getName() + ").");
        return ProductResponse.from(saved);
    }

    @Transactional
    public ProductResponse updateProduct(Long id, ProductRequest request) {
        Product product = findEntityById(id);
        String normalizedSku = request.sku().trim().toUpperCase();

        if (!product.getSku().equalsIgnoreCase(normalizedSku)
                && productRepository.existsBySkuIgnoreCase(normalizedSku)) {
            throw new DuplicateResourceException("Product with SKU '" + normalizedSku + "' already exists");
        }

        product.setSku(normalizedSku);
        product.setName(request.name().trim());
        product.setDescription(request.description() == null ? null : request.description().trim());
        product.setUnitPrice(request.unitPrice());
        if (request.active() != null) {
            product.setActive(request.active());
        }
        applyExtendedFields(product, request);

        Product saved = productRepository.save(product);
        auditService.record("PRODUCT_UPDATED", "PRODUCT", saved.getId(),
                "Updated product " + saved.getSku() + ".");
        return ProductResponse.from(saved);
    }

    @Transactional(readOnly = true)
    public ProductResponse getProductById(Long id) {
        return ProductResponse.from(findEntityById(id));
    }

    @Transactional(readOnly = true)
    public List<ProductResponse> getAllProducts() {
        return productRepository.findAll().stream()
                .map(ProductResponse::from)
                .toList();
    }

    @Transactional(readOnly = true)
    public Product findEntityById(Long id) {
        return productRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Product not found with id: " + id));
    }

    private void applyExtendedFields(Product product, ProductRequest request) {
        if (request.category() != null && !request.category().isBlank()) {
            product.setCategory(request.category().trim());
        }
        if (request.imageUrl() != null) {
            product.setImageUrl(request.imageUrl().trim());
        }
        if (request.reorderPoint() != null) {
            product.setReorderPoint(request.reorderPoint());
        }
        if (request.safetyStock() != null) {
            product.setSafetyStock(request.safetyStock());
        }
        if (request.leadTimeDays() != null) {
            product.setLeadTimeDays(request.leadTimeDays());
        }
    }
}
