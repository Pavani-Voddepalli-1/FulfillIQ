package com.fulfilliq.service;

import com.fulfilliq.dto.WarehouseRequest;
import com.fulfilliq.dto.WarehouseResponse;
import com.fulfilliq.entity.Warehouse;
import com.fulfilliq.exception.DuplicateResourceException;
import com.fulfilliq.exception.ResourceNotFoundException;
import com.fulfilliq.repository.WarehouseRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
public class WarehouseService {

    private final WarehouseRepository warehouseRepository;

    public WarehouseService(WarehouseRepository warehouseRepository) {
        this.warehouseRepository = warehouseRepository;
    }

    @Transactional
    public WarehouseResponse createWarehouse(WarehouseRequest request) {
        String normalizedCode = request.code().trim().toUpperCase();
        if (warehouseRepository.existsByCodeIgnoreCase(normalizedCode)) {
            throw new DuplicateResourceException("Warehouse with code '" + normalizedCode + "' already exists");
        }

        Warehouse warehouse = new Warehouse(
                normalizedCode,
                request.name().trim(),
                request.city().trim(),
                request.state().trim(),
                request.country().trim(),
                request.distanceKm(),
                request.fulfilmentCost(),
                request.active() == null || request.active()
        );

        return WarehouseResponse.from(warehouseRepository.save(warehouse));
    }

    @Transactional
    public WarehouseResponse updateWarehouse(Long id, WarehouseRequest request) {
        Warehouse warehouse = findEntityById(id);
        String normalizedCode = request.code().trim().toUpperCase();

        if (!warehouse.getCode().equalsIgnoreCase(normalizedCode)
                && warehouseRepository.existsByCodeIgnoreCase(normalizedCode)) {
            throw new DuplicateResourceException("Warehouse with code '" + normalizedCode + "' already exists");
        }

        warehouse.setCode(normalizedCode);
        warehouse.setName(request.name().trim());
        warehouse.setCity(request.city().trim());
        warehouse.setState(request.state().trim());
        warehouse.setCountry(request.country().trim());
        warehouse.setDistanceKm(request.distanceKm());
        warehouse.setFulfilmentCost(request.fulfilmentCost());
        if (request.active() != null) {
            warehouse.setActive(request.active());
        }

        return WarehouseResponse.from(warehouseRepository.save(warehouse));
    }

    @Transactional(readOnly = true)
    public WarehouseResponse getWarehouseById(Long id) {
        return WarehouseResponse.from(findEntityById(id));
    }

    @Transactional(readOnly = true)
    public List<WarehouseResponse> getAllWarehouses() {
        return warehouseRepository.findAll().stream()
                .map(WarehouseResponse::from)
                .toList();
    }

    @Transactional(readOnly = true)
    public Warehouse findEntityById(Long id) {
        return warehouseRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Warehouse not found with id: " + id));
    }
}
