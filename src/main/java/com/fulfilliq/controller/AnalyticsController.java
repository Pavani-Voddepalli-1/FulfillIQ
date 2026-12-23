package com.fulfilliq.controller;

import com.fulfilliq.dto.EnterpriseDtos.AnalyticsSummaryDto;
import com.fulfilliq.dto.EnterpriseDtos.ForecastItemDto;
import com.fulfilliq.service.AnalyticsService;
import com.fulfilliq.service.ForecastingService;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/analytics")
@PreAuthorize("hasAnyRole('SUPER_ADMIN','OPERATIONS_MANAGER','WAREHOUSE_MANAGER','INVENTORY_MANAGER','ANALYST')")
public class AnalyticsController {

    private final AnalyticsService analyticsService;
    private final ForecastingService forecastingService;

    public AnalyticsController(AnalyticsService analyticsService, ForecastingService forecastingService) {
        this.analyticsService = analyticsService;
        this.forecastingService = forecastingService;
    }

    @GetMapping("/summary")
    public ResponseEntity<AnalyticsSummaryDto> summary() {
        return ResponseEntity.ok(analyticsService.buildSummary());
    }

    @GetMapping("/forecasts")
    public ResponseEntity<List<ForecastItemDto>> forecasts() {
        return ResponseEntity.ok(forecastingService.generateForecasts());
    }

    @GetMapping(value = "/export/orders.csv", produces = "text/csv")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN','OPERATIONS_MANAGER','ANALYST')")
    public ResponseEntity<String> exportOrdersCsv() {
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=fulfilliq-orders-report.csv")
                .contentType(MediaType.parseMediaType("text/csv"))
                .body(analyticsService.exportOrdersCsv());
    }
}
