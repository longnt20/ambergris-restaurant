package com.ambergris.ambergris;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.ambergris.ambergris.dto.CategoryForm;
import com.ambergris.ambergris.dto.CustomerForm;
import com.ambergris.ambergris.dto.MenuItemForm;
import com.ambergris.ambergris.service.CategoryService;
import com.ambergris.ambergris.service.CustomerService;
import com.ambergris.ambergris.service.MenuItemService;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;

/** Real Chrome -> HTTP -> Spring Security -> Oracle; temporary records are deleted afterward. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@EnabledIfSystemProperty(named = "ambergris.browser.it", matches = "true")
class M12BrowserOracleTests {
    private static final DateTimeFormatter FORM_TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm");
    @LocalServerPort int port;
    @Autowired JdbcTemplate jdbc;
    @Autowired PasswordEncoder passwords;
    @Autowired CategoryService categories;
    @Autowired MenuItemService menuItems;
    @Autowired CustomerService customers;
    private final String chrome = System.getenv().getOrDefault("AMBERGRIS_CHROME_PATH",
            "C:\\Program Files\\Google\\Chrome\\Application\\chrome.exe");

    @Test
    void browserRunsTheDemoFlow() throws Exception {
        assertTrue(Files.isRegularFile(Path.of(chrome)), "Chrome is required for browser acceptance");
        String marker = UUID.randomUUID().toString().substring(0, 8);
        String username = "m12_" + marker;
        String password = UUID.randomUUID().toString() + UUID.randomUUID();
        int tableNumber = 100000000 + Math.floorMod(UUID.randomUUID().hashCode(), 800000000);
        Long employeeId = null, customerId = null, tableId = null, categoryId = null;
        try {
            jdbc.update("INSERT INTO EMPLOYEES (FULL_NAME,HIRE_DATE,SALARY,POSITION,IS_ACTIVE) VALUES (?,TRUNC(SYSDATE),0,'ADMIN',1)", "IT M12 " + marker);
            employeeId = requiredId("SELECT EMPLOYEE_ID FROM EMPLOYEES WHERE FULL_NAME=?", "IT M12 " + marker);
            jdbc.update("INSERT INTO APP_USERS (EMPLOYEE_ID,USERNAME,PASSWORD_HASH,APP_ROLE,IS_ACTIVE) VALUES (?,?,?,'ADMIN',1)",
                    employeeId, username, passwords.encode(password));
            jdbc.update("INSERT INTO RESTAURANT_TABLES (TABLE_NUMBER,CAPACITY,AREA) VALUES (?,4,'IT')", tableNumber);
            tableId = requiredId("SELECT TABLE_ID FROM RESTAURANT_TABLES WHERE TABLE_NUMBER=?", tableNumber);
            CustomerForm customer = new CustomerForm();
            customer.setFullName("IT M12 " + marker);
            customer.setPhone("09" + Math.floorMod(UUID.randomUUID().hashCode(), 100000000));
            customer.setEmail("m12-browser-" + marker + "@example.invalid");
            customers.create(customer);
            customerId = requiredId("SELECT CUSTOMER_ID FROM CUSTOMERS WHERE EMAIL=?", customer.getEmail());
            CategoryForm category = new CategoryForm();
            category.setCategoryName("IT M12 browser " + marker);
            categories.create(category);
            categoryId = requiredId("SELECT CATEGORY_ID FROM MENU_CATEGORIES WHERE CATEGORY_NAME=?", category.getCategoryName());
            long kgId = item(categoryId, "IT kg " + marker, "KG", "2850000.00");
            long plateId = item(categoryId, "IT suất " + marker, "PLATE", "480000.00");

            LocalDateTime arrival = LocalDateTime.now().plusMinutes(20).withSecond(0).withNano(0);
            ProcessBuilder command = new ProcessBuilder("node", "scripts/browser-acceptance.mjs");
            command.redirectErrorStream(true);
            var environment = command.environment();
            environment.put("AMBERGRIS_BROWSER_BASE", "http://127.0.0.1:" + port);
            environment.put("AMBERGRIS_BROWSER_USER", username);
            environment.put("AMBERGRIS_BROWSER_PASSWORD", password);
            environment.put("AMBERGRIS_BROWSER_CUSTOMER", String.valueOf(customerId));
            environment.put("AMBERGRIS_BROWSER_CUSTOMER_PHONE", customer.getPhone());
            environment.put("AMBERGRIS_BROWSER_TABLE_ID", String.valueOf(tableId));
            environment.put("AMBERGRIS_BROWSER_KG_ID", String.valueOf(kgId));
            environment.put("AMBERGRIS_BROWSER_PLATE_ID", String.valueOf(plateId));
            environment.put("AMBERGRIS_BROWSER_ARRIVAL", FORM_TIME.format(arrival));
            environment.put("AMBERGRIS_BROWSER_END", FORM_TIME.format(arrival.plusHours(2)));
            environment.put("AMBERGRIS_CHROME_PATH", chrome);
            Process browser = command.start();
            if (!browser.waitFor(480, TimeUnit.SECONDS)) {
                browser.destroyForcibly();
                throw new AssertionError("Browser acceptance timed out");
            }
            String output = new String(browser.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
            assertEquals(0, browser.exitValue(), output);
            assertTrue(output.contains("\"ok\":true"), output);
            long reservationId = requiredId("SELECT RESERVATION_ID FROM RESERVATIONS WHERE CUSTOMER_ID=?", customerId);
            long sessionId = requiredId("SELECT SESSION_ID FROM SERVICE_SESSIONS WHERE RESERVATION_ID=?", reservationId);
            long billId = requiredId("SELECT BILL_ID FROM BILLS WHERE SESSION_ID=?", sessionId);
            assertEquals("COMPLETED", jdbc.queryForObject("SELECT STATUS FROM RESERVATIONS WHERE RESERVATION_ID=?", String.class, reservationId));
            assertEquals("CLOSED", jdbc.queryForObject("SELECT STATUS FROM SERVICE_SESSIONS WHERE SESSION_ID=?", String.class, sessionId));
            assertEquals("PAID", jdbc.queryForObject("SELECT PAYMENT_STATUS FROM BILLS WHERE BILL_ID=?", String.class, billId));
            assertEquals(2, jdbc.queryForObject("SELECT COUNT(*) FROM ORDER_ITEMS oi JOIN ORDERS o ON o.ORDER_ID=oi.ORDER_ID WHERE o.SESSION_ID=?", Integer.class, sessionId));
            assertEquals(0, new BigDecimal("1.800").compareTo(jdbc.queryForObject("SELECT oi.QUANTITY FROM ORDER_ITEMS oi JOIN ORDERS o ON o.ORDER_ID=oi.ORDER_ID JOIN MENU_ITEMS m ON m.ITEM_ID=oi.ITEM_ID WHERE o.SESSION_ID=? AND m.SELLING_UNIT='KG'", BigDecimal.class, sessionId)));
            assertEquals(0, new BigDecimal("2").compareTo(jdbc.queryForObject("SELECT oi.QUANTITY FROM ORDER_ITEMS oi JOIN ORDERS o ON o.ORDER_ID=oi.ORDER_ID JOIN MENU_ITEMS m ON m.ITEM_ID=oi.ITEM_ID WHERE o.SESSION_ID=? AND m.SELLING_UNIT='PLATE'", BigDecimal.class, sessionId)));
            assertEquals(0, new BigDecimal("6090000").compareTo(jdbc.queryForObject("SELECT SUM(AMOUNT) FROM PAYMENTS WHERE BILL_ID=? AND PAYMENT_STATUS='SUCCESS'", BigDecimal.class, billId)));
            assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM SESSION_TABLES st JOIN SERVICE_SESSIONS s ON s.SESSION_ID=st.SESSION_ID WHERE st.TABLE_ID=? AND s.STATUS='ACTIVE'", Integer.class, tableId));
            System.out.println(output.strip());
        } finally {
            if (customerId != null) {
                for (Long reservationId : jdbc.queryForList("SELECT RESERVATION_ID FROM RESERVATIONS WHERE CUSTOMER_ID=?", Long.class, customerId)) {
                    for (Long sessionId : jdbc.queryForList("SELECT SESSION_ID FROM SERVICE_SESSIONS WHERE RESERVATION_ID=?", Long.class, reservationId)) {
                        jdbc.update("DELETE FROM PAYMENTS WHERE BILL_ID IN (SELECT BILL_ID FROM BILLS WHERE SESSION_ID=?)", sessionId);
                        jdbc.update("DELETE FROM BILLS WHERE SESSION_ID=?", sessionId);
                        jdbc.update("DELETE FROM ORDER_ITEMS WHERE ORDER_ID IN (SELECT ORDER_ID FROM ORDERS WHERE SESSION_ID=?)", sessionId);
                        jdbc.update("DELETE FROM ORDERS WHERE SESSION_ID=?", sessionId);
                        jdbc.update("DELETE FROM SESSION_TABLES WHERE SESSION_ID=?", sessionId);
                        jdbc.update("DELETE FROM SERVICE_SESSIONS WHERE SESSION_ID=?", sessionId);
                    }
                    jdbc.update("DELETE FROM RESERVATION_TABLES WHERE RESERVATION_ID=?", reservationId);
                    jdbc.update("DELETE FROM RESERVATIONS WHERE RESERVATION_ID=?", reservationId);
                }
            }
            if (categoryId != null) {
                jdbc.update("DELETE FROM MENU_ITEMS WHERE CATEGORY_ID=?", categoryId);
                jdbc.update("DELETE FROM MENU_CATEGORIES WHERE CATEGORY_ID=?", categoryId);
            }
            if (customerId != null) jdbc.update("DELETE FROM CUSTOMERS WHERE CUSTOMER_ID=?", customerId);
            if (tableId != null) jdbc.update("DELETE FROM RESTAURANT_TABLES WHERE TABLE_ID=?", tableId);
            if (employeeId != null) {
                jdbc.update("DELETE FROM APP_USERS WHERE EMPLOYEE_ID=?", employeeId);
                jdbc.update("DELETE FROM EMPLOYEES WHERE EMPLOYEE_ID=?", employeeId);
            }
        }
    }

    private long item(long categoryId, String name, String unit, String price) {
        MenuItemForm form = new MenuItemForm();
        form.setCategoryId(categoryId);
        form.setItemName(name);
        form.setCurrentPrice(new BigDecimal(price));
        form.setSellingUnit(unit);
        form.setAvailable(true);
        menuItems.create(form);
        return requiredId("SELECT ITEM_ID FROM MENU_ITEMS WHERE ITEM_NAME=?", name);
    }

    private long requiredId(String sql, Object... args) {
        Long id = jdbc.queryForObject(sql, Long.class, args);
        assertNotNull(id);
        return id;
    }
}
