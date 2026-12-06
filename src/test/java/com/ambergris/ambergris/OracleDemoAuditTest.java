package com.ambergris.ambergris;

import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.sql.ResultSet;
import java.util.List;
import java.util.Map;

import javax.sql.DataSource;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

/** Read-only metadata and demo account audit. Output stays under ignored target/. */
@SpringBootTest
@EnabledIfSystemProperty(named = "ambergris.oracle.audit", matches = "true")
class OracleDemoAuditTest {
    private static final List<String> TABLES = List.of(
            "RESERVATIONS", "RESERVATION_TABLES", "RESTAURANT_TABLES", "EMPLOYEES", "APP_USERS",
            "MENU_CATEGORIES", "MENU_ITEMS",
            "SERVICE_SESSIONS", "SESSION_TABLES", "ORDERS", "ORDER_ITEMS", "BILLS", "PAYMENTS");

    @Autowired DataSource dataSource;
    @Autowired JdbcTemplate jdbc;

    @Test
    void writeReadOnlyAudit() throws Exception {
        StringBuilder out = new StringBuilder("# Oracle demo audit (read-only)\n\n");
        try (Connection connection = dataSource.getConnection()) {
            DatabaseMetaData metadata = connection.getMetaData();
            String schema = connection.getSchema();
            for (String table : TABLES) {
                out.append("## ").append(table).append("\n\n");
                out.append("| Column | Type | Required | Default | Identity |\n|---|---|---|---|---|\n");
                try (ResultSet columns = metadata.getColumns(null, schema, table, null)) {
                    while (columns.next()) {
                        // Oracle exposes COLUMN_DEF as LONG; consume it before other column getters.
                        String defaultValue = columns.getString("COLUMN_DEF");
                        String type = columns.getString("TYPE_NAME");
                        int size = columns.getInt("COLUMN_SIZE");
                        int scale = columns.getInt("DECIMAL_DIGITS");
                        out.append('|').append(columns.getString("COLUMN_NAME"))
                                .append('|').append(type).append('(').append(size);
                        if (scale > 0) out.append(',').append(scale);
                        out.append(")|").append("NO".equals(columns.getString("IS_NULLABLE")) ? "yes" : "no")
                                .append('|').append(safe(defaultValue))
                                .append('|').append(safe(columns.getString("IS_AUTOINCREMENT")))
                                .append("|\n");
                    }
                }
                out.append("\n### Constraints\n\n| Name | Type | Columns | Check / referenced table | Status |\n|---|---|---|---|---|\n");
                List<Map<String, Object>> constraints = jdbc.queryForList("""
                        SELECT c.CONSTRAINT_NAME, c.CONSTRAINT_TYPE, c.SEARCH_CONDITION_VC,
                               c.STATUS, c.R_CONSTRAINT_NAME, r.TABLE_NAME REFERENCED_TABLE,
                               (SELECT LISTAGG(cc.COLUMN_NAME, ', ') WITHIN GROUP (ORDER BY cc.POSITION)
                                  FROM USER_CONS_COLUMNS cc
                                 WHERE cc.CONSTRAINT_NAME = c.CONSTRAINT_NAME) COLUMNS
                          FROM USER_CONSTRAINTS c
                          LEFT JOIN USER_CONSTRAINTS r ON r.CONSTRAINT_NAME = c.R_CONSTRAINT_NAME
                         WHERE c.TABLE_NAME = ? AND c.CONSTRAINT_TYPE IN ('P','U','R','C')
                         ORDER BY c.CONSTRAINT_TYPE, c.CONSTRAINT_NAME
                        """, table);
                for (Map<String, Object> row : constraints) {
                    out.append('|').append(safe(row.get("CONSTRAINT_NAME")))
                            .append('|').append(safe(row.get("CONSTRAINT_TYPE")))
                            .append('|').append(safe(row.get("COLUMNS")))
                            .append('|').append(safe(row.get("SEARCH_CONDITION_VC")));
                    if (row.get("REFERENCED_TABLE") != null) out.append(" → ").append(safe(row.get("REFERENCED_TABLE")));
                    out.append('|').append(safe(row.get("STATUS"))).append("|\n");
                }
                out.append("\n");
            }
        }

        out.append("## Observed status and method values\n\n");
        for (String[] field : List.of(
                new String[] {"RESERVATIONS", "STATUS"},
                new String[] {"RESTAURANT_TABLES", "OPERATIONAL_STATUS"},
                new String[] {"SERVICE_SESSIONS", "STATUS"},
                new String[] {"ORDERS", "STATUS"},
                new String[] {"ORDER_ITEMS", "STATUS"},
                new String[] {"BILLS", "STATUS"},
                new String[] {"PAYMENTS", "PAYMENT_STATUS"},
                new String[] {"PAYMENTS", "PAYMENT_METHOD"})) {
            List<String> values = jdbc.queryForList(
                    "SELECT DISTINCT " + field[1] + " FROM " + field[0] + " ORDER BY " + field[1], String.class);
            out.append("- ").append(field[0]).append('.').append(field[1]).append(": ")
                    .append(values.isEmpty() ? "(no rows)" : values).append('\n');
        }

        out.append("\n## Demo account readiness\n\n");
        out.append("| Role | Accounts | Active linked employees | Parseable BCrypt hashes |\n|---|---:|---:|---:|\n");
        StringBuilder accountDetails = new StringBuilder("\n### Accounts to prepare\n\n");
        for (String role : List.of("ADMIN", "MANAGER", "WAITER", "CASHIER")) {
            List<Map<String, Object>> rows = jdbc.queryForList("""
                    SELECT u.USERNAME, u.IS_ACTIVE USER_ACTIVE, u.PASSWORD_HASH, e.IS_ACTIVE EMPLOYEE_ACTIVE
                      FROM APP_USERS u LEFT JOIN EMPLOYEES e ON e.EMPLOYEE_ID = u.EMPLOYEE_ID
                     WHERE u.APP_ROLE = ?
                    """, role);
            long linked = rows.stream().filter(row -> active(row.get("USER_ACTIVE"))
                    && active(row.get("EMPLOYEE_ACTIVE"))).count();
            long ready = rows.stream().filter(row -> active(row.get("USER_ACTIVE"))
                    && active(row.get("EMPLOYEE_ACTIVE"))
                    && parseableBcrypt(row.get("PASSWORD_HASH"))).count();
            out.append('|').append(role).append('|').append(rows.size()).append('|')
                    .append(linked).append('|').append(ready).append("|\n");
            for (Map<String, Object> row : rows) {
                boolean eligible = active(row.get("USER_ACTIVE")) && active(row.get("EMPLOYEE_ACTIVE"));
                boolean bcrypt = parseableBcrypt(row.get("PASSWORD_HASH"));
                accountDetails.append("- ").append(role).append(" / ").append(safe(row.get("USERNAME")))
                        .append(eligible ? " (active employee)" : " (inactive or unlinked employee)")
                        .append(bcrypt ? " / BCrypt ready" : " / needs password reset").append('\n');
            }
        }
        out.append(accountDetails);
        Path report = Path.of("target", "oracle-demo-audit.md");
        Files.createDirectories(report.getParent());
        Files.writeString(report, out.toString());
        System.out.println("Oracle demo audit written to " + report);
    }

    private static boolean active(Object value) {
        return value instanceof Number number ? number.intValue() == 1
                : value != null && ("1".equals(value.toString()) || "ACTIVE".equalsIgnoreCase(value.toString()));
    }

    private static String safe(Object value) {
        return value == null ? "" : value.toString().replace('|', '/').replace('\n', ' ').replace('\r', ' ').trim();
    }

    private static boolean parseableBcrypt(Object value) {
        String hash = safe(value);
        if (!hash.matches("\\$2[aby]\\$.{56}")) return false;
        try {
            new BCryptPasswordEncoder().matches("audit-only-nonsecret-probe", hash);
            return true;
        } catch (IllegalArgumentException ex) {
            return false;
        }
    }
}
