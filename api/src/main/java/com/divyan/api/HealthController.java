package com.divyan.api;

import java.util.Map;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class HealthController {

    private final JdbcTemplate jdbc;

    public HealthController(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @GetMapping("/api/health")
    public Map<String, String> health() {
        return Map.of("status", "ok");
    }

    @GetMapping("/api/health/db")
    public Map<String, Object> dbHealth() {
        Long prices = jdbc.queryForObject("SELECT COUNT(*) FROM prices", Long.class);
        Long renewables = jdbc.queryForObject("SELECT COUNT(*) FROM renewables", Long.class);
        return Map.of("prices_rows", prices, "renewables_rows", renewables);
    }
}