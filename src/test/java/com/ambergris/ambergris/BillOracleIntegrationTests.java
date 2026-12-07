package com.ambergris.ambergris;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.ambergris.ambergris.dto.BillForm;
import com.ambergris.ambergris.dto.CategoryForm;
import com.ambergris.ambergris.dto.CustomerForm;
import com.ambergris.ambergris.dto.MenuItemForm;
import com.ambergris.ambergris.dto.OrderForm;
import com.ambergris.ambergris.dto.OrderLineForm;
import com.ambergris.ambergris.dto.PaymentForm;
import com.ambergris.ambergris.dto.ReservationForm;
import com.ambergris.ambergris.dto.SessionForm;
import com.ambergris.ambergris.service.BillService;
import com.ambergris.ambergris.service.CategoryService;
import com.ambergris.ambergris.service.CustomerService;
import com.ambergris.ambergris.service.MenuItemService;
import com.ambergris.ambergris.service.OrderService;
import com.ambergris.ambergris.service.ReservationService;
import com.ambergris.ambergris.service.SessionService;
import com.ambergris.ambergris.service.TableService;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;

@SpringBootTest
@EnabledIfSystemProperty(named = "ambergris.oracle.it", matches = "true")
class BillOracleIntegrationTests {
    @Autowired JdbcTemplate jdbc;
    @Autowired SessionService sessions;
    @Autowired OrderService orders;
    @Autowired BillService bills;
    @Autowired CategoryService categories;
    @Autowired MenuItemService menuItems;
    @Autowired CustomerService customers;
    @Autowired ReservationService reservations;
    @Autowired TableService tables;

    @Test
    void issuesOnceExcludesCancelledItemsAndCollectsConcurrentFinalPaymentOnce() throws Exception {
        String marker = UUID.randomUUID().toString().substring(0, 8);
        int tableNumber = 100000000 + Math.floorMod(UUID.randomUUID().hashCode(), 800000000);
        Long tableId = null, categoryId = null, sessionId = null;
        try {
            jdbc.update("INSERT INTO RESTAURANT_TABLES (TABLE_NUMBER, CAPACITY, AREA) VALUES (?, 4, 'IT')", tableNumber);
            tableId = jdbc.queryForObject("SELECT TABLE_ID FROM RESTAURANT_TABLES WHERE TABLE_NUMBER=?", Long.class, tableNumber);
            String waiterName = username("WAITER");
            String cashierName = username("CASHIER");
            var waiter = auth(waiterName, "WAITER");
            var cashier = auth(cashierName, "CASHIER");
            var manager = auth("manager-it", "MANAGER");
            SessionForm sessionForm = sessions.newForm(null, waiter);
            sessionForm.setTableIds(List.of(tableId));
            sessionId = sessions.open(sessionForm, waiter);

            CategoryForm category = new CategoryForm();
            category.setCategoryName("IT BILL " + marker);
            categories.create(category);
            categoryId = jdbc.queryForObject("SELECT CATEGORY_ID FROM MENU_CATEGORIES WHERE CATEGORY_NAME=?", Long.class, category.getCategoryName());
            long kgId = createItem(categoryId, "IT Tôm " + marker, "KG", "2850000.00");
            long plateId = createItem(categoryId, "IT Hàu " + marker, "PLATE", "480000.00");
            OrderForm order = new OrderForm();
            order.setItems(List.of(line(kgId, "1.800"), line(plateId, "2")));
            long orderId = orders.submit(sessionId, order, waiter).id();
            long servedItem = jdbc.queryForObject("SELECT ORDER_ITEM_ID FROM ORDER_ITEMS WHERE ORDER_ID=? AND ITEM_ID=?", Long.class, orderId, kgId);
            long cancelledItem = jdbc.queryForObject("SELECT ORDER_ITEM_ID FROM ORDER_ITEMS WHERE ORDER_ID=? AND ITEM_ID=?", Long.class, orderId, plateId);

            BillForm form = new BillForm();
            form.setDiscountAmount(new BigDecimal("130000.00"));
            form.setTaxAmount(new BigDecimal("80000.00"));
            form.setServiceChargeAmount(new BigDecimal("50000.00"));
            Long activeSessionId = sessionId;
            assertThrows(BillService.BillConflictException.class, () -> bills.issue(activeSessionId, form, cashier));
            orders.transitionItem(sessionId, orderId, cancelledItem, "CANCELLED", waiter);
            orders.transitionItem(sessionId, orderId, servedItem, "PREPARING", manager);
            orders.transitionItem(sessionId, orderId, servedItem, "READY", manager);
            orders.transitionItem(sessionId, orderId, servedItem, "SERVED", waiter);
            assertTrue(bills.awaitingBills().stream().anyMatch(row ->
                    ((Number) row.get("SESSION_ID")).longValue() == activeSessionId));
            long billId = bills.issue(sessionId, form, cashier);
            assertEquals(0, jdbc.queryForObject("SELECT SUBTOTAL_AMOUNT FROM BILLS WHERE BILL_ID=?", BigDecimal.class, billId)
                    .compareTo(new BigDecimal("5130000.00")));
            assertEquals(0, jdbc.queryForObject("SELECT FINAL_AMOUNT FROM BILLS WHERE BILL_ID=?", BigDecimal.class, billId)
                    .compareTo(new BigDecimal("5130000.00")));
            assertThrows(BillService.BillConflictException.class, () -> bills.issue(activeSessionId, form, cashier));

            PaymentForm invalid = payment("6000000.00", "CASH", null);
            assertThrows(BillService.BillConflictException.class, () -> bills.pay(billId, invalid, cashier));
            assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM PAYMENTS WHERE BILL_ID=?", Long.class, billId));
            PaymentForm missingReference = payment("1000.00", "BANK_TRANSFER", null);
            assertThrows(BillService.BillConflictException.class, () -> bills.pay(billId, missingReference, cashier));

            bills.pay(billId, payment("2000000.00", "BANK_TRANSFER", "IT-" + marker), cashier);
            assertEquals("PARTIALLY_PAID", jdbc.queryForObject("SELECT PAYMENT_STATUS FROM BILLS WHERE BILL_ID=?", String.class, billId));
            assertEquals("ACTIVE", jdbc.queryForObject("SELECT STATUS FROM SERVICE_SESSIONS WHERE SESSION_ID=?", String.class, sessionId));
            assertThrows(BillService.BillConflictException.class,
                    () -> bills.pay(billId, payment("1000.00", "BANK_TRANSFER", "IT-" + marker), cashier));

            CountDownLatch ready = new CountDownLatch(2);
            CountDownLatch start = new CountDownLatch(1);
            try (var workers = Executors.newFixedThreadPool(2)) {
                var one = workers.submit(() -> attemptPayment(billId, payment("3130000.00", "CASH", null), cashier, ready, start));
                var two = workers.submit(() -> attemptPayment(billId, payment("3130000.00", "BANK_TRANSFER", "IT-FINAL-" + marker), cashier, ready, start));
                assertTrue(ready.await(10, TimeUnit.SECONDS));
                start.countDown();
                assertEquals(1, (one.get(30, TimeUnit.SECONDS) ? 1 : 0) + (two.get(30, TimeUnit.SECONDS) ? 1 : 0));
            }
            assertEquals(0, bills.detail(billId).remaining().compareTo(BigDecimal.ZERO));
            assertEquals("PAID", jdbc.queryForObject("SELECT PAYMENT_STATUS FROM BILLS WHERE BILL_ID=?", String.class, billId));
            assertEquals("ACTIVE", jdbc.queryForObject("SELECT STATUS FROM SERVICE_SESSIONS WHERE SESSION_ID=?", String.class, sessionId));
            assertEquals(2, jdbc.queryForObject("SELECT COUNT(*) FROM PAYMENTS WHERE BILL_ID=?", Long.class, billId));
            assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM SESSION_TABLES st JOIN SERVICE_SESSIONS s "
                    + "ON s.SESSION_ID=st.SESSION_ID WHERE st.TABLE_ID=? AND s.STATUS='ACTIVE'", Long.class, tableId));
            sessions.close(sessionId);
            assertEquals("CLEANING", jdbc.queryForObject("SELECT TURNOVER_STATUS FROM RESTAURANT_TABLES WHERE TABLE_ID=?", String.class, tableId));
            assertThrows(SessionService.SessionConflictException.class, () -> sessions.open(sessionForm, waiter));
            tables.markReady(tableId);
            assertEquals("READY", jdbc.queryForObject("SELECT TURNOVER_STATUS FROM RESTAURANT_TABLES WHERE TABLE_ID=?", String.class, tableId));
            assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM SESSION_TABLES st JOIN SERVICE_SESSIONS s "
                    + "ON s.SESSION_ID=st.SESSION_ID WHERE st.TABLE_ID=? AND s.STATUS='ACTIVE'", Long.class, tableId));
        } finally {
            if (sessionId != null) {
                jdbc.update("DELETE FROM PAYMENTS WHERE BILL_ID IN (SELECT BILL_ID FROM BILLS WHERE SESSION_ID=?)", sessionId);
                jdbc.update("DELETE FROM BILLS WHERE SESSION_ID=?", sessionId);
                jdbc.update("DELETE FROM ORDER_ITEMS WHERE ORDER_ID IN (SELECT ORDER_ID FROM ORDERS WHERE SESSION_ID=?)", sessionId);
                jdbc.update("DELETE FROM ORDERS WHERE SESSION_ID=?", sessionId);
                jdbc.update("DELETE FROM SESSION_TABLES WHERE SESSION_ID=?", sessionId);
                jdbc.update("DELETE FROM SERVICE_SESSIONS WHERE SESSION_ID=?", sessionId);
            }
            if (categoryId != null) {
                jdbc.update("DELETE FROM MENU_ITEMS WHERE CATEGORY_ID=?", categoryId);
                jdbc.update("DELETE FROM MENU_CATEGORIES WHERE CATEGORY_ID=?", categoryId);
            }
            if (tableId != null) jdbc.update("DELETE FROM RESTAURANT_TABLES WHERE TABLE_ID=?", tableId);
        }
    }

    @Test
    void paymentRemainsRecordedWhenReservationCompletionNeedsAttention() {
        String marker = UUID.randomUUID().toString().substring(0, 8);
        int tableNumber = 100000000 + Math.floorMod(UUID.randomUUID().hashCode(), 800000000);
        Long tableId = null, customerId = null, reservationId = null, sessionId = null;
        try {
            jdbc.update("INSERT INTO RESTAURANT_TABLES (TABLE_NUMBER, CAPACITY, AREA) VALUES (?, 4, 'IT')", tableNumber);
            tableId = jdbc.queryForObject("SELECT TABLE_ID FROM RESTAURANT_TABLES WHERE TABLE_NUMBER=?", Long.class, tableNumber);
            CustomerForm customer = new CustomerForm();
            customer.setFullName("IT Bill rollback " + marker);
            customer.setEmail("bill-" + marker + "@example.test");
            customers.create(customer);
            customerId = jdbc.queryForObject("SELECT CUSTOMER_ID FROM CUSTOMERS WHERE EMAIL=?", Long.class, customer.getEmail());
            ReservationForm reservation = new ReservationForm();
            reservation.setCustomerId(customerId);
            reservation.setArrivalTime(LocalDateTime.now().plusMinutes(10));
            reservation.setExpectedEndTime(LocalDateTime.now().plusHours(2));
            reservation.setNumberOfPeople(2);
            reservation.setTableIds(List.of(tableId));
            reservationId = reservations.create(reservation);
            reservations.changeStatus(reservationId, "CONFIRMED");
            var waiter = auth(username("WAITER"), "WAITER");
            var cashier = auth(username("CASHIER"), "CASHIER");
            SessionForm sessionForm = sessions.newForm(reservationId, waiter);
            sessionId = sessions.open(sessionForm, waiter);
            long employeeId = sessions.currentEmployeeId(cashier);
            jdbc.update("INSERT INTO BILLS (SESSION_ID, EMPLOYEE_ID, ISSUED_AT, SUBTOTAL_AMOUNT, "
                    + "FINAL_AMOUNT, STATUS, PAYMENT_STATUS) VALUES (?, ?, SYSTIMESTAMP, 1000, 1000, 'ISSUED', 'UNPAID')",
                    sessionId, employeeId);
            long billId = jdbc.queryForObject("SELECT BILL_ID FROM BILLS WHERE SESSION_ID=?", Long.class, sessionId);
            jdbc.update("UPDATE RESERVATIONS SET STATUS='CANCELLED' WHERE RESERVATION_ID=?", reservationId);

            bills.pay(billId, payment("1000.00", "CASH", null), cashier);
            assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM PAYMENTS WHERE BILL_ID=?", Long.class, billId));
            assertEquals("PAID", jdbc.queryForObject("SELECT PAYMENT_STATUS FROM BILLS WHERE BILL_ID=?", String.class, billId));
            assertEquals("ACTIVE", jdbc.queryForObject("SELECT STATUS FROM SERVICE_SESSIONS WHERE SESSION_ID=?", String.class, sessionId));
            Long activeSessionId = sessionId;
            assertThrows(SessionService.SessionConflictException.class, () -> sessions.close(activeSessionId));
        } finally {
            if (sessionId != null) {
                jdbc.update("DELETE FROM PAYMENTS WHERE BILL_ID IN (SELECT BILL_ID FROM BILLS WHERE SESSION_ID=?)", sessionId);
                jdbc.update("DELETE FROM BILLS WHERE SESSION_ID=?", sessionId);
                jdbc.update("DELETE FROM SESSION_TABLES WHERE SESSION_ID=?", sessionId);
                jdbc.update("DELETE FROM SERVICE_SESSIONS WHERE SESSION_ID=?", sessionId);
            }
            if (reservationId != null) {
                jdbc.update("DELETE FROM RESERVATION_TABLES WHERE RESERVATION_ID=?", reservationId);
                jdbc.update("DELETE FROM RESERVATIONS WHERE RESERVATION_ID=?", reservationId);
            }
            if (customerId != null) jdbc.update("DELETE FROM CUSTOMERS WHERE CUSTOMER_ID=?", customerId);
            if (tableId != null) jdbc.update("DELETE FROM RESTAURANT_TABLES WHERE TABLE_ID=?", tableId);
        }
    }

    private boolean attemptPayment(long id, PaymentForm form, UsernamePasswordAuthenticationToken cashier,
                                   CountDownLatch ready, CountDownLatch start) throws Exception {
        ready.countDown();
        if (!start.await(10, TimeUnit.SECONDS)) throw new IllegalStateException("Timed out");
        try { bills.pay(id, form, cashier); return true; }
        catch (BillService.BillConflictException ex) { return false; }
    }
    private String username(String role) {
        return jdbc.queryForObject("SELECT u.USERNAME FROM APP_USERS u JOIN EMPLOYEES e ON e.EMPLOYEE_ID=u.EMPLOYEE_ID "
                + "WHERE u.APP_ROLE=? AND u.IS_ACTIVE=1 AND e.IS_ACTIVE=1 FETCH FIRST 1 ROWS ONLY", String.class, role);
    }
    private long createItem(long categoryId, String name, String unit, String price) {
        MenuItemForm form = new MenuItemForm();
        form.setCategoryId(categoryId);
        form.setItemName(name);
        form.setCurrentPrice(new BigDecimal(price));
        form.setSellingUnit(unit);
        form.setAvailable(true);
        menuItems.create(form);
        return jdbc.queryForObject("SELECT ITEM_ID FROM MENU_ITEMS WHERE ITEM_NAME=?", Long.class, name);
    }
    private static OrderLineForm line(long id, String quantity) {
        OrderLineForm line = new OrderLineForm();
        line.setItemId(id);
        line.setQuantity(new BigDecimal(quantity));
        return line;
    }
    private static PaymentForm payment(String amount, String method, String reference) {
        PaymentForm form = new PaymentForm();
        form.setAmount(new BigDecimal(amount));
        form.setPaymentMethod(method);
        form.setTransactionReference(reference);
        return form;
    }
    private static UsernamePasswordAuthenticationToken auth(String name, String role) {
        return new UsernamePasswordAuthenticationToken(name, "", List.of(new SimpleGrantedAuthority("ROLE_" + role)));
    }
}
