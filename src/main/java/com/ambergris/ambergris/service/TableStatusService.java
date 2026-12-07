package com.ambergris.ambergris.service;

import java.util.HashMap;
import java.util.Map;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

import com.ambergris.ambergris.repository.TableStatusRepository;
import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Service;

@Service
public class TableStatusService {
    public record TableState(String label, String tone, int activeSessions, int currentReservations,
                             boolean needsCleaning, String upcomingWarning) {}
    private static final DateTimeFormatter NEXT_TIME = DateTimeFormatter.ofPattern("HH:mm dd/MM");
    private final TableStatusRepository tables;
    public TableStatusService(TableStatusRepository tables) { this.tables = tables; }

    public Map<String, TableState> current() {
        Map<String, TableState> states = new HashMap<>();
        try {
            for (var row : tables.current()) {
                String operational = row.operationalStatus();
                int sessions = row.activeSessions();
                int reservations = row.currentReservations();
                LocalDateTime next = row.nextReservation();
                String upcomingWarning = sessions > 0 && next != null
                        && next.isBefore(LocalDateTime.now().plusHours(1))
                        ? "Lịch đặt tiếp theo: " + NEXT_TIME.format(next) + "; kiểm tra tiến độ và chuẩn bị bàn thay thế nếu cần."
                        : null;
                TableState state;
                boolean cleaning = "CLEANING".equals(row.turnoverStatus());
                if (!"ACTIVE".equals(operational)) state = new TableState("Ngừng sử dụng", "neutral", sessions, reservations, cleaning, upcomingWarning);
                else if (sessions > 0) state = new TableState("Đang phục vụ", "warning", sessions, reservations, false, upcomingWarning);
                else if (cleaning) state = new TableState("Đang dọn", "warning", sessions, reservations, true, upcomingWarning);
                else if (reservations > 0) state = new TableState("Đã đặt trước", "info", sessions, reservations, false, upcomingWarning);
                else state = new TableState("Còn trống", "success", sessions, reservations, false, upcomingWarning);
                states.put(String.valueOf(row.id()), state);
            }
        } catch (DataAccessException ex) {
            return Map.of();
        }
        return states;
    }
}
