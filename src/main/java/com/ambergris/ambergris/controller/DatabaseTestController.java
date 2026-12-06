package com.ambergris.ambergris.controller;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.context.annotation.Profile;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@Profile("demo")
public class DatabaseTestController {

    private final JdbcTemplate jdbcTemplate;

    public DatabaseTestController(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @GetMapping("/api/test-db")
    public Map<String, Object> testDatabase() {

        String username = jdbcTemplate.queryForObject(
                "SELECT USER FROM DUAL",
                String.class
        );

        Integer totalTables = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM USER_TABLES",
                Integer.class
        );

        Integer totalMenuItems = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM MENU_ITEMS",
                Integer.class
        );

        return Map.of(
                "application", "Ambergris",
                "status", "success",
                "database", "Oracle",
                "schema", username,
                "totalTables", totalTables,
                "totalMenuItems", totalMenuItems
        );
    }
}
