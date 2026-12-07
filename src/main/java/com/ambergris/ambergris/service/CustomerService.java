package com.ambergris.ambergris.service;

import com.ambergris.ambergris.exception.ResourceNotFoundException;
import com.ambergris.ambergris.exception.BusinessConflictException;
import com.ambergris.ambergris.exception.OracleConstraint;
import com.ambergris.ambergris.dto.CustomerForm;
import com.ambergris.ambergris.repository.CustomerRepository;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class CustomerService {
    public static class DuplicateContactException extends BusinessConflictException {
        public DuplicateContactException(String field) {
            super("customer.duplicate_contact", field, null);
        }
    }

    private final CustomerRepository customers;
    public CustomerService(CustomerRepository customers) { this.customers = customers; }

    public CustomerForm find(long id) {
        var row = customers.find(id).orElseThrow(() ->
                new ResourceNotFoundException("Khách hàng không tồn tại"));
        CustomerForm form = new CustomerForm();
        form.setFullName(row.fullName());
        form.setPhone(row.phone());
        form.setEmail(row.email());
        return form;
    }

    @Transactional
    public void create(CustomerForm form) {
        createReturningId(form);
    }

    @Transactional
    public long createReturningId(CustomerForm form) {
        checkUnique(form, null);
        try {
            Long id = customers.create(form.getFullName().trim(), optional(form.getPhone()), optional(form.getEmail()));
            if (id == null) throw new IllegalStateException("Oracle không trả về mã khách hàng.");
            return id;
        } catch (DataIntegrityViolationException ex) {
            throw contactConflict(ex);
        }
    }

    @Transactional
    public void update(long id, CustomerForm form) {
        checkUnique(form, id);
        int affected;
        try {
            affected = customers.update(id, form.getFullName().trim(), optional(form.getPhone()), optional(form.getEmail()));
        } catch (DataIntegrityViolationException ex) {
            throw contactConflict(ex);
        }
        if (affected == 0) throw new ResourceNotFoundException("Khách hàng không tồn tại");
    }

    @Transactional
    public void setActive(long id, boolean active) {
        int affected = customers.setActive(id, active);
        if (affected == 0) throw new ResourceNotFoundException("Khách hàng không tồn tại");
    }

    private void checkUnique(CustomerForm form, Long excludeId) {
        String phone = optional(form.getPhone());
        if (phone != null && customers.countByPhone(phone, excludeId) > 0) throw new DuplicateContactException("phone");
        String email = optional(form.getEmail());
        if (email != null && customers.countByEmail(email, excludeId) > 0) throw new DuplicateContactException("email");
    }

    private static RuntimeException contactConflict(DataIntegrityViolationException ex) {
        if (OracleConstraint.unique(ex, "UQ_CUSTOMERS_PHONE")) return new DuplicateContactException("phone");
        if (OracleConstraint.unique(ex, "UQ_CUSTOMERS_EMAIL")) return new DuplicateContactException("email");
        return ex;
    }

    private static String optional(String value) { return value == null || value.isBlank() ? null : value.trim(); }
}
