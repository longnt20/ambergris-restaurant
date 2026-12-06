package com.ambergris.ambergris.service;

import com.ambergris.ambergris.dto.CategoryForm;
import com.ambergris.ambergris.repository.CategoryRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class CategoryService {
    private final CategoryRepository categories;

    public CategoryService(CategoryRepository categories) { this.categories = categories; }

    public CategoryForm find(long id) {
        var row = categories.find(id).orElseThrow(
                () -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Danh mục không tồn tại"));
        CategoryForm form = new CategoryForm();
        form.setCategoryName(row.name());
        form.setDescription(row.description());
        return form;
    }

    @Transactional
    public void create(CategoryForm form) {
        categories.create(form.getCategoryName().trim(), optional(form.getDescription()));
    }

    @Transactional
    public void update(long id, CategoryForm form) {
        int affected = categories.update(id, form.getCategoryName().trim(), optional(form.getDescription()));
        if (affected == 0) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Danh mục không tồn tại");
    }

    @Transactional
    public void setActive(long id, boolean active) {
        if (!categories.lock(id)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Danh mục không tồn tại");
        }
        if (!active) {
            Long activeItems = categories.countActiveItems(id);
            if (activeItems != null && activeItems > 0) {
                throw new IllegalStateException("Danh mục còn món đang kinh doanh; hãy xử lý món trước khi ngừng danh mục.");
            }
        }
        categories.setActive(id, active);
    }

    private static String optional(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
