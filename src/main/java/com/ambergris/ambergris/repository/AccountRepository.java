package com.ambergris.ambergris.repository;

import java.sql.PreparedStatement;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.stereotype.Repository;

@Repository
public class AccountRepository {
    public record AccountRow(long id, String username, long employeeId, String employee, String role, boolean active) {}
    public record EmployeeRow(long id, String name, String position) {}
    private record Filter(String where, List<Object> args) {}

    private final JdbcTemplate jdbc;
    public AccountRepository(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    public long count(String search, String role, String state) {
        Filter filter = filter(search, role, state);
        Long result = jdbc.queryForObject("SELECT COUNT(*)" + from() + filter.where(), Long.class,
                filter.args().toArray());
        return result == null ? 0 : result;
    }

    public List<AccountRow> page(String search, String role, String state, int page) {
        Filter filter = filter(search, role, state);
        List<Object> args = new ArrayList<>(filter.args());
        args.add((page - 1) * 25); args.add(25);
        return jdbc.query("SELECT u.USER_ID,u.USERNAME,u.EMPLOYEE_ID,e.FULL_NAME,u.APP_ROLE,u.IS_ACTIVE"
                        + from() + filter.where() + " ORDER BY u.USER_ID DESC OFFSET ? ROWS FETCH NEXT ? ROWS ONLY",
                (rs, n) -> new AccountRow(rs.getLong(1), rs.getString(2), rs.getLong(3),
                        rs.getString(4), rs.getString(5), rs.getInt(6) == 1), args.toArray());
    }

    public List<EmployeeRow> unassignedEmployees() {
        return jdbc.query("SELECT e.EMPLOYEE_ID,e.FULL_NAME,e.POSITION FROM EMPLOYEES e WHERE e.IS_ACTIVE=1 "
                + "AND NOT EXISTS (SELECT 1 FROM APP_USERS u WHERE u.EMPLOYEE_ID=e.EMPLOYEE_ID) ORDER BY e.FULL_NAME",
                (rs, n) -> new EmployeeRow(rs.getLong(1), rs.getString(2), rs.getString(3)));
    }

    public boolean lockActiveEmployee(long id) {
        return !jdbc.queryForList("SELECT EMPLOYEE_ID FROM EMPLOYEES WHERE EMPLOYEE_ID=? AND IS_ACTIVE=1 FOR UPDATE",
                Long.class, id).isEmpty();
    }

    public long countByEmployee(long id) {
        Long result = jdbc.queryForObject("SELECT COUNT(*) FROM APP_USERS WHERE EMPLOYEE_ID=?", Long.class, id);
        return result == null ? 0 : result;
    }

    public long countByUsername(String username) {
        Long result = jdbc.queryForObject("SELECT COUNT(*) FROM APP_USERS WHERE UPPER(USERNAME)=UPPER(?)",
                Long.class, username);
        return result == null ? 0 : result;
    }

    public Long create(long employeeId, String username, String hash, String role) {
        GeneratedKeyHolder key = new GeneratedKeyHolder();
        jdbc.update(connection -> {
            PreparedStatement statement = connection.prepareStatement(
                    "INSERT INTO APP_USERS (EMPLOYEE_ID,USERNAME,PASSWORD_HASH,APP_ROLE,IS_ACTIVE) VALUES (?,?,?,?,0)",
                    new String[]{"USER_ID"});
            statement.setLong(1, employeeId);
            statement.setString(2, username);
            statement.setString(3, hash);
            statement.setString(4, role);
            return statement;
        }, key);
        Number id = key.getKey();
        return id == null ? null : id.longValue();
    }

    public void lockAdminAccounts() {
        jdbc.queryForList("SELECT USER_ID FROM APP_USERS WHERE APP_ROLE='ADMIN' ORDER BY USER_ID FOR UPDATE", Long.class);
    }

    public Optional<Map<String, Object>> lockAccount(long id) {
        return jdbc.queryForList("SELECT u.USERNAME,u.APP_ROLE,u.IS_ACTIVE,e.IS_ACTIVE EMPLOYEE_ACTIVE "
                + "FROM APP_USERS u JOIN EMPLOYEES e ON e.EMPLOYEE_ID=u.EMPLOYEE_ID "
                + "WHERE u.USER_ID=? FOR UPDATE OF u.USER_ID", id).stream().findFirst();
    }

    public long activeAdminCount() {
        Long result = jdbc.queryForObject("SELECT COUNT(*) FROM APP_USERS u JOIN EMPLOYEES e "
                + "ON e.EMPLOYEE_ID=u.EMPLOYEE_ID WHERE u.APP_ROLE='ADMIN' AND u.IS_ACTIVE=1 AND e.IS_ACTIVE=1",
                Long.class);
        return result == null ? 0 : result;
    }

    public void reissue(long id, String hash) {
        jdbc.update("UPDATE APP_USERS SET PASSWORD_HASH=?,IS_ACTIVE=0 WHERE USER_ID=?", hash, id);
    }

    public Optional<Map<String, Object>> invitePreview(long id) {
        return jdbc.queryForList("SELECT u.USERNAME,u.PASSWORD_HASH,u.APP_ROLE,u.IS_ACTIVE,e.EMPLOYEE_ID,e.FULL_NAME,e.EMAIL,e.PHONE,e.IS_ACTIVE EMPLOYEE_ACTIVE "
                + "FROM APP_USERS u JOIN EMPLOYEES e ON e.EMPLOYEE_ID=u.EMPLOYEE_ID WHERE u.USER_ID=?", id)
                .stream().findFirst();
    }

    public Optional<Map<String, Object>> lockActivation(long id) {
        return jdbc.queryForList("SELECT u.PASSWORD_HASH,u.IS_ACTIVE,e.IS_ACTIVE EMPLOYEE_ACTIVE "
                + "FROM APP_USERS u JOIN EMPLOYEES e ON e.EMPLOYEE_ID=u.EMPLOYEE_ID "
                + "WHERE u.USER_ID=? FOR UPDATE OF u.USER_ID", id).stream().findFirst();
    }

    public int activate(long id, String currentHash, String newHash) {
        return jdbc.update("UPDATE APP_USERS SET PASSWORD_HASH=?,IS_ACTIVE=1 "
                + "WHERE USER_ID=? AND IS_ACTIVE=0 AND PASSWORD_HASH=?", newHash, id, currentHash);
    }

    public void changeRole(long id, String role) {
        jdbc.update("UPDATE APP_USERS SET APP_ROLE=? WHERE USER_ID=?", role, id);
    }

    public void lock(long id) {
        jdbc.update("UPDATE APP_USERS SET IS_ACTIVE=0 WHERE USER_ID=?", id);
    }

    private static String from() { return " FROM APP_USERS u JOIN EMPLOYEES e ON e.EMPLOYEE_ID=u.EMPLOYEE_ID"; }
    private static Filter filter(String search, String role, String state) {
        StringBuilder where = new StringBuilder(" WHERE 1=1");
        List<Object> args = new ArrayList<>();
        if (!search.isBlank()) {
            where.append(" AND (UPPER(u.USERNAME) LIKE ? OR UPPER(e.FULL_NAME) LIKE ?)");
            args.add("%" + search.toUpperCase(Locale.ROOT) + "%");
            args.add("%" + search.toUpperCase(Locale.ROOT) + "%");
        }
        if (!role.isBlank()) { where.append(" AND u.APP_ROLE=?"); args.add(role); }
        if ("ACTIVE".equals(state)) where.append(" AND u.IS_ACTIVE=1");
        if ("INACTIVE".equals(state)) where.append(" AND u.IS_ACTIVE=0");
        return new Filter(where.toString(), args);
    }
}
