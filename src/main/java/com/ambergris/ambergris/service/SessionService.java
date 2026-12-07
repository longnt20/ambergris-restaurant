package com.ambergris.ambergris.service;

import com.ambergris.ambergris.exception.ResourceNotFoundException;
import com.ambergris.ambergris.exception.BusinessConflictException;
import com.ambergris.ambergris.exception.OracleConstraint;
import com.ambergris.ambergris.dto.SessionForm;
import com.ambergris.ambergris.repository.SessionRepository;
import org.springframework.dao.DataIntegrityViolationException;
import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class SessionService {
    public static class SessionConflictException extends BusinessConflictException {
        public SessionConflictException(String message) { super("session.conflict", null, message); }
        public SessionConflictException(String code, String message) { super(code, null, message); }
    }

    public record SessionDetail(Map<String, Object> session, List<Map<String, Object>> tables,
                                List<Map<String, Object>> orders, List<Map<String, Object>> bills) {}

    private final SessionRepository sessions;
    private final ReservationTimingPolicy timing;
    public SessionService(SessionRepository sessions, ReservationTimingPolicy timing) {
        this.sessions = sessions;
        this.timing = timing;
    }

    public List<Map<String, Object>> tables() { return sessions.tables(); }

    public List<Map<String, Object>> employees(Authentication authentication) {
        long ownId = currentEmployeeId(authentication);
        if (!canAssignOthers(authentication)) return sessions.ownEmployee(ownId);
        return sessions.assignableEmployees();
    }

    public long currentEmployeeId(Authentication authentication) {
        if (authentication == null || authentication.getName() == null)
            throw new SessionConflictException("Vui lòng đăng nhập lại.");
        List<Long> ids = sessions.activeEmployeeIdsForUsername(authentication.getName());
        if (ids.size() != 1)
            throw new SessionConflictException("Tài khoản không gắn với nhân viên đang hoạt động.");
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
            form.setTableIds(sessions.reservationTableIds(reservationId));
        }
        return form;
    }

    @Transactional
    public long open(SessionForm form, Authentication authentication) {
        long ownId = currentEmployeeId(authentication);
        if (form.getEmployeeId() == null)
            throw new SessionConflictException("Vui lòng chọn nhân viên phụ trách.");
        if (!canAssignOthers(authentication) && form.getEmployeeId() != ownId)
            throw new SessionConflictException("Bạn chỉ có thể phụ trách phiên của mình.");
        if (sessions.assignableEmployeeCount(form.getEmployeeId()) != 1)
            throw new SessionConflictException("Nhân viên phụ trách không còn hoạt động.");
        if (form.getNumberOfPeople() < 1)
            throw new SessionConflictException("Số khách phải lớn hơn 0.");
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
        List<Map<String, Object>> selected = sessions.lockTables(ordered);
        if (selected.size() != ordered.size()
                || selected.stream().anyMatch(row -> !"ACTIVE".equals(row.get("OPERATIONAL_STATUS"))))
            throw new SessionConflictException("Một số bàn không còn hoạt động.");
        if (selected.stream().anyMatch(row -> !"READY".equals(row.get("TURNOVER_STATUS"))))
            throw new SessionConflictException("Bàn đang dọn; hãy xác nhận bàn đã sẵn sàng trước khi nhận khách.");
        int capacity = selected.stream().mapToInt(row -> ((Number) row.get("CAPACITY")).intValue()).sum();
        if (capacity < form.getNumberOfPeople())
            throw new SessionConflictException("Sức chứa các bàn không đủ cho số khách.");

        for (long id : ordered) {
            if (sessions.activeSessionCount(id) > 0)
                throw new SessionConflictException("Bàn " + id + " đang phục vụ.");
            if (sessions.bookedCount(id, Timestamp.valueOf(timing.protectedEnd(form.getExpectedEndTime())), form.getReservationId()) > 0)
                throw new SessionConflictException("Bàn " + id + " đã có lịch đặt trong thời gian phục vụ dự kiến.");
        }

        Long sessionId;
        try {
            sessionId = sessions.create(form.getReservationId(), form.getEmployeeId(), form.getNumberOfPeople(),
                    form.getExpectedEndTime());
        } catch (DataIntegrityViolationException ex) {
            if (OracleConstraint.unique(ex, "UQ_SESSION_RESERVATION"))
                throw new SessionConflictException("session.reservation_taken", "Đặt bàn đã được nhận khách hoặc không còn hiệu lực.");
            throw ex;
        }
        if (sessionId == null) throw new IllegalStateException("Oracle không trả về mã phiên.");
        for (long tableId : ordered) sessions.addTable(sessionId, tableId);
        if (form.getReservationId() != null && sessions.checkInReservation(form.getReservationId()) != 1)
            throw new SessionConflictException("Đặt bàn đã thay đổi trạng thái. Vui lòng tải lại.");
        return sessionId;
    }

    public SessionDetail detail(long id) {
        Map<String, Object> row = sessions.detail(id).orElseThrow(() -> sessionNotFound());
        return new SessionDetail(row, sessions.detailTables(id), sessions.orders(id), sessions.bills(id));
    }

    public List<Map<String, Object>> recent(boolean active) { return sessions.recent(active); }

    @Transactional
    public void close(long id) {
        Map<String, Object> session = sessions.lockSession(id).orElseThrow(() -> sessionNotFound());
        if (!"ACTIVE".equals(session.get("STATUS")))
            throw new SessionConflictException("Phiên không còn hoạt động.");
        List<Map<String, Object>> bills = sessions.lockBills(id);
        if (bills.size() != 1 || !"ISSUED".equals(bills.getFirst().get("STATUS"))
                || !"PAID".equals(bills.getFirst().get("PAYMENT_STATUS")))
            throw new SessionConflictException("Chỉ đóng phiên sau khi hóa đơn đã phát hành và thanh toán đầy đủ.");
        BigDecimal received = sessions.received(((Number) bills.getFirst().get("BILL_ID")).longValue());
        BigDecimal due = (BigDecimal) bills.getFirst().get("FINAL_AMOUNT");
        if (received == null || received.compareTo(due) < 0)
            throw new SessionConflictException("Số tiền thanh toán thành công chưa đủ để đóng phiên.");
        sessions.close(id);
        sessions.markTablesCleaning(id);
        Object reservationId = session.get("RESERVATION_ID");
        if (reservationId != null && sessions.completeReservation(((Number) reservationId).longValue()) != 1)
            throw new SessionConflictException("Đặt bàn không ở trạng thái đã nhận khách.");
    }

    private Map<String, Object> reservation(long id, boolean lock) {
        return sessions.reservation(id, lock).orElseThrow(() ->
                new ResourceNotFoundException("Không tìm thấy đặt bàn."));
    }

    private static ResourceNotFoundException sessionNotFound() {
        return new ResourceNotFoundException("Không tìm thấy phiên phục vụ.");
    }

    private static boolean canAssignOthers(Authentication authentication) {
        return authentication != null && authentication.getAuthorities().stream().anyMatch(authority ->
                Set.of("ROLE_ADMIN", "ROLE_MANAGER").contains(authority.getAuthority()));
    }
}
