package com.ambergris.ambergris.service;

import java.util.HashMap;
import java.util.Map;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Service;

@Service
public class TableStatusService {
    public record TableState(String label, String tone, int activeSessions, int currentReservations) {}
    private final JdbcTemplate jdbc;
    public TableStatusService(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    public Map<String, TableState> current() {
        String sql = "SELECT t.TABLE_ID, t.OPERATIONAL_STATUS, "
                + "(SELECT COUNT(*) FROM SESSION_TABLES st JOIN SERVICE_SESSIONS s ON s.SESSION_ID=st.SESSION_ID "
                + "WHERE st.TABLE_ID=t.TABLE_ID AND s.STATUS='ACTIVE') AS ACTIVE_SESSIONS, "
                + "(SELECT COUNT(*) FROM RESERVATION_TABLES rt JOIN RESERVATIONS r ON r.RESERVATION_ID=rt.RESERVATION_ID "
                + "WHERE rt.TABLE_ID=t.TABLE_ID AND r.STATUS IN ('PENDING','CONFIRMED') "
                + "AND r.ARRIVAL_TIME <= LOCALTIMESTAMP AND r.EXPECTED_END_TIME > LOCALTIMESTAMP) AS CURRENT_RESERVATIONS "
                + "FROM RESTAURANT_TABLES t";
        Map<String, TableState> states = new HashMap<>();
        try { jdbc.query(sql, rs -> {
            String operational = rs.getString("OPERATIONAL_STATUS");
            int sessions = rs.getInt("ACTIVE_SESSIONS");
            int reservations = rs.getInt("CURRENT_RESERVATIONS");
            TableState state;
            if (!"ACTIVE".equals(operational)) state = new TableState("Ngừng sử dụng", "neutral", sessions, reservations);
            else if (sessions > 0) state = new TableState("Đang phục vụ", "warning", sessions, reservations);
            else if (reservations > 0) state = new TableState("Đã đặt trước", "info", sessions, reservations);
            else state = new TableState("Còn trống", "success", sessions, reservations);
            states.put(String.valueOf(rs.getLong("TABLE_ID")), state);
        }); } catch (DataAccessException ex) { return Map.of(); }
        return states;
    }
}
