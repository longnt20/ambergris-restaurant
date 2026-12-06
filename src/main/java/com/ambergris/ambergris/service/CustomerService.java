package com.ambergris.ambergris.service;

import com.ambergris.ambergris.dto.CustomerForm;
import com.ambergris.ambergris.repository.CustomerRepository;
import org.springframework.http.HttpStatus;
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

    private final CustomerRepository customers;
    public CustomerService(CustomerRepository customers) { this.customers = customers; }

    public CustomerForm find(long id) {
        var row = customers.find(id).orElseThrow(() ->
                new ResponseStatusException(HttpStatus.NOT_FOUND, "Khách hàng không tồn tại"));
        CustomerForm form = new CustomerForm();
        form.setFullName(row.fullName());
        form.setPhone(row.phone());
        form.setEmail(row.email());
        return form;
    }

    @Transactional
    public void create(CustomerForm form) {
        checkUnique(form, null);
        customers.create(form.getFullName().trim(), optional(form.getPhone()), optional(form.getEmail()));
    }

    @Transactional
    public void update(long id, CustomerForm form) {
        checkUnique(form, id);
        int affected = customers.update(id, form.getFullName().trim(), optional(form.getPhone()), optional(form.getEmail()));
        if (affected == 0) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Khách hàng không tồn tại");
    }

    @Transactional
    public void setActive(long id, boolean active) {
        int affected = customers.setActive(id, active);
        if (affected == 0) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Khách hàng không tồn tại");
    }

    private void checkUnique(CustomerForm form, Long excludeId) {
        String phone = optional(form.getPhone());
        if (phone != null && customers.countByPhone(phone, excludeId) > 0) throw new DuplicateContactException("phone");
        String email = optional(form.getEmail());
        if (email != null && customers.countByEmail(email, excludeId) > 0) throw new DuplicateContactException("email");
    }

    private static String optional(String value) { return value == null || value.isBlank() ? null : value.trim(); }
}
