package com.ambergris.ambergris.repository;

import java.math.BigDecimal;
import java.sql.PreparedStatement;
import java.sql.Timestamp;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.stereotype.Repository;

@Repository
public class OrderRepository {
    public record CategoryRow(long id, String name) {}
    public record MenuRow(long id, long categoryId, String name, String description, BigDecimal price, String unit) {}
    public record LineRow(long id, String name, BigDecimal quantity, BigDecimal unitPrice,
                          String unit, String note, String status) {}
    public record KitchenRow(long sessionId, long orderId, long itemId, String tableNames,
                             String name, BigDecimal quantity, String unit, String note,
                             String orderNote, String status, Timestamp orderedAt) {}

    private final JdbcTemplate jdbc;
    public OrderRepository(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    public Optional<Map<String, Object>> session(long id, boolean lock) {
        return jdbc.queryForList("SELECT s.SESSION_ID, s.STATUS, s.EMPLOYEE_ID, "
                + "s.NUMBER_OF_PEOPLE, e.FULL_NAME EMPLOYEE_NAME, "
                + "(SELECT LISTAGG(t.TABLE_NUMBER, ', ') WITHIN GROUP (ORDER BY t.TABLE_NUMBER) FROM SESSION_TABLES st "
                + "JOIN RESTAURANT_TABLES t ON t.TABLE_ID=st.TABLE_ID WHERE st.SESSION_ID=s.SESSION_ID) TABLE_NAMES, "
                + "b.STATUS BILL_STATUS, b.PAYMENT_STATUS FROM SERVICE_SESSIONS s "
                + "JOIN EMPLOYEES e ON e.EMPLOYEE_ID=s.EMPLOYEE_ID "
                + "LEFT JOIN BILLS b ON b.SESSION_ID=s.SESSION_ID WHERE s.SESSION_ID=?"
                + (lock ? " FOR UPDATE OF s.STATUS" : ""), id).stream().findFirst();
    }

    public List<CategoryRow> categories() {
        return jdbc.query("SELECT CATEGORY_ID, CATEGORY_NAME FROM MENU_CATEGORIES WHERE IS_ACTIVE=1 ORDER BY CATEGORY_NAME",
                (rs, n) -> new CategoryRow(rs.getLong(1), rs.getString(2)));
    }

    public List<MenuRow> menu(String search, Long categoryId) {
        StringBuilder sql = new StringBuilder("SELECT m.ITEM_ID, m.CATEGORY_ID, m.ITEM_NAME, m.DESCRIPTION, "
                + "m.CURRENT_PRICE, m.SELLING_UNIT FROM MENU_ITEMS m JOIN MENU_CATEGORIES c "
                + "ON c.CATEGORY_ID=m.CATEGORY_ID WHERE m.IS_ACTIVE=1 AND m.IS_AVAILABLE=1 AND c.IS_ACTIVE=1");
        List<Object> args = new ArrayList<>();
        if (categoryId != null) { sql.append(" AND m.CATEGORY_ID=?"); args.add(categoryId); }
        if (!search.isBlank()) {
            sql.append(" AND UPPER(m.ITEM_NAME) LIKE ?");
            args.add("%" + search.toUpperCase(Locale.ROOT) + "%");
        }
        sql.append(" ORDER BY m.ITEM_NAME");
        return jdbc.query(sql.toString(), (rs, n) -> new MenuRow(rs.getLong("ITEM_ID"),
                rs.getLong("CATEGORY_ID"), rs.getString("ITEM_NAME"), rs.getString("DESCRIPTION"),
                rs.getBigDecimal("CURRENT_PRICE"), rs.getString("SELLING_UNIT")), args.toArray());
    }

    public List<Map<String, Object>> orders(long sessionId) {
        return jdbc.queryForList("SELECT ORDER_ID, " + restaurantOrderTime("ORDER_TIME")
                + " ORDER_TIME, STATUS, NOTE FROM ORDERS "
                + "WHERE SESSION_ID=? ORDER BY ORDER_ID DESC", sessionId);
    }

    public List<LineRow> lines(long orderId) {
        return jdbc.query("SELECT ORDER_ITEM_ID, ITEM_NAME_SNAPSHOT, QUANTITY, UNIT_PRICE, "
                + "UNIT_NAME, NOTE, STATUS FROM ORDER_ITEMS WHERE ORDER_ID=? ORDER BY ORDER_ITEM_ID",
                (rs, n) -> new LineRow(rs.getLong("ORDER_ITEM_ID"), rs.getString("ITEM_NAME_SNAPSHOT"),
                        rs.getBigDecimal("QUANTITY"), rs.getBigDecimal("UNIT_PRICE"),
                        rs.getString("UNIT_NAME"), rs.getString("NOTE"), rs.getString("STATUS")), orderId);
    }

    public List<KitchenRow> kitchenItems() {
        return jdbc.query("SELECT s.SESSION_ID, o.ORDER_ID, oi.ORDER_ITEM_ID, "
                + "(SELECT LISTAGG(t.TABLE_NUMBER, ', ') WITHIN GROUP (ORDER BY t.TABLE_NUMBER) "
                + "FROM SESSION_TABLES st JOIN RESTAURANT_TABLES t ON t.TABLE_ID=st.TABLE_ID "
                + "WHERE st.SESSION_ID=s.SESSION_ID) TABLE_NAMES, "
                + "oi.ITEM_NAME_SNAPSHOT, oi.QUANTITY, oi.UNIT_NAME, oi.NOTE ITEM_NOTE, "
                + "o.NOTE ORDER_NOTE, oi.STATUS, " + restaurantOrderTime("o.ORDER_TIME") + " ORDER_TIME "
                + "FROM ORDER_ITEMS oi JOIN ORDERS o ON o.ORDER_ID=oi.ORDER_ID "
                + "JOIN SERVICE_SESSIONS s ON s.SESSION_ID=o.SESSION_ID "
                + "LEFT JOIN BILLS b ON b.SESSION_ID=s.SESSION_ID "
                + "WHERE s.STATUS='ACTIVE' AND o.STATUS<>'CANCELLED' "
                + "AND oi.STATUS IN ('WAITING', 'PREPARING', 'READY') "
                + "AND (b.BILL_ID IS NULL OR (b.STATUS='DRAFT' AND b.PAYMENT_STATUS='UNPAID')) "
                + "ORDER BY o.ORDER_TIME, oi.ORDER_ITEM_ID",
                (rs, n) -> new KitchenRow(rs.getLong("SESSION_ID"), rs.getLong("ORDER_ID"),
                        rs.getLong("ORDER_ITEM_ID"), rs.getString("TABLE_NAMES"),
                        rs.getString("ITEM_NAME_SNAPSHOT"), rs.getBigDecimal("QUANTITY"),
                        rs.getString("UNIT_NAME"), rs.getString("ITEM_NOTE"),
                        rs.getString("ORDER_NOTE"), rs.getString("STATUS"), rs.getTimestamp("ORDER_TIME")));
    }

    // ORDER_TIME is a TIMESTAMP without zone populated by Oracle SYSTIMESTAMP.
    // Interpret it in the database server's offset before showing restaurant-local time.
    private static String restaurantOrderTime(String column) {
        return "CAST(FROM_TZ(" + column + ", TO_CHAR(SYSTIMESTAMP, 'TZH:TZM')) "
                + "AT TIME ZONE 'Asia/Ho_Chi_Minh' AS TIMESTAMP)";
    }

    public Long create(long sessionId, long employeeId, String note) {
        GeneratedKeyHolder key = new GeneratedKeyHolder();
        jdbc.update(connection -> {
            PreparedStatement statement = connection.prepareStatement("INSERT INTO ORDERS "
                    + "(SESSION_ID, EMPLOYEE_ID, STATUS, NOTE) VALUES (?, ?, 'CONFIRMED', ?)",
                    new String[] {"ORDER_ID"});
            statement.setLong(1, sessionId);
            statement.setLong(2, employeeId);
            statement.setString(3, note);
            return statement;
        }, key);
        Number id = key.getKey();
        return id == null ? null : id.longValue();
    }

    public Optional<Map<String, Object>> lockMenuItem(long itemId) {
        return jdbc.queryForList("SELECT m.ITEM_NAME, m.CURRENT_PRICE, m.SELLING_UNIT, "
                + "m.IS_ACTIVE, m.IS_AVAILABLE, c.IS_ACTIVE CATEGORY_ACTIVE FROM MENU_ITEMS m "
                + "JOIN MENU_CATEGORIES c ON c.CATEGORY_ID=m.CATEGORY_ID WHERE m.ITEM_ID=? FOR UPDATE", itemId)
                .stream().findFirst();
    }

    public void addItem(long orderId, long itemId, String name, BigDecimal quantity,
                        BigDecimal price, String unit, String note) {
        jdbc.update("INSERT INTO ORDER_ITEMS (ORDER_ID, ITEM_ID, ITEM_NAME_SNAPSHOT, QUANTITY, "
                + "UNIT_PRICE, UNIT_NAME, NOTE, STATUS) VALUES (?, ?, ?, ?, ?, ?, ?, 'WAITING')",
                orderId, itemId, name, quantity, price, unit, note);
    }

    public Optional<String> lockOrderStatus(long sessionId, long orderId) {
        return jdbc.queryForList("SELECT STATUS FROM ORDERS WHERE ORDER_ID=? "
                + "AND SESSION_ID=? FOR UPDATE", String.class, orderId, sessionId).stream().findFirst();
    }

    public Optional<String> lockItemStatus(long orderId, long itemId) {
        return jdbc.queryForList("SELECT STATUS FROM ORDER_ITEMS WHERE ORDER_ITEM_ID=? "
                + "AND ORDER_ID=? FOR UPDATE", String.class, itemId, orderId).stream().findFirst();
    }

    public List<String> itemStatuses(long orderId, boolean lock) {
        return jdbc.queryForList("SELECT STATUS FROM ORDER_ITEMS WHERE ORDER_ID=?" + (lock ? " FOR UPDATE" : ""),
                String.class, orderId);
    }

    public void setItemStatus(long itemId, String target) {
        jdbc.update("UPDATE ORDER_ITEMS SET STATUS=? WHERE ORDER_ITEM_ID=?", target, itemId);
    }

    public void cancelItems(long orderId) {
        jdbc.update("UPDATE ORDER_ITEMS SET STATUS='CANCELLED' WHERE ORDER_ID=?", orderId);
    }

    public void cancelOrder(long orderId) {
        jdbc.update("UPDATE ORDERS SET STATUS='CANCELLED' WHERE ORDER_ID=?", orderId);
    }

    public void setOrderStatus(long orderId, String status) {
        jdbc.update("UPDATE ORDERS SET STATUS=? WHERE ORDER_ID=?", status, orderId);
    }
}
