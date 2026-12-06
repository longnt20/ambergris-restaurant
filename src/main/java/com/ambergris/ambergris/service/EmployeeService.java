package com.ambergris.ambergris.service;

import com.ambergris.ambergris.dto.EmployeeForm;
import java.sql.Date;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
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
    private final JdbcTemplate jdbc;
    public EmployeeService(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    public EmployeePage list(String query, String position, String status, int requestedPage) {
        String search = query == null ? "" : query.trim();
        if (search.length() > 80) search = search.substring(0, 80);
        String role = position == null ? "" : position.trim().toUpperCase(Locale.ROOT);
        if (!List.of("", "ADMIN", "MANAGER", "WAITER", "CASHIER", "KITCHEN").contains(role)) role = "";
        String state = status == null ? "" : status.trim().toUpperCase(Locale.ROOT);
        if (!List.of("", "ACTIVE", "INACTIVE").contains(state)) state = "";
        StringBuilder where = new StringBuilder(" WHERE 1=1");
        List<Object> args = new ArrayList<>();
        if (!search.isBlank()) {
            where.append(" AND (UPPER(e.FULL_NAME) LIKE ? OR e.PHONE LIKE ? OR TO_CHAR(e.EMPLOYEE_ID) LIKE ?)");
            args.add("%" + search.toUpperCase(Locale.ROOT) + "%"); args.add("%" + search + "%"); args.add("%" + search + "%");
        }
        if (!role.isBlank()) { where.append(" AND e.POSITION=?"); args.add(role); }
        if ("ACTIVE".equals(state)) where.append(" AND e.IS_ACTIVE=1");
        if ("INACTIVE".equals(state)) where.append(" AND e.IS_ACTIVE=0");
        String from = " FROM EMPLOYEES e LEFT JOIN APP_USERS u ON u.EMPLOYEE_ID=e.EMPLOYEE_ID";
        Long total = jdbc.queryForObject("SELECT COUNT(*)" + from + where, Long.class, args.toArray());
        long count = total == null ? 0 : total;
        int pages = Math.max(1, (int) Math.ceil(count / 25.0));
        int page = Math.max(1, Math.min(requestedPage, pages));
        args.add((page - 1) * 25); args.add(25);
        List<EmployeeRow> rows = jdbc.query("SELECT e.EMPLOYEE_ID,e.FULL_NAME,e.PHONE,e.POSITION,e.HIRE_DATE,e.SALARY,u.USERNAME,u.APP_ROLE,e.IS_ACTIVE"
                + from + where + " ORDER BY e.EMPLOYEE_ID DESC OFFSET ? ROWS FETCH NEXT ? ROWS ONLY",
                (rs, n) -> new EmployeeRow(rs.getLong(1), rs.getString(2), rs.getString(3), rs.getString(4),
                        rs.getDate(5).toLocalDate(), rs.getBigDecimal(6), rs.getString(7), rs.getString(8), rs.getInt(9) == 1),
                args.toArray());
        return new EmployeePage(rows, count, page, pages);
    }

    public EmployeeForm find(long id) {
        List<Map<String,Object>> rows = jdbc.queryForList("SELECT FULL_NAME,PHONE,EMAIL,HIRE_DATE,SALARY,POSITION FROM EMPLOYEES WHERE EMPLOYEE_ID=?", id);
        if (rows.isEmpty()) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy nhân viên.");
        Map<String,Object> row = rows.getFirst();
        EmployeeForm form = new EmployeeForm();
        form.setFullName((String) row.get("FULL_NAME")); form.setPhone((String) row.get("PHONE"));
        form.setEmail((String) row.get("EMAIL")); form.setHireDate(((Date) row.get("HIRE_DATE")).toLocalDate());
        form.setSalary((java.math.BigDecimal) row.get("SALARY")); form.setPosition((String) row.get("POSITION"));
        return form;
    }

    @Transactional
    public void create(EmployeeForm form) {
        checkUnique(form, null);
        jdbc.update("INSERT INTO EMPLOYEES (FULL_NAME,PHONE,EMAIL,HIRE_DATE,SALARY,POSITION) VALUES (?,?,?,?,?,?)",
                form.getFullName().trim(), optional(form.getPhone()), optional(form.getEmail()), Date.valueOf(form.getHireDate()),
                form.getSalary(), form.getPosition());
    }

    @Transactional
    public void update(long id, EmployeeForm form) {
        lock(id);
        checkUnique(form, id);
        jdbc.update("UPDATE EMPLOYEES SET FULL_NAME=?,PHONE=?,EMAIL=?,HIRE_DATE=?,SALARY=?,POSITION=? WHERE EMPLOYEE_ID=?",
                form.getFullName().trim(), optional(form.getPhone()), optional(form.getEmail()), Date.valueOf(form.getHireDate()),
                form.getSalary(), form.getPosition(), id);
    }

    @Transactional
    public void setActive(long id, boolean active, String actor, boolean adminActor) {
        lock(id);
        jdbc.queryForList("SELECT USER_ID FROM APP_USERS WHERE APP_ROLE='ADMIN' ORDER BY USER_ID FOR UPDATE", Long.class);
        if (!adminActor && isAdminAccount(id))
            throw new EmployeeConflictException("status", "Chỉ ADMIN được thay đổi nhân viên quản trị.");
        if (!active) {
            List<Map<String,Object>> accounts = jdbc.queryForList("SELECT USERNAME,APP_ROLE FROM APP_USERS WHERE EMPLOYEE_ID=? FOR UPDATE", id);
            if (!accounts.isEmpty()) {
                Map<String,Object> account = accounts.getFirst();
                if (String.valueOf(account.get("USERNAME")).equalsIgnoreCase(actor))
                    throw new EmployeeConflictException("status", "Không thể ngừng tài khoản đang sử dụng.");
                if ("ADMIN".equals(account.get("APP_ROLE")) && activeAdminCount() <= 1)
                    throw new EmployeeConflictException("status", "Cần giữ ít nhất một quản trị viên đang hoạt động.");
            }
            Long sessions = jdbc.queryForObject("SELECT COUNT(*) FROM SERVICE_SESSIONS WHERE EMPLOYEE_ID=? AND STATUS='ACTIVE'", Long.class, id);
            if (sessions != null && sessions > 0)
                throw new EmployeeConflictException("status", "Nhân viên đang phụ trách phiên phục vụ; hãy chuyển hoặc đóng phiên trước.");
            jdbc.update("UPDATE APP_USERS SET IS_ACTIVE=0 WHERE EMPLOYEE_ID=?", id);
        }
        jdbc.update("UPDATE EMPLOYEES SET IS_ACTIVE=? WHERE EMPLOYEE_ID=?", active ? 1 : 0, id);
    }

    public boolean isAdminAccount(long id) {
        return count("SELECT COUNT(*) FROM EMPLOYEES e LEFT JOIN APP_USERS u ON u.EMPLOYEE_ID=e.EMPLOYEE_ID "
                + "WHERE e.EMPLOYEE_ID=? AND (e.POSITION='ADMIN' OR u.APP_ROLE='ADMIN')", id) > 0;
    }

    private long count(String sql, Object... args) {
        Long result = jdbc.queryForObject(sql, Long.class, args);
        return result == null ? 0 : result;
    }

    private long activeAdminCount() {
        Long result = jdbc.queryForObject("SELECT COUNT(*) FROM APP_USERS u JOIN EMPLOYEES e ON e.EMPLOYEE_ID=u.EMPLOYEE_ID WHERE u.APP_ROLE='ADMIN' AND u.IS_ACTIVE=1 AND e.IS_ACTIVE=1", Long.class);
        return result == null ? 0 : result;
    }
    private void lock(long id) {
        if (jdbc.queryForList("SELECT EMPLOYEE_ID FROM EMPLOYEES WHERE EMPLOYEE_ID=? FOR UPDATE", Long.class, id).isEmpty())
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy nhân viên.");
    }
    private void checkUnique(EmployeeForm form, Long excluded) {
        unique("PHONE", optional(form.getPhone()), excluded, "phone", "Số điện thoại đã được sử dụng.");
        unique("EMAIL", optional(form.getEmail()), excluded, "email", "Email đã được sử dụng.");
    }
    private void unique(String column, String value, Long excluded, String field, String message) {
        if (value == null) return;
        Long count = excluded == null
                ? jdbc.queryForObject("SELECT COUNT(*) FROM EMPLOYEES WHERE " + column + "=?", Long.class, value)
                : jdbc.queryForObject("SELECT COUNT(*) FROM EMPLOYEES WHERE " + column + "=? AND EMPLOYEE_ID<>?", Long.class, value, excluded);
        if (count != null && count > 0) throw new EmployeeConflictException(field, message);
    }
    private static String optional(String value) { return value == null || value.isBlank() ? null : value.trim(); }
}
