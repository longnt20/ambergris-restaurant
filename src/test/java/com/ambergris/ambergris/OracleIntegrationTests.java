package com.ambergris.ambergris;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestBuilders.formLogin;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.security.test.web.servlet.response.SecurityMockMvcResultMatchers.authenticated;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.Base64;

import com.ambergris.ambergris.dto.CategoryForm;
import com.ambergris.ambergris.dto.CustomerForm;
import com.ambergris.ambergris.dto.MenuItemForm;
import com.ambergris.ambergris.dto.ReservationForm;
import com.ambergris.ambergris.dto.SessionForm;
import com.ambergris.ambergris.dto.TableForm;
import com.ambergris.ambergris.service.CategoryService;
import com.ambergris.ambergris.service.AccountPasswordResetService;
import com.ambergris.ambergris.service.CustomerService;
import com.ambergris.ambergris.service.MenuItemService;
import com.ambergris.ambergris.service.ModuleReadService;
import com.ambergris.ambergris.service.OracleUserDetailsService;
import com.ambergris.ambergris.service.AccountPrincipal;
import com.ambergris.ambergris.service.ReportService;
import com.ambergris.ambergris.service.DashboardService;
import com.ambergris.ambergris.service.RoleDashboardService;
import com.ambergris.ambergris.repository.RoleDashboardRepository;
import com.ambergris.ambergris.repository.BillRepository;
import com.ambergris.ambergris.service.ReservationService;
import com.ambergris.ambergris.service.TableStatusService;
import com.ambergris.ambergris.service.TableService;
import com.ambergris.ambergris.service.SessionService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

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
    @Autowired SessionService sessions;
    @Autowired ModuleReadService modules;
    @Autowired ReportService reports;
    @Autowired DashboardService dashboard;
    @Autowired RoleDashboardService roleDashboard;
    @Autowired RoleDashboardRepository roleDashboardRepository;
    @Autowired BillRepository billRepository;
    @Autowired TableStatusService tableStatus;
    @Autowired TableService tables;
    @Autowired OracleUserDetailsService users;
    @Autowired PasswordEncoder passwordEncoder;
    @Autowired AccountPasswordResetService passwordReset;
    @Autowired PlatformTransactionManager transactionManager;
    @Autowired MockMvc mvc;

    @Test
    void loginPrincipalUsesLinkedEmployeeName() {
        var rows = jdbc.queryForList("SELECT u.USERNAME, e.FULL_NAME FROM APP_USERS u "
                + "JOIN EMPLOYEES e ON e.EMPLOYEE_ID=u.EMPLOYEE_ID "
                + "WHERE u.IS_ACTIVE=1 AND e.IS_ACTIVE=1 AND LENGTH(u.PASSWORD_HASH)=60 "
                + "AND SUBSTR(u.PASSWORD_HASH,1,4) IN ('$2a$','$2b$','$2y$') "
                + "FETCH FIRST 1 ROWS ONLY");
        org.junit.jupiter.api.Assumptions.assumeFalse(rows.isEmpty());
        String username = (String) rows.getFirst().get("USERNAME");
        var principal = (AccountPrincipal) users.loadUserByUsername(username);
        assertEquals(username, principal.getUsername());
        assertEquals(rows.getFirst().get("FULL_NAME"), principal.displayName());
    }

    @Test
    void roleDashboardsReadExistingOracleSchema() {
        long employeeId = jdbc.queryForObject("SELECT EMPLOYEE_ID FROM EMPLOYEES "
                + "WHERE IS_ACTIVE=1 FETCH FIRST 1 ROWS ONLY", Long.class);
        assertTrue(roleDashboardRepository.activeSessions(employeeId) >= 0);
        assertNotNull(roleDashboardRepository.waiterSessions(employeeId));
        assertTrue(roleDashboardRepository.readyDishes(employeeId) >= 0);
        assertNotNull(roleDashboardRepository.readyDishRows(employeeId));
        var start = java.sql.Timestamp.valueOf(LocalDate.now().atStartOfDay());
        var end = java.sql.Timestamp.valueOf(LocalDate.now().plusDays(1).atStartOfDay());
        assertTrue(roleDashboardRepository.upcomingReservations(start, end) >= 0);
        assertNotNull(roleDashboardRepository.upcomingReservationRows(start, end));
        assertTrue(billRepository.awaitingBillCount() >= billRepository.awaitingBills().size());
        assertEquals(null, roleDashboard.cashier().error());
    }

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
        var login = mvc.perform(formLogin("/login").user(names.getFirst()).password(oneTimePassword))
                .andExpect(status().is3xxRedirection())
                .andExpect(authenticated().withUsername(names.getFirst())).andReturn();
        var session = (MockHttpSession) login.getRequest().getSession(false);
        assertNotNull(session);
        mvc.perform(get("/dashboard").session(session)).andExpect(status().isOk());
        passwordReset.resetExistingActiveAccount(names.getFirst(), UUID.randomUUID().toString() + UUID.randomUUID());
        mvc.perform(get("/dashboard").session(session))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/login?revoked"));
    }

    @Test
    void categoryMenuItemAndCustomerChangesRollBack() {
        String marker = UUID.randomUUID().toString().substring(0, 8);
        CategoryForm category = new CategoryForm();
        category.setCategoryName("IT-Danh-muc-" + marker);
        category.setDescription("Kiểm tra rollback");
        categories.create(category);
        long categoryId = jdbc.queryForObject("SELECT CATEGORY_ID FROM MENU_CATEGORIES WHERE CATEGORY_NAME=?", Long.class, category.getCategoryName());
        assertThrows(CategoryService.CategoryConflictException.class, () -> categories.create(category));
        category.setDescription("Đã sửa");
        categories.update(categoryId, category);
        assertEquals("Đã sửa", categories.find(categoryId).getDescription());

        MenuItemForm item = new MenuItemForm();
        item.setCategoryId(categoryId);
        item.setItemName("IT-Mon-" + marker);
        item.setCurrentPrice(new BigDecimal("125000.00"));
        item.setSellingUnit("PLATE");
        byte[] image = Base64.getDecoder().decode("iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mP8/x8AAwMCAO+/Xq0AAAAASUVORK5CYII=");
        item.setImageFile(new MockMultipartFile("imageFile", "first.png", "image/png", image));
        item.setAvailable(true);
        items.create(item);
        long itemId = jdbc.queryForObject("SELECT ITEM_ID FROM MENU_ITEMS WHERE ITEM_NAME=?", Long.class, item.getItemName());
        String firstImage = jdbc.queryForObject("SELECT IMAGE_URL FROM MENU_ITEMS WHERE ITEM_ID=?", String.class, itemId);
        assertTrue(firstImage.startsWith("/menu-images/"));
        assertEquals(firstImage, items.find(itemId).getImageUrl());
        assertTrue(items.list(item.getItemName(), categoryId, "ACTIVE", 1).rows().stream()
                .anyMatch(row -> row.id() == itemId && row.category().equals(category.getCategoryName())));
        assertThrows(CategoryService.CategoryConflictException.class, () -> categories.setActive(categoryId, false));
        item.setCurrentPrice(new BigDecimal("150000.00"));
        item.setImageFile(new MockMultipartFile("imageFile", "updated.png", "image/png", image));
        items.update(itemId, item);
        assertEquals(0, items.find(itemId).getCurrentPrice().compareTo(new BigDecimal("150000")));
        String updatedImage = jdbc.queryForObject("SELECT IMAGE_URL FROM MENU_ITEMS WHERE ITEM_ID=?", String.class, itemId);
        assertTrue(updatedImage.startsWith("/menu-images/") && !updatedImage.equals(firstImage));
        item.setImageFile(null);
        item.setRemoveImage(true);
        items.update(itemId, item);
        assertEquals(null, jdbc.queryForObject("SELECT IMAGE_URL FROM MENU_ITEMS WHERE ITEM_ID=?", String.class, itemId));
        items.setActive(itemId, false);
        assertTrue(items.list(item.getItemName(), categoryId, "INACTIVE", 1).rows().stream().anyMatch(row -> row.id() == itemId));
        categories.setActive(categoryId, false);
        categories.setActive(categoryId, true);

        CustomerForm customer = new CustomerForm();
        customer.setFullName("IT Khách " + marker);
        customer.setEmail("it-" + marker + "@example.invalid");
        customers.create(customer);
        long customerId = jdbc.queryForObject("SELECT CUSTOMER_ID FROM CUSTOMERS WHERE EMAIL=?", Long.class, customer.getEmail());
        assertTrue(reservations.customers().stream().anyMatch(row -> ((Number) row.get("CUSTOMER_ID")).longValue() == customerId));
        customer.setFullName("IT Khách đã sửa " + marker);
        customers.update(customerId, customer);
        assertEquals(customer.getFullName(), customers.find(customerId).getFullName());
        customers.setActive(customerId, false);
        assertFalse(reservations.customers().stream().anyMatch(row -> ((Number) row.get("CUSTOMER_ID")).longValue() == customerId));
        customers.setActive(customerId, true);
        var customerSnapshot = modules.snapshot(modules.module("customers"), customer.getFullName(), 1);
        Long loyaltyColumns = jdbc.queryForObject("SELECT COUNT(*) FROM USER_TAB_COLUMNS WHERE TABLE_NAME='CUSTOMERS' AND COLUMN_NAME='LOYALTY_POINTS'", Long.class);
        assertEquals(loyaltyColumns != null && loyaltyColumns > 0, customerSnapshot.columns().contains("LOYALTY_POINTS"));
    }

    @Test
    void menuPaginationAndStatusFiltersKeepDatabaseOrder() {
        String marker = UUID.randomUUID().toString().substring(0, 8);
        CategoryForm category = new CategoryForm();
        category.setCategoryName("IT-Page-" + marker);
        categories.create(category);
        long categoryId = jdbc.queryForObject("SELECT CATEGORY_ID FROM MENU_CATEGORIES WHERE CATEGORY_NAME=?",
                Long.class, category.getCategoryName());
        MenuItemForm item = new MenuItemForm();
        item.setCategoryId(categoryId);
        item.setCurrentPrice(new BigDecimal("120000"));
        item.setSellingUnit("PLATE");
        item.setAvailable(true);
        for (int index = 0; index < 26; index++) {
            item.setItemName("IT-Page-" + marker + "-" + index);
            items.create(item);
        }
        String search = "IT-Page-" + marker;
        var first = items.list(search, categoryId, "ACTIVE", 1);
        var second = items.list(search, categoryId, "ACTIVE", 2);
        assertEquals(26, first.count());
        assertEquals(2, first.pages());
        assertEquals(25, first.rows().size());
        assertEquals(1, second.rows().size());
        assertTrue(first.rows().getLast().id() > second.rows().getFirst().id());
        assertEquals(2, items.list(search, categoryId, "ACTIVE", 99).page());

        items.setActive(second.rows().getFirst().id(), false);
        assertEquals(25, items.list(search, categoryId, "ACTIVE", 1).count());
        assertEquals(1, items.list(search, categoryId, "INACTIVE", 1).count());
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
        assertThrows(TableService.TableConflictException.class, () -> tables.setStatus(tableId, "DISABLED"));
        var collision = assertThrows(ReservationService.ReservationConflictException.class, () -> reservations.create(form));
        assertTrue(collision.getMessage().contains("Bàn "));
        assertTrue(collision.getMessage().contains("chọn bàn hoặc giờ khác"));
        assertTrue(reservations.list(arrival.toLocalDate(), "PENDING", 1).rows().stream().anyMatch(row -> row.id() == id));
        assertFalse(reservations.list(arrival.toLocalDate().plusDays(1), "PENDING", 1).rows().stream().anyMatch(row -> row.id() == id));
        assertEquals(customerId, reservations.find(id).getCustomerId());
        form.setExpectedEndTime(arrival.plusHours(3));
        reservations.update(id, form);
        assertEquals(arrival.plusHours(3), reservations.find(id).getExpectedEndTime());
        reservations.changeStatus(id, "CONFIRMED");
        assertTrue(reservations.list(arrival.toLocalDate(), "CONFIRMED", 1).rows().stream().anyMatch(row -> row.id() == id));
        reservations.changeStatus(id, "CANCELLED");
        assertEquals("CANCELLED", jdbc.queryForObject("SELECT STATUS FROM RESERVATIONS WHERE RESERVATION_ID=?", String.class, id));
        long staffReservationId = reservations.createConfirmed(form);
        assertEquals("CONFIRMED", jdbc.queryForObject("SELECT STATUS FROM RESERVATIONS WHERE RESERVATION_ID=?", String.class, staffReservationId));
    }

    @Test
    void newCustomerAndReservationCommitTogetherOrRollBackTogether() {
        String marker = UUID.randomUUID().toString().substring(0, 8);
        int number = 800000000 + Math.floorMod(UUID.randomUUID().hashCode(), 100000000);
        TableForm table = new TableForm();
        table.setTableNumber(number);
        table.setCapacity(4);
        table.setArea("IT");
        tables.create(table);
        long tableId = jdbc.queryForObject("SELECT TABLE_ID FROM RESTAURANT_TABLES WHERE TABLE_NUMBER=?", Long.class, number);

        ReservationForm form = new ReservationForm();
        form.setCustomerMode("NEW");
        form.setNewCustomerName("IT Khách mới " + marker);
        form.setNewCustomerPhone("09" + Math.floorMod(UUID.randomUUID().hashCode(), 100000000));
        form.setArrivalTime(LocalDateTime.of(2036, 1, 1, 18, 0));
        form.setExpectedEndTime(form.getArrivalTime().plusHours(2));
        form.setNumberOfPeople(2);
        form.setTableIds(List.of(tableId));
        long reservationId = reservations.create(form);
        long customerId = jdbc.queryForObject("SELECT CUSTOMER_ID FROM CUSTOMERS WHERE PHONE=?", Long.class,
                form.getNewCustomerPhone());
        assertEquals(customerId, reservations.find(reservationId).getCustomerId());

        ReservationForm invalid = new ReservationForm();
        invalid.setCustomerMode("NEW");
        invalid.setNewCustomerName("IT Rollback " + marker);
        invalid.setNewCustomerEmail("rollback-" + marker + "@example.invalid");
        invalid.setArrivalTime(form.getArrivalTime().plusDays(1));
        invalid.setExpectedEndTime(invalid.getArrivalTime().plusHours(2));
        invalid.setNumberOfPeople(2);
        TransactionTemplate isolated = new TransactionTemplate(transactionManager);
        isolated.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        assertThrows(ReservationService.ReservationConflictException.class,
                () -> isolated.execute(status -> reservations.create(invalid)));
        assertEquals(0L, jdbc.queryForObject("SELECT COUNT(*) FROM CUSTOMERS WHERE EMAIL=?", Long.class,
                invalid.getNewCustomerEmail()));
    }

    @Test
    void tableManagementHonorsOracleConstraintsAndActiveSession() {
        int number = 700000 + Math.abs(UUID.randomUUID().hashCode() % 100000);
        TableForm form = new TableForm();
        form.setTableNumber(number); form.setCapacity(4); form.setArea("IT");
        tables.create(form);
        long id = jdbc.queryForObject("SELECT TABLE_ID FROM RESTAURANT_TABLES WHERE TABLE_NUMBER=?", Long.class, number);
        assertEquals(4, tables.find(id).getCapacity());
        assertEquals("ROUND", tables.find(id).getTableShape());
        assertThrows(TableService.TableConflictException.class, () -> tables.create(form));
        form.setCapacity(6); form.setTableShape("RECTANGULAR"); tables.update(id, form);
        assertEquals(6, tables.find(id).getCapacity());
        assertEquals("RECTANGULAR", tables.find(id).getTableShape());
        tables.setStatus(id, "DISABLED");
        assertEquals("DISABLED", jdbc.queryForObject("SELECT OPERATIONAL_STATUS FROM RESTAURANT_TABLES WHERE TABLE_ID=?", String.class, id));
        tables.setStatus(id, "ACTIVE");
        assertEquals("ACTIVE", jdbc.queryForObject("SELECT OPERATIONAL_STATUS FROM RESTAURANT_TABLES WHERE TABLE_ID=?", String.class, id));
    }

    @Test
    void categoryAndTableHttpContractsSurviveRepositorySplit() throws Exception {
        var admin = users.loadUserByUsername("admin01");
        long missingCategory = jdbc.queryForObject("SELECT NVL(MAX(CATEGORY_ID),0)+1000 FROM MENU_CATEGORIES", Long.class);
        long missingTable = jdbc.queryForObject("SELECT NVL(MAX(TABLE_ID),0)+1000 FROM RESTAURANT_TABLES", Long.class);
        mvc.perform(get("/categories/{id}/edit", missingCategory).with(user(admin))).andExpect(status().isNotFound());
        mvc.perform(get("/tables/{id}/edit", missingTable).with(user(admin))).andExpect(status().isNotFound());

        int number = 100000000 + Math.floorMod(UUID.randomUUID().hashCode(), 700000000);
        TableForm table = new TableForm();
        table.setTableNumber(number); table.setCapacity(6); table.setArea("IT"); table.setTableShape("RECTANGULAR");
        tables.create(table);
        mvc.perform(post("/tables").with(user(admin)).with(csrf())
                        .param("tableNumber", String.valueOf(number)).param("capacity", "6")
                        .param("area", "IT").param("tableShape", "RECTANGULAR"))
                .andExpect(status().isOk())
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.content()
                        .string(containsString("Số bàn đã tồn tại")));

        CategoryForm category = new CategoryForm();
        category.setCategoryName("IT-Danh-muc-" + UUID.randomUUID().toString().substring(0, 8));
        categories.create(category);
        mvc.perform(post("/categories").with(user(admin)).with(csrf())
                        .param("categoryName", category.getCategoryName()))
                .andExpect(status().isOk())
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.content()
                        .string(containsString("Tên danh mục đã tồn tại")));
    }

    @Test
    void adjacentReservationsNeedTwentyMinuteTurnover() {
        String marker = UUID.randomUUID().toString().substring(0, 8);
        CustomerForm customer = new CustomerForm();
        customer.setFullName("IT Buffer " + marker);
        customer.setEmail("buffer-" + marker + "@example.invalid");
        customers.create(customer);
        long customerId = jdbc.queryForObject("SELECT CUSTOMER_ID FROM CUSTOMERS WHERE EMAIL=?", Long.class, customer.getEmail());
        int tableNumber = 100000000 + Math.floorMod(UUID.randomUUID().hashCode(), 800000000);
        jdbc.update("INSERT INTO RESTAURANT_TABLES (TABLE_NUMBER, CAPACITY, AREA) VALUES (?, 4, 'IT')", tableNumber);
        long tableId = jdbc.queryForObject("SELECT TABLE_ID FROM RESTAURANT_TABLES WHERE TABLE_NUMBER=?", Long.class, tableNumber);
        LocalDateTime firstStart = LocalDateTime.now().plusDays(1).withSecond(0).withNano(0);
        ReservationForm first = new ReservationForm();
        first.setCustomerId(customerId);
        first.setArrivalTime(firstStart);
        first.setExpectedEndTime(firstStart.plusHours(2));
        first.setNumberOfPeople(2);
        first.setTableIds(List.of(tableId));
        reservations.create(first);

        ReservationForm second = new ReservationForm();
        second.setCustomerId(customerId);
        second.setArrivalTime(firstStart.plusHours(2));
        second.setExpectedEndTime(firstStart.plusHours(3));
        second.setNumberOfPeople(2);
        second.setTableIds(List.of(tableId));
        assertThrows(ReservationService.ReservationConflictException.class, () -> reservations.create(second));
        second.setArrivalTime(firstStart.plusHours(2).plusMinutes(20));
        reservations.create(second);
    }

    @Test
    void activeSessionAllowsFutureBookingOnlyAfterPredictedTurnover() {
        String marker = UUID.randomUUID().toString().substring(0, 8);
        CustomerForm customer = new CustomerForm();
        customer.setFullName("IT Future " + marker);
        customer.setEmail("future-" + marker + "@example.invalid");
        customers.create(customer);
        long customerId = jdbc.queryForObject("SELECT CUSTOMER_ID FROM CUSTOMERS WHERE EMAIL=?", Long.class, customer.getEmail());
        int tableNumber = 100000000 + Math.floorMod(UUID.randomUUID().hashCode(), 800000000);
        jdbc.update("INSERT INTO RESTAURANT_TABLES (TABLE_NUMBER, CAPACITY, AREA) VALUES (?, 4, 'IT')", tableNumber);
        long tableId = jdbc.queryForObject("SELECT TABLE_ID FROM RESTAURANT_TABLES WHERE TABLE_NUMBER=?", Long.class, tableNumber);
        String username = jdbc.queryForObject("SELECT u.USERNAME FROM APP_USERS u JOIN EMPLOYEES e ON e.EMPLOYEE_ID=u.EMPLOYEE_ID "
                + "WHERE u.APP_ROLE='WAITER' AND u.IS_ACTIVE=1 AND e.IS_ACTIVE=1 FETCH FIRST 1 ROWS ONLY", String.class);
        var auth = new UsernamePasswordAuthenticationToken(username, "", List.of(new SimpleGrantedAuthority("ROLE_WAITER")));
        SessionForm session = sessions.newForm(null, auth);
        LocalDateTime predictedEnd = LocalDateTime.now().plusMinutes(30).withSecond(0).withNano(0);
        session.setExpectedEndTime(predictedEnd);
        session.setTableIds(List.of(tableId));
        session.setNumberOfPeople(2);
        sessions.open(session, auth);

        ReservationForm booking = new ReservationForm();
        booking.setCustomerId(customerId);
        booking.setArrivalTime(predictedEnd.plusMinutes(19));
        booking.setExpectedEndTime(predictedEnd.plusHours(1));
        booking.setNumberOfPeople(2);
        booking.setTableIds(List.of(tableId));
        assertThrows(ReservationService.ReservationConflictException.class, () -> reservations.create(booking));
        booking.setArrivalTime(predictedEnd.plusMinutes(20));
        reservations.create(booking);
        assertNotNull(tableStatus.current().get(String.valueOf(tableId)).upcomingWarning());
    }

    @Test
    void confirmedReservationChecksInAndPaidSessionClosesWithRollback() {
        String marker = UUID.randomUUID().toString().substring(0, 8);
        CustomerForm customer = new CustomerForm();
        customer.setFullName("IT Phiên " + marker);
        customer.setEmail("session-" + marker + "@example.invalid");
        customers.create(customer);
        long customerId = jdbc.queryForObject("SELECT CUSTOMER_ID FROM CUSTOMERS WHERE EMAIL=?", Long.class, customer.getEmail());
        int tableNumber = 100000000 + (int) (Math.random() * 800000000);
        jdbc.update("INSERT INTO RESTAURANT_TABLES (TABLE_NUMBER, CAPACITY, AREA) VALUES (?, 4, 'IT')", tableNumber);
        long tableId = jdbc.queryForObject("SELECT TABLE_ID FROM RESTAURANT_TABLES WHERE TABLE_NUMBER=?", Long.class, tableNumber);
        String username = jdbc.queryForObject("SELECT u.USERNAME FROM APP_USERS u JOIN EMPLOYEES e ON e.EMPLOYEE_ID=u.EMPLOYEE_ID "
                + "WHERE u.APP_ROLE='WAITER' AND u.IS_ACTIVE=1 AND e.IS_ACTIVE=1 FETCH FIRST 1 ROWS ONLY", String.class);
        var auth = new UsernamePasswordAuthenticationToken(username, "", List.of(new SimpleGrantedAuthority("ROLE_WAITER")));
        long employeeId = sessions.currentEmployeeId(auth);
        ReservationForm reservation = new ReservationForm();
        reservation.setCustomerId(customerId);
        reservation.setArrivalTime(LocalDateTime.now().plusMinutes(10));
        reservation.setExpectedEndTime(LocalDateTime.now().plusHours(2));
        reservation.setNumberOfPeople(2);
        reservation.setTableIds(List.of(tableId));
        long reservationId = reservations.create(reservation);
        reservations.changeStatus(reservationId, "CONFIRMED");

        SessionForm checkIn = sessions.newForm(reservationId, auth);
        long sessionId = sessions.open(checkIn, auth);
        assertEquals("CHECKED_IN", jdbc.queryForObject("SELECT STATUS FROM RESERVATIONS WHERE RESERVATION_ID=?", String.class, reservationId));
        assertEquals(1, tableStatus.current().get(String.valueOf(tableId)).activeSessions());
        assertThrows(TableService.TableConflictException.class, () -> tables.setStatus(tableId, "DISABLED"));
        assertEquals(1, sessions.detail(sessionId).tables().size());
        assertTrue(sessions.recent(true).stream().anyMatch(row -> ((Number) row.get("SESSION_ID")).longValue() == sessionId));
        assertThrows(SessionService.SessionConflictException.class, () -> sessions.open(checkIn, auth));
        assertThrows(SessionService.SessionConflictException.class, () -> sessions.close(sessionId));

        jdbc.update("INSERT INTO BILLS (SESSION_ID, EMPLOYEE_ID, ISSUED_AT, SUBTOTAL_AMOUNT, FINAL_AMOUNT, STATUS, PAYMENT_STATUS) "
                + "VALUES (?, ?, SYSTIMESTAMP, 100, 100, 'ISSUED', 'PAID')", sessionId, employeeId);
        long billId = jdbc.queryForObject("SELECT BILL_ID FROM BILLS WHERE SESSION_ID=?", Long.class, sessionId);
        assertThrows(SessionService.SessionConflictException.class, () -> sessions.close(sessionId));
        jdbc.update("INSERT INTO PAYMENTS (BILL_ID, AMOUNT, PAYMENT_METHOD, PAYMENT_STATUS) VALUES (?, 100, 'CASH', 'SUCCESS')", billId);
        sessions.close(sessionId);
        assertEquals("CLOSED", jdbc.queryForObject("SELECT STATUS FROM SERVICE_SESSIONS WHERE SESSION_ID=?", String.class, sessionId));
        assertEquals("CLEANING", jdbc.queryForObject("SELECT TURNOVER_STATUS FROM RESTAURANT_TABLES WHERE TABLE_ID=?", String.class, tableId));
        tables.markReady(tableId);
        assertEquals("READY", jdbc.queryForObject("SELECT TURNOVER_STATUS FROM RESTAURANT_TABLES WHERE TABLE_ID=?", String.class, tableId));
        assertThrows(TableService.TableConflictException.class, () -> tables.markReady(tableId));
        assertEquals("COMPLETED", jdbc.queryForObject("SELECT STATUS FROM RESERVATIONS WHERE RESERVATION_ID=?", String.class, reservationId));
        assertEquals(0, tableStatus.current().get(String.valueOf(tableId)).activeSessions());
        assertTrue(sessions.recent(false).stream().anyMatch(row -> ((Number) row.get("SESSION_ID")).longValue() == sessionId));
    }

    @Test
    void walkInRejectsOccupiedInactiveAndOverCapacityTablesWithRollback() {
        int tableNumber = 100000000 + Math.floorMod(UUID.randomUUID().hashCode(), 800000000);
        jdbc.update("INSERT INTO RESTAURANT_TABLES (TABLE_NUMBER, CAPACITY, AREA) VALUES (?, 2, 'IT')", tableNumber);
        long tableId = jdbc.queryForObject("SELECT TABLE_ID FROM RESTAURANT_TABLES WHERE TABLE_NUMBER=?", Long.class, tableNumber);
        String username = jdbc.queryForObject("SELECT u.USERNAME FROM APP_USERS u JOIN EMPLOYEES e ON e.EMPLOYEE_ID=u.EMPLOYEE_ID "
                + "WHERE u.APP_ROLE='WAITER' AND u.IS_ACTIVE=1 AND e.IS_ACTIVE=1 FETCH FIRST 1 ROWS ONLY", String.class);
        var auth = new UsernamePasswordAuthenticationToken(username, "", List.of(new SimpleGrantedAuthority("ROLE_WAITER")));
        SessionForm form = sessions.newForm(null, auth);
        form.setTableIds(List.of(tableId));
        form.setNumberOfPeople(3);
        assertThrows(SessionService.SessionConflictException.class, () -> sessions.open(form, auth));
        assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM SERVICE_SESSIONS s JOIN SESSION_TABLES st "
                + "ON st.SESSION_ID=s.SESSION_ID WHERE st.TABLE_ID=?", Long.class, tableId));
        form.setNumberOfPeople(2);
        long sessionId = sessions.open(form, auth);
        assertEquals("ACTIVE", jdbc.queryForObject("SELECT STATUS FROM SERVICE_SESSIONS WHERE SESSION_ID=?", String.class, sessionId));
        assertThrows(SessionService.SessionConflictException.class, () -> sessions.open(form, auth));
        jdbc.update("UPDATE SERVICE_SESSIONS SET STATUS='CANCELLED', END_TIME=SYSTIMESTAMP WHERE SESSION_ID=?", sessionId);
        jdbc.update("UPDATE RESTAURANT_TABLES SET OPERATIONAL_STATUS='DISABLED' WHERE TABLE_ID=?", tableId);
        assertThrows(SessionService.SessionConflictException.class, () -> sessions.open(form, auth));
    }
}
