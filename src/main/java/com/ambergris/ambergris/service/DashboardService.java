package com.ambergris.ambergris.service;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

@Service
public class DashboardService {
    public record Dashboard(BigDecimal todayRevenue, BigDecimal monthRevenue, long todayBills,
            long occupiedTables, long freeTables, long todayReservations, long availableItems,
            long activeSessions, List<Map<String, Object>> daily, List<Map<String, Object>> monthly,
            List<Map<String, Object>> bestSellers, List<Map<String, Object>> methods,
            List<Map<String, Object>> areas, List<Map<String, Object>> sessions,
            List<Map<String, Object>> upcoming, String error) {}

    private final JdbcTemplate jdbc;

    public DashboardService(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    public Dashboard load(LocalDate day) {
        Timestamp start = Timestamp.valueOf(day.atStartOfDay());
        Timestamp end = Timestamp.valueOf(day.plusDays(1).atStartOfDay());
        Timestamp month = Timestamp.valueOf(day.withDayOfMonth(1).atStartOfDay());
        Timestamp week = Timestamp.valueOf(day.minusDays(6).atStartOfDay());
        Timestamp sixMonths = Timestamp.valueOf(day.withDayOfMonth(1).minusMonths(5).atStartOfDay());
        try {
            BigDecimal todayRevenue = amount("SELECT NVL(SUM(AMOUNT),0) FROM PAYMENTS WHERE PAYMENT_STATUS='SUCCESS' AND PAID_AT>=? AND PAID_AT<?", start, end);
            BigDecimal monthRevenue = amount("SELECT NVL(SUM(AMOUNT),0) FROM PAYMENTS WHERE PAYMENT_STATUS='SUCCESS' AND PAID_AT>=? AND PAID_AT<?", month, end);
            long todayBills = count("SELECT COUNT(*) FROM BILLS WHERE ISSUED_AT>=? AND ISSUED_AT<?", start, end);
            long occupied = count("SELECT COUNT(DISTINCT st.TABLE_ID) FROM SESSION_TABLES st JOIN SERVICE_SESSIONS s ON s.SESSION_ID=st.SESSION_ID WHERE s.STATUS='ACTIVE'");
            long free = count("SELECT COUNT(*) FROM RESTAURANT_TABLES t WHERE t.OPERATIONAL_STATUS='ACTIVE' AND NOT EXISTS (SELECT 1 FROM SESSION_TABLES st JOIN SERVICE_SESSIONS s ON s.SESSION_ID=st.SESSION_ID WHERE st.TABLE_ID=t.TABLE_ID AND s.STATUS='ACTIVE')");
            long reservations = count("SELECT COUNT(*) FROM RESERVATIONS WHERE ARRIVAL_TIME>=? AND ARRIVAL_TIME<? AND STATUS<>'CANCELLED'", start, end);
            long menu = count("SELECT COUNT(*) FROM MENU_ITEMS WHERE IS_ACTIVE=1 AND IS_AVAILABLE=1");
            long sessions = count("SELECT COUNT(*) FROM SERVICE_SESSIONS WHERE STATUS='ACTIVE'");
            List<Map<String,Object>> daily = jdbc.queryForList("SELECT TO_CHAR(TRUNC(PAID_AT),'DD/MM') LABEL, SUM(AMOUNT) TOTAL FROM PAYMENTS WHERE PAYMENT_STATUS='SUCCESS' AND PAID_AT>=? AND PAID_AT<? GROUP BY TRUNC(PAID_AT) ORDER BY TRUNC(PAID_AT)", week, end);
            List<Map<String,Object>> monthly = jdbc.queryForList("SELECT TO_CHAR(TRUNC(PAID_AT,'MM'),'MM/YYYY') LABEL, SUM(AMOUNT) TOTAL FROM PAYMENTS WHERE PAYMENT_STATUS='SUCCESS' AND PAID_AT>=? AND PAID_AT<? GROUP BY TRUNC(PAID_AT,'MM') ORDER BY TRUNC(PAID_AT,'MM')", sixMonths, end);
            List<Map<String,Object>> bestSellers = jdbc.queryForList("SELECT ITEM_NAME_SNAPSHOT LABEL, SUM(QUANTITY) TOTAL FROM ORDER_ITEMS oi JOIN ORDERS o ON o.ORDER_ID=oi.ORDER_ID WHERE o.ORDER_TIME>=? AND o.ORDER_TIME<? AND o.STATUS<>'CANCELLED' AND oi.STATUS<>'CANCELLED' GROUP BY ITEM_NAME_SNAPSHOT ORDER BY TOTAL DESC FETCH FIRST 5 ROWS ONLY", Timestamp.valueOf(day.minusDays(29).atStartOfDay()), end);
            List<Map<String,Object>> methods = jdbc.queryForList("SELECT PAYMENT_METHOD LABEL, SUM(AMOUNT) TOTAL FROM PAYMENTS WHERE PAYMENT_STATUS='SUCCESS' AND PAID_AT>=? AND PAID_AT<? GROUP BY PAYMENT_METHOD ORDER BY TOTAL DESC", month, end);
            List<Map<String,Object>> areas = jdbc.queryForList("SELECT NVL(t.AREA,'Chưa phân khu') LABEL, COUNT(*) TOTAL, SUM(CASE WHEN EXISTS (SELECT 1 FROM SESSION_TABLES st JOIN SERVICE_SESSIONS s ON s.SESSION_ID=st.SESSION_ID WHERE st.TABLE_ID=t.TABLE_ID AND s.STATUS='ACTIVE') THEN 1 ELSE 0 END) OCCUPIED FROM RESTAURANT_TABLES t WHERE t.OPERATIONAL_STATUS='ACTIVE' GROUP BY NVL(t.AREA,'Chưa phân khu') ORDER BY LABEL");
            List<Map<String,Object>> activeRows = jdbc.queryForList("SELECT s.SESSION_ID, s.NUMBER_OF_PEOPLE, TO_CHAR(s.START_TIME,'HH24:MI') START_TIME, e.FULL_NAME EMPLOYEE_NAME, (SELECT LISTAGG(t.TABLE_NUMBER, ', ') WITHIN GROUP (ORDER BY t.TABLE_NUMBER) FROM SESSION_TABLES st JOIN RESTAURANT_TABLES t ON t.TABLE_ID=st.TABLE_ID WHERE st.SESSION_ID=s.SESSION_ID) TABLES FROM SERVICE_SESSIONS s LEFT JOIN EMPLOYEES e ON e.EMPLOYEE_ID=s.EMPLOYEE_ID WHERE s.STATUS='ACTIVE' ORDER BY s.START_TIME DESC FETCH FIRST 5 ROWS ONLY");
            List<Map<String,Object>> upcoming = jdbc.queryForList("SELECT r.RESERVATION_ID, c.FULL_NAME CUSTOMER_NAME, TO_CHAR(r.ARRIVAL_TIME,'DD/MM HH24:MI') ARRIVAL, r.NUMBER_OF_PEOPLE, r.STATUS FROM RESERVATIONS r JOIN CUSTOMERS c ON c.CUSTOMER_ID=r.CUSTOMER_ID WHERE r.ARRIVAL_TIME>=? AND r.ARRIVAL_TIME<? AND r.STATUS IN ('PENDING','CONFIRMED') ORDER BY r.ARRIVAL_TIME FETCH FIRST 4 ROWS ONLY", start, end);
            return new Dashboard(todayRevenue, monthRevenue, todayBills, occupied, free, reservations, menu, sessions,
                    daily, monthly, bestSellers, methods, areas, activeRows, upcoming, null);
        } catch (DataAccessException ex) {
            return new Dashboard(BigDecimal.ZERO, BigDecimal.ZERO, 0, 0, 0, 0, 0, 0,
                    List.of(), List.of(), List.of(), List.of(), List.of(), List.of(), List.of(),
                    "Không tải được dữ liệu Oracle.");
        }
    }

    private long count(String sql, Object... args) {
        Number result = jdbc.queryForObject(sql, Long.class, args);
        return result == null ? 0 : result.longValue();
    }

    private BigDecimal amount(String sql, Object... args) {
        BigDecimal result = jdbc.queryForObject(sql, BigDecimal.class, args);
        return result == null ? BigDecimal.ZERO : result;
    }
}
