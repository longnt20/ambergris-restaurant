package com.ambergris.ambergris.service;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.ArrayList;
import java.util.Locale;

import com.ambergris.ambergris.dto.MenuItemForm;
import org.springframework.dao.EmptyResultDataAccessException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class MenuItemService {
    public record CategoryOption(long id, String name, boolean active) {}
    public record MenuRow(long id, String name, String category, BigDecimal price, String unit,
                          boolean available, boolean active) {}
    public record MenuPage(List<MenuRow> rows, int page, int pages, long count) {}
    private final JdbcTemplate jdbc;

    public MenuItemService(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    public List<CategoryOption> categories() {
        return jdbc.query("SELECT CATEGORY_ID, CATEGORY_NAME, IS_ACTIVE FROM MENU_CATEGORIES ORDER BY CATEGORY_NAME",
                (rs, index) -> new CategoryOption(rs.getLong(1), rs.getString(2), rs.getInt(3) == 1));
    }

    public MenuPage list(String query, Long categoryId, String status, int requestedPage) {
        String search = query == null ? "" : query.trim();
        if (search.length() > 80) search = search.substring(0, 80);
        String state = status == null ? "" : status.trim().toUpperCase(Locale.ROOT);
        if (!List.of("", "ACTIVE", "INACTIVE", "UNAVAILABLE").contains(state)) state = "";
        StringBuilder where = new StringBuilder(" WHERE 1=1");
        List<Object> args = new ArrayList<>();
        if (!search.isBlank()) {
            where.append(" AND (UPPER(i.ITEM_NAME) LIKE ? OR TO_CHAR(i.ITEM_ID) LIKE ?)");
            args.add("%" + search.toUpperCase(Locale.ROOT) + "%"); args.add("%" + search + "%");
        }
        if (categoryId != null) { where.append(" AND i.CATEGORY_ID=?"); args.add(categoryId); }
        if ("ACTIVE".equals(state)) where.append(" AND i.IS_ACTIVE=1 AND i.IS_AVAILABLE=1");
        if ("INACTIVE".equals(state)) where.append(" AND i.IS_ACTIVE=0");
        if ("UNAVAILABLE".equals(state)) where.append(" AND i.IS_ACTIVE=1 AND i.IS_AVAILABLE=0");
        String from = " FROM MENU_ITEMS i JOIN MENU_CATEGORIES c ON c.CATEGORY_ID=i.CATEGORY_ID";
        Long total = jdbc.queryForObject("SELECT COUNT(*)" + from + where, Long.class, args.toArray());
        long count = total == null ? 0 : total;
        int pages = Math.max(1, (int) Math.ceil(count / 25.0));
        int page = Math.max(1, Math.min(requestedPage, pages));
        args.add((page - 1) * 25); args.add(25);
        List<MenuRow> rows = jdbc.query("SELECT i.ITEM_ID,i.ITEM_NAME,c.CATEGORY_NAME,i.CURRENT_PRICE,i.SELLING_UNIT,i.IS_AVAILABLE,i.IS_ACTIVE"
                + from + where + " ORDER BY i.ITEM_ID DESC OFFSET ? ROWS FETCH NEXT ? ROWS ONLY",
                (rs, n) -> new MenuRow(rs.getLong(1), rs.getString(2), rs.getString(3), rs.getBigDecimal(4),
                        rs.getString(5), rs.getInt(6) == 1, rs.getInt(7) == 1), args.toArray());
        return new MenuPage(rows, page, pages, count);
    }

    public MenuItemForm find(long id) {
        try {
            Map<String, Object> row = jdbc.queryForMap("SELECT CATEGORY_ID, ITEM_NAME, DESCRIPTION, CURRENT_PRICE, SELLING_UNIT, IS_AVAILABLE FROM MENU_ITEMS WHERE ITEM_ID = ?", id);
            MenuItemForm form = new MenuItemForm();
            form.setCategoryId(((Number) row.get("CATEGORY_ID")).longValue());
            form.setItemName((String) row.get("ITEM_NAME"));
            form.setDescription((String) row.get("DESCRIPTION"));
            form.setCurrentPrice((BigDecimal) row.get("CURRENT_PRICE"));
            form.setSellingUnit((String) row.get("SELLING_UNIT"));
            form.setAvailable(((Number) row.get("IS_AVAILABLE")).intValue() == 1);
            return form;
        } catch (EmptyResultDataAccessException ex) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Món ăn không tồn tại");
        }
    }

    @Transactional
    public void create(MenuItemForm form) {
        requireActiveCategory(form.getCategoryId());
        jdbc.update("INSERT INTO MENU_ITEMS (CATEGORY_ID, ITEM_NAME, DESCRIPTION, CURRENT_PRICE, SELLING_UNIT, IS_AVAILABLE) VALUES (?, ?, ?, ?, ?, ?)",
                form.getCategoryId(), form.getItemName().trim(), optional(form.getDescription()), form.getCurrentPrice(), form.getSellingUnit(), form.isAvailable() ? 1 : 0);
    }

    @Transactional
    public void update(long id, MenuItemForm form) {
        requireActiveCategory(form.getCategoryId());
        int affected = jdbc.update("UPDATE MENU_ITEMS SET CATEGORY_ID = ?, ITEM_NAME = ?, DESCRIPTION = ?, CURRENT_PRICE = ?, SELLING_UNIT = ?, IS_AVAILABLE = ?, UPDATED_AT = SYSTIMESTAMP WHERE ITEM_ID = ?",
                form.getCategoryId(), form.getItemName().trim(), optional(form.getDescription()), form.getCurrentPrice(), form.getSellingUnit(), form.isAvailable() ? 1 : 0, id);
        if (affected == 0) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Món ăn không tồn tại");
    }

    @Transactional
    public void setActive(long id, boolean active) {
        int affected = jdbc.update("UPDATE MENU_ITEMS SET IS_ACTIVE = ?, UPDATED_AT = SYSTIMESTAMP WHERE ITEM_ID = ?",
                active ? 1 : 0, id);
        if (affected == 0) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Món ăn không tồn tại");
    }

    private void requireActiveCategory(Long id) {
        Long count = jdbc.queryForObject("SELECT COUNT(*) FROM MENU_CATEGORIES WHERE CATEGORY_ID = ? AND IS_ACTIVE = 1", Long.class, id);
        if (count == null || count == 0) throw new IllegalArgumentException("Danh mục không tồn tại hoặc đã ngừng hoạt động.");
    }

    private static String optional(String value) { return value == null || value.isBlank() ? null : value.trim(); }
}
