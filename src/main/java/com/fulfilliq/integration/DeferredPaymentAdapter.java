package com.fulfilliq.integration;

import com.fulfilliq.entity.PaymentMethod;
import com.fulfilliq.entity.PaymentStatus;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;

/**
 * Default safe adapter used when no live payment gateway (e.g. Razorpay/Stripe) is configured.
 * Supports Cash on Delivery (COD_PENDING) and Online Payment (PAYMENT_PENDING).
 */
@Component
public class DeferredPaymentAdapter implements PaymentGatewayPort {

    @Override
    public PaymentOutcome initiate(String orderNumber, BigDecimal amount, PaymentMethod method) {
        if (method == PaymentMethod.ONLINE_PENDING) {
            return new PaymentOutcome(
                    PaymentStatus.PAYMENT_PENDING,
                    null,
                    "Online payment gateway is not configured; payment remains pending confirmation."
            );
        }
        return new PaymentOutcome(
                PaymentStatus.COD_PENDING,
                "COD-" + orderNumber,
                "Cash on Delivery selected; payment due upon delivery."
        );
    }

    @Override
    public String providerName() {
        return "Deferred / Cash on Delivery";
    }

    @Override
    public boolean isLiveGatewayConfigured() {
        return false;
    }
}
