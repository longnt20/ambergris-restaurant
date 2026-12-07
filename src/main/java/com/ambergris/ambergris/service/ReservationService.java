package com.ambergris.ambergris.service;

import com.ambergris.ambergris.exception.ResourceNotFoundException;
import com.ambergris.ambergris.exception.BusinessConflictException;
import com.ambergris.ambergris.dto.ReservationForm;
import com.ambergris.ambergris.dto.CustomerForm;
import com.ambergris.ambergris.repository.ReservationRepository;
import jakarta.validation.Validator;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ReservationService {
    public record ReservationRow(long id, String customer, String phone, LocalDateTime arrival,
                                 int people, String tables, String status) {}
    public record ReservationPage(List<ReservationRow> rows, int page, int pages, long count) {}
    public static class ReservationConflictException extends BusinessConflictException {
        public ReservationConflictException(String message) { super("reservation.conflict", null, message); }
        public ReservationConflictException(String field, String message) { super("reservation.conflict", field, message); }
    }

    private final ReservationRepository reservations;
    private final CustomerService customers;
    private final Validator validator;
    private final ReservationTimingPolicy timing;
    public ReservationService(ReservationRepository reservations, CustomerService customers, Validator validator,
                              ReservationTimingPolicy timing) {
        this.reservations = reservations;
        this.customers = customers;
        this.validator = validator;
        this.timing = timing;
    }

    public List<Map<String, Object>> customers() { return reservations.customers(); }
    public List<Map<String, Object>> tables() { return reservations.tables(); }
    public int turnoverMinutes() { return timing.turnoverMinutes(); }

    public ReservationPage list(LocalDate date, String status, int requestedPage) {
        String state = status == null ? "" : status.trim().toUpperCase(java.util.Locale.ROOT);
        if (!List.of("", "PENDING", "CONFIRMED", "CHECKED_IN", "COMPLETED", "CANCELLED", "NO_SHOW").contains(state)) state = "";
        long count = reservations.count(date, state);
        int pages = Math.max(1, (int) Math.ceil(count / 25.0));
        int page = Math.max(1, Math.min(requestedPage, pages));
        List<ReservationRow> rows = reservations.page(date, state, page).stream()
                .map(row -> new ReservationRow(row.id(), row.customer(), row.phone(), row.arrival(),
                        row.people(), row.tables(), row.status())).toList();
        return new ReservationPage(rows, page, pages, count);
    }

    public ReservationForm find(long id) {
        var row = reservations.find(id).orElseThrow(() -> notFound());
        ReservationForm form = new ReservationForm();
        form.setCustomerId(row.customerId());
        form.setArrivalTime(row.arrival().truncatedTo(ChronoUnit.MINUTES));
        form.setExpectedEndTime(row.expectedEnd().truncatedTo(ChronoUnit.MINUTES));
        form.setNumberOfPeople(row.people());
        form.setNote(row.note());
        form.setTableIds(reservations.tableIds(id));
        return form;
    }

    @Transactional
    public long create(ReservationForm form) {
        return createWithStatus(form, "PENDING");
    }

    @Transactional
    public long createConfirmed(ReservationForm form) {
        return createWithStatus(form, "CONFIRMED");
    }

    private long createWithStatus(ReservationForm form, String status) {
        long customerId = resolveCustomer(form);
        validate(form, null, customerId);
        Long id = reservations.create(customerId, form.getArrivalTime(), form.getExpectedEndTime(),
                form.getNumberOfPeople(), form.getNote(), status);
        if (id == null) throw new IllegalStateException("Oracle không trả về mã đặt bàn.");
        for (Long tableId : form.getTableIds().stream().distinct().toList()) reservations.addTable(id, tableId);
        return id;
    }

    @Transactional
    public void update(long id, ReservationForm form) {
        String status = statusForUpdate(id);
        if (!List.of("PENDING", "CONFIRMED").contains(status))
            throw new ReservationConflictException("Chỉ có thể sửa đặt bàn đang chờ hoặc đã xác nhận.");
        if (form.getCustomerId() == null)
            throw new ReservationConflictException("customerId", "Vui lòng chọn khách hàng.");
        validate(form, id, form.getCustomerId());
        reservations.update(id, form.getCustomerId(), form.getArrivalTime(), form.getExpectedEndTime(),
                form.getNumberOfPeople(), form.getNote());
        reservations.removeTables(id);
        for (Long tableId : form.getTableIds().stream().distinct().toList()) reservations.addTable(id, tableId);
    }

    @Transactional
    public void changeStatus(long id, String target) {
        String current = statusForUpdate(id);
        boolean allowed = ("PENDING".equals(current) && List.of("CONFIRMED", "CANCELLED").contains(target))
                || ("CONFIRMED".equals(current) && "CANCELLED".equals(target));
        if (!allowed) throw new ReservationConflictException("Không thể chuyển trạng thái đặt bàn này.");
        reservations.changeStatus(id, target);
    }

    private String statusForUpdate(long id) { return reservations.lockStatus(id).orElseThrow(() -> notFound()); }
    private static ResourceNotFoundException notFound() {
        return new ResourceNotFoundException("Không tìm thấy đặt bàn.");
    }

    private long resolveCustomer(ReservationForm form) {
        if ("EXISTING".equals(form.getCustomerMode())) {
            if (form.getCustomerId() == null)
                throw new ReservationConflictException("customerId", "Vui lòng chọn khách hàng.");
            return form.getCustomerId();
        }
        if (!"NEW".equals(form.getCustomerMode()))
            throw new ReservationConflictException("customerMode", "Vui lòng chọn loại khách hàng hợp lệ.");
        CustomerForm customer = new CustomerForm();
        customer.setFullName(form.getNewCustomerName());
        customer.setPhone(form.getNewCustomerPhone());
        customer.setEmail(form.getNewCustomerEmail());
        var violations = validator.validate(customer);
        if (!violations.isEmpty()) {
            var violation = violations.iterator().next();
            String property = violation.getPropertyPath().toString();
            String field = switch (property) {
                case "phone" -> "newCustomerPhone";
                case "email" -> "newCustomerEmail";
                default -> "newCustomerName";
            };
            throw new ReservationConflictException(field, violation.getMessage());
        }
        try {
            return customers.createReturningId(customer);
        } catch (CustomerService.DuplicateContactException ex) {
            String field = "phone".equals(ex.field()) ? "newCustomerPhone" : "newCustomerEmail";
            throw new ReservationConflictException(field, "phone".equals(ex.field())
                    ? "Số điện thoại đã được sử dụng. Hãy tìm khách cũ theo số này."
                    : "Email đã được sử dụng. Hãy tìm khách cũ theo email này.");
        }
    }

    private void validate(ReservationForm form, Long excludedId, long customerId) {
        if (form.getArrivalTime() == null || form.getExpectedEndTime() == null
                || !form.getExpectedEndTime().isAfter(form.getArrivalTime()))
            throw new ReservationConflictException("Giờ kết thúc phải sau giờ đến.");
        if (form.getArrivalTime().isBefore(LocalDateTime.now()))
            throw new ReservationConflictException("Giờ đến phải ở tương lai.");
        if (form.getTableIds() == null || form.getTableIds().isEmpty()
                || form.getTableIds().stream().anyMatch(java.util.Objects::isNull))
            throw new ReservationConflictException("Vui lòng chọn ít nhất một bàn.");
        if (form.getTableIds().stream().distinct().count() != form.getTableIds().size())
            throw new ReservationConflictException("Có bàn được chọn nhiều lần.");

        List<Map<String, Object>> selected = reservations.lockTables(form.getTableIds());
        if (selected.size() != form.getTableIds().size()
                || selected.stream().anyMatch(row -> !"ACTIVE".equals(row.get("OPERATIONAL_STATUS"))))
            throw new ReservationConflictException("Một số bàn không còn hoạt động.");
        int capacity = selected.stream().mapToInt(row -> ((Number) row.get("CAPACITY")).intValue()).sum();
        if (form.getNumberOfPeople() < 1 || capacity < form.getNumberOfPeople())
            throw new ReservationConflictException("Sức chứa các bàn đã chọn không đủ cho số khách.");
        if (reservations.activeCustomerCount(customerId) != 1)
            throw new ReservationConflictException("Khách hàng không còn hoạt động.");

        for (Long tableId : form.getTableIds()) {
            if (reservations.collisionCount(tableId, timing.protectedStart(form.getArrivalTime()),
                    timing.protectedEnd(form.getExpectedEndTime()), excludedId) > 0)
                throw new ReservationConflictException("Bàn " + tableNumber(selected, tableId)
                        + " đã có đặt chỗ trong khoảng thời gian này (bao gồm " + timing.turnoverMinutes()
                        + " phút dọn bàn). Vui lòng chọn bàn hoặc giờ khác.");
            if (reservations.activeSessionOverlapCount(tableId, timing.protectedStart(form.getArrivalTime())) > 0)
                throw new ReservationConflictException("Bàn " + tableNumber(selected, tableId)
                        + " có phiên phục vụ dự kiến trùng lịch. Vui lòng chọn bàn hoặc giờ khác.");
            if (form.getArrivalTime().isBefore(LocalDateTime.now().plusMinutes(timing.turnoverMinutes()))
                    && (reservations.activeSessionCount(tableId) > 0
                    || "CLEANING".equals(selected.stream().filter(row -> ((Number) row.get("TABLE_ID")).longValue() == tableId)
                            .findFirst().orElseThrow().get("TURNOVER_STATUS"))))
                throw new ReservationConflictException("Bàn " + tableNumber(selected, tableId)
                        + " chưa sẵn sàng đón khách vào giờ đã chọn.");
        }
    }

    private static int tableNumber(List<Map<String, Object>> rows, Long id) {
        return rows.stream().filter(row -> ((Number) row.get("TABLE_ID")).longValue() == id)
                .map(row -> ((Number) row.get("TABLE_NUMBER")).intValue()).findFirst().orElse(id.intValue());
    }
}
