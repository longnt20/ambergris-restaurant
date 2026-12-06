package com.ambergris.ambergris;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;

/** Real Chrome checks the table illustration and both area controls. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@EnabledIfSystemProperty(named = "ambergris.browser.it", matches = "true")
class TableMapBrowserOracleTests {
    @LocalServerPort int port;
    @Autowired JdbcTemplate jdbc;
    @Autowired PasswordEncoder passwords;

    @Test
    void tableMapMatchesCapacityAndFiltersArea() throws Exception {
        String marker = UUID.randomUUID().toString().substring(0, 8);
        String username = "tableqa_" + marker;
        String password = UUID.randomUUID().toString() + UUID.randomUUID();
        String area = "IT-MAP-" + marker;
        int number = 100000000 + Math.floorMod(UUID.randomUUID().hashCode(), 700000000);
        Long employeeId = null;
        Long tableId = null;
        try {
            jdbc.update("INSERT INTO EMPLOYEES (FULL_NAME,HIRE_DATE,SALARY,POSITION,IS_ACTIVE) VALUES (?,TRUNC(SYSDATE),0,'ADMIN',1)",
                    "IT Table Map " + marker);
            employeeId = jdbc.queryForObject("SELECT EMPLOYEE_ID FROM EMPLOYEES WHERE FULL_NAME=?", Long.class,
                    "IT Table Map " + marker);
            jdbc.update("INSERT INTO APP_USERS (EMPLOYEE_ID,USERNAME,PASSWORD_HASH,APP_ROLE,IS_ACTIVE) VALUES (?,?,?,'ADMIN',1)",
                    employeeId, username, passwords.encode(password));
            jdbc.update("INSERT INTO RESTAURANT_TABLES (TABLE_NUMBER,CAPACITY,AREA,TABLE_SHAPE) VALUES (?,6,?,'RECTANGULAR')",
                    number, area);
            tableId = jdbc.queryForObject("SELECT TABLE_ID FROM RESTAURANT_TABLES WHERE TABLE_NUMBER=?", Long.class, number);

            var command = new ProcessBuilder("node", "scripts/table-map-browser.mjs");
            command.redirectErrorStream(true);
            var env = command.environment();
            env.put("AMBERGRIS_BROWSER_BASE", "http://127.0.0.1:" + port);
            env.put("AMBERGRIS_BROWSER_USER", username);
            env.put("AMBERGRIS_BROWSER_PASSWORD", password);
            env.put("AMBERGRIS_BROWSER_AREA", area);
            env.put("AMBERGRIS_BROWSER_TABLE_NUMBER", String.valueOf(number));
            String chrome = System.getenv().getOrDefault("AMBERGRIS_CHROME_PATH",
                    "C:\\Program Files\\Google\\Chrome\\Application\\chrome.exe");
            assertTrue(Files.isRegularFile(Path.of(chrome)), "Chrome is required for visual verification");
            env.put("AMBERGRIS_CHROME_PATH", chrome);
            Process browser = command.start();
            if (!browser.waitFor(180, TimeUnit.SECONDS)) {
                browser.destroyForcibly();
                throw new AssertionError("Table map browser verification timed out");
            }
            String output = new String(browser.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
            assertEquals(0, browser.exitValue(), output);
            assertTrue(output.contains("\"ok\":true"), output);
            System.out.println(output.strip());
        } finally {
            if (tableId != null) jdbc.update("DELETE FROM RESTAURANT_TABLES WHERE TABLE_ID=?", tableId);
            if (employeeId != null) {
                jdbc.update("DELETE FROM APP_USERS WHERE EMPLOYEE_ID=?", employeeId);
                jdbc.update("DELETE FROM EMPLOYEES WHERE EMPLOYEE_ID=?", employeeId);
            }
        }
    }
}
