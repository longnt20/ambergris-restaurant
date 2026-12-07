package com.ambergris.ambergris.service;

import com.ambergris.ambergris.repository.BillRepository;
import com.ambergris.ambergris.repository.RoleDashboardRepository;
import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import org.springframework.dao.DataAccessException;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;

@Service
public class RoleDashboardService {
    public record Waiter(long activeSessions, long readyDishes, long upcomingReservations,
                         List<Map<String, Object>> sessions, List<Map<String, Object>> dishes,
                         List<Map<String, Object>> reservations, String error) {}

    public record Cashier(BigDecimal received, long payments, long openBills, BigDecimal amountDue,
                          long awaitingBills, List<Map<String, Object>> bills,
                          List<Map<String, Object>> awaiting, List<Map<String, Object>> recentPayments,
                          List<Map<String, Object>> methods, String error) {}

    private static final ZoneId RESTAURANT_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");
    private final RoleDashboardRepository dashboard;
    private final BillRepository bills;
    private final SessionService sessions;

    public RoleDashboardService(RoleDashboardRepository dashboard, BillRepository bills, SessionService sessions) {
        this.dashboard = dashboard;
        this.bills = bills;
        this.sessions = sessions;
    }

    public Waiter waiter(Authentication authentication) {
        long employeeId = sessions.currentEmployeeId(authentication);
        LocalDateTime now = LocalDateTime.now(RESTAURANT_ZONE);
        Timestamp start = Timestamp.valueOf(now);
        Timestamp end = Timestamp.valueOf(now.toLocalDate().plusDays(1).atStartOfDay());
        try {
            return new Waiter(dashboard.activeSessions(employeeId), dashboard.readyDishes(employeeId),
                    dashboard.upcomingReservations(start, end), dashboard.waiterSessions(employeeId),
                    dashboard.readyDishRows(employeeId), dashboard.upcomingReservationRows(start, end), null);
        } catch (DataAccessException ex) {
            return new Waiter(0, 0, 0, List.of(), List.of(), List.of(), "Không tải được công việc từ Oracle.");
        }
    }

    public Cashier cashier() {
        LocalDate today = LocalDate.now(RESTAURANT_ZONE);
        Timestamp start = Timestamp.valueOf(today.atStartOfDay());
        Timestamp end = Timestamp.valueOf(today.plusDays(1).atStartOfDay());
        try {
            Map<String, Object> paid = dashboard.cashierPayments(start, end);
            Map<String, Object> open = dashboard.openBillSummary();
            long awaitingCount = bills.awaitingBillCount();
            List<Map<String, Object>> awaiting = bills.awaitingBills();
            return new Cashier((BigDecimal) paid.get("RECEIVED"), number(paid, "PAYMENT_COUNT"),
                    number(open, "BILL_COUNT"), (BigDecimal) open.get("AMOUNT_DUE"), awaitingCount,
                    dashboard.openBills(), awaiting.stream().limit(8).toList(), dashboard.recentPayments(start, end),
                    dashboard.cashierMethods(start, end), null);
        } catch (DataAccessException ex) {
            return new Cashier(BigDecimal.ZERO, 0, 0, BigDecimal.ZERO, 0,
                    List.of(), List.of(), List.of(), List.of(), "Không tải được thanh toán từ Oracle.");
        }
    }

    private static long number(Map<String, Object> row, String key) {
        return ((Number) row.get(key)).longValue();
    }
}
