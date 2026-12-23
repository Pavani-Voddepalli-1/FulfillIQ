package com.fulfilliq.integration;

import com.fulfilliq.entity.PaymentMethod;
import com.fulfilliq.entity.PaymentStatus;

import java.math.BigDecimal;

/**
 * Clean integration port for payment handling.
 * Never reports CONFIRMED payment unless a verified payment provider confirms settlement.
 */
public interface PaymentGatewayPort {

    PaymentOutcome initiate(String orderNumber, BigDecimal amount, PaymentMethod method);

    String providerName();

    boolean isLiveGatewayConfigured();

    record PaymentOutcome(PaymentStatus status, String reference, String note) {}
}
