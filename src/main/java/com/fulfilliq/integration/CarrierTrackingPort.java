package com.fulfilliq.integration;

import java.util.Optional;

/**
 * Clean integration port for external carrier tracking providers.
 * Returns empty when no live carrier API integration is configured.
 */
public interface CarrierTrackingPort {

    boolean isLiveTrackingConfigured();

    String providerName();

    Optional<String> fetchLatestExternalCheckpoint(String carrier, String trackingReference);
}
