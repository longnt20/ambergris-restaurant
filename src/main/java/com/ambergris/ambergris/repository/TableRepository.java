package com.ambergris.ambergris.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class TableRepository {
    public record TableRow(int number, int capacity, String area, String shape) {}

    private final JdbcTemplate jdbc;

    public TableRepository(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    public Optional<TableRow> find(long id) {
        List<TableRow> rows = jdbc.query(
                "SELECT TABLE_NUMBER,CAPACITY,AREA,TABLE_SHAPE FROM RESTAURANT_TABLES WHERE TABLE_ID=?",
                (rs, rowNum) -> new TableRow(rs.getInt("TABLE_NUMBER"), rs.getInt("CAPACITY"),
                        rs.getString("AREA"), rs.getString("TABLE_SHAPE")), id);
        return rows.stream().findFirst();
    }

    public void create(Integer number, Integer capacity, String area, String shape) {
        jdbc.update("INSERT INTO RESTAURANT_TABLES (TABLE_NUMBER,CAPACITY,AREA,TABLE_SHAPE) VALUES (?,?,?,?)",
                number, capacity, area, shape);
    }

    public int update(long id, Integer number, Integer capacity, String area, String shape) {
        return jdbc.update("UPDATE RESTAURANT_TABLES SET TABLE_NUMBER=?,CAPACITY=?,AREA=?,TABLE_SHAPE=? WHERE TABLE_ID=?",
                number, capacity, area, shape, id);
    }

    public boolean lock(long id) {
        return !jdbc.queryForList("SELECT TABLE_ID FROM RESTAURANT_TABLES WHERE TABLE_ID=? FOR UPDATE",
                Long.class, id).isEmpty();
    }

    public Long countByNumber(Integer number, Long excludedId) {
        return excludedId == null
                ? jdbc.queryForObject("SELECT COUNT(*) FROM RESTAURANT_TABLES WHERE TABLE_NUMBER=?", Long.class, number)
                : jdbc.queryForObject("SELECT COUNT(*) FROM RESTAURANT_TABLES WHERE TABLE_NUMBER=? AND TABLE_ID<>?",
                        Long.class, number, excludedId);
    }

    public Long countActiveSessions(long id) {
        return jdbc.queryForObject("SELECT COUNT(*) FROM SESSION_TABLES st JOIN SERVICE_SESSIONS s ON s.SESSION_ID=st.SESSION_ID WHERE st.TABLE_ID=? AND s.STATUS='ACTIVE'",
                Long.class, id);
    }

    public Long countFutureReservations(long id) {
        return jdbc.queryForObject("SELECT COUNT(*) FROM RESERVATION_TABLES rt JOIN RESERVATIONS r ON r.RESERVATION_ID=rt.RESERVATION_ID WHERE rt.TABLE_ID=? AND r.STATUS IN ('PENDING','CONFIRMED') AND r.EXPECTED_END_TIME>SYSTIMESTAMP",
                Long.class, id);
    }

    public void setStatus(long id, String status) {
        jdbc.update("UPDATE RESTAURANT_TABLES SET OPERATIONAL_STATUS=? WHERE TABLE_ID=?", status, id);
    }

    public int markReady(long id) {
        return jdbc.update("UPDATE RESTAURANT_TABLES SET TURNOVER_STATUS='READY' "
                + "WHERE TABLE_ID=? AND TURNOVER_STATUS='CLEANING'", id);
    }
}
