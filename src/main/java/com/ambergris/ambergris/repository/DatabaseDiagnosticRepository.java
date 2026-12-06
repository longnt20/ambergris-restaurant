package com.ambergris.ambergris.repository;

import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
@Profile("demo")
public class DatabaseDiagnosticRepository {
    private final JdbcTemplate jdbc;
    public DatabaseDiagnosticRepository(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    public String username() { return jdbc.queryForObject("SELECT USER FROM DUAL", String.class); }
    public Integer totalTables() { return jdbc.queryForObject("SELECT COUNT(*) FROM USER_TABLES", Integer.class); }
    public Integer totalMenuItems() { return jdbc.queryForObject("SELECT COUNT(*) FROM MENU_ITEMS", Integer.class); }
}
