package com.ambergris.ambergris.repository;

import java.math.BigDecimal;
import java.sql.Date;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class EmployeeRepository {
    public record EmployeeRow(long id, String name, String phone, String position, LocalDate hired,
                              BigDecimal salary, String username, String role, boolean active) {}
    public record Detail(String name, String phone, String email, LocalDate hired, BigDecimal salary, String position) {}
    public record Account(String username, String role) {}
    private record Filter(String where, List<Object> args) {}

    private final JdbcTemplate jdbc;
    public EmployeeRepository(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    public long count(String search, String role, String state) {
        Filter filter = filter(search, role, state);
        Long result = jdbc.queryForObject("SELECT COUNT(*)" + from() + filter.where(), Long.class,
                filter.args().toArray());
        return result == null ? 0 : result;
    }

    public List<EmployeeRow> page(String search, String role, String state, int page) {
        Filter filter = filter(search, role, state);
        List<Object> args = new ArrayList<>(filter.args());
        args.add((page - 1) * 25); args.add(25);
        return jdbc.query("SELECT e.EMPLOYEE_ID,e.FULL_NAME,e.PHONE,e.POSITION,e.HIRE_DATE,e.SALARY,u.USERNAME,u.APP_ROLE,e.IS_ACTIVE"
                        + from() + filter.where() + " ORDER BY e.EMPLOYEE_ID DESC OFFSET ? ROWS FETCH NEXT ? ROWS ONLY",
                (rs, n) -> new EmployeeRow(rs.getLong(1), rs.getString(2), rs.getString(3), rs.getString(4),
                        rs.getDate(5).toLocalDate(), rs.getBigDecimal(6), rs.getString(7), rs.getString(8), rs.getInt(9) == 1),
                args.toArray());
    }

    public Optional<Detail> find(long id) {
        return jdbc.query("SELECT FULL_NAME,PHONE,EMAIL,HIRE_DATE,SALARY,POSITION FROM EMPLOYEES WHERE EMPLOYEE_ID=?",
                (rs, n) -> new Detail(rs.getString(1), rs.getString(2), rs.getString(3),
                        rs.getDate(4).toLocalDate(), rs.getBigDecimal(5), rs.getString(6)), id).stream().findFirst();
    }

    public void create(String name, String phone, String email, LocalDate hired, BigDecimal salary, String position) {
        jdbc.update("INSERT INTO EMPLOYEES (FULL_NAME,PHONE,EMAIL,HIRE_DATE,SALARY,POSITION) VALUES (?,?,?,?,?,?)",
                name, phone, email, Date.valueOf(hired), salary, position);
    }

    public void update(long id, String name, String phone, String email, LocalDate hired, BigDecimal salary, String position) {
        jdbc.update("UPDATE EMPLOYEES SET FULL_NAME=?,PHONE=?,EMAIL=?,HIRE_DATE=?,SALARY=?,POSITION=? WHERE EMPLOYEE_ID=?",
                name, phone, email, Date.valueOf(hired), salary, position, id);
    }

    public boolean lock(long id) {
        return !jdbc.queryForList("SELECT EMPLOYEE_ID FROM EMPLOYEES WHERE EMPLOYEE_ID=? FOR UPDATE", Long.class, id).isEmpty();
    }

    public void lockAdminAccounts() {
        jdbc.queryForList("SELECT USER_ID FROM APP_USERS WHERE APP_ROLE='ADMIN' ORDER BY USER_ID FOR UPDATE", Long.class);
    }

    public Optional<Account> lockAccount(long id) {
        return jdbc.query("SELECT USERNAME,APP_ROLE FROM APP_USERS WHERE EMPLOYEE_ID=? FOR UPDATE",
                (rs, n) -> new Account(rs.getString(1), rs.getString(2)), id).stream().findFirst();
    }

    public long activeSessionCount(long id) {
        Long result = jdbc.queryForObject("SELECT COUNT(*) FROM SERVICE_SESSIONS WHERE EMPLOYEE_ID=? AND STATUS='ACTIVE'", Long.class, id);
        return result == null ? 0 : result;
    }

    public void deactivateAccounts(long id) {
        jdbc.update("UPDATE APP_USERS SET IS_ACTIVE=0 WHERE EMPLOYEE_ID=?", id);
    }

    public void setActive(long id, boolean active) {
        jdbc.update("UPDATE EMPLOYEES SET IS_ACTIVE=? WHERE EMPLOYEE_ID=?", active ? 1 : 0, id);
    }

    public boolean isAdminAccount(long id) {
        Long result = jdbc.queryForObject("SELECT COUNT(*) FROM EMPLOYEES e LEFT JOIN APP_USERS u ON u.EMPLOYEE_ID=e.EMPLOYEE_ID "
                + "WHERE e.EMPLOYEE_ID=? AND (e.POSITION='ADMIN' OR u.APP_ROLE='ADMIN')", Long.class, id);
        return result != null && result > 0;
    }

    public long activeAdminCount() {
        Long result = jdbc.queryForObject("SELECT COUNT(*) FROM APP_USERS u JOIN EMPLOYEES e ON e.EMPLOYEE_ID=u.EMPLOYEE_ID WHERE u.APP_ROLE='ADMIN' AND u.IS_ACTIVE=1 AND e.IS_ACTIVE=1", Long.class);
        return result == null ? 0 : result;
    }

    public long countByPhone(String value, Long excluded) { return countContact("PHONE", value, excluded); }
    public long countByEmail(String value, Long excluded) { return countContact("EMAIL", value, excluded); }

    private long countContact(String column, String value, Long excluded) {
        Long result = excluded == null
                ? jdbc.queryForObject("SELECT COUNT(*) FROM EMPLOYEES WHERE " + column + "=?", Long.class, value)
                : jdbc.queryForObject("SELECT COUNT(*) FROM EMPLOYEES WHERE " + column + "=? AND EMPLOYEE_ID<>?", Long.class, value, excluded);
        return result == null ? 0 : result;
    }

    private static String from() { return " FROM EMPLOYEES e LEFT JOIN APP_USERS u ON u.EMPLOYEE_ID=e.EMPLOYEE_ID"; }

    private static Filter filter(String search, String role, String state) {
        StringBuilder where = new StringBuilder(" WHERE 1=1");
        List<Object> args = new ArrayList<>();
        if (!search.isBlank()) {
            where.append(" AND (UPPER(e.FULL_NAME) LIKE ? OR e.PHONE LIKE ? OR TO_CHAR(e.EMPLOYEE_ID) LIKE ?)");
            args.add("%" + search.toUpperCase(Locale.ROOT) + "%"); args.add("%" + search + "%"); args.add("%" + search + "%");
        }
        if (!role.isBlank()) { where.append(" AND e.POSITION=?"); args.add(role); }
        if ("ACTIVE".equals(state)) where.append(" AND e.IS_ACTIVE=1");
        if ("INACTIVE".equals(state)) where.append(" AND e.IS_ACTIVE=0");
        return new Filter(where.toString(), args);
    }
}
