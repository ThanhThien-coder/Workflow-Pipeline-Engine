package com.pipeline.wpe.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.util.Map;

/**
 * Endpoint công khai cho Docker healthcheck. Mất kết nối PostgreSQL thì trả 503 để container bị đánh dấu
 * unhealthy. Chi tiết lỗi chỉ ghi vào log máy chủ, không trả ra ngoài vì endpoint này không cần đăng nhập.
 */
@Slf4j
@RestController
@RequestMapping({"/api/v1/health", "/api/health"})
@RequiredArgsConstructor
@Tag(name = "10. System Health", description = "Kiểm tra tình trạng hoạt động của hệ thống và Database")
public class HealthCheckController {

    private final JdbcTemplate jdbcTemplate;

    @GetMapping
    @Operation(
        summary = "Kiểm tra sức khỏe hệ thống",
        description = "200 UP khi kết nối được PostgreSQL, 503 DOWN khi mất kết nối."
    )
    public ResponseEntity<Map<String, Object>> checkHealth() {
        boolean databaseUp = isDatabaseUp();
        HttpStatus httpStatus = databaseUp ? HttpStatus.OK : HttpStatus.SERVICE_UNAVAILABLE;

        return ResponseEntity.status(httpStatus).body(Map.of(
            "status", databaseUp ? "UP" : "DOWN",
            "service", "Workflow-Pipeline-Engine",
            "version", "0.0.1-SNAPSHOT",
            "database", databaseUp ? "CONNECTED" : "DISCONNECTED",
            "timestamp", Instant.now().toString()
        ));
    }

    private boolean isDatabaseUp() {
        try {
            jdbcTemplate.queryForObject("SELECT 1", Integer.class);
            return true;
        } catch (RuntimeException e) {
            log.warn("Health check: không kết nối được PostgreSQL", e);
            return false;
        }
    }
}
