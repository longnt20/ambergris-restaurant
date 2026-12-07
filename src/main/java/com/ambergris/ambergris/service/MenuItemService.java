package com.ambergris.ambergris.service;

import com.ambergris.ambergris.exception.ResourceNotFoundException;
import java.math.BigDecimal;
import java.util.List;
import java.util.Locale;

import com.ambergris.ambergris.dto.MenuItemForm;
import com.ambergris.ambergris.repository.MenuItemRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

@Service
public class MenuItemService {
    public record CategoryOption(long id, String name, boolean active) {}
    public record MenuRow(long id, String name, String category, String imageUrl, BigDecimal price, String unit,
                          boolean available, boolean active) {}
    public record MenuPage(List<MenuRow> rows, int page, int pages, long count) {}
    private final MenuItemRepository items;
    private final MenuImageStorage images;

    public MenuItemService(MenuItemRepository items, MenuImageStorage images) {
        this.items = items;
        this.images = images;
    }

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
                .map(row -> new MenuRow(row.id(), row.name(), row.category(), row.imageUrl(), row.price(), row.unit(),
                        row.available(), row.active())).toList();
        return new MenuPage(rows, page, pages, count);
    }

    public MenuItemForm find(long id) {
        var row = items.find(id).orElseThrow(
                () -> new ResourceNotFoundException("Món ăn không tồn tại"));
        MenuItemForm form = new MenuItemForm();
        form.setCategoryId(row.categoryId());
        form.setItemName(row.name());
        form.setDescription(row.description());
        form.setImageUrl(row.imageUrl());
        form.setCurrentPrice(row.price());
        form.setSellingUnit(row.unit());
        form.setAvailable(row.available());
        return form;
    }

    public String imageUrl(long id) {
        return items.find(id).orElseThrow(() -> new ResourceNotFoundException("Món ăn không tồn tại")).imageUrl();
    }

    @Transactional
    public void create(MenuItemForm form) {
        requireActiveCategory(form.getCategoryId());
        String uploaded = images.save(form.getImageFile());
        try {
            items.create(form.getCategoryId(), form.getItemName().trim(), optional(form.getDescription()), uploaded,
                    form.getCurrentPrice(), form.getSellingUnit(), form.isAvailable());
            cleanupAfterTransaction(uploaded, null);
        } catch (RuntimeException ex) {
            images.deleteOwned(uploaded);
            throw ex;
        }
    }

    @Transactional
    public void update(long id, MenuItemForm form) {
        requireActiveCategory(form.getCategoryId());
        String previous = imageUrl(id);
        String uploaded = images.save(form.getImageFile());
        String selected = uploaded != null ? uploaded : form.isRemoveImage() ? null : previous;
        try {
            int affected = items.update(id, form.getCategoryId(), form.getItemName().trim(),
                    optional(form.getDescription()), selected, form.getCurrentPrice(), form.getSellingUnit(), form.isAvailable());
            if (affected == 0) throw new ResourceNotFoundException("Món ăn không tồn tại");
            cleanupAfterTransaction(uploaded, selected == null || !selected.equals(previous) ? previous : null);
        } catch (RuntimeException ex) {
            images.deleteOwned(uploaded);
            throw ex;
        }
    }

    @Transactional
    public void setActive(long id, boolean active) {
        int affected = items.setActive(id, active);
        if (affected == 0) throw new ResourceNotFoundException("Món ăn không tồn tại");
    }

    private void requireActiveCategory(Long id) {
        Long count = items.countActiveCategory(id);
        if (count == null || count == 0) throw new IllegalArgumentException("Danh mục không tồn tại hoặc đã ngừng hoạt động.");
    }

    private static String optional(String value) { return value == null || value.isBlank() ? null : value.trim(); }

    private void cleanupAfterTransaction(String uploaded, String replaced) {
        if (uploaded == null && replaced == null) return;
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCompletion(int status) {
                if (status == STATUS_COMMITTED) images.deleteOwned(replaced);
                else images.deleteOwned(uploaded);
            }
        });
    }
}
