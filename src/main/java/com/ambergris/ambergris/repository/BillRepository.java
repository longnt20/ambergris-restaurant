package com.ambergris.ambergris.repository;

import java.math.BigDecimal;
import java.sql.PreparedStatement;
import java.sql.Timestamp;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.stereotype.Repository;

@Repository
public class BillRepository {
    private static final String AWAITING_FILTER = " FROM SERVICE_SESSIONS s "
            + "WHERE s.STATUS='ACTIVE' AND NOT EXISTS (SELECT 1 FROM BILLS b WHERE b.SESSION_ID=s.SESSION_ID) "
            + "AND EXISTS (SELECT 1 FROM ORDERS o JOIN ORDER_ITEMS oi ON oi.ORDER_ID=o.ORDER_ID "
            + "WHERE o.SESSION_ID=s.SESSION_ID AND o.STATUS<>'CANCELLED' AND oi.STATUS='SERVED') "
            + "AND NOT EXISTS (SELECT 1 FROM ORDERS o JOIN ORDER_ITEMS oi ON oi.ORDER_ID=o.ORDER_ID "
            + "WHERE o.SESSION_ID=s.SESSION_ID AND o.STATUS<>'CANCELLED' "
            + "AND oi.STATUS NOT IN ('SERVED','CANCELLED')) ";
    public record SummaryRow(long id, long sessionId, BigDecimal amount, String status,
                             String paymentStatus, Timestamp issuedAt, String tables) {}
    public record LineRow(String name, BigDecimal quantity, String unit, BigDecimal price, String status) {}

    private final JdbcTemplate jdbc;
    public BillRepository(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    public List<SummaryRow> recent() {
        return jdbc.query("SELECT b.BILL_ID, b.SESSION_ID, b.FINAL_AMOUNT, b.STATUS, b.PAYMENT_STATUS, "
                + "b.ISSUED_AT, (SELECT LISTAGG(t.TABLE_NUMBER, ', ') WITHIN GROUP (ORDER BY t.TABLE_NUMBER) "
                + "FROM SESSION_TABLES st JOIN RESTAURANT_TABLES t ON t.TABLE_ID=st.TABLE_ID "
                + "WHERE st.SESSION_ID=b.SESSION_ID) TABLE_NAMES FROM BILLS b "
                + "ORDER BY b.BILL_ID DESC FETCH FIRST 50 ROWS ONLY",
                (rs, n) -> new SummaryRow(rs.getLong("BILL_ID"), rs.getLong("SESSION_ID"),
                        rs.getBigDecimal("FINAL_AMOUNT"), rs.getString("STATUS"),
                        rs.getString("PAYMENT_STATUS"), rs.getTimestamp("ISSUED_AT"), rs.getString("TABLE_NAMES")));
    }

    public List<Map<String, Object>> awaitingBills() {
        return jdbc.queryForList("SELECT s.SESSION_ID, s.NUMBER_OF_PEOPLE, "
                + "(SELECT LISTAGG(t.TABLE_NUMBER, ', ') WITHIN GROUP (ORDER BY t.TABLE_NUMBER) "
                + "FROM SESSION_TABLES st JOIN RESTAURANT_TABLES t ON t.TABLE_ID=st.TABLE_ID "
                + "WHERE st.SESSION_ID=s.SESSION_ID) TABLE_NAMES " + AWAITING_FILTER
                + "ORDER BY s.SESSION_ID DESC FETCH FIRST 30 ROWS ONLY");
    }

    public long awaitingBillCount() {
        Long count = jdbc.queryForObject("SELECT COUNT(*)" + AWAITING_FILTER, Long.class);
        return count == null ? 0 : count;
    }

    public Optional<Map<String, Object>> session(long id, boolean lock) {
        return jdbc.queryForList("SELECT s.SESSION_ID, s.STATUS, s.NUMBER_OF_PEOPLE, "
                + "(SELECT LISTAGG(t.TABLE_NUMBER, ', ') WITHIN GROUP (ORDER BY t.TABLE_NUMBER) "
                + "FROM SESSION_TABLES st JOIN RESTAURANT_TABLES t ON t.TABLE_ID=st.TABLE_ID "
                + "WHERE st.SESSION_ID=s.SESSION_ID) TABLE_NAMES FROM SERVICE_SESSIONS s WHERE s.SESSION_ID=?"
                + (lock ? " FOR UPDATE OF s.STATUS" : ""), id).stream().findFirst();
    }

    public List<Long> billIds(long sessionId) {
        return jdbc.queryForList("SELECT BILL_ID FROM BILLS WHERE SESSION_ID=?", Long.class, sessionId);
    }

    public long countForSession(long sessionId) {
        Long result = jdbc.queryForObject("SELECT COUNT(*) FROM BILLS WHERE SESSION_ID=?", Long.class, sessionId);
        return result == null ? 0 : result;
    }

    public List<LineRow> lines(long sessionId) {
        return jdbc.query("SELECT oi.ITEM_NAME_SNAPSHOT, oi.QUANTITY, oi.UNIT_NAME, oi.UNIT_PRICE, oi.STATUS "
                + "FROM ORDERS o JOIN ORDER_ITEMS oi ON oi.ORDER_ID=o.ORDER_ID "
                + "WHERE o.SESSION_ID=? AND o.STATUS<>'CANCELLED' AND oi.STATUS<>'CANCELLED' "
                + "ORDER BY o.ORDER_ID, oi.ORDER_ITEM_ID",
                (rs, n) -> new LineRow(rs.getString("ITEM_NAME_SNAPSHOT"), rs.getBigDecimal("QUANTITY"),
                        rs.getString("UNIT_NAME"), rs.getBigDecimal("UNIT_PRICE"), rs.getString("STATUS")), sessionId);
    }

    public Long create(long sessionId, long employeeId, BigDecimal subtotal, BigDecimal discount,
                       BigDecimal tax, BigDecimal charge, BigDecimal total, String paymentStatus) {
        GeneratedKeyHolder key = new GeneratedKeyHolder();
        jdbc.update(connection -> {
            PreparedStatement statement = connection.prepareStatement("INSERT INTO BILLS "
                    + "(SESSION_ID, EMPLOYEE_ID, ISSUED_AT, SUBTOTAL_AMOUNT, DISCOUNT_AMOUNT, TAX_AMOUNT, "
                    + "SERVICE_CHARGE_AMOUNT, FINAL_AMOUNT, STATUS, PAYMENT_STATUS) "
                    + "VALUES (?, ?, SYSTIMESTAMP, ?, ?, ?, ?, ?, 'ISSUED', ?)", new String[] {"BILL_ID"});
            statement.setLong(1, sessionId);
            statement.setLong(2, employeeId);
            statement.setBigDecimal(3, subtotal);
            statement.setBigDecimal(4, discount);
            statement.setBigDecimal(5, tax);
            statement.setBigDecimal(6, charge);
            statement.setBigDecimal(7, total);
            statement.setString(8, paymentStatus);
            return statement;
        }, key);
        Number id = key.getKey();
        return id == null ? null : id.longValue();
    }

    public Optional<Map<String, Object>> detail(long billId) {
        return jdbc.queryForList("SELECT b.*, s.STATUS SESSION_STATUS, "
                + "s.NUMBER_OF_PEOPLE, e.FULL_NAME EMPLOYEE_NAME, "
                + "(SELECT LISTAGG(t.TABLE_NUMBER, ', ') WITHIN GROUP (ORDER BY t.TABLE_NUMBER) "
                + "FROM SESSION_TABLES st JOIN RESTAURANT_TABLES t ON t.TABLE_ID=st.TABLE_ID "
                + "WHERE st.SESSION_ID=s.SESSION_ID) TABLE_NAMES FROM BILLS b "
                + "JOIN SERVICE_SESSIONS s ON s.SESSION_ID=b.SESSION_ID "
                + "JOIN EMPLOYEES e ON e.EMPLOYEE_ID=b.EMPLOYEE_ID WHERE b.BILL_ID=?", billId)
                .stream().findFirst();
    }

    public Optional<Long> sessionId(long billId) {
        return jdbc.queryForList("SELECT SESSION_ID FROM BILLS WHERE BILL_ID=?", Long.class, billId)
                .stream().findFirst();
    }

    public Optional<Map<String, Object>> lockForPayment(long billId, long sessionId) {
        return jdbc.queryForList("SELECT FINAL_AMOUNT, STATUS, PAYMENT_STATUS FROM BILLS "
                + "WHERE BILL_ID=? AND SESSION_ID=? FOR UPDATE", billId, sessionId).stream().findFirst();
    }

    public void setPaymentStatus(long billId, String status) {
        jdbc.update("UPDATE BILLS SET PAYMENT_STATUS=? WHERE BILL_ID=?", status, billId);
    }
}
