package com.ambergris.ambergris.repository;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class MenuItemRepository {
    public record CategoryRow(long id, String name, boolean active) {}
    public record ItemRow(long id, String name, String category, String imageUrl, BigDecimal price, String unit,
                          boolean available, boolean active) {}
    public record ItemDetail(long categoryId, String name, String description, String imageUrl, BigDecimal price,
                             String unit, boolean available) {}

    private final JdbcTemplate jdbc;

    public MenuItemRepository(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    public List<CategoryRow> categories() {
        return jdbc.query("SELECT CATEGORY_ID, CATEGORY_NAME, IS_ACTIVE FROM MENU_CATEGORIES ORDER BY CATEGORY_NAME",
                (rs, index) -> new CategoryRow(rs.getLong(1), rs.getString(2), rs.getInt(3) == 1));
    }

    public long count(String search, Long categoryId, String state) {
        Filter filter = filter(search, categoryId, state);
        Long result = jdbc.queryForObject("SELECT COUNT(*)" + from() + filter.where(), Long.class,
                filter.args().toArray());
        return result == null ? 0 : result;
    }

    public List<ItemRow> page(String search, Long categoryId, String state, int page) {
        Filter filter = filter(search, categoryId, state);
        List<Object> args = new ArrayList<>(filter.args());
        args.add((page - 1) * 25);
        args.add(25);
        return jdbc.query("SELECT i.ITEM_ID,i.ITEM_NAME,c.CATEGORY_NAME,i.IMAGE_URL,i.CURRENT_PRICE,i.SELLING_UNIT,i.IS_AVAILABLE,i.IS_ACTIVE"
                        + from() + filter.where() + " ORDER BY i.ITEM_ID DESC OFFSET ? ROWS FETCH NEXT ? ROWS ONLY",
                (rs, n) -> new ItemRow(rs.getLong(1), rs.getString(2), rs.getString(3), rs.getString(4), rs.getBigDecimal(5),
                        rs.getString(6), rs.getInt(7) == 1, rs.getInt(8) == 1), args.toArray());
    }

    public Optional<ItemDetail> find(long id) {
        return jdbc.query("SELECT CATEGORY_ID, ITEM_NAME, DESCRIPTION, IMAGE_URL, CURRENT_PRICE, SELLING_UNIT, IS_AVAILABLE FROM MENU_ITEMS WHERE ITEM_ID = ?",
                (rs, n) -> new ItemDetail(rs.getLong(1), rs.getString(2), rs.getString(3), rs.getString(4),
                        rs.getBigDecimal(5), rs.getString(6), rs.getInt(7) == 1), id).stream().findFirst();
    }

    public void create(Long categoryId, String name, String description, String imageUrl, BigDecimal price,
                       String unit, boolean available) {
        jdbc.update("INSERT INTO MENU_ITEMS (CATEGORY_ID, ITEM_NAME, DESCRIPTION, IMAGE_URL, CURRENT_PRICE, SELLING_UNIT, IS_AVAILABLE) VALUES (?, ?, ?, ?, ?, ?, ?)",
                categoryId, name, description, imageUrl, price, unit, available ? 1 : 0);
    }

    public int update(long id, Long categoryId, String name, String description, String imageUrl, BigDecimal price,
                      String unit, boolean available) {
        return jdbc.update("UPDATE MENU_ITEMS SET CATEGORY_ID = ?, ITEM_NAME = ?, DESCRIPTION = ?, IMAGE_URL = ?, CURRENT_PRICE = ?, SELLING_UNIT = ?, IS_AVAILABLE = ?, UPDATED_AT = SYSTIMESTAMP WHERE ITEM_ID = ?",
                categoryId, name, description, imageUrl, price, unit, available ? 1 : 0, id);
    }

    public int setActive(long id, boolean active) {
        return jdbc.update("UPDATE MENU_ITEMS SET IS_ACTIVE = ?, UPDATED_AT = SYSTIMESTAMP WHERE ITEM_ID = ?",
                active ? 1 : 0, id);
    }

    public Long countActiveCategory(Long id) {
        return jdbc.queryForObject("SELECT COUNT(*) FROM MENU_CATEGORIES WHERE CATEGORY_ID = ? AND IS_ACTIVE = 1",
                Long.class, id);
    }

    private static String from() {
        return " FROM MENU_ITEMS i JOIN MENU_CATEGORIES c ON c.CATEGORY_ID=i.CATEGORY_ID";
    }

    private static Filter filter(String search, Long categoryId, String state) {
        StringBuilder where = new StringBuilder(" WHERE 1=1");
        List<Object> args = new ArrayList<>();
        if (!search.isBlank()) {
            where.append(" AND (UPPER(i.ITEM_NAME) LIKE ? OR TO_CHAR(i.ITEM_ID) LIKE ?)");
            args.add("%" + search.toUpperCase(java.util.Locale.ROOT) + "%");
            args.add("%" + search + "%");
        }
        if (categoryId != null) { where.append(" AND i.CATEGORY_ID=?"); args.add(categoryId); }
        if ("ACTIVE".equals(state)) where.append(" AND i.IS_ACTIVE=1 AND i.IS_AVAILABLE=1");
        if ("INACTIVE".equals(state)) where.append(" AND i.IS_ACTIVE=0");
        if ("UNAVAILABLE".equals(state)) where.append(" AND i.IS_ACTIVE=1 AND i.IS_AVAILABLE=0");
        return new Filter(where.toString(), args);
    }

    private record Filter(String where, List<Object> args) {}
}
