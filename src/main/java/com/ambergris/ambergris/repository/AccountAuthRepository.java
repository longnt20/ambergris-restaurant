package com.ambergris.ambergris.repository;

import java.util.List;
import java.util.Map;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class AccountAuthRepository {
    public record StateRow(String role, String hash, int userActive, int employeeActive) {}

    private final JdbcTemplate jdbc;
    public AccountAuthRepository(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    public List<StateRow> state(String username) {
        return jdbc.query("SELECT u.APP_ROLE,u.PASSWORD_HASH,u.IS_ACTIVE USER_ACTIVE,e.IS_ACTIVE EMPLOYEE_ACTIVE "
                        + "FROM APP_USERS u JOIN EMPLOYEES e ON e.EMPLOYEE_ID=u.EMPLOYEE_ID WHERE UPPER(u.USERNAME)=UPPER(?)",
                (rs, n) -> new StateRow(rs.getString("APP_ROLE"), rs.getString("PASSWORD_HASH"),
                        rs.getInt("USER_ACTIVE"), rs.getInt("EMPLOYEE_ACTIVE")), username);
    }

    public int resetExistingActiveAccount(String username, String hash) {
        return jdbc.update("UPDATE APP_USERS u SET PASSWORD_HASH = ? "
                        + "WHERE UPPER(u.USERNAME) = UPPER(?) AND u.IS_ACTIVE = 1 "
                        + "AND u.APP_ROLE IN ('ADMIN','MANAGER','WAITER','CASHIER') "
                        + "AND EXISTS (SELECT 1 FROM EMPLOYEES e "
                        + "WHERE e.EMPLOYEE_ID = u.EMPLOYEE_ID AND e.IS_ACTIVE = 1)",
                hash, username);
    }

    public List<String> userColumns() { return columns("APP_USERS"); }
    public List<String> employeeColumns() { return columns("EMPLOYEES"); }

    public List<Map<String, Object>> users(String loginColumn, String passwordColumn, String roleColumn,
                                            String activeColumn, String employeeColumn, String username) {
        return jdbc.queryForList("SELECT " + identifier(loginColumn) + ", " + identifier(passwordColumn) + ", "
                + identifier(roleColumn) + ", " + identifier(activeColumn) + ", " + identifier(employeeColumn)
                + " FROM APP_USERS WHERE UPPER(" + identifier(loginColumn) + ") = UPPER(?)", username);
    }

    public List<Map<String, Object>> employees(String keyColumn, String statusColumn, String nameColumn, Object id) {
        String key = identifier(keyColumn);
        String selected = statusColumn == null ? key : identifier(statusColumn);
        if (nameColumn != null) selected += ", " + identifier(nameColumn);
        return jdbc.queryForList("SELECT " + selected + " FROM EMPLOYEES WHERE " + key + " = ?", id);
    }

    private List<String> columns(String table) {
        return jdbc.queryForList("SELECT column_name FROM user_tab_columns WHERE table_name = ?", String.class, table);
    }

    private static String identifier(String column) {
        if (column == null || !column.matches("[A-Z][A-Z0-9_]*"))
            throw new IllegalStateException("Invalid schema identifier");
        return column;
    }
}
