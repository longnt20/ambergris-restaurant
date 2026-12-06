package com.ambergris.ambergris.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class CategoryRepository {
    public record CategoryRow(String name, String description) {}

    private final JdbcTemplate jdbc;

    public CategoryRepository(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    public Optional<CategoryRow> find(long id) {
        List<CategoryRow> rows = jdbc.query(
                "SELECT CATEGORY_NAME, DESCRIPTION FROM MENU_CATEGORIES WHERE CATEGORY_ID = ?",
                (rs, rowNum) -> new CategoryRow(rs.getString("CATEGORY_NAME"), rs.getString("DESCRIPTION")), id);
        return rows.stream().findFirst();
    }

    public void create(String name, String description) {
        jdbc.update("INSERT INTO MENU_CATEGORIES (CATEGORY_NAME, DESCRIPTION) VALUES (?, ?)", name, description);
    }

    public int update(long id, String name, String description) {
        return jdbc.update("UPDATE MENU_CATEGORIES SET CATEGORY_NAME = ?, DESCRIPTION = ? WHERE CATEGORY_ID = ?",
                name, description, id);
    }

    public boolean lock(long id) {
        return !jdbc.queryForList("SELECT IS_ACTIVE FROM MENU_CATEGORIES WHERE CATEGORY_ID = ? FOR UPDATE",
                Integer.class, id).isEmpty();
    }

    public Long countActiveItems(long id) {
        return jdbc.queryForObject(
                "SELECT COUNT(*) FROM MENU_ITEMS WHERE CATEGORY_ID = ? AND IS_ACTIVE = 1", Long.class, id);
    }

    public void setActive(long id, boolean active) {
        jdbc.update("UPDATE MENU_CATEGORIES SET IS_ACTIVE = ? WHERE CATEGORY_ID = ?", active ? 1 : 0, id);
    }
}
