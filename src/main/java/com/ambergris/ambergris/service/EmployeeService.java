package com.ambergris.ambergris.service;

import com.ambergris.ambergris.dto.EmployeeForm;
import com.ambergris.ambergris.repository.EmployeeRepository;
import java.time.LocalDate;
import java.util.List;
import java.util.Locale;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class EmployeeService {
    public record EmployeeRow(long id, String name, String phone, String position, LocalDate hired,
                              java.math.BigDecimal salary, String username, String role, boolean active) {}
    public record EmployeePage(List<EmployeeRow> rows, long count, int page, int pages) {}
    public static class EmployeeConflictException extends RuntimeException {
        private final String field;
        public EmployeeConflictException(String field, String message) { super(message); this.field = field; }
        public String field() { return field; }
    }

    private final EmployeeRepository employees;
    public EmployeeService(EmployeeRepository employees) { this.employees = employees; }

    public EmployeePage list(String query, String position, String status, int requestedPage) {
        String search = query == null ? "" : query.trim();
        if (search.length() > 80) search = search.substring(0, 80);
        String role = position == null ? "" : position.trim().toUpperCase(Locale.ROOT);
        if (!List.of("", "ADMIN", "MANAGER", "WAITER", "CASHIER", "KITCHEN").contains(role)) role = "";
        String state = status == null ? "" : status.trim().toUpperCase(Locale.ROOT);
        if (!List.of("", "ACTIVE", "INACTIVE").contains(state)) state = "";
        long count = employees.count(search, role, state);
        int pages = Math.max(1, (int) Math.ceil(count / 25.0));
        int page = Math.max(1, Math.min(requestedPage, pages));
        List<EmployeeRow> rows = employees.page(search, role, state, page).stream()
                .map(row -> new EmployeeRow(row.id(), row.name(), row.phone(), row.position(), row.hired(),
                        row.salary(), row.username(), row.role(), row.active())).toList();
        return new EmployeePage(rows, count, page, pages);
    }

    public EmployeeForm find(long id) {
        var row = employees.find(id).orElseThrow(() -> notFound());
        EmployeeForm form = new EmployeeForm();
        form.setFullName(row.name()); form.setPhone(row.phone()); form.setEmail(row.email());
        form.setHireDate(row.hired()); form.setSalary(row.salary()); form.setPosition(row.position());
        return form;
    }

    @Transactional
    public void create(EmployeeForm form) {
        checkUnique(form, null);
        employees.create(form.getFullName().trim(), optional(form.getPhone()), optional(form.getEmail()),
                form.getHireDate(), form.getSalary(), form.getPosition());
    }

    @Transactional
    public void update(long id, EmployeeForm form) {
        lock(id);
        checkUnique(form, id);
        employees.update(id, form.getFullName().trim(), optional(form.getPhone()), optional(form.getEmail()),
                form.getHireDate(), form.getSalary(), form.getPosition());
    }

    @Transactional
    public void setActive(long id, boolean active, String actor, boolean adminActor) {
        lock(id);
        employees.lockAdminAccounts();
        if (!adminActor && isAdminAccount(id))
            throw new EmployeeConflictException("status", "Chỉ ADMIN được thay đổi nhân viên quản trị.");
        if (!active) {
            var account = employees.lockAccount(id);
            if (account.isPresent()) {
                if (account.get().username().equalsIgnoreCase(actor))
                    throw new EmployeeConflictException("status", "Không thể ngừng tài khoản đang sử dụng.");
                if ("ADMIN".equals(account.get().role()) && employees.activeAdminCount() <= 1)
                    throw new EmployeeConflictException("status", "Cần giữ ít nhất một quản trị viên đang hoạt động.");
            }
            if (employees.activeSessionCount(id) > 0)
                throw new EmployeeConflictException("status", "Nhân viên đang phụ trách phiên phục vụ; hãy chuyển hoặc đóng phiên trước.");
            employees.deactivateAccounts(id);
        }
        employees.setActive(id, active);
    }

    public boolean isAdminAccount(long id) { return employees.isAdminAccount(id); }

    private void lock(long id) {
        if (!employees.lock(id)) throw notFound();
    }

    private static ResponseStatusException notFound() {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy nhân viên.");
    }

    private void checkUnique(EmployeeForm form, Long excluded) {
        String phone = optional(form.getPhone());
        if (phone != null && employees.countByPhone(phone, excluded) > 0)
            throw new EmployeeConflictException("phone", "Số điện thoại đã được sử dụng.");
        String email = optional(form.getEmail());
        if (email != null && employees.countByEmail(email, excluded) > 0)
            throw new EmployeeConflictException("email", "Email đã được sử dụng.");
    }

    private static String optional(String value) { return value == null || value.isBlank() ? null : value.trim(); }
}
