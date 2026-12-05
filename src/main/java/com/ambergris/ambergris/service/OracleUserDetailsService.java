package com.ambergris.ambergris.service;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;

/** Authenticates existing Oracle accounts only; never creates a fallback account. */
@Service
public class OracleUserDetailsService implements UserDetailsService {
    private static final Set<String> ROLES = Set.of("ADMIN", "MANAGER", "WAITER", "CASHIER");
    private final JdbcTemplate jdbc;

    public OracleUserDetailsService(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    @Override
    public UserDetails loadUserByUsername(String username) throws UsernameNotFoundException {
        if (username == null || username.isBlank() || username.length() > 100) throw invalid();
        try {
            List<String> userColumns = columns("APP_USERS");
            String loginColumn = required(userColumns, "USERNAME", "USER_NAME", "LOGIN_NAME");
            String passwordColumn = required(userColumns, "PASSWORD_HASH", "PASS_HASH", "PASSWORD");
            String roleColumn = required(userColumns, "APP_ROLE", "ROLE", "USER_ROLE", "ROLE_CODE");
            String activeColumn = required(userColumns, "IS_ACTIVE", "ACTIVE", "STATUS", "ACCOUNT_STATUS");
            String employeeColumn = required(userColumns, "EMPLOYEE_ID", "EMP_ID");

            List<Map<String, Object>> users = jdbc.queryForList(
                    "SELECT " + loginColumn + ", " + passwordColumn + ", " + roleColumn + ", " + activeColumn + ", " + employeeColumn
                            + " FROM APP_USERS WHERE UPPER(" + loginColumn + ") = UPPER(?)", username.trim());
            if (users.size() != 1) throw invalid();
            Map<String, Object> row = users.get(0);
            String hash = string(row.get(passwordColumn));
            String role = string(row.get(roleColumn)).toUpperCase(Locale.ROOT).replaceFirst("^ROLE_", "");
            if (!active(row.get(activeColumn)) || !ROLES.contains(role) || !hash.matches("^\\$2[aby]\\$.{56}$")) throw invalid();
            Object employeeId = row.get(employeeColumn);
            if (employeeId == null || !employeeActive(employeeId)) throw invalid();
            return new User(string(row.get(loginColumn)), hash, List.of(new SimpleGrantedAuthority("ROLE_" + role)));
        } catch (DataAccessException | IllegalStateException ex) {
            throw invalid();
        }
    }

    private boolean employeeActive(Object id) {
        List<String> fields = columns("EMPLOYEES");
        String key = required(fields, "EMPLOYEE_ID", "EMP_ID");
        String status = optional(fields, "IS_ACTIVE", "ACTIVE", "STATUS", "EMPLOYMENT_STATUS");
        List<Map<String, Object>> rows = jdbc.queryForList("SELECT " + (status == null ? key : status)
                + " FROM EMPLOYEES WHERE " + key + " = ?", id);
        return rows.size() == 1 && (status == null || active(rows.get(0).get(status)));
    }

    private List<String> columns(String table) {
        return jdbc.queryForList("SELECT column_name FROM user_tab_columns WHERE table_name = ?", String.class, table);
    }

    private static String required(List<String> fields, String... candidates) {
        String found = optional(fields, candidates);
        if (found == null) throw new IllegalStateException("Required schema column missing");
        return found;
    }

    private static String optional(List<String> fields, String... candidates) {
        for (String candidate : candidates) if (fields.contains(candidate)) return candidate;
        return null;
    }

    private static boolean active(Object value) {
        if (value instanceof Boolean flag) return flag;
        if (value instanceof Number number) return number.intValue() == 1;
        return value != null && Set.of("1", "Y", "YES", "TRUE", "ACTIVE", "ENABLED", "DANG_HOAT_DONG")
                .contains(value.toString().trim().toUpperCase(Locale.ROOT));
    }

    private static String string(Object value) { return value == null ? "" : value.toString().trim(); }
    private static UsernameNotFoundException invalid() { return new UsernameNotFoundException("Tài khoản không hợp lệ"); }
}
