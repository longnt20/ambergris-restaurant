package com.ambergris.ambergris.repository;

import java.sql.PreparedStatement;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.stereotype.Repository;

@Repository
public class ReservationRepository {
    public record ReservationRow(long id, String customer, String phone, LocalDateTime arrival,
                                 int people, String tables, String status) {}
    public record Detail(long customerId, LocalDateTime arrival, LocalDateTime expectedEnd,
                         int people, String note) {}

    private final JdbcTemplate jdbc;
    public ReservationRepository(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    public List<Map<String, Object>> customers() {
        return jdbc.queryForList("SELECT CUSTOMER_ID, FULL_NAME, PHONE FROM CUSTOMERS WHERE IS_ACTIVE = 1 ORDER BY FULL_NAME");
    }

    public List<Map<String, Object>> tables() {
        return jdbc.queryForList("SELECT TABLE_ID, TABLE_NUMBER, CAPACITY, AREA FROM RESTAURANT_TABLES WHERE OPERATIONAL_STATUS = 'ACTIVE' ORDER BY AREA, TABLE_NUMBER");
    }

    public long count(LocalDate date, String state) {
        Filter filter = filter(date, state);
        Long result = jdbc.queryForObject("SELECT COUNT(*)" + from() + filter.where(), Long.class, filter.args().toArray());
        return result == null ? 0 : result;
    }

    public List<ReservationRow> page(LocalDate date, String state, int page) {
        Filter filter = filter(date, state);
        List<Object> args = new ArrayList<>(filter.args());
        args.add((page - 1) * 25); args.add(25);
        return jdbc.query("SELECT r.RESERVATION_ID,c.FULL_NAME,c.PHONE,r.ARRIVAL_TIME,r.NUMBER_OF_PEOPLE,"
                        + "(SELECT LISTAGG(t.TABLE_NUMBER, ', ') WITHIN GROUP (ORDER BY t.TABLE_NUMBER) FROM RESERVATION_TABLES rt JOIN RESTAURANT_TABLES t ON t.TABLE_ID=rt.TABLE_ID WHERE rt.RESERVATION_ID=r.RESERVATION_ID) TABLES,r.STATUS"
                        + from() + filter.where() + " ORDER BY r.ARRIVAL_TIME DESC,r.RESERVATION_ID DESC OFFSET ? ROWS FETCH NEXT ? ROWS ONLY",
                (rs, n) -> new ReservationRow(rs.getLong(1), rs.getString(2), rs.getString(3),
                        rs.getTimestamp(4).toLocalDateTime(), rs.getInt(5), rs.getString(6), rs.getString(7)), args.toArray());
    }

    public Optional<Detail> find(long id) {
        return jdbc.query("SELECT CUSTOMER_ID, ARRIVAL_TIME, EXPECTED_END_TIME, NUMBER_OF_PEOPLE, NOTE FROM RESERVATIONS WHERE RESERVATION_ID = ?",
                (rs, n) -> new Detail(rs.getLong(1), rs.getTimestamp(2).toLocalDateTime(),
                        rs.getTimestamp(3).toLocalDateTime(), rs.getInt(4), rs.getString(5)), id).stream().findFirst();
    }

    public List<Long> tableIds(long reservationId) {
        return jdbc.queryForList("SELECT TABLE_ID FROM RESERVATION_TABLES WHERE RESERVATION_ID = ?", Long.class, reservationId);
    }

    public Long create(long customerId, LocalDateTime arrival, LocalDateTime end, int people, String note, String status) {
        GeneratedKeyHolder key = new GeneratedKeyHolder();
        jdbc.update(connection -> {
            PreparedStatement statement = connection.prepareStatement(
                    "INSERT INTO RESERVATIONS (CUSTOMER_ID, ARRIVAL_TIME, EXPECTED_END_TIME, NUMBER_OF_PEOPLE, STATUS, NOTE) VALUES (?, ?, ?, ?, ?, ?)",
                    new String[]{"RESERVATION_ID"});
            statement.setLong(1, customerId);
            statement.setTimestamp(2, Timestamp.valueOf(arrival));
            statement.setTimestamp(3, Timestamp.valueOf(end));
            statement.setInt(4, people);
            statement.setString(5, status);
            statement.setString(6, note);
            return statement;
        }, key);
        Number id = key.getKey();
        return id == null ? null : id.longValue();
    }

    public void addTable(long reservationId, long tableId) {
        jdbc.update("INSERT INTO RESERVATION_TABLES (RESERVATION_ID, TABLE_ID) VALUES (?, ?)", reservationId, tableId);
    }

    public void update(long id, long customerId, LocalDateTime arrival, LocalDateTime end, int people, String note) {
        jdbc.update("UPDATE RESERVATIONS SET CUSTOMER_ID=?, ARRIVAL_TIME=?, EXPECTED_END_TIME=?, NUMBER_OF_PEOPLE=?, NOTE=?, UPDATED_AT=SYSTIMESTAMP WHERE RESERVATION_ID=?",
                customerId, Timestamp.valueOf(arrival), Timestamp.valueOf(end), people, note, id);
    }

    public void removeTables(long id) {
        jdbc.update("DELETE FROM RESERVATION_TABLES WHERE RESERVATION_ID=?", id);
    }

    public void changeStatus(long id, String target) {
        jdbc.update("UPDATE RESERVATIONS SET STATUS=?, UPDATED_AT=SYSTIMESTAMP WHERE RESERVATION_ID=?", target, id);
    }

    public Optional<String> lockStatus(long id) {
        return jdbc.queryForList("SELECT STATUS FROM RESERVATIONS WHERE RESERVATION_ID=? FOR UPDATE", String.class, id)
                .stream().findFirst();
    }

    public List<Map<String, Object>> lockTables(List<Long> tableIds) {
        String placeholders = tableIds.stream().map(value -> "?").collect(Collectors.joining(","));
        return jdbc.queryForList("SELECT TABLE_ID, TABLE_NUMBER, CAPACITY, OPERATIONAL_STATUS, TURNOVER_STATUS FROM RESTAURANT_TABLES WHERE TABLE_ID IN ("
                + placeholders + ") ORDER BY TABLE_ID FOR UPDATE", tableIds.toArray());
    }

    public long activeCustomerCount(long id) {
        Long result = jdbc.queryForObject("SELECT COUNT(*) FROM CUSTOMERS WHERE CUSTOMER_ID=? AND IS_ACTIVE=1", Long.class, id);
        return result == null ? 0 : result;
    }

    public long collisionCount(long tableId, LocalDateTime start, LocalDateTime end, Long excludedId) {
        String sql = "SELECT COUNT(*) FROM RESERVATION_TABLES rt JOIN RESERVATIONS r ON r.RESERVATION_ID=rt.RESERVATION_ID "
                + "WHERE rt.TABLE_ID=? AND r.STATUS IN ('PENDING','CONFIRMED','CHECKED_IN') "
                + "AND r.ARRIVAL_TIME < ? AND r.EXPECTED_END_TIME > ?";
        Long result = excludedId == null
                ? jdbc.queryForObject(sql, Long.class, tableId, Timestamp.valueOf(end), Timestamp.valueOf(start))
                : jdbc.queryForObject(sql + " AND r.RESERVATION_ID <> ?", Long.class,
                        tableId, Timestamp.valueOf(end), Timestamp.valueOf(start), excludedId);
        return result == null ? 0 : result;
    }

    public long activeSessionCount(long tableId) {
        Long result = jdbc.queryForObject("SELECT COUNT(*) FROM SESSION_TABLES st JOIN SERVICE_SESSIONS s ON s.SESSION_ID=st.SESSION_ID "
                + "WHERE st.TABLE_ID=? AND s.STATUS='ACTIVE'", Long.class, tableId);
        return result == null ? 0 : result;
    }

    public long activeSessionOverlapCount(long tableId, LocalDateTime protectedStart) {
        Long result = jdbc.queryForObject("SELECT COUNT(*) FROM SESSION_TABLES st "
                + "JOIN SERVICE_SESSIONS s ON s.SESSION_ID=st.SESSION_ID "
                + "LEFT JOIN RESERVATIONS r ON r.RESERVATION_ID=s.RESERVATION_ID "
                + "WHERE st.TABLE_ID=? AND s.STATUS='ACTIVE' "
                + "AND COALESCE(s.EXPECTED_END_TIME,r.EXPECTED_END_TIME,s.START_TIME + INTERVAL '2' HOUR) > ?",
                Long.class, tableId, Timestamp.valueOf(protectedStart));
        return result == null ? 0 : result;
    }

    private static String from() { return " FROM RESERVATIONS r JOIN CUSTOMERS c ON c.CUSTOMER_ID=r.CUSTOMER_ID"; }
    private record Filter(String where, List<Object> args) {}
    private static Filter filter(LocalDate date, String state) {
        StringBuilder where = new StringBuilder(" WHERE 1=1");
        List<Object> args = new ArrayList<>();
        if (date != null) {
            where.append(" AND r.ARRIVAL_TIME>=? AND r.ARRIVAL_TIME<?");
            args.add(Timestamp.valueOf(date.atStartOfDay()));
            args.add(Timestamp.valueOf(date.plusDays(1).atStartOfDay()));
        }
        if (!state.isBlank()) { where.append(" AND r.STATUS=?"); args.add(state); }
        return new Filter(where.toString(), args);
    }
}
