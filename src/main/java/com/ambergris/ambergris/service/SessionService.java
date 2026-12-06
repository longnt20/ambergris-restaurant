package com.ambergris.ambergris.service;

import java.sql.PreparedStatement;
import java.sql.Timestamp;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import com.ambergris.ambergris.dto.SessionForm;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class SessionService {
    public static class SessionConflictException extends RuntimeException {
        public SessionConflictException(String message) { super(message); }
    }

    public record SessionDetail(Map<String, Object> session, List<Map<String, Object>> tables,
                                List<Map<String, Object>> orders, List<Map<String, Object>> bills) {}

    private final JdbcTemplate jdbc;
    public SessionService(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    public List<Map<String, Object>> tables() {
        return jdbc.queryForList("SELECT TABLE_ID, TABLE_NUMBER, CAPACITY, AREA FROM RESTAURANT_TABLES "
                + "WHERE OPERATIONAL_STATUS='ACTIVE' ORDER BY AREA, TABLE_NUMBER");
    }

    public List<Map<String, Object>> employees(Authentication authentication) {
        long ownId = currentEmployeeId(authentication);
        if (!canAssignOthers(authentication))
            return jdbc.queryForList("SELECT EMPLOYEE_ID, FULL_NAME, POSITION FROM EMPLOYEES WHERE EMPLOYEE_ID=? AND IS_ACTIVE=1", ownId);
        return jdbc.queryForList("SELECT EMPLOYEE_ID, FULL_NAME, POSITION FROM EMPLOYEES "
                + "WHERE IS_ACTIVE=1 AND POSITION IN ('WAITER','MANAGER','ADMIN') ORDER BY FULL_NAME");
    }

    public long currentEmployeeId(Authentication authentication) {
        if (authentication == null || authentication.getName() == null) throw new SessionConflictException("Vui lòng đăng nhập lại.");
        List<Long> ids = jdbc.queryForList("SELECT u.EMPLOYEE_ID FROM APP_USERS u JOIN EMPLOYEES e "
                + "ON e.EMPLOYEE_ID=u.EMPLOYEE_ID WHERE UPPER(u.USERNAME)=UPPER(?) "
                + "AND u.IS_ACTIVE=1 AND e.IS_ACTIVE=1", Long.class, authentication.getName());
        if (ids.size() != 1) throw new SessionConflictException("Tài khoản không gắn với nhân viên đang hoạt động.");
        return ids.getFirst();
    }

    public SessionForm newForm(Long reservationId, Authentication authentication) {
        SessionForm form = new SessionForm();
        form.setEmployeeId(currentEmployeeId(authentication));
        form.setExpectedEndTime(LocalDateTime.now().plusHours(2).truncatedTo(ChronoUnit.MINUTES));
        if (reservationId != null) {
            Map<String, Object> reservation = reservation(reservationId, false);
            if (!"CONFIRMED".equals(reservation.get("STATUS")))
                throw new SessionConflictException("Chỉ có thể nhận khách từ đặt bàn đã xác nhận.");
            form.setReservationId(reservationId);
            form.setNumberOfPeople(((Number) reservation.get("NUMBER_OF_PEOPLE")).intValue());
            Timestamp end = (Timestamp) reservation.get("EXPECTED_END_TIME");
            if (end != null && end.toLocalDateTime().isAfter(LocalDateTime.now()))
                form.setExpectedEndTime(end.toLocalDateTime().truncatedTo(ChronoUnit.MINUTES));
            form.setTableIds(jdbc.queryForList("SELECT TABLE_ID FROM RESERVATION_TABLES "
                    + "WHERE RESERVATION_ID=? ORDER BY TABLE_ID", Long.class, reservationId));
        }
        return form;
    }

    @Transactional
    public long open(SessionForm form, Authentication authentication) {
        long ownId = currentEmployeeId(authentication);
        if (form.getEmployeeId() == null) throw new SessionConflictException("Vui lòng chọn nhân viên phụ trách.");
        if (!canAssignOthers(authentication) && form.getEmployeeId() != ownId)
            throw new SessionConflictException("Bạn chỉ có thể phụ trách phiên của mình.");
        Long employeeCount = jdbc.queryForObject("SELECT COUNT(*) FROM EMPLOYEES WHERE EMPLOYEE_ID=? "
                + "AND IS_ACTIVE=1 AND POSITION IN ('WAITER','MANAGER','ADMIN')", Long.class, form.getEmployeeId());
        if (employeeCount == null || employeeCount != 1)
            throw new SessionConflictException("Nhân viên phụ trách không còn hoạt động.");
        if (form.getNumberOfPeople() < 1) throw new SessionConflictException("Số khách phải lớn hơn 0.");
        if (form.getExpectedEndTime() == null || !form.getExpectedEndTime().isAfter(LocalDateTime.now()))
            throw new SessionConflictException("Giờ kết thúc dự kiến phải ở tương lai.");

        if (form.getReservationId() != null) {
            Map<String, Object> reservation = reservation(form.getReservationId(), true);
            if (!"CONFIRMED".equals(reservation.get("STATUS")))
                throw new SessionConflictException("Đặt bàn đã được nhận khách hoặc không còn hiệu lực.");
            if (((Number) reservation.get("NUMBER_OF_PEOPLE")).intValue() != form.getNumberOfPeople())
                throw new SessionConflictException("Số khách phải khớp với đặt bàn; hãy sửa đặt bàn trước khi nhận khách.");
        }

        List<Long> ids = form.getTableIds();
        if (ids == null || ids.isEmpty() || ids.stream().anyMatch(id -> id == null || id < 1)
                || ids.stream().distinct().count() != ids.size())
            throw new SessionConflictException("Vui lòng chọn các bàn hợp lệ, không trùng nhau.");
        List<Long> ordered = ids.stream().sorted().toList();
        String placeholders = ordered.stream().map(id -> "?").collect(Collectors.joining(","));
        List<Map<String, Object>> selected = jdbc.queryForList("SELECT TABLE_ID, CAPACITY, OPERATIONAL_STATUS "
                + "FROM RESTAURANT_TABLES WHERE TABLE_ID IN (" + placeholders + ") ORDER BY TABLE_ID FOR UPDATE", ordered.toArray());
        if (selected.size() != ordered.size() || selected.stream().anyMatch(row -> !"ACTIVE".equals(row.get("OPERATIONAL_STATUS"))))
            throw new SessionConflictException("Một số bàn không còn hoạt động.");
        int capacity = selected.stream().mapToInt(row -> ((Number) row.get("CAPACITY")).intValue()).sum();
        if (capacity < form.getNumberOfPeople()) throw new SessionConflictException("Sức chứa các bàn không đủ cho số khách.");

        for (long id : ordered) {
            Long active = jdbc.queryForObject("SELECT COUNT(*) FROM SESSION_TABLES st "
                    + "JOIN SERVICE_SESSIONS s ON s.SESSION_ID=st.SESSION_ID "
                    + "WHERE st.TABLE_ID=? AND s.STATUS='ACTIVE'", Long.class, id);
            if (active != null && active > 0) throw new SessionConflictException("Bàn " + id + " đang phục vụ.");
            String bookedSql = "SELECT COUNT(*) FROM RESERVATION_TABLES rt "
                    + "JOIN RESERVATIONS r ON r.RESERVATION_ID=rt.RESERVATION_ID "
                    + "WHERE rt.TABLE_ID=? AND r.STATUS IN ('PENDING','CONFIRMED') "
                    + "AND r.ARRIVAL_TIME < ? AND r.EXPECTED_END_TIME > LOCALTIMESTAMP";
            Long booked = form.getReservationId() == null
                    ? jdbc.queryForObject(bookedSql, Long.class, id, Timestamp.valueOf(form.getExpectedEndTime()))
                    : jdbc.queryForObject(bookedSql + " AND r.RESERVATION_ID <> ?", Long.class,
                            id, Timestamp.valueOf(form.getExpectedEndTime()), form.getReservationId());
            if (booked != null && booked > 0) throw new SessionConflictException("Bàn " + id + " đã có lịch đặt trong thời gian phục vụ dự kiến.");
        }

        GeneratedKeyHolder key = new GeneratedKeyHolder();
        jdbc.update(connection -> {
            PreparedStatement statement = connection.prepareStatement("INSERT INTO SERVICE_SESSIONS "
                    + "(RESERVATION_ID, EMPLOYEE_ID, NUMBER_OF_PEOPLE, STATUS) VALUES (?, ?, ?, 'ACTIVE')",
                    new String[] {"SESSION_ID"});
            if (form.getReservationId() == null) statement.setNull(1, java.sql.Types.NUMERIC);
            else statement.setLong(1, form.getReservationId());
            statement.setLong(2, form.getEmployeeId());
            statement.setInt(3, form.getNumberOfPeople());
            return statement;
        }, key);
        Number sessionId = key.getKey();
        if (sessionId == null) throw new IllegalStateException("Oracle không trả về mã phiên.");
        for (long tableId : ordered)
            jdbc.update("INSERT INTO SESSION_TABLES (SESSION_ID, TABLE_ID) VALUES (?, ?)", sessionId.longValue(), tableId);
        if (form.getReservationId() != null) {
            int changed = jdbc.update("UPDATE RESERVATIONS SET STATUS='CHECKED_IN', UPDATED_AT=SYSTIMESTAMP "
                    + "WHERE RESERVATION_ID=? AND STATUS='CONFIRMED'", form.getReservationId());
            if (changed != 1) throw new SessionConflictException("Đặt bàn đã thay đổi trạng thái. Vui lòng tải lại.");
        }
        return sessionId.longValue();
    }

    public SessionDetail detail(long id) {
        List<Map<String, Object>> rows = jdbc.queryForList("SELECT s.SESSION_ID, s.RESERVATION_ID, s.NUMBER_OF_PEOPLE, "
                + "s.START_TIME, s.END_TIME, s.STATUS, e.FULL_NAME EMPLOYEE_NAME, c.FULL_NAME CUSTOMER_NAME "
                + "FROM SERVICE_SESSIONS s JOIN EMPLOYEES e ON e.EMPLOYEE_ID=s.EMPLOYEE_ID "
                + "LEFT JOIN RESERVATIONS r ON r.RESERVATION_ID=s.RESERVATION_ID "
                + "LEFT JOIN CUSTOMERS c ON c.CUSTOMER_ID=r.CUSTOMER_ID WHERE s.SESSION_ID=?", id);
        if (rows.isEmpty()) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy phiên phục vụ.");
        return new SessionDetail(rows.getFirst(),
                jdbc.queryForList("SELECT t.TABLE_ID, t.TABLE_NUMBER, t.AREA, t.CAPACITY FROM SESSION_TABLES st "
                        + "JOIN RESTAURANT_TABLES t ON t.TABLE_ID=st.TABLE_ID WHERE st.SESSION_ID=? ORDER BY t.AREA,t.TABLE_NUMBER", id),
                jdbc.queryForList("SELECT ORDER_ID, ORDER_TIME, STATUS, NOTE FROM ORDERS WHERE SESSION_ID=? ORDER BY ORDER_TIME DESC", id),
                jdbc.queryForList("SELECT BILL_ID, STATUS, PAYMENT_STATUS, FINAL_AMOUNT FROM BILLS WHERE SESSION_ID=? ORDER BY BILL_ID DESC", id));
    }

    public List<Map<String, Object>> recent(boolean active) {
        return jdbc.queryForList("SELECT s.SESSION_ID, s.RESERVATION_ID, s.NUMBER_OF_PEOPLE, s.START_TIME, s.END_TIME, "
                + "s.STATUS, e.FULL_NAME EMPLOYEE_NAME, "
                + "(SELECT LISTAGG(t.TABLE_NUMBER, ', ') WITHIN GROUP (ORDER BY t.TABLE_NUMBER) "
                + "FROM SESSION_TABLES st JOIN RESTAURANT_TABLES t ON t.TABLE_ID=st.TABLE_ID "
                + "WHERE st.SESSION_ID=s.SESSION_ID) TABLE_NAMES, "
                + "(SELECT COUNT(*) FROM ORDERS o WHERE o.SESSION_ID=s.SESSION_ID) ORDER_COUNT, "
                + "(SELECT b.PAYMENT_STATUS FROM BILLS b WHERE b.SESSION_ID=s.SESSION_ID) PAYMENT_STATUS "
                + "FROM SERVICE_SESSIONS s JOIN EMPLOYEES e ON e.EMPLOYEE_ID=s.EMPLOYEE_ID "
                + "WHERE s.STATUS " + (active ? "='ACTIVE'" : "<>'ACTIVE'")
                + " ORDER BY s.SESSION_ID DESC FETCH FIRST 30 ROWS ONLY");
    }

    @Transactional
    public void close(long id) {
        List<Map<String, Object>> rows = jdbc.queryForList("SELECT RESERVATION_ID, STATUS FROM SERVICE_SESSIONS "
                + "WHERE SESSION_ID=? FOR UPDATE", id);
        if (rows.isEmpty()) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy phiên phục vụ.");
        Map<String, Object> session = rows.getFirst();
        if (!"ACTIVE".equals(session.get("STATUS"))) throw new SessionConflictException("Phiên không còn hoạt động.");
        List<Map<String, Object>> bills = jdbc.queryForList("SELECT BILL_ID, STATUS, PAYMENT_STATUS, FINAL_AMOUNT FROM BILLS "
                + "WHERE SESSION_ID=? FOR UPDATE", id);
        if (bills.size() != 1 || !"ISSUED".equals(bills.getFirst().get("STATUS"))
                || !"PAID".equals(bills.getFirst().get("PAYMENT_STATUS")))
            throw new SessionConflictException("Chỉ đóng phiên sau khi hóa đơn đã phát hành và thanh toán đầy đủ.");
        BigDecimal received = jdbc.queryForObject("SELECT COALESCE(SUM(AMOUNT), 0) FROM PAYMENTS "
                + "WHERE BILL_ID=? AND PAYMENT_STATUS='SUCCESS'", BigDecimal.class, bills.getFirst().get("BILL_ID"));
        BigDecimal due = (BigDecimal) bills.getFirst().get("FINAL_AMOUNT");
        if (received == null || received.compareTo(due) < 0)
            throw new SessionConflictException("Số tiền thanh toán thành công chưa đủ để đóng phiên.");
        jdbc.update("UPDATE SERVICE_SESSIONS SET STATUS='CLOSED', END_TIME=SYSTIMESTAMP "
                + "WHERE SESSION_ID=? AND STATUS='ACTIVE'", id);
        Object reservationId = session.get("RESERVATION_ID");
        if (reservationId != null) {
            int changed = jdbc.update("UPDATE RESERVATIONS SET STATUS='COMPLETED', UPDATED_AT=SYSTIMESTAMP "
                    + "WHERE RESERVATION_ID=? AND STATUS='CHECKED_IN'", reservationId);
            if (changed != 1) throw new SessionConflictException("Đặt bàn không ở trạng thái đã nhận khách.");
        }
    }

    private Map<String, Object> reservation(long id, boolean lock) {
        List<Map<String, Object>> rows = jdbc.queryForList("SELECT RESERVATION_ID, STATUS, NUMBER_OF_PEOPLE, EXPECTED_END_TIME "
                + "FROM RESERVATIONS WHERE RESERVATION_ID=?" + (lock ? " FOR UPDATE" : ""), id);
        if (rows.isEmpty()) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy đặt bàn.");
        return rows.getFirst();
    }

    private static boolean canAssignOthers(Authentication authentication) {
        return authentication != null && authentication.getAuthorities().stream().anyMatch(authority ->
                Set.of("ROLE_ADMIN", "ROLE_MANAGER").contains(authority.getAuthority()));
    }
}
