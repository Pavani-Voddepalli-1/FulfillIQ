package com.fulfilliq.service;

import com.fulfilliq.dto.EnterpriseDtos.ShipmentResponse;
import com.fulfilliq.dto.EnterpriseDtos.UpdateShipmentStatusRequest;
import com.fulfilliq.entity.*;
import com.fulfilliq.exception.InvalidOrderStateException;
import com.fulfilliq.exception.ResourceNotFoundException;
import com.fulfilliq.repository.OrderRepository;
import com.fulfilliq.repository.ShipmentRepository;
import com.fulfilliq.security.AccessGuard;
import com.fulfilliq.security.UserPrincipal;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;

@Service
public class ShipmentService {

    private final ShipmentRepository shipmentRepository;
    private final OrderRepository orderRepository;
    private final AccessGuard accessGuard;
    private final AuditService auditService;
    private final NotificationService notificationService;
    private final EmailNotificationService emailNotificationService;

    public ShipmentService(ShipmentRepository shipmentRepository,
                           OrderRepository orderRepository,
                           AccessGuard accessGuard,
                           AuditService auditService,
                           NotificationService notificationService,
                           EmailNotificationService emailNotificationService) {
        this.shipmentRepository = shipmentRepository;
        this.orderRepository = orderRepository;
        this.accessGuard = accessGuard;
        this.auditService = auditService;
        this.notificationService = notificationService;
        this.emailNotificationService = emailNotificationService;
    }

    @Transactional(readOnly = true)
    public List<ShipmentResponse> listShipments(ShipmentStatus status) {
        UserPrincipal user = accessGuard.requireUser();
        List<Shipment> shipments = status != null
                ? shipmentRepository.findByStatusOrderByDispatchedAtDesc(status)
                : shipmentRepository.findAllByOrderByDispatchedAtDesc();

        if (user.getRole() == Role.CUSTOMER) {
            shipments = shipments.stream()
                    .filter(s -> s.getOrder().getCustomerEmail().equalsIgnoreCase(user.getEmail()))
                    .toList();
        } else if (accessGuard.isWarehouseScopedRole(user.getRole())) {
            Set<Long> allowed = user.getAssignedWarehouseIds();
            shipments = shipments.stream()
                    .filter(s -> allowed.contains(s.getWarehouse().getId()))
                    .toList();
        }
        return shipments.stream().map(ShipmentResponse::from).toList();
    }

    @Transactional(readOnly = true)
    public List<ShipmentResponse> getByOrderId(Long orderId) {
        Order order = orderRepository.findWithDetailsById(orderId)
                .orElseThrow(() -> new ResourceNotFoundException("Order not found: " + orderId));
        accessGuard.requireOrderReadAccess(order);
        return shipmentRepository.findByOrderIdOrderByDispatchedAtDesc(orderId).stream()
                .map(ShipmentResponse::from)
                .toList();
    }

    @Transactional(readOnly = true)
    public ShipmentResponse trackByReference(String trackingReference) {
        Shipment shipment = shipmentRepository.findByTrackingReferenceIgnoreCase(trackingReference.trim())
                .orElseThrow(() -> new ResourceNotFoundException("Shipment not found: " + trackingReference));
        accessGuard.requireOrderReadAccess(shipment.getOrder());
        return ShipmentResponse.from(shipment);
    }

    @Transactional
    public ShipmentResponse updateStatus(Long shipmentId, UpdateShipmentStatusRequest request) {
        Shipment shipment = shipmentRepository.findById(shipmentId)
                .orElseThrow(() -> new ResourceNotFoundException("Shipment not found: " + shipmentId));
        accessGuard.requireWarehouseAccess(shipment.getWarehouse().getId());

        if (shipment.getStatus() == ShipmentStatus.DELIVERED) {
            throw new InvalidOrderStateException("Delivered shipments cannot be modified.");
        }

        shipment.setStatus(request.status());
        if (request.note() != null && !request.note().isBlank()) {
            shipment.setLastUpdateNote(request.note().trim());
        }

        Order order = shipment.getOrder();
        if (request.status() == ShipmentStatus.IN_TRANSIT || request.status() == ShipmentStatus.OUT_FOR_DELIVERY) {
            order.setStatus(OrderStatus.IN_TRANSIT);
            orderRepository.save(order);
        } else if (request.status() == ShipmentStatus.DELAYED) {
            notificationService.notifyRole(Role.OPERATIONS_MANAGER, NotificationType.SHIPMENT_DELAY,
                    "Shipment delayed: " + shipment.getTrackingReference(),
                    "Order " + order.getOrderNumber() + " via " + shipment.getCarrier() + " is delayed. "
                            + (request.note() != null ? request.note().trim() : ""),
                    "SHIPMENT", shipment.getId());
            if (order.getCustomerUserId() != null) {
                notificationService.notifyUser(order.getCustomerUserId(), NotificationType.SHIPMENT_DELAY,
                        "Delivery delay update",
                        "Your order " + order.getOrderNumber() + " has a delivery delay update.",
                        "ORDER", order.getId());
            }
        } else if (request.status() == ShipmentStatus.DELIVERED) {
            shipment.setActualDeliveryDate(request.actualDeliveryDate() != null
                    ? request.actualDeliveryDate()
                    : LocalDate.now());
            order.setStatus(OrderStatus.DELIVERED);
            order.setDeliveredAt(Instant.now());
            orderRepository.save(order);
            if (order.getCustomerUserId() != null) {
                notificationService.notifyUser(order.getCustomerUserId(), NotificationType.ORDER_UPDATE,
                        "Order delivered",
                        "Your order " + order.getOrderNumber() + " has been confirmed delivered.",
                        "ORDER", order.getId());
            }
            emailNotificationService.send(
                    order.getCustomerEmail(),
                    "FulfillIQ Order Delivered — " + order.getOrderNumber(),
                    "Your order " + order.getOrderNumber() + " (" + shipment.getTrackingReference() + ") has been delivered.",
                    "ORDER_DELIVERED"
            );
        }

        Shipment saved = shipmentRepository.save(shipment);
        auditService.record("SHIPMENT_STATUS_UPDATED", "SHIPMENT", saved.getId(),
                saved.getTrackingReference() + " moved to " + request.status() + ".");
        return ShipmentResponse.from(saved);
    }
}
