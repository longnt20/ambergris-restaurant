package com.ambergris.ambergris;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.ambergris.ambergris.dto.CategoryForm;
import com.ambergris.ambergris.dto.MenuItemForm;
import com.ambergris.ambergris.dto.OrderForm;
import com.ambergris.ambergris.dto.OrderLineForm;
import com.ambergris.ambergris.dto.SessionForm;
import com.ambergris.ambergris.service.CategoryService;
import com.ambergris.ambergris.service.MenuItemService;
import com.ambergris.ambergris.service.OrderService;
import com.ambergris.ambergris.service.SessionService;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.Duration;
import java.time.ZoneId;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;

/** Uses its own Oracle records, verifies committed writes and rollback, then deletes those records. */
@SpringBootTest
@EnabledIfSystemProperty(named = "ambergris.oracle.it", matches = "true")
class OrderOracleIntegrationTests {
    @Autowired JdbcTemplate jdbc;
    @Autowired CategoryService categories;
    @Autowired MenuItemService menuItems;
    @Autowired SessionService sessions;
    @Autowired OrderService orders;

    @Test
    void snapshotsPricesSupportsKgAndRollsBackFailedRounds() {
        String marker = UUID.randomUUID().toString().substring(0, 8);
        int tableNumber = 100000000 + Math.floorMod(UUID.randomUUID().hashCode(), 800000000);
        Long tableId = null;
        Long categoryId = null;
        Long sessionId = null;
        try {
            jdbc.update("INSERT INTO RESTAURANT_TABLES (TABLE_NUMBER, CAPACITY, AREA) VALUES (?, 4, 'IT')", tableNumber);
            tableId = jdbc.queryForObject("SELECT TABLE_ID FROM RESTAURANT_TABLES WHERE TABLE_NUMBER=?", Long.class, tableNumber);
            String username = jdbc.queryForObject("SELECT u.USERNAME FROM APP_USERS u JOIN EMPLOYEES e ON e.EMPLOYEE_ID=u.EMPLOYEE_ID "
                    + "WHERE u.APP_ROLE='WAITER' AND u.IS_ACTIVE=1 AND e.IS_ACTIVE=1 FETCH FIRST 1 ROWS ONLY", String.class);
            var waiter = new UsernamePasswordAuthenticationToken(username, "", List.of(new SimpleGrantedAuthority("ROLE_WAITER")));
            var kitchen = new UsernamePasswordAuthenticationToken("kitchen-it", "", List.of(new SimpleGrantedAuthority("ROLE_KITCHEN")));
            long employeeId = sessions.currentEmployeeId(waiter);
            SessionForm sessionForm = sessions.newForm(null, waiter);
            sessionForm.setTableIds(List.of(tableId));
            sessionId = sessions.open(sessionForm, waiter);

            CategoryForm category = new CategoryForm();
            category.setCategoryName("IT POS " + marker);
            categories.create(category);
            categoryId = jdbc.queryForObject("SELECT CATEGORY_ID FROM MENU_CATEGORIES WHERE CATEGORY_NAME=?", Long.class, category.getCategoryName());
            MenuItemForm kg = item(categoryId, "IT Tôm " + marker, "KG", "2850000.00");
            MenuItemForm plate = item(categoryId, "IT Hàu " + marker, "PLATE", "480000.00");
            menuItems.create(kg);
            menuItems.create(plate);
            long kgId = jdbc.queryForObject("SELECT ITEM_ID FROM MENU_ITEMS WHERE ITEM_NAME=?", Long.class, kg.getItemName());
            long plateId = jdbc.queryForObject("SELECT ITEM_ID FROM MENU_ITEMS WHERE ITEM_NAME=?", Long.class, plate.getItemName());

            long first = orders.submit(sessionId, order(line(kgId, "1.800"), line(plateId, "2")), waiter).id();
            var waitingBoard = orders.kitchenBoard();
            assertTrue(waitingBoard.waiting().stream().anyMatch(ticket -> ticket.orderId() == first
                    && ticket.name().equals(kg.getItemName()) && ticket.tableNames().contains(String.valueOf(tableNumber))
                    && ticket.waitMinutes() >= 0));
            var firstRound = orders.view(sessionId, "", null, waiter).rounds().getFirst();
            assertTrue(firstRound.orderedAtIso().endsWith("+07:00"));
            long ageMinutes = Duration.between(firstRound.orderedAt(),
                    LocalDateTime.now(ZoneId.of("Asia/Ho_Chi_Minh"))).toMinutes();
            assertTrue(ageMinutes > -5 && ageMinutes < 5,
                    "orderTime=" + firstRound.orderedAt() + ", ageMinutes=" + ageMinutes);
            assertEquals("CONFIRMED", jdbc.queryForObject("SELECT STATUS FROM ORDERS WHERE ORDER_ID=?", String.class, first));
            assertEquals(0, jdbc.queryForObject("SELECT UNIT_PRICE FROM ORDER_ITEMS WHERE ORDER_ID=? AND ITEM_ID=?",
                    BigDecimal.class, first, kgId).compareTo(new BigDecimal("2850000.00")));
            menuItems.setActive(kgId, false);
            assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM ORDER_ITEMS WHERE ORDER_ID=? AND ITEM_ID=?", Long.class, first, kgId));
            assertTrue(menuItems.list(kg.getItemName(), categoryId, "INACTIVE", 1).rows().stream().anyMatch(row -> row.id() == kgId));
            menuItems.setActive(kgId, true);
            assertEquals("KG", jdbc.queryForObject("SELECT UNIT_NAME FROM ORDER_ITEMS WHERE ORDER_ID=? AND ITEM_ID=?", String.class, first, kgId));
            assertEquals(kg.getItemName(), jdbc.queryForObject("SELECT ITEM_NAME_SNAPSHOT FROM ORDER_ITEMS WHERE ORDER_ID=? AND ITEM_ID=?",
                    String.class, first, kgId));
            kg.setCurrentPrice(new BigDecimal("3100000.00"));
            menuItems.update(kgId, kg);
            assertEquals(0, jdbc.queryForObject("SELECT UNIT_PRICE FROM ORDER_ITEMS WHERE ORDER_ID=? AND ITEM_ID=?",
                    BigDecimal.class, first, kgId).compareTo(new BigDecimal("2850000.00")));
            assertEquals(0, orders.view(sessionId, "", null, waiter).previousTotal().compareTo(new BigDecimal("6090000.00")));
            long second = orders.submit(sessionId, order(line(kgId, "0.500")), waiter).id();
            assertTrue(second > first);

            long firstItem = jdbc.queryForObject("SELECT ORDER_ITEM_ID FROM ORDER_ITEMS WHERE ORDER_ID=? AND ITEM_ID=?", Long.class, first, kgId);
            long otherItem = jdbc.queryForObject("SELECT ORDER_ITEM_ID FROM ORDER_ITEMS WHERE ORDER_ID=? AND ITEM_ID=?", Long.class, first, plateId);
            Long activeSessionId = sessionId;
            assertThrows(OrderService.OrderConflictException.class,
                    () -> orders.transitionItem(activeSessionId, first, firstItem, "PREPARING", waiter));
            orders.transitionItem(sessionId, first, firstItem, "PREPARING", kitchen);
            assertTrue(orders.kitchenBoard().preparing().stream().anyMatch(ticket -> ticket.itemId() == firstItem));
            orders.transitionItem(sessionId, first, firstItem, "READY", kitchen);
            assertTrue(orders.kitchenBoard().ready().stream().anyMatch(ticket -> ticket.itemId() == firstItem));
            orders.transitionItem(sessionId, first, firstItem, "SERVED", waiter);
            assertTrue(orders.kitchenBoard().ready().stream().noneMatch(ticket -> ticket.itemId() == firstItem));
            orders.transitionItem(sessionId, first, otherItem, "CANCELLED", waiter);
            assertEquals("SERVED", jdbc.queryForObject("SELECT STATUS FROM ORDERS WHERE ORDER_ID=?", String.class, first));
            assertThrows(OrderService.OrderConflictException.class, () -> orders.cancelOrder(activeSessionId, first, waiter));
            orders.cancelOrder(sessionId, second, waiter);
            assertEquals("CANCELLED", jdbc.queryForObject("SELECT STATUS FROM ORDERS WHERE ORDER_ID=?", String.class, second));

            Long before = jdbc.queryForObject("SELECT COUNT(*) FROM ORDERS WHERE SESSION_ID=?", Long.class, sessionId);
            assertThrows(OrderService.OrderConflictException.class,
                    () -> orders.submit(activeSessionId, order(line(kgId, "1"), line(plateId, "1.5")), waiter));
            assertEquals(before, jdbc.queryForObject("SELECT COUNT(*) FROM ORDERS WHERE SESSION_ID=?", Long.class, sessionId));
            assertEquals(3, jdbc.queryForObject("SELECT COUNT(*) FROM ORDER_ITEMS WHERE ORDER_ID IN "
                    + "(SELECT ORDER_ID FROM ORDERS WHERE SESSION_ID=?)", Long.class, sessionId));
            assertThrows(OrderService.OrderConflictException.class,
                    () -> orders.submit(activeSessionId, order(line(kgId, "0.0001")), waiter));
            assertEquals(before, jdbc.queryForObject("SELECT COUNT(*) FROM ORDERS WHERE SESSION_ID=?", Long.class, sessionId));

            plate.setAvailable(false);
            menuItems.update(plateId, plate);
            assertThrows(OrderService.OrderConflictException.class,
                    () -> orders.submit(activeSessionId, order(line(plateId, "1")), waiter));
            assertEquals(before, jdbc.queryForObject("SELECT COUNT(*) FROM ORDERS WHERE SESSION_ID=?", Long.class, sessionId));

            jdbc.update("INSERT INTO BILLS (SESSION_ID, EMPLOYEE_ID, STATUS, PAYMENT_STATUS) "
                    + "VALUES (?, ?, 'ISSUED', 'UNPAID')", sessionId, employeeId);
            assertThrows(OrderService.OrderConflictException.class,
                    () -> orders.submit(activeSessionId, order(line(kgId, "1")), waiter));
            assertEquals(before, jdbc.queryForObject("SELECT COUNT(*) FROM ORDERS WHERE SESSION_ID=?", Long.class, sessionId));
            jdbc.update("UPDATE SERVICE_SESSIONS SET STATUS='CLOSED', END_TIME=SYSTIMESTAMP WHERE SESSION_ID=?", sessionId);
            assertThrows(OrderService.OrderConflictException.class,
                    () -> orders.submit(activeSessionId, order(line(kgId, "1")), waiter));
        } finally {
            if (sessionId != null) {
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

    private static MenuItemForm item(long categoryId, String name, String unit, String price) {
        MenuItemForm form = new MenuItemForm();
        form.setCategoryId(categoryId);
        form.setItemName(name);
        form.setCurrentPrice(new BigDecimal(price));
        form.setSellingUnit(unit);
        form.setAvailable(true);
        return form;
    }

    private static OrderLineForm line(long itemId, String quantity) {
        OrderLineForm line = new OrderLineForm();
        line.setItemId(itemId);
        line.setQuantity(new BigDecimal(quantity));
        return line;
    }

    private static OrderForm order(OrderLineForm... lines) {
        OrderForm form = new OrderForm();
        form.setItems(List.of(lines));
        return form;
    }
}
