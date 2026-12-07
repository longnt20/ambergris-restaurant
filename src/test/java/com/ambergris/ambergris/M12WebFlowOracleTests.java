package com.ambergris.ambergris;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.hamcrest.Matchers.containsString;

import com.ambergris.ambergris.dto.CategoryForm;
import com.ambergris.ambergris.dto.CustomerForm;
import com.ambergris.ambergris.dto.MenuItemForm;
import com.ambergris.ambergris.service.CategoryService;
import com.ambergris.ambergris.service.CustomerService;
import com.ambergris.ambergris.service.DashboardService;
import com.ambergris.ambergris.service.MenuItemService;
import com.ambergris.ambergris.service.OracleUserDetailsService;
import com.ambergris.ambergris.service.ReportService;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

/** Exercises MVC, CSRF and Oracle as one demo flow; every inserted row rolls back. */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
@EnabledIfSystemProperty(named = "ambergris.oracle.it", matches = "true")
class M12WebFlowOracleTests {
    private static final DateTimeFormatter FORM_TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm");
    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;
    @Autowired OracleUserDetailsService users;
    @Autowired CustomerService customers;
    @Autowired CategoryService categories;
    @Autowired MenuItemService menuItems;
    @Autowired ReportService reports;
    @Autowired DashboardService dashboards;

    @Test
    void reservationThroughPaymentReleasesTableAndReconcilesRevenue() throws Exception {
        UserDetails admin = users.loadUserByUsername("admin01");
        String marker = UUID.randomUUID().toString().substring(0, 8);
        int tableNumber = 100000000 + Math.floorMod(UUID.randomUUID().hashCode(), 800000000);
        jdbc.update("INSERT INTO RESTAURANT_TABLES (TABLE_NUMBER,CAPACITY,AREA) VALUES (?,4,'IT')", tableNumber);
        long tableId = requiredId("SELECT TABLE_ID FROM RESTAURANT_TABLES WHERE TABLE_NUMBER=?", tableNumber);
        CustomerForm customer = new CustomerForm();
        customer.setFullName("IT M12 " + marker);
        customer.setEmail("m12-" + marker + "@example.invalid");
        customers.create(customer);
        long customerId = requiredId("SELECT CUSTOMER_ID FROM CUSTOMERS WHERE EMAIL=?", customer.getEmail());
        CategoryForm category = new CategoryForm();
        category.setCategoryName("IT M12 " + marker);
        categories.create(category);
        long categoryId = requiredId("SELECT CATEGORY_ID FROM MENU_CATEGORIES WHERE CATEGORY_NAME=?", category.getCategoryName());
        long kgId = item(categoryId, "IT kg " + marker, "KG", "2850000.00");
        long plateId = item(categoryId, "IT suất " + marker, "PLATE", "480000.00");
        long employeeId = requiredId("SELECT EMPLOYEE_ID FROM APP_USERS WHERE UPPER(USERNAME)=UPPER(?)", admin.getUsername());
        BigDecimal revenueBefore = reports.calculate(LocalDate.now(), LocalDate.now()).revenue();

        LocalDateTime arrival = LocalDateTime.now().plusMinutes(20).withSecond(0).withNano(0);
        LocalDateTime end = arrival.plusHours(2);
        mvc.perform(get("/reservations/new").with(user(admin))).andExpect(status().isOk());
        mvc.perform(post("/reservations").with(user(admin)).with(csrf())
                        .param("customerId", String.valueOf(customerId))
                        .param("arrivalTime", FORM_TIME.format(arrival))
                        .param("expectedEndTime", FORM_TIME.format(end))
                        .param("numberOfPeople", "2").param("tableIds", String.valueOf(tableId)))
                .andExpect(status().is3xxRedirection()).andExpect(redirectedUrl("/reservations"));
        long reservationId = requiredId("SELECT RESERVATION_ID FROM RESERVATIONS WHERE CUSTOMER_ID=?", customerId);
        assertEquals("PENDING", jdbc.queryForObject("SELECT STATUS FROM RESERVATIONS WHERE RESERVATION_ID=?", String.class, reservationId));
        mvc.perform(post("/reservations/{id}/confirm", reservationId).with(user(admin)).with(csrf()))
                .andExpect(status().is3xxRedirection());
        mvc.perform(get("/sessions/new").param("reservationId", String.valueOf(reservationId)).with(user(admin)))
                .andExpect(status().isOk());
        mvc.perform(post("/sessions").with(user(admin)).with(csrf())
                        .param("reservationId", String.valueOf(reservationId))
                        .param("employeeId", String.valueOf(employeeId))
                        .param("numberOfPeople", "2")
                        .param("expectedEndTime", FORM_TIME.format(end))
                        .param("tableIds", String.valueOf(tableId)))
                .andExpect(status().is3xxRedirection());
        long sessionId = requiredId("SELECT SESSION_ID FROM SERVICE_SESSIONS WHERE RESERVATION_ID=?", reservationId);
        assertEquals("CHECKED_IN", jdbc.queryForObject("SELECT STATUS FROM RESERVATIONS WHERE RESERVATION_ID=?", String.class, reservationId));
        mvc.perform(get("/sessions/{id}/orders", sessionId).with(user(admin))).andExpect(status().isOk());
        mvc.perform(post("/sessions/{id}/orders", sessionId).with(user(admin)).with(csrf())
                        .param("items[0].itemId", String.valueOf(kgId)).param("items[0].quantity", "1.800")
                        .param("items[1].itemId", String.valueOf(plateId)).param("items[1].quantity", "2"))
                .andExpect(status().is3xxRedirection());
        long orderId = requiredId("SELECT ORDER_ID FROM ORDERS WHERE SESSION_ID=?", sessionId);
        assertEquals(2, jdbc.queryForObject("SELECT COUNT(*) FROM ORDER_ITEMS WHERE ORDER_ID=?", Integer.class, orderId));
        assertEquals(0, jdbc.queryForObject("SELECT UNIT_PRICE FROM ORDER_ITEMS WHERE ORDER_ID=? AND ITEM_ID=?", BigDecimal.class, orderId, kgId)
                .compareTo(new BigDecimal("2850000.00")));

        mvc.perform(get("/sessions/{id}/bill/new", sessionId).with(user(admin)))
                .andExpect(status().isOk()).andExpect(content().string(containsString("Chỉ lập hóa đơn")));
        for (long itemId : new long[]{kgId, plateId}) {
            long lineId = requiredId("SELECT ORDER_ITEM_ID FROM ORDER_ITEMS WHERE ORDER_ID=? AND ITEM_ID=?", orderId, itemId);
            for (String target : new String[]{"PREPARING", "READY", "SERVED"})
                mvc.perform(post("/sessions/{sid}/orders/{oid}/items/{iid}/status", sessionId, orderId, lineId)
                                .with(user(admin)).with(csrf()).param("target", target))
                        .andExpect(status().is3xxRedirection());
        }
        mvc.perform(post("/sessions/{id}/bill", sessionId).with(user(admin)).with(csrf())
                        .param("discountAmount", "0").param("taxAmount", "0").param("serviceChargeAmount", "0"))
                .andExpect(status().is3xxRedirection());
        long billId = requiredId("SELECT BILL_ID FROM BILLS WHERE SESSION_ID=?", sessionId);
        BigDecimal total = jdbc.queryForObject("SELECT FINAL_AMOUNT FROM BILLS WHERE BILL_ID=?", BigDecimal.class, billId);
        assertNotNull(total);
        assertEquals(0, total.compareTo(new BigDecimal("6090000.00")));
        mvc.perform(get("/bills/{id}/print", billId).with(user(admin))).andExpect(status().isOk());
        mvc.perform(post("/bills/{id}/payments", billId).with(user(admin)).with(csrf())
                        .param("amount", total.toPlainString()).param("paymentMethod", "CASH")
                        .param("requestKey", UUID.randomUUID().toString()))
                .andExpect(status().is3xxRedirection());
        assertEquals("PAID", jdbc.queryForObject("SELECT PAYMENT_STATUS FROM BILLS WHERE BILL_ID=?", String.class, billId));
        assertEquals("ACTIVE", jdbc.queryForObject("SELECT STATUS FROM SERVICE_SESSIONS WHERE SESSION_ID=?", String.class, sessionId));
        mvc.perform(post("/sessions/{id}/close", sessionId).with(user(admin)).with(csrf()))
                .andExpect(status().is3xxRedirection());
        assertEquals("CLEANING", jdbc.queryForObject("SELECT TURNOVER_STATUS FROM RESTAURANT_TABLES WHERE TABLE_ID=?", String.class, tableId));
        mvc.perform(post("/tables/{id}/ready", tableId).with(user(admin)).with(csrf()))
                .andExpect(status().is3xxRedirection());
        assertEquals("READY", jdbc.queryForObject("SELECT TURNOVER_STATUS FROM RESTAURANT_TABLES WHERE TABLE_ID=?", String.class, tableId));
        assertEquals("CLOSED", jdbc.queryForObject("SELECT STATUS FROM SERVICE_SESSIONS WHERE SESSION_ID=?", String.class, sessionId));
        assertEquals("COMPLETED", jdbc.queryForObject("SELECT STATUS FROM RESERVATIONS WHERE RESERVATION_ID=?", String.class, reservationId));
        assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM SESSION_TABLES st JOIN SERVICE_SESSIONS s ON s.SESSION_ID=st.SESSION_ID WHERE st.TABLE_ID=? AND s.STATUS='ACTIVE'", Integer.class, tableId));
        BigDecimal revenueAfter = reports.calculate(LocalDate.now(), LocalDate.now()).revenue();
        assertEquals(0, revenueAfter.subtract(revenueBefore).compareTo(total));
        LocalDate day = LocalDate.now();
        BigDecimal directSql = jdbc.queryForObject(
                "SELECT NVL(SUM(AMOUNT),0) FROM PAYMENTS WHERE PAYMENT_STATUS='SUCCESS' AND PAID_AT>=? AND PAID_AT<?",
                BigDecimal.class, Timestamp.valueOf(day.atStartOfDay()), Timestamp.valueOf(day.plusDays(1).atStartOfDay()));
        assertEquals(0, directSql.compareTo(revenueAfter));
        assertEquals(0, directSql.compareTo(dashboards.load(day).todayRevenue()));
        Path evidence = Path.of("target", "acceptance", "transaction-flow.md");
        Files.createDirectories(evidence.getParent());
        Files.writeString(evidence, """
                # M12 transaction flow evidence

                The MVC POST flow ran against Oracle in a transaction and rolled back after assertions.

                | Step | Oracle result |
                |---|---|
                | Reservation -> session | CHECKED_IN -> COMPLETED / CLOSED |
                | Order items | 1.800 KG at 2,850,000; 2 PLATE at 480,000 |
                | Bill and successful payment | 6,090,000 |
                | Revenue delta in ReportService | %s |
                | Today revenue, direct SQL | %s |
                | Today revenue, DashboardService | %s |
                | Active allocations after departure and cleaning | 0 |

                Direct SQL: `SELECT NVL(SUM(AMOUNT),0) FROM PAYMENTS WHERE PAYMENT_STATUS='SUCCESS' AND PAID_AT>=? AND PAID_AT<?`.
                """.formatted(revenueAfter.subtract(revenueBefore), directSql, dashboards.load(day).todayRevenue()));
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
