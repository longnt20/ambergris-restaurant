package com.ambergris.ambergris.repository;

import java.util.Optional;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class CustomerRepository {
    public record CustomerRow(String fullName, String phone, String email) {}

    private final JdbcTemplate jdbc;
    public CustomerRepository(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    public Optional<CustomerRow> find(long id) {
        return jdbc.query("SELECT FULL_NAME, PHONE, EMAIL FROM CUSTOMERS WHERE CUSTOMER_ID = ?",
                (rs, n) -> new CustomerRow(rs.getString(1), rs.getString(2), rs.getString(3)), id)
                .stream().findFirst();
    }

    public Long create(String name, String phone, String email) {
        GeneratedKeyHolder key = new GeneratedKeyHolder();
        jdbc.update(connection -> {
            var statement = connection.prepareStatement(
                    "INSERT INTO CUSTOMERS (FULL_NAME, PHONE, EMAIL) VALUES (?, ?, ?)",
                    new String[]{"CUSTOMER_ID"});
            statement.setString(1, name);
            statement.setString(2, phone);
            statement.setString(3, email);
            return statement;
        }, key);
        Number id = key.getKey();
        return id == null ? null : id.longValue();
    }

    public int update(long id, String name, String phone, String email) {
        return jdbc.update("UPDATE CUSTOMERS SET FULL_NAME = ?, PHONE = ?, EMAIL = ? WHERE CUSTOMER_ID = ?",
                name, phone, email, id);
    }

    public int setActive(long id, boolean active) {
        return jdbc.update("UPDATE CUSTOMERS SET IS_ACTIVE = ? WHERE CUSTOMER_ID = ?", active ? 1 : 0, id);
    }

    public long countByPhone(String phone, Long excludeId) { return count("PHONE", phone, excludeId); }
    public long countByEmail(String email, Long excludeId) { return count("EMAIL", email, excludeId); }

    private long count(String column, String value, Long excludeId) {
        String sql = "SELECT COUNT(*) FROM CUSTOMERS WHERE " + column + " = ?";
        Long result = excludeId == null ? jdbc.queryForObject(sql, Long.class, value)
                : jdbc.queryForObject(sql + " AND CUSTOMER_ID <> ?", Long.class, value, excludeId);
        return result == null ? 0 : result;
    }
}
