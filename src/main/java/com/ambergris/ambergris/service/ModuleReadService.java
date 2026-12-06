package com.ambergris.ambergris.service;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.text.NumberFormat;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import org.springframework.dao.DataAccessException;
import com.ambergris.ambergris.repository.ModuleReadRepository;
import org.springframework.stereotype.Service;

/** Read-only, allowlisted database overview until business transactions are implemented. */
@Service
public class ModuleReadService {
    public record Module(String key, String title, String table, String description, String icon) {}
    public record Snapshot(List<String> columns, List<Map<String, String>> rows, Long count, String error,
                           int page, int pages, String query) {}

    public static final List<Module> MODULES = List.of(
            new Module("categories", "Danh mục món ăn", "MENU_CATEGORIES", "Các nhóm món ăn trong thực đơn", "bi-tags"),
            new Module("menu-items", "Thực đơn", "MENU_ITEMS", "Món ăn và giá bán hiện tại", "bi-journal-text"),
            new Module("tables", "Sơ đồ bàn ăn", "RESTAURANT_TABLES", "Bàn và khu vực phục vụ", "bi-grid-3x3-gap"),
            new Module("customers", "Khách hàng", "CUSTOMERS", "Thông tin khách hàng", "bi-people"),
            new Module("employees", "Nhân viên", "EMPLOYEES", "Nhân sự nhà hàng", "bi-person-badge"),
            new Module("users", "Tài khoản và phân quyền", "APP_USERS", "Tài khoản nội bộ", "bi-shield-lock"),
            new Module("reservations", "Quản lý đặt bàn", "RESERVATIONS", "Lịch đặt bàn", "bi-calendar2-check"),
            new Module("sessions", "Phiên phục vụ", "SERVICE_SESSIONS", "Các phiên phục vụ", "bi-clock-history"),
            new Module("orders", "Gọi món", "ORDERS", "Các lượt gọi món", "bi-basket"),
            new Module("bills", "Hóa đơn và thanh toán", "BILLS", "Hóa đơn đã lập", "bi-receipt"),
            new Module("reports", "Báo cáo hoạt động", "PAYMENTS", "Dữ liệu thanh toán", "bi-bar-chart"));

    private static final DateTimeFormatter DATE_TIME = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");
    private static final ZoneId ZONE = ZoneId.of("Asia/Ho_Chi_Minh");
    private final ModuleReadRepository modules;

    public ModuleReadService(ModuleReadRepository modules) { this.modules = modules; }

    public Module module(String key) {
        return MODULES.stream().filter(m -> m.key().equals(key)).findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Unknown module"));
    }

    public Snapshot snapshot(Module module) { return snapshot(module, "", 1); }

    public Snapshot snapshot(Module module, String rawQuery, int requestedPage) {
        return snapshot(module, rawQuery, requestedPage, "");
    }

    public List<String> tableAreas() {
        try {
            return modules.tableAreas();
        } catch (DataAccessException ex) {
            return List.of();
        }
    }

    public Snapshot snapshot(Module module, String rawQuery, int requestedPage, String rawArea) {
        String search = rawQuery == null ? "" : rawQuery.trim();
        if (search.length() > 80) search = search.substring(0, 80);
        String area = "tables".equals(module.key()) && rawArea != null ? rawArea.trim() : "";
        if (area.length() > 50) area = area.substring(0, 50);
        try {
            var data = modules.read(module.key(), search, requestedPage, area);
            if (data.columns().isEmpty()) return new Snapshot(List.of(), List.of(), null,
                    "Không tìm thấy bảng hoặc cột có thể hiển thị trong schema hiện tại.", 1, 1, search);
            List<Map<String, String>> rows = new java.util.ArrayList<>();
            for (Map<String, Object> source : data.rows()) {
                Map<String, String> row = new LinkedHashMap<>();
                for (String column : data.columns()) row.put(column, display(column, source.get(column)));
                rows.add(row);
            }
            return new Snapshot(data.columns(), rows, data.count(), null, data.page(), data.pages(), search);
        } catch (DataAccessException ex) {
            return new Snapshot(List.of(), List.of(), null,
                    "Không thể đọc dữ liệu Oracle. Kiểm tra kết nối và quyền truy cập bảng.", 1, 1, search);
        }
    }

    private static String display(String column, Object value) {
        if (value == null) return "—";
        if (value instanceof Timestamp timestamp) return DATE_TIME.format(timestamp.toInstant().atZone(ZONE));
        if (value instanceof java.sql.Date date) return DATE_TIME.format(date.toLocalDate().atStartOfDay());
        if (value instanceof BigDecimal number && column.matches(".*(PRICE|AMOUNT|TOTAL|DISCOUNT|TAX|FEE).*")) {
            return NumberFormat.getNumberInstance(Locale.forLanguageTag("vi-VN")).format(number) + " ₫";
        }
        String text = value.toString();
        return text.length() > 120 ? text.substring(0, 117) + "…" : text;
    }
}
