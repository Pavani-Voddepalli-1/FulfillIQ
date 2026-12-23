package com.fulfilliq.controller;

import com.fulfilliq.dto.CancelOrderRequest;
import com.fulfilliq.dto.EnterpriseDtos.DispatchOrderRequest;
import com.fulfilliq.dto.EnterpriseDtos.ProcessReturnRequest;
import com.fulfilliq.dto.EnterpriseDtos.ReturnRequest;
import com.fulfilliq.dto.OrderResponse;
import com.fulfilliq.dto.PlaceOrderRequest;
import com.fulfilliq.entity.OrderStatus;
import com.fulfilliq.service.OrderService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/orders")
public class OrderController {

    private final OrderService orderService;

    public OrderController(OrderService orderService) {
        this.orderService = orderService;
    }

    @PostMapping
    @PreAuthorize("hasAnyRole('SUPER_ADMIN','OPERATIONS_MANAGER','CUSTOMER')")
    public ResponseEntity<OrderResponse> placeOrder(@Valid @RequestBody PlaceOrderRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(orderService.placeOrder(request));
    }

    @GetMapping
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<List<OrderResponse>> getOrders(
            @RequestParam(required = false) String customerEmail,
            @RequestParam(required = false) OrderStatus status) {
        return ResponseEntity.ok(orderService.getOrderHistory(customerEmail, status));
    }

    @GetMapping("/{id}")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<OrderResponse> getOrderById(@PathVariable Long id) {
        return ResponseEntity.ok(orderService.getOrderById(id));
    }

    @GetMapping("/number/{orderNumber}")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<OrderResponse> getOrderByNumber(@PathVariable String orderNumber) {
        return ResponseEntity.ok(orderService.getOrderByOrderNumber(orderNumber));
    }

    @PostMapping("/{id}/start-picking")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN','OPERATIONS_MANAGER','WAREHOUSE_MANAGER','FULFILMENT_OPERATOR')")
    public ResponseEntity<OrderResponse> startPicking(@PathVariable Long id) {
        return ResponseEntity.ok(orderService.startPicking(id));
    }

    @PostMapping("/{id}/pack")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN','OPERATIONS_MANAGER','WAREHOUSE_MANAGER','FULFILMENT_OPERATOR')")
    public ResponseEntity<OrderResponse> packOrder(@PathVariable Long id) {
        return ResponseEntity.ok(orderService.packOrder(id));
    }

    @PostMapping("/{id}/dispatch")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN','OPERATIONS_MANAGER','WAREHOUSE_MANAGER','FULFILMENT_OPERATOR')")
    public ResponseEntity<OrderResponse> dispatchOrder(@PathVariable Long id,
                                                       @Valid @RequestBody DispatchOrderRequest request) {
        return ResponseEntity.ok(orderService.dispatchOrder(id, request));
    }

    @PostMapping("/{id}/cancel")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN','OPERATIONS_MANAGER','WAREHOUSE_MANAGER','CUSTOMER')")
    public ResponseEntity<OrderResponse> cancelOrder(
            @PathVariable Long id,
            @Valid @RequestBody(required = false) CancelOrderRequest request) {
        String reason = request != null ? request.reason() : null;
        return ResponseEntity.ok(orderService.cancelOrder(id, reason));
    }

    @PostMapping("/{id}/request-return")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN','OPERATIONS_MANAGER','CUSTOMER')")
    public ResponseEntity<OrderResponse> requestReturn(@PathVariable Long id,
                                                       @Valid @RequestBody ReturnRequest request) {
        return ResponseEntity.ok(orderService.requestReturn(id, request.reason()));
    }

    @PostMapping("/{id}/process-return")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN','OPERATIONS_MANAGER','WAREHOUSE_MANAGER')")
    public ResponseEntity<OrderResponse> processReturn(@PathVariable Long id,
                                                       @Valid @RequestBody ProcessReturnRequest request) {
        return ResponseEntity.ok(orderService.processReturn(id, request.approve(), request.note()));
    }
}
