package com.fulfilliq.service;

import com.fulfilliq.dto.EnterpriseDtos.CreateTransferRequest;
import com.fulfilliq.dto.EnterpriseDtos.TransferResponse;
import com.fulfilliq.entity.*;
import com.fulfilliq.exception.InsufficientInventoryException;
import com.fulfilliq.exception.InvalidOrderStateException;
import com.fulfilliq.exception.ResourceNotFoundException;
import com.fulfilliq.repository.InventoryMovementRepository;
import com.fulfilliq.repository.InventoryRepository;
import com.fulfilliq.repository.StockTransferRepository;
import com.fulfilliq.security.AccessGuard;
import com.fulfilliq.security.UserPrincipal;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Set;
import java.util.UUID;

@Service
public class StockTransferService {

    private static final DateTimeFormatter DATE_FMT = DateTimeFormatter.ofPattern("yyyyMMdd");

    private final StockTransferRepository transferRepository;
    private final InventoryRepository inventoryRepository;
    private final InventoryMovementRepository movementRepository;
    private final WarehouseService warehouseService;
    private final ProductService productService;
    private final AccessGuard accessGuard;
    private final AuditService auditService;
    private final NotificationService notificationService;

    public StockTransferService(StockTransferRepository transferRepository,
                                InventoryRepository inventoryRepository,
                                InventoryMovementRepository movementRepository,
                                WarehouseService warehouseService,
                                ProductService productService,
                                AccessGuard accessGuard,
                                AuditService auditService,
                                NotificationService notificationService) {
        this.transferRepository = transferRepository;
        this.inventoryRepository = inventoryRepository;
        this.movementRepository = movementRepository;
        this.warehouseService = warehouseService;
        this.productService = productService;
        this.accessGuard = accessGuard;
        this.auditService = auditService;
        this.notificationService = notificationService;
    }

    @Transactional(readOnly = true)
    public List<TransferResponse> listTransfers(TransferStatus status) {
        Set<Long> scopedIds = accessGuard.scopedWarehouseIdsOrNull();
        List<StockTransfer> transfers = status != null
                ? transferRepository.findByStatusOrderByCreatedAtDesc(status)
                : transferRepository.findAllByOrderByCreatedAtDesc();

        return transfers.stream()
                .filter(t -> scopedIds == null
                        || scopedIds.contains(t.getSourceWarehouse().getId())
                        || scopedIds.contains(t.getDestinationWarehouse().getId()))
                .map(TransferResponse::from)
                .toList();
    }

    @Transactional
    public TransferResponse createRequest(CreateTransferRequest request) {
        if (request.sourceWarehouseId().equals(request.destinationWarehouseId())) {
            throw new IllegalArgumentException("Source and destination warehouses must be different.");
        }
        accessGuard.requireAnyWarehouseAccess(request.sourceWarehouseId(), request.destinationWarehouseId());
        Warehouse source = warehouseService.findEntityById(request.sourceWarehouseId());
        Warehouse dest = warehouseService.findEntityById(request.destinationWarehouseId());
        Product product = productService.findEntityById(request.productId());

        Inventory sourceInv = inventoryRepository.findByWarehouseIdAndProductId(source.getId(), product.getId())
                .orElse(null);
        int available = sourceInv != null ? sourceInv.getQuantityAvailable() : 0;
        if (available < request.quantity()) {
            throw new InsufficientInventoryException(
                    "Insufficient stock at " + source.getCode() + " for " + product.getSku()
                            + " (needed " + request.quantity() + ", available " + available + ").");
        }

        UserPrincipal actor = accessGuard.requireUser();
        StockTransfer transfer = new StockTransfer();
        transfer.setTransferNumber("TRF-" + LocalDate.now().format(DATE_FMT) + "-"
                + UUID.randomUUID().toString().replace("-", "").substring(0, 6).toUpperCase());
        transfer.setSourceWarehouse(source);
        transfer.setDestinationWarehouse(dest);
        transfer.setProduct(product);
        transfer.setQuantity(request.quantity());
        transfer.setStatus(TransferStatus.REQUESTED);
        transfer.setReason(request.reason() != null ? request.reason().trim() : "Inter-warehouse rebalancing");
        transfer.setRequestedByEmail(actor.getEmail());

        StockTransfer saved = transferRepository.save(transfer);
        auditService.record("TRANSFER_REQUESTED", "STOCK_TRANSFER", saved.getId(),
                saved.getTransferNumber() + ": " + request.quantity() + "× " + product.getSku()
                        + " from " + source.getCode() + " to " + dest.getCode() + ".");
        notificationService.notifyRole(Role.OPERATIONS_MANAGER, NotificationType.TRANSFER_APPROVAL,
                "Transfer awaiting approval",
                saved.getTransferNumber() + " requests moving " + saved.getQuantity() + "× " + product.getSku()
                        + " from " + source.getCode() + " to " + dest.getCode() + ".",
                "STOCK_TRANSFER", saved.getId());
        return TransferResponse.from(saved);
    }

    @Transactional
    public TransferResponse approve(Long id) {
        UserPrincipal actor = accessGuard.requireUser();
        if (actor.getRole() != Role.SUPER_ADMIN && actor.getRole() != Role.OPERATIONS_MANAGER) {
            throw new org.springframework.security.access.AccessDeniedException("Only Admin or Operations Manager can approve stock transfers.");
        }
        StockTransfer transfer = lockTransfer(id);
        if (transfer.getStatus() != TransferStatus.REQUESTED) {
            throw new InvalidOrderStateException("Only REQUESTED transfers can be approved.");
        }
        transfer.setStatus(TransferStatus.APPROVED);
        transfer.setApprovedByEmail(actor.getEmail());
        StockTransfer saved = transferRepository.save(transfer);

        auditService.record("TRANSFER_APPROVED", "STOCK_TRANSFER", saved.getId(),
                "Approved transfer " + saved.getTransferNumber() + ".");
        notificationService.notifyRole(Role.WAREHOUSE_MANAGER, NotificationType.TRANSFER_UPDATE,
                "Transfer approved for dispatch",
                saved.getTransferNumber() + " is approved and ready to dispatch from "
                        + saved.getSourceWarehouse().getCode() + ".",
                "STOCK_TRANSFER", saved.getId());
        return TransferResponse.from(saved);
    }

    @Transactional
    public TransferResponse reject(Long id, String reason) {
        UserPrincipal actor = accessGuard.requireUser();
        if (actor.getRole() != Role.SUPER_ADMIN && actor.getRole() != Role.OPERATIONS_MANAGER) {
            throw new org.springframework.security.access.AccessDeniedException("Only Admin or Operations Manager can reject stock transfers.");
        }
        StockTransfer transfer = lockTransfer(id);
        if (transfer.getStatus() != TransferStatus.REQUESTED) {
            throw new InvalidOrderStateException("Only REQUESTED transfers can be rejected.");
        }
        transfer.setStatus(TransferStatus.REJECTED);
        transfer.setApprovedByEmail(actor.getEmail());
        if (reason != null && !reason.isBlank()) {
            transfer.setReason(reason.trim());
        }
        StockTransfer saved = transferRepository.save(transfer);
        auditService.record("TRANSFER_REJECTED", "STOCK_TRANSFER", saved.getId(),
                "Rejected transfer " + saved.getTransferNumber() + ".");
        return TransferResponse.from(saved);
    }

    @Transactional
    public TransferResponse dispatch(Long id) {
        StockTransfer transfer = lockTransfer(id);
        accessGuard.requireWarehouseAccess(transfer.getSourceWarehouse().getId());
        if (transfer.getStatus() != TransferStatus.APPROVED) {
            throw new InvalidOrderStateException("Transfer must be APPROVED before dispatch.");
        }

        Long productId = transfer.getProduct().getId();
        Inventory sourceInv = inventoryRepository
                .findByWarehouseIdAndProductIdForUpdate(transfer.getSourceWarehouse().getId(), productId)
                .orElseThrow(() -> new InsufficientInventoryException("Source inventory record not found."));

        if (sourceInv.getQuantityAvailable() < transfer.getQuantity()) {
            throw new InsufficientInventoryException(
                    "Source warehouse " + transfer.getSourceWarehouse().getCode()
                            + " has only " + sourceInv.getQuantityAvailable() + " available units.");
        }

        int srcBefore = sourceInv.getQuantityAvailable();
        sourceInv.setQuantityAvailable(srcBefore - transfer.getQuantity());
        inventoryRepository.save(sourceInv);

        Inventory destInv = inventoryRepository
                .findByWarehouseIdAndProductIdForUpdate(transfer.getDestinationWarehouse().getId(), productId)
                .orElseGet(() -> new Inventory(transfer.getDestinationWarehouse(), transfer.getProduct(), 0));
        destInv.setQuantityIncoming(destInv.getQuantityIncoming() + transfer.getQuantity());
        inventoryRepository.save(destInv);

        String actor = accessGuard.requireUser().getEmail();
        movementRepository.save(new InventoryMovement(
                transfer.getSourceWarehouse(), transfer.getProduct(), MovementType.TRANSFER_OUT,
                -transfer.getQuantity(), srcBefore, sourceInv.getQuantityAvailable(),
                sourceInv.getQuantityReserved(), sourceInv.getQuantityReserved(),
                "Dispatched under " + transfer.getTransferNumber() + " to " + transfer.getDestinationWarehouse().getCode(),
                "STOCK_TRANSFER", String.valueOf(transfer.getId()), actor
        ));

        transfer.setStatus(TransferStatus.DISPATCHED);
        transfer.setDispatchedAt(Instant.now());
        StockTransfer saved = transferRepository.save(transfer);

        auditService.record("TRANSFER_DISPATCHED", "STOCK_TRANSFER", saved.getId(),
                "Dispatched " + saved.getTransferNumber() + " from " + saved.getSourceWarehouse().getCode() + ".");
        return TransferResponse.from(saved);
    }

    @Transactional
    public TransferResponse receive(Long id) {
        StockTransfer transfer = lockTransfer(id);
        accessGuard.requireWarehouseAccess(transfer.getDestinationWarehouse().getId());
        if (transfer.getStatus() != TransferStatus.DISPATCHED) {
            throw new InvalidOrderStateException("Only DISPATCHED transfers can be confirmed as received.");
        }

        Inventory destInv = inventoryRepository
                .findByWarehouseIdAndProductIdForUpdate(
                        transfer.getDestinationWarehouse().getId(), transfer.getProduct().getId())
                .orElseGet(() -> new Inventory(transfer.getDestinationWarehouse(), transfer.getProduct(), 0));

        int destBefore = destInv.getQuantityAvailable();
        destInv.setQuantityIncoming(Math.max(0, destInv.getQuantityIncoming() - transfer.getQuantity()));
        destInv.setQuantityAvailable(destBefore + transfer.getQuantity());
        inventoryRepository.save(destInv);

        String actor = accessGuard.requireUser().getEmail();
        movementRepository.save(new InventoryMovement(
                transfer.getDestinationWarehouse(), transfer.getProduct(), MovementType.TRANSFER_IN,
                transfer.getQuantity(), destBefore, destInv.getQuantityAvailable(),
                destInv.getQuantityReserved(), destInv.getQuantityReserved(),
                "Received under " + transfer.getTransferNumber() + " from " + transfer.getSourceWarehouse().getCode(),
                "STOCK_TRANSFER", String.valueOf(transfer.getId()), actor
        ));

        transfer.setStatus(TransferStatus.RECEIVED);
        transfer.setReceivedAt(Instant.now());
        StockTransfer saved = transferRepository.save(transfer);

        auditService.record("TRANSFER_RECEIVED", "STOCK_TRANSFER", saved.getId(),
                "Confirmed receipt of " + saved.getTransferNumber() + " at "
                        + saved.getDestinationWarehouse().getCode() + ".");
        return TransferResponse.from(saved);
    }

    private StockTransfer lockTransfer(Long id) {
        return transferRepository.findByIdForUpdate(id)
                .orElseThrow(() -> new ResourceNotFoundException("Stock transfer not found: " + id));
    }
}
