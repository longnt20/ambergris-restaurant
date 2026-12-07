package com.ambergris.ambergris.repository;

import java.math.BigDecimal;
import java.sql.PreparedStatement;
import java.sql.Timestamp;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.stereotype.Repository;

@Repository
public class SessionRepository {
    private final JdbcTemplate jdbc;
    public SessionRepository(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    public List<Map<String, Object>> tables() {
        return jdbc.queryForList("SELECT TABLE_ID, TABLE_NUMBER, CAPACITY, AREA FROM RESTAURANT_TABLES "
                + "WHERE OPERATIONAL_STATUS='ACTIVE' ORDER BY AREA, TABLE_NUMBER");
    }

    public List<Map<String, Object>> ownEmployee(long id) {
        return jdbc.queryForList("SELECT EMPLOYEE_ID, FULL_NAME, POSITION FROM EMPLOYEES WHERE EMPLOYEE_ID=? AND IS_ACTIVE=1", id);
    }

    public List<Map<String, Object>> assignableEmployees() {
        return jdbc.queryForList("SELECT EMPLOYEE_ID, FULL_NAME, POSITION FROM EMPLOYEES "
                + "WHERE IS_ACTIVE=1 AND POSITION IN ('WAITER','MANAGER','ADMIN') ORDER BY FULL_NAME");
    }

    public List<Long> activeEmployeeIdsForUsername(String username) {
        return jdbc.queryForList("SELECT u.EMPLOYEE_ID FROM APP_USERS u JOIN EMPLOYEES e "
                + "ON e.EMPLOYEE_ID=u.EMPLOYEE_ID WHERE UPPER(u.USERNAME)=UPPER(?) "
                + "AND u.IS_ACTIVE=1 AND e.IS_ACTIVE=1", Long.class, username);
    }

    public Optional<Map<String, Object>> reservation(long id, boolean lock) {
        return jdbc.queryForList("SELECT RESERVATION_ID, STATUS, NUMBER_OF_PEOPLE, EXPECTED_END_TIME "
                + "FROM RESERVATIONS WHERE RESERVATION_ID=?" + (lock ? " FOR UPDATE" : ""), id)
                .stream().findFirst();
    }

    public List<Long> reservationTableIds(long reservationId) {
        return jdbc.queryForList("SELECT TABLE_ID FROM RESERVATION_TABLES WHERE RESERVATION_ID=? ORDER BY TABLE_ID",
                Long.class, reservationId);
    }

    public long assignableEmployeeCount(long employeeId) {
        Long result = jdbc.queryForObject("SELECT COUNT(*) FROM EMPLOYEES WHERE EMPLOYEE_ID=? "
                + "AND IS_ACTIVE=1 AND POSITION IN ('WAITER','MANAGER','ADMIN')", Long.class, employeeId);
        return result == null ? 0 : result;
    }

    public List<Map<String, Object>> lockTables(List<Long> orderedIds) {
        String placeholders = orderedIds.stream().map(id -> "?").collect(Collectors.joining(","));
        return jdbc.queryForList("SELECT TABLE_ID, CAPACITY, OPERATIONAL_STATUS, TURNOVER_STATUS "
                + "FROM RESTAURANT_TABLES WHERE TABLE_ID IN (" + placeholders + ") ORDER BY TABLE_ID FOR UPDATE",
                orderedIds.toArray());
    }

    public long activeSessionCount(long tableId) {
        Long result = jdbc.queryForObject("SELECT COUNT(*) FROM SESSION_TABLES st "
                + "JOIN SERVICE_SESSIONS s ON s.SESSION_ID=st.SESSION_ID "
                + "WHERE st.TABLE_ID=? AND s.STATUS='ACTIVE'", Long.class, tableId);
        return result == null ? 0 : result;
    }

    public long bookedCount(long tableId, Timestamp expectedEnd, Long excludedReservationId) {
        String sql = "SELECT COUNT(*) FROM RESERVATION_TABLES rt "
                + "JOIN RESERVATIONS r ON r.RESERVATION_ID=rt.RESERVATION_ID "
                + "WHERE rt.TABLE_ID=? AND r.STATUS IN ('PENDING','CONFIRMED') "
                + "AND r.ARRIVAL_TIME < ? AND r.EXPECTED_END_TIME > LOCALTIMESTAMP";
        Long result = excludedReservationId == null
                ? jdbc.queryForObject(sql, Long.class, tableId, expectedEnd)
                : jdbc.queryForObject(sql + " AND r.RESERVATION_ID <> ?", Long.class,
                        tableId, expectedEnd, excludedReservationId);
        return result == null ? 0 : result;
    }

    public Long create(Long reservationId, long employeeId, int people, java.time.LocalDateTime expectedEnd) {
        GeneratedKeyHolder key = new GeneratedKeyHolder();
        jdbc.update(connection -> {
            PreparedStatement statement = connection.prepareStatement("INSERT INTO SERVICE_SESSIONS "
                    + "(RESERVATION_ID, EMPLOYEE_ID, NUMBER_OF_PEOPLE, EXPECTED_END_TIME, STATUS) VALUES (?, ?, ?, ?, 'ACTIVE')",
                    new String[] {"SESSION_ID"});
            if (reservationId == null) statement.setNull(1, java.sql.Types.NUMERIC);
            else statement.setLong(1, reservationId);
            statement.setLong(2, employeeId);
            statement.setInt(3, people);
            statement.setTimestamp(4, Timestamp.valueOf(expectedEnd));
            return statement;
        }, key);
        Number id = key.getKey();
        return id == null ? null : id.longValue();
    }

    public void addTable(long sessionId, long tableId) {
        jdbc.update("INSERT INTO SESSION_TABLES (SESSION_ID, TABLE_ID) VALUES (?, ?)", sessionId, tableId);
    }

    public int checkInReservation(long reservationId) {
        return jdbc.update("UPDATE RESERVATIONS SET STATUS='CHECKED_IN', UPDATED_AT=SYSTIMESTAMP "
                + "WHERE RESERVATION_ID=? AND STATUS='CONFIRMED'", reservationId);
    }

    public Optional<Map<String, Object>> detail(long id) {
        return jdbc.queryForList("SELECT s.SESSION_ID, s.RESERVATION_ID, s.NUMBER_OF_PEOPLE, "
                + "s.START_TIME, s.END_TIME, s.STATUS, TO_CHAR(s.EXPECTED_END_TIME,'HH24:MI DD/MM/YYYY') EXPECTED_END_TEXT, "
                + "e.FULL_NAME EMPLOYEE_NAME, c.FULL_NAME CUSTOMER_NAME "
                + "FROM SERVICE_SESSIONS s JOIN EMPLOYEES e ON e.EMPLOYEE_ID=s.EMPLOYEE_ID "
                + "LEFT JOIN RESERVATIONS r ON r.RESERVATION_ID=s.RESERVATION_ID "
                + "LEFT JOIN CUSTOMERS c ON c.CUSTOMER_ID=r.CUSTOMER_ID WHERE s.SESSION_ID=?", id)
                .stream().findFirst();
    }

    public List<Map<String, Object>> detailTables(long id) {
        return jdbc.queryForList("SELECT t.TABLE_ID, t.TABLE_NUMBER, t.AREA, t.CAPACITY FROM SESSION_TABLES st "
                + "JOIN RESTAURANT_TABLES t ON t.TABLE_ID=st.TABLE_ID WHERE st.SESSION_ID=? ORDER BY t.AREA,t.TABLE_NUMBER", id);
    }

    public List<Map<String, Object>> orders(long id) {
        return jdbc.queryForList("SELECT ORDER_ID, ORDER_TIME, STATUS, NOTE FROM ORDERS WHERE SESSION_ID=? ORDER BY ORDER_TIME DESC", id);
    }

    public List<Map<String, Object>> bills(long id) {
        return jdbc.queryForList("SELECT BILL_ID, STATUS, PAYMENT_STATUS, FINAL_AMOUNT FROM BILLS WHERE SESSION_ID=? ORDER BY BILL_ID DESC", id);
    }

    public List<Map<String, Object>> recent(boolean active) {
        return jdbc.queryForList("SELECT s.SESSION_ID, s.RESERVATION_ID, s.NUMBER_OF_PEOPLE, s.START_TIME, s.END_TIME, "
                + "s.STATUS, TO_CHAR(s.EXPECTED_END_TIME,'HH24:MI DD/MM/YYYY') EXPECTED_END_TEXT, e.FULL_NAME EMPLOYEE_NAME, "
                + "(SELECT LISTAGG(t.TABLE_NUMBER, ', ') WITHIN GROUP (ORDER BY t.TABLE_NUMBER) "
                + "FROM SESSION_TABLES st JOIN RESTAURANT_TABLES t ON t.TABLE_ID=st.TABLE_ID "
                + "WHERE st.SESSION_ID=s.SESSION_ID) TABLE_NAMES, "
                + "(SELECT COUNT(*) FROM ORDERS o WHERE o.SESSION_ID=s.SESSION_ID) ORDER_COUNT, "
                + "(SELECT b.PAYMENT_STATUS FROM BILLS b WHERE b.SESSION_ID=s.SESSION_ID) PAYMENT_STATUS "
                + "FROM SERVICE_SESSIONS s JOIN EMPLOYEES e ON e.EMPLOYEE_ID=s.EMPLOYEE_ID "
                + "WHERE s.STATUS " + (active ? "='ACTIVE'" : "<>'ACTIVE'")
                + " ORDER BY s.SESSION_ID DESC FETCH FIRST 30 ROWS ONLY");
    }

    public Optional<Map<String, Object>> lockSession(long id) {
        return jdbc.queryForList("SELECT RESERVATION_ID, STATUS FROM SERVICE_SESSIONS "
                + "WHERE SESSION_ID=? FOR UPDATE", id).stream().findFirst();
    }

    public List<Map<String, Object>> lockBills(long sessionId) {
        return jdbc.queryForList("SELECT BILL_ID, STATUS, PAYMENT_STATUS, FINAL_AMOUNT FROM BILLS "
                + "WHERE SESSION_ID=? FOR UPDATE", sessionId);
    }

    public BigDecimal received(long billId) {
        return jdbc.queryForObject("SELECT COALESCE(SUM(AMOUNT), 0) FROM PAYMENTS "
                + "WHERE BILL_ID=? AND PAYMENT_STATUS='SUCCESS'", BigDecimal.class, billId);
    }

    public void close(long id) {
        jdbc.update("UPDATE SERVICE_SESSIONS SET STATUS='CLOSED', END_TIME=SYSTIMESTAMP "
                + "WHERE SESSION_ID=? AND STATUS='ACTIVE'", id);
    }

    public void markTablesCleaning(long sessionId) {
        jdbc.update("UPDATE RESTAURANT_TABLES SET TURNOVER_STATUS='CLEANING' "
                + "WHERE TABLE_ID IN (SELECT TABLE_ID FROM SESSION_TABLES WHERE SESSION_ID=?)", sessionId);
    }

    public int completeReservation(long id) {
        return jdbc.update("UPDATE RESERVATIONS SET STATUS='COMPLETED', UPDATED_AT=SYSTIMESTAMP "
                + "WHERE RESERVATION_ID=? AND STATUS='CHECKED_IN'", id);
    }
}
