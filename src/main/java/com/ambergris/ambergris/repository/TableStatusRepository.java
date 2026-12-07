package com.ambergris.ambergris.repository;

import java.util.List;
import java.time.LocalDateTime;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class TableStatusRepository {
    public record TableOccupancy(long id, String operationalStatus, String turnoverStatus,
                                 int activeSessions, int currentReservations, LocalDateTime nextReservation) {}

    private final JdbcTemplate jdbc;

    public TableStatusRepository(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    public List<TableOccupancy> current() {
        String sql = "SELECT t.TABLE_ID, t.OPERATIONAL_STATUS, t.TURNOVER_STATUS, "
                + "(SELECT COUNT(*) FROM SESSION_TABLES st JOIN SERVICE_SESSIONS s ON s.SESSION_ID=st.SESSION_ID "
                + "WHERE st.TABLE_ID=t.TABLE_ID AND s.STATUS='ACTIVE') AS ACTIVE_SESSIONS, "
                + "(SELECT COUNT(*) FROM RESERVATION_TABLES rt JOIN RESERVATIONS r ON r.RESERVATION_ID=rt.RESERVATION_ID "
                + "WHERE rt.TABLE_ID=t.TABLE_ID AND r.STATUS IN ('PENDING','CONFIRMED') "
                + "AND r.ARRIVAL_TIME <= LOCALTIMESTAMP AND r.EXPECTED_END_TIME > LOCALTIMESTAMP) AS CURRENT_RESERVATIONS, "
                + "(SELECT MIN(r.ARRIVAL_TIME) FROM RESERVATION_TABLES rt JOIN RESERVATIONS r ON r.RESERVATION_ID=rt.RESERVATION_ID "
                + "WHERE rt.TABLE_ID=t.TABLE_ID AND r.STATUS IN ('PENDING','CONFIRMED') "
                + "AND r.EXPECTED_END_TIME > LOCALTIMESTAMP) AS NEXT_RESERVATION "
                + "FROM RESTAURANT_TABLES t";
        return jdbc.query(sql, (rs, rowNum) -> new TableOccupancy(rs.getLong("TABLE_ID"),
                rs.getString("OPERATIONAL_STATUS"), rs.getString("TURNOVER_STATUS"), rs.getInt("ACTIVE_SESSIONS"),
                rs.getInt("CURRENT_RESERVATIONS"), rs.getTimestamp("NEXT_RESERVATION") == null
                        ? null : rs.getTimestamp("NEXT_RESERVATION").toLocalDateTime()));
    }
}
