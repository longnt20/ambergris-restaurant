package com.ambergris.ambergris.service;

import java.util.Map;

import com.ambergris.ambergris.dto.CustomerForm;
import org.springframework.dao.EmptyResultDataAccessException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class CustomerService {
    public static class DuplicateContactException extends RuntimeException {
        private final String field;
        public DuplicateContactException(String field) { this.field = field; }
        public String field() { return field; }
    }

    private final JdbcTemplate jdbc;
    public CustomerService(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    public CustomerForm find(long id) {
        try {
            Map<String, Object> row = jdbc.queryForMap(
                    "SELECT FULL_NAME, PHONE, EMAIL FROM CUSTOMERS WHERE CUSTOMER_ID = ?", id);
            CustomerForm form = new CustomerForm();
            form.setFullName((String) row.get("FULL_NAME"));
            form.setPhone((String) row.get("PHONE"));
            form.setEmail((String) row.get("EMAIL"));
            return form;
        } catch (EmptyResultDataAccessException ex) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Khách hàng không tồn tại");
        }
    }

    @Transactional
    public void create(CustomerForm form) {
        checkUnique(form, null);
        jdbc.update("INSERT INTO CUSTOMERS (FULL_NAME, PHONE, EMAIL) VALUES (?, ?, ?)",
                form.getFullName().trim(), optional(form.getPhone()), optional(form.getEmail()));
    }

    @Transactional
    public void update(long id, CustomerForm form) {
        checkUnique(form, id);
        int affected = jdbc.update("UPDATE CUSTOMERS SET FULL_NAME = ?, PHONE = ?, EMAIL = ? WHERE CUSTOMER_ID = ?",
                form.getFullName().trim(), optional(form.getPhone()), optional(form.getEmail()), id);
        if (affected == 0) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Khách hàng không tồn tại");
    }

    @Transactional
    public void setActive(long id, boolean active) {
        int affected = jdbc.update("UPDATE CUSTOMERS SET IS_ACTIVE = ? WHERE CUSTOMER_ID = ?", active ? 1 : 0, id);
        if (affected == 0) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Khách hàng không tồn tại");
    }

    private void checkUnique(CustomerForm form, Long excludeId) {
        String phone = optional(form.getPhone());
        if (phone != null && count("PHONE", phone, excludeId) > 0) throw new DuplicateContactException("phone");
        String email = optional(form.getEmail());
        if (email != null && count("EMAIL", email, excludeId) > 0) throw new DuplicateContactException("email");
    }

    private long count(String column, String value, Long excludeId) {
        String sql = "SELECT COUNT(*) FROM CUSTOMERS WHERE " + column + " = ?";
        Long result = excludeId == null ? jdbc.queryForObject(sql, Long.class, value)
                : jdbc.queryForObject(sql + " AND CUSTOMER_ID <> ?", Long.class, value, excludeId);
        return result == null ? 0 : result;
    }

    private static String optional(String value) { return value == null || value.isBlank() ? null : value.trim(); }
}
