package com.ambergris.ambergris.repository;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.util.List;
import java.util.Map;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class RoleDashboardRepository {
    private final JdbcTemplate jdbc;

    public RoleDashboardRepository(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    public long activeSessions(long employeeId) {
        return count("SELECT COUNT(*) FROM SERVICE_SESSIONS WHERE EMPLOYEE_ID=? AND STATUS='ACTIVE'", employeeId);
    }

    public List<Map<String, Object>> waiterSessions(long employeeId) {
        return jdbc.queryForList("SELECT s.SESSION_ID, s.NUMBER_OF_PEOPLE, "
                + "TO_CHAR(s.START_TIME,'HH24:MI') START_TIME, "
                + "(SELECT LISTAGG(t.TABLE_NUMBER, ', ') WITHIN GROUP (ORDER BY t.TABLE_NUMBER) "
                + "FROM SESSION_TABLES st JOIN RESTAURANT_TABLES t ON t.TABLE_ID=st.TABLE_ID "
                + "WHERE st.SESSION_ID=s.SESSION_ID) TABLE_NAMES "
                + "FROM SERVICE_SESSIONS s WHERE s.EMPLOYEE_ID=? AND s.STATUS='ACTIVE' "
                + "ORDER BY s.START_TIME DESC FETCH FIRST 8 ROWS ONLY", employeeId);
    }

    public long readyDishes(long employeeId) {
        return count("SELECT COUNT(*) FROM ORDER_ITEMS oi JOIN ORDERS o ON o.ORDER_ID=oi.ORDER_ID "
                + "JOIN SERVICE_SESSIONS s ON s.SESSION_ID=o.SESSION_ID "
                + "WHERE s.EMPLOYEE_ID=? AND s.STATUS='ACTIVE' AND o.STATUS<>'CANCELLED' "
                + "AND oi.STATUS='READY'", employeeId);
    }

    public List<Map<String, Object>> readyDishRows(long employeeId) {
        return jdbc.queryForList("SELECT s.SESSION_ID, oi.ITEM_NAME_SNAPSHOT ITEM_NAME, oi.QUANTITY, "
                + "oi.UNIT_NAME, TO_CHAR(CAST(FROM_TZ(o.ORDER_TIME, TO_CHAR(SYSTIMESTAMP, 'TZH:TZM')) "
                + "AT TIME ZONE 'Asia/Ho_Chi_Minh' AS TIMESTAMP),'HH24:MI') ORDER_TIME, "
                + "(SELECT LISTAGG(t.TABLE_NUMBER, ', ') WITHIN GROUP (ORDER BY t.TABLE_NUMBER) "
                + "FROM SESSION_TABLES st JOIN RESTAURANT_TABLES t ON t.TABLE_ID=st.TABLE_ID "
                + "WHERE st.SESSION_ID=s.SESSION_ID) TABLE_NAMES "
                + "FROM ORDER_ITEMS oi JOIN ORDERS o ON o.ORDER_ID=oi.ORDER_ID "
                + "JOIN SERVICE_SESSIONS s ON s.SESSION_ID=o.SESSION_ID "
                + "WHERE s.EMPLOYEE_ID=? AND s.STATUS='ACTIVE' AND o.STATUS<>'CANCELLED' "
                + "AND oi.STATUS='READY' ORDER BY o.ORDER_TIME, oi.ORDER_ITEM_ID "
                + "FETCH FIRST 8 ROWS ONLY", employeeId);
    }

    public long upcomingReservations(Timestamp now, Timestamp end) {
        return count("SELECT COUNT(*) FROM RESERVATIONS WHERE ARRIVAL_TIME>=? AND ARRIVAL_TIME<? "
                + "AND STATUS IN ('PENDING','CONFIRMED')", now, end);
    }

    public List<Map<String, Object>> upcomingReservationRows(Timestamp now, Timestamp end) {
        return jdbc.queryForList("SELECT r.RESERVATION_ID, c.FULL_NAME CUSTOMER_NAME, "
                + "TO_CHAR(r.ARRIVAL_TIME,'HH24:MI') ARRIVAL_TIME, r.NUMBER_OF_PEOPLE, r.STATUS "
                + "FROM RESERVATIONS r JOIN CUSTOMERS c ON c.CUSTOMER_ID=r.CUSTOMER_ID "
                + "WHERE r.ARRIVAL_TIME>=? AND r.ARRIVAL_TIME<? AND r.STATUS IN ('PENDING','CONFIRMED') "
                + "ORDER BY r.ARRIVAL_TIME FETCH FIRST 8 ROWS ONLY", now, end);
    }

    public Map<String, Object> cashierPayments(Timestamp start, Timestamp end) {
        return jdbc.queryForMap("SELECT NVL(SUM(AMOUNT),0) RECEIVED, COUNT(*) PAYMENT_COUNT "
                + "FROM PAYMENTS WHERE PAYMENT_STATUS='SUCCESS' AND PAID_AT>=? AND PAID_AT<?", start, end);
    }

    public List<Map<String, Object>> cashierMethods(Timestamp start, Timestamp end) {
        return jdbc.queryForList("SELECT PAYMENT_METHOD, SUM(AMOUNT) AMOUNT, COUNT(*) PAYMENT_COUNT "
                + "FROM PAYMENTS WHERE PAYMENT_STATUS='SUCCESS' AND PAID_AT>=? AND PAID_AT<? "
                + "GROUP BY PAYMENT_METHOD ORDER BY AMOUNT DESC", start, end);
    }

    public List<Map<String, Object>> recentPayments(Timestamp start, Timestamp end) {
        return jdbc.queryForList("SELECT p.PAYMENT_ID, p.BILL_ID, p.AMOUNT, p.PAYMENT_METHOD, "
                + "TO_CHAR(p.PAID_AT,'HH24:MI') PAID_TIME FROM PAYMENTS p "
                + "WHERE p.PAYMENT_STATUS='SUCCESS' AND p.PAID_AT>=? AND p.PAID_AT<? "
                + "ORDER BY p.PAID_AT DESC, p.PAYMENT_ID DESC FETCH FIRST 8 ROWS ONLY", start, end);
    }

    public Map<String, Object> openBillSummary() {
        return jdbc.queryForMap("SELECT COUNT(*) BILL_COUNT, NVL(SUM(GREATEST(b.FINAL_AMOUNT "
                + "- NVL((SELECT SUM(p.AMOUNT) FROM PAYMENTS p WHERE p.BILL_ID=b.BILL_ID "
                + "AND p.PAYMENT_STATUS='SUCCESS'),0),0)),0) AMOUNT_DUE "
                + "FROM BILLS b JOIN SERVICE_SESSIONS s ON s.SESSION_ID=b.SESSION_ID "
                + "WHERE b.STATUS='ISSUED' AND s.STATUS='ACTIVE' "
                + "AND b.PAYMENT_STATUS IN ('UNPAID','PARTIALLY_PAID')");
    }

    public List<Map<String, Object>> openBills() {
        return jdbc.queryForList("SELECT b.BILL_ID, b.SESSION_ID, b.PAYMENT_STATUS, "
                + "GREATEST(b.FINAL_AMOUNT-NVL((SELECT SUM(p.AMOUNT) FROM PAYMENTS p "
                + "WHERE p.BILL_ID=b.BILL_ID AND p.PAYMENT_STATUS='SUCCESS'),0),0) AMOUNT_DUE, "
                + "(SELECT LISTAGG(t.TABLE_NUMBER, ', ') WITHIN GROUP (ORDER BY t.TABLE_NUMBER) "
                + "FROM SESSION_TABLES st JOIN RESTAURANT_TABLES t ON t.TABLE_ID=st.TABLE_ID "
                + "WHERE st.SESSION_ID=b.SESSION_ID) TABLE_NAMES "
                + "FROM BILLS b JOIN SERVICE_SESSIONS s ON s.SESSION_ID=b.SESSION_ID "
                + "WHERE b.STATUS='ISSUED' AND s.STATUS='ACTIVE' "
                + "AND b.PAYMENT_STATUS IN ('UNPAID','PARTIALLY_PAID') "
                + "ORDER BY b.ISSUED_AT, b.BILL_ID FETCH FIRST 8 ROWS ONLY");
    }

    private long count(String sql, Object... args) {
        Number value = jdbc.queryForObject(sql, Long.class, args);
        return value == null ? 0 : value.longValue();
    }
}
