package com.fulfilliq.service;

import com.fulfilliq.dto.AuthDtos.UserResponse;
import com.fulfilliq.dto.WarehouseRequest;
import com.fulfilliq.dto.WarehouseResponse;
import com.fulfilliq.entity.Warehouse;
import com.fulfilliq.entity.WarehouseStatus;
import com.fulfilliq.exception.DuplicateResourceException;
import com.fulfilliq.exception.ResourceNotFoundException;
import com.fulfilliq.repository.WarehouseRepository;
import com.fulfilliq.security.AccessGuard;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;
import java.util.Set;

@Service
public class WarehouseService {

    private final WarehouseRepository warehouseRepository;
    private final AuditService auditService;
    private final AccessGuard accessGuard;
    private final UserManagementService userManagementService;

    public WarehouseService(WarehouseRepository warehouseRepository,
                            AuditService auditService,
                            AccessGuard accessGuard,
                            UserManagementService userManagementService) {
        this.warehouseRepository = warehouseRepository;
        this.auditService = auditService;
        this.accessGuard = accessGuard;
        this.userManagementService = userManagementService;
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
        applyExtendedFields(warehouse, request);

        Warehouse saved = warehouseRepository.save(warehouse);
        auditService.record("WAREHOUSE_CREATED", "WAREHOUSE", saved.getId(),
                "Registered warehouse " + saved.getCode() + " (" + saved.getName() + ").");
        return WarehouseResponse.from(saved);
    }

    @Transactional
    public WarehouseResponse updateWarehouse(Long id, WarehouseRequest request) {
        accessGuard.requireWarehouseAccess(id);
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
        if (request.status() != null) {
            warehouse.setStatus(request.status());
        } else if (request.active() != null) {
            warehouse.setActive(request.active());
        }
        applyExtendedFields(warehouse, request);

        Warehouse saved = warehouseRepository.save(warehouse);
        auditService.record("WAREHOUSE_UPDATED", "WAREHOUSE", saved.getId(),
                "Updated warehouse " + saved.getCode() + " (status=" + saved.getStatus() + ").");
        return WarehouseResponse.from(saved);
    }

    @Transactional(readOnly = true)
    public WarehouseResponse getWarehouseById(Long id) {
        accessGuard.requireWarehouseAccess(id);
        return WarehouseResponse.from(findEntityById(id));
    }

    @Transactional(readOnly = true)
    public List<WarehouseResponse> getAllWarehouses() {
        Set<Long> scopedIds = accessGuard.scopedWarehouseIdsOrNull();
        return warehouseRepository.findAll().stream()
                .filter(w -> scopedIds == null || scopedIds.contains(w.getId()))
                .map(WarehouseResponse::from)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<UserResponse> getAssignedStaff(Long warehouseId) {
        accessGuard.requireWarehouseAccess(warehouseId);
        findEntityById(warehouseId);
        return userManagementService.listStaffForWarehouse(warehouseId);
    }

    @Transactional(readOnly = true)
    public Warehouse findEntityById(Long id) {
        return warehouseRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Warehouse not found with id: " + id));
    }

    private void applyExtendedFields(Warehouse warehouse, WarehouseRequest request) {
        if (request.address() != null) warehouse.setAddress(request.address().trim());
        if (request.latitude() != null) warehouse.setLatitude(request.latitude());
        if (request.longitude() != null) warehouse.setLongitude(request.longitude());
        if (request.capacityUnits() != null) warehouse.setCapacityUnits(request.capacityUnits());
        if (request.status() != null) warehouse.setStatus(request.status());
        else if (warehouse.getStatus() == null) warehouse.setStatus(WarehouseStatus.ACTIVE);
        if (request.operatingHours() != null) warehouse.setOperatingHours(request.operatingHours().trim());
        if (request.serviceAreas() != null) warehouse.setServiceAreas(request.serviceAreas().trim());
        if (request.avgFulfilmentHours() != null) warehouse.setAvgFulfilmentHours(request.avgFulfilmentHours());
        else if (warehouse.getAvgFulfilmentHours() == null) warehouse.setAvgFulfilmentHours(new BigDecimal("24.00"));
        if (request.imageUrl() != null) warehouse.setImageUrl(request.imageUrl().trim());
        if (request.galleryUrls() != null) warehouse.setGalleryUrls(request.galleryUrls().trim());
    }
}
