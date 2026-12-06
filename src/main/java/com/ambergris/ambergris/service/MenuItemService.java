package com.ambergris.ambergris.service;

import java.math.BigDecimal;
import java.util.List;
import java.util.Locale;

import com.ambergris.ambergris.dto.MenuItemForm;
import com.ambergris.ambergris.repository.MenuItemRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class MenuItemService {
    public record CategoryOption(long id, String name, boolean active) {}
    public record MenuRow(long id, String name, String category, BigDecimal price, String unit,
                          boolean available, boolean active) {}
    public record MenuPage(List<MenuRow> rows, int page, int pages, long count) {}
    private final MenuItemRepository items;

    public MenuItemService(MenuItemRepository items) { this.items = items; }

    public List<CategoryOption> categories() {
        return items.categories().stream()
                .map(row -> new CategoryOption(row.id(), row.name(), row.active())).toList();
    }

    public MenuPage list(String query, Long categoryId, String status, int requestedPage) {
        String search = query == null ? "" : query.trim();
        if (search.length() > 80) search = search.substring(0, 80);
        String state = status == null ? "" : status.trim().toUpperCase(Locale.ROOT);
        if (!List.of("", "ACTIVE", "INACTIVE", "UNAVAILABLE").contains(state)) state = "";
        long count = items.count(search, categoryId, state);
        int pages = Math.max(1, (int) Math.ceil(count / 25.0));
        int page = Math.max(1, Math.min(requestedPage, pages));
        List<MenuRow> rows = items.page(search, categoryId, state, page).stream()
                .map(row -> new MenuRow(row.id(), row.name(), row.category(), row.price(), row.unit(),
                        row.available(), row.active())).toList();
        return new MenuPage(rows, page, pages, count);
    }

    public MenuItemForm find(long id) {
        var row = items.find(id).orElseThrow(
                () -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Món ăn không tồn tại"));
        MenuItemForm form = new MenuItemForm();
        form.setCategoryId(row.categoryId());
        form.setItemName(row.name());
        form.setDescription(row.description());
        form.setCurrentPrice(row.price());
        form.setSellingUnit(row.unit());
        form.setAvailable(row.available());
        return form;
    }

    @Transactional
    public void create(MenuItemForm form) {
        requireActiveCategory(form.getCategoryId());
        items.create(form.getCategoryId(), form.getItemName().trim(), optional(form.getDescription()),
                form.getCurrentPrice(), form.getSellingUnit(), form.isAvailable());
    }

    @Transactional
    public void update(long id, MenuItemForm form) {
        requireActiveCategory(form.getCategoryId());
        int affected = items.update(id, form.getCategoryId(), form.getItemName().trim(),
                optional(form.getDescription()), form.getCurrentPrice(), form.getSellingUnit(), form.isAvailable());
        if (affected == 0) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Món ăn không tồn tại");
    }

    @Transactional
    public void setActive(long id, boolean active) {
        int affected = items.setActive(id, active);
        if (affected == 0) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Món ăn không tồn tại");
    }

    private void requireActiveCategory(Long id) {
        Long count = items.countActiveCategory(id);
        if (count == null || count == 0) throw new IllegalArgumentException("Danh mục không tồn tại hoặc đã ngừng hoạt động.");
    }

    private static String optional(String value) { return value == null || value.isBlank() ? null : value.trim(); }
}
