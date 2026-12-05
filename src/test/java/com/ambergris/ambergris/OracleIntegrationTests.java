package com.ambergris.ambergris;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestBuilders.formLogin;
import static org.springframework.security.test.web.servlet.response.SecurityMockMvcResultMatchers.authenticated;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Map;
import java.util.UUID;

import com.ambergris.ambergris.dto.CategoryForm;
import com.ambergris.ambergris.dto.CustomerForm;
import com.ambergris.ambergris.dto.MenuItemForm;
import com.ambergris.ambergris.dto.ReservationForm;
import com.ambergris.ambergris.service.CategoryService;
import com.ambergris.ambergris.service.AccountPasswordResetService;
import com.ambergris.ambergris.service.CustomerService;
import com.ambergris.ambergris.service.MenuItemService;
import com.ambergris.ambergris.service.ModuleReadService;
import com.ambergris.ambergris.service.OracleUserDetailsService;
import com.ambergris.ambergris.service.ReportService;
import com.ambergris.ambergris.service.DashboardService;
import com.ambergris.ambergris.service.ReservationService;
import com.ambergris.ambergris.service.TableStatusService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

/** Run explicitly against a disposable or development Oracle schema with -Dambergris.oracle.it=true. */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
@EnabledIfSystemProperty(named = "ambergris.oracle.it", matches = "true")
class OracleIntegrationTests {
    @Autowired JdbcTemplate jdbc;
    @Autowired CategoryService categories;
    @Autowired MenuItemService items;
    @Autowired CustomerService customers;
    @Autowired ReservationService reservations;
    @Autowired ModuleReadService modules;
    @Autowired ReportService reports;
    @Autowired DashboardService dashboard;
    @Autowired TableStatusService tableStatus;
    @Autowired OracleUserDetailsService users;
    @Autowired PasswordEncoder passwordEncoder;
    @Autowired AccountPasswordResetService passwordReset;
    @Autowired MockMvc mvc;

    @Test
    void readsEveryModuleAndLiveReport() {
        assertEquals(1, jdbc.queryForObject("SELECT 1 FROM DUAL", Integer.class));
        for (var module : ModuleReadService.MODULES) {
            var snapshot = modules.snapshot(module, "", 1);
            assertEquals(null, snapshot.error(), module.key());
            assertNotNull(snapshot.count(), module.key());
        }
        assertFalse(tableStatus.current().isEmpty());
        var report = reports.calculate(LocalDate.now().minusDays(30), LocalDate.now());
        assertEquals(null, report.error());
        assertTrue(report.revenue().signum() >= 0);
        assertEquals(null, dashboard.load(LocalDate.now()).error());
    }

    @Test
    void logsInWithTemporaryBcryptHash() throws Exception {
        var names = jdbc.queryForList("SELECT u.USERNAME FROM APP_USERS u JOIN EMPLOYEES e ON e.EMPLOYEE_ID=u.EMPLOYEE_ID "
                + "WHERE u.IS_ACTIVE=1 AND e.IS_ACTIVE=1 AND u.APP_ROLE IN ('ADMIN','MANAGER','WAITER','CASHIER') "
                + "FETCH FIRST 1 ROWS ONLY", String.class);
        assertFalse(names.isEmpty(), "Schema cần ít nhất một tài khoản nội bộ đang hoạt động.");
        String oneTimePassword = UUID.randomUUID().toString() + UUID.randomUUID();
        passwordReset.resetExistingActiveAccount(names.getFirst(), oneTimePassword);
        var details = users.loadUserByUsername(names.getFirst());
        assertEquals(names.getFirst(), details.getUsername());
        assertTrue(passwordEncoder.matches(oneTimePassword, details.getPassword()));
        assertFalse(details.getAuthorities().isEmpty());
        mvc.perform(formLogin("/login").user(names.getFirst()).password(oneTimePassword))
                .andExpect(status().is3xxRedirection())
                .andExpect(authenticated().withUsername(names.getFirst()));
    }

    @Test
    void categoryMenuItemAndCustomerChangesRollBack() {
        String marker = UUID.randomUUID().toString().substring(0, 8);
        CategoryForm category = new CategoryForm();
        category.setCategoryName("IT-Danh-muc-" + marker);
        category.setDescription("Kiểm tra rollback");
        categories.create(category);
        long categoryId = jdbc.queryForObject("SELECT CATEGORY_ID FROM MENU_CATEGORIES WHERE CATEGORY_NAME=?", Long.class, category.getCategoryName());
        category.setDescription("Đã sửa");
        categories.update(categoryId, category);
        assertEquals("Đã sửa", categories.find(categoryId).getDescription());

        MenuItemForm item = new MenuItemForm();
        item.setCategoryId(categoryId);
        item.setItemName("IT-Mon-" + marker);
        item.setCurrentPrice(new BigDecimal("125000.00"));
        item.setSellingUnit("PLATE");
        item.setAvailable(true);
        items.create(item);
        long itemId = jdbc.queryForObject("SELECT ITEM_ID FROM MENU_ITEMS WHERE ITEM_NAME=?", Long.class, item.getItemName());
        assertThrows(IllegalStateException.class, () -> categories.setActive(categoryId, false));
        item.setCurrentPrice(new BigDecimal("150000.00"));
        items.update(itemId, item);
        assertEquals(0, items.find(itemId).getCurrentPrice().compareTo(new BigDecimal("150000")));
        items.setActive(itemId, false);
        categories.setActive(categoryId, false);
        categories.setActive(categoryId, true);

        CustomerForm customer = new CustomerForm();
        customer.setFullName("IT Khách " + marker);
        customer.setEmail("it-" + marker + "@example.invalid");
        customers.create(customer);
        long customerId = jdbc.queryForObject("SELECT CUSTOMER_ID FROM CUSTOMERS WHERE EMAIL=?", Long.class, customer.getEmail());
        customer.setFullName("IT Khách đã sửa " + marker);
        customers.update(customerId, customer);
        assertEquals(customer.getFullName(), customers.find(customerId).getFullName());
        customers.setActive(customerId, false);
        customers.setActive(customerId, true);
    }

    @Test
    void reservationCreateEditConfirmAndCancelRollBack() {
        String marker = UUID.randomUUID().toString().substring(0, 8);
        CustomerForm customer = new CustomerForm();
        customer.setFullName("IT Đặt bàn " + marker);
        customer.setEmail("reservation-" + marker + "@example.invalid");
        customers.create(customer);
        long customerId = jdbc.queryForObject("SELECT CUSTOMER_ID FROM CUSTOMERS WHERE EMAIL=?", Long.class, customer.getEmail());
        Map<String, Object> table = reservations.tables().stream()
                .filter(row -> ((Number) row.get("CAPACITY")).intValue() >= 2).findFirst().orElseThrow();
        long tableId = ((Number) table.get("TABLE_ID")).longValue();
        LocalDateTime arrival = LocalDateTime.of(2035, 1, 1, 18, 0);
        ReservationForm form = new ReservationForm();
        form.setCustomerId(customerId);
        form.setArrivalTime(arrival);
        form.setExpectedEndTime(arrival.plusHours(2));
        form.setNumberOfPeople(2);
        form.setTableIds(java.util.List.of(tableId));
        long id = reservations.create(form);
        assertEquals(customerId, reservations.find(id).getCustomerId());
        form.setExpectedEndTime(arrival.plusHours(3));
        reservations.update(id, form);
        assertEquals(arrival.plusHours(3), reservations.find(id).getExpectedEndTime());
        reservations.changeStatus(id, "CONFIRMED");
        reservations.changeStatus(id, "CANCELLED");
        assertEquals("CANCELLED", jdbc.queryForObject("SELECT STATUS FROM RESERVATIONS WHERE RESERVATION_ID=?", String.class, id));
    }
}
