package com.ambergris.ambergris.service;

import com.ambergris.ambergris.exception.ResourceNotFoundException;
import com.ambergris.ambergris.exception.BusinessConflictException;
import com.ambergris.ambergris.exception.OracleConstraint;
import com.ambergris.ambergris.dto.CategoryForm;
import com.ambergris.ambergris.repository.CategoryRepository;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class CategoryService {
    public static class CategoryConflictException extends BusinessConflictException {
        public CategoryConflictException(String field, String message) {
            super("category.conflict", field, message);
        }
    }
    private final CategoryRepository categories;

    public CategoryService(CategoryRepository categories) { this.categories = categories; }

    public CategoryForm find(long id) {
        var row = categories.find(id).orElseThrow(
                () -> new ResourceNotFoundException("Danh mục không tồn tại"));
        CategoryForm form = new CategoryForm();
        form.setCategoryName(row.name());
        form.setDescription(row.description());
        return form;
    }

    @Transactional
    public void create(CategoryForm form) {
        try {
            categories.create(form.getCategoryName().trim(), optional(form.getDescription()));
        } catch (DataIntegrityViolationException ex) {
            if (OracleConstraint.unique(ex, "UQ_MENU_CATEGORY_NAME"))
                throw new CategoryConflictException("categoryName", "Tên danh mục đã tồn tại hoặc không hợp lệ.");
            throw ex;
        }
    }

    @Transactional
    public void update(long id, CategoryForm form) {
        int affected;
        try {
            affected = categories.update(id, form.getCategoryName().trim(), optional(form.getDescription()));
        } catch (DataIntegrityViolationException ex) {
            if (OracleConstraint.unique(ex, "UQ_MENU_CATEGORY_NAME"))
                throw new CategoryConflictException("categoryName", "Tên danh mục đã tồn tại hoặc không hợp lệ.");
            throw ex;
        }
        if (affected == 0) throw new ResourceNotFoundException("Danh mục không tồn tại");
    }

    @Transactional
    public void setActive(long id, boolean active) {
        if (!categories.lock(id)) {
            throw new ResourceNotFoundException("Danh mục không tồn tại");
        }
        if (!active) {
            Long activeItems = categories.countActiveItems(id);
            if (activeItems != null && activeItems > 0) {
                throw new CategoryConflictException("status", "Danh mục còn món đang kinh doanh; hãy xử lý món trước khi ngừng danh mục.");
            }
        }
        categories.setActive(id, active);
    }

    private static String optional(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
