package com.fulfilliq.integration;

import org.springframework.stereotype.Component;

import java.util.Optional;

/**
 * Default safe adapter when no external carrier webhook/API is connected.
 * Never generates fake tracking checkpoints.
 */
@Component
public class ManualCarrierTrackingAdapter implements CarrierTrackingPort {

    @Override
    public boolean isLiveTrackingConfigured() {
        return false;
    }

    @Override
    public String providerName() {
        return "Internal Dispatch Updates";
    }

    @Override
    public Optional<String> fetchLatestExternalCheckpoint(String carrier, String trackingReference) {
        return Optional.empty();
    }
}
