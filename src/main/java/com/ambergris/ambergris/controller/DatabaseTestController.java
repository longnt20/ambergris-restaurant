package com.ambergris.ambergris.controller;

import com.ambergris.ambergris.repository.DatabaseDiagnosticRepository;
import org.springframework.context.annotation.Profile;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@Profile("demo")
public class DatabaseTestController {

    private final DatabaseDiagnosticRepository diagnostics;

    public DatabaseTestController(DatabaseDiagnosticRepository diagnostics) {
        this.diagnostics = diagnostics;
    }

    @GetMapping("/api/test-db")
    public Map<String, Object> testDatabase() {

        String username = diagnostics.username();
        Integer totalTables = diagnostics.totalTables();
        Integer totalMenuItems = diagnostics.totalMenuItems();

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
