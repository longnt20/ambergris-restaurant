package com.ambergris.ambergris.service;

import java.util.Map;

import com.ambergris.ambergris.dto.CategoryForm;
import org.springframework.dao.EmptyResultDataAccessException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class CategoryService {
    private final JdbcTemplate jdbc;

    public CategoryService(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    public CategoryForm find(long id) {
        try {
            Map<String, Object> row = jdbc.queryForMap(
                    "SELECT CATEGORY_NAME, DESCRIPTION FROM MENU_CATEGORIES WHERE CATEGORY_ID = ?", id);
            CategoryForm form = new CategoryForm();
            form.setCategoryName((String) row.get("CATEGORY_NAME"));
            form.setDescription((String) row.get("DESCRIPTION"));
            return form;
        } catch (EmptyResultDataAccessException ex) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Danh mục không tồn tại");
        }
    }

    @Transactional
    public void create(CategoryForm form) {
        jdbc.update("INSERT INTO MENU_CATEGORIES (CATEGORY_NAME, DESCRIPTION) VALUES (?, ?)",
                form.getCategoryName().trim(), optional(form.getDescription()));
    }

    @Transactional
    public void update(long id, CategoryForm form) {
        int affected = jdbc.update("UPDATE MENU_CATEGORIES SET CATEGORY_NAME = ?, DESCRIPTION = ? WHERE CATEGORY_ID = ?",
                form.getCategoryName().trim(), optional(form.getDescription()), id);
        if (affected == 0) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Danh mục không tồn tại");
    }

    @Transactional
    public void setActive(long id, boolean active) {
        try {
            jdbc.queryForObject("SELECT IS_ACTIVE FROM MENU_CATEGORIES WHERE CATEGORY_ID = ? FOR UPDATE", Integer.class, id);
        } catch (EmptyResultDataAccessException ex) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Danh mục không tồn tại");
        }
        if (!active) {
            Long activeItems = jdbc.queryForObject(
                    "SELECT COUNT(*) FROM MENU_ITEMS WHERE CATEGORY_ID = ? AND IS_ACTIVE = 1", Long.class, id);
            if (activeItems != null && activeItems > 0) {
                throw new IllegalStateException("Danh mục còn món đang kinh doanh; hãy xử lý món trước khi ngừng danh mục.");
            }
        }
        jdbc.update("UPDATE MENU_CATEGORIES SET IS_ACTIVE = ? WHERE CATEGORY_ID = ?", active ? 1 : 0, id);
    }

    private static String optional(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
