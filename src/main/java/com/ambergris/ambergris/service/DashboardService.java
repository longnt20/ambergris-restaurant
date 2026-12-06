package com.ambergris.ambergris.service;

import com.ambergris.ambergris.repository.DashboardRepository;
import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Service;

@Service
public class DashboardService {
    public record Dashboard(BigDecimal todayRevenue, BigDecimal monthRevenue, long todayBills,
            long occupiedTables, long freeTables, long todayReservations, long availableItems,
            long activeSessions, List<Map<String, Object>> daily, List<Map<String, Object>> monthly,
            List<Map<String, Object>> bestSellers, List<Map<String, Object>> methods,
            List<Map<String, Object>> areas, List<Map<String, Object>> sessions,
            List<Map<String, Object>> upcoming, String error) {}

    private final DashboardRepository dashboard;
    public DashboardService(DashboardRepository dashboard) { this.dashboard = dashboard; }

    public Dashboard load(LocalDate day) {
        Timestamp start = Timestamp.valueOf(day.atStartOfDay());
        Timestamp end = Timestamp.valueOf(day.plusDays(1).atStartOfDay());
        Timestamp month = Timestamp.valueOf(day.withDayOfMonth(1).atStartOfDay());
        Timestamp week = Timestamp.valueOf(day.minusDays(6).atStartOfDay());
        Timestamp sixMonths = Timestamp.valueOf(day.withDayOfMonth(1).minusMonths(5).atStartOfDay());
        Timestamp thirtyDays = Timestamp.valueOf(day.minusDays(29).atStartOfDay());
        try {
            var row = dashboard.load(start, end, month, week, sixMonths, thirtyDays);
            return new Dashboard(row.todayRevenue(), row.monthRevenue(), row.todayBills(), row.occupiedTables(),
                    row.freeTables(), row.todayReservations(), row.availableItems(), row.activeSessions(),
                    row.daily(), row.monthly(), row.bestSellers(), row.methods(), row.areas(), row.sessions(),
                    row.upcoming(), null);
        } catch (DataAccessException ex) {
            return new Dashboard(BigDecimal.ZERO, BigDecimal.ZERO, 0, 0, 0, 0, 0, 0,
                    List.of(), List.of(), List.of(), List.of(), List.of(), List.of(), List.of(),
                    "Không tải được dữ liệu Oracle.");
        }
    }
}
