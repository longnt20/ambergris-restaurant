package com.ambergris.ambergris.service;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.text.NumberFormat;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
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
    private final JdbcTemplate jdbc;

    public ModuleReadService(JdbcTemplate jdbc) { this.jdbc = jdbc; }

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
            return jdbc.queryForList("SELECT DISTINCT AREA FROM RESTAURANT_TABLES WHERE AREA IS NOT NULL ORDER BY AREA",
                    String.class);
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
            List<String> availableColumns = jdbc.queryForList(
                    "SELECT column_name FROM user_tab_columns WHERE table_name = ? "
                    + "AND (data_type IN ('VARCHAR2','NVARCHAR2','CHAR','NCHAR','NUMBER','DATE') "
                    + "OR data_type LIKE 'TIMESTAMP%') ORDER BY column_id",
                    String.class, module.table()).stream().filter(ModuleReadService::safeColumn).toList();
            List<String> columns = "customers".equals(module.key())
                    ? List.of("CUSTOMER_ID", "FULL_NAME", "PHONE", "EMAIL", "LOYALTY_POINTS", "IS_ACTIVE").stream()
                        .filter(availableColumns::contains).toList()
                    : availableColumns.stream().limit("tables".equals(module.key()) ? 12 : 8).toList();
            if (columns.isEmpty()) return new Snapshot(List.of(), List.of(), null,
                    "Không tìm thấy bảng hoặc cột có thể hiển thị trong schema hiện tại.", 1, 1, search);
            List<String> searchable = jdbc.query("SELECT column_name FROM user_tab_columns WHERE table_name = ? "
                    + "AND data_type IN ('VARCHAR2','NVARCHAR2','CHAR','NCHAR') ORDER BY column_id",
                    (rs, index) -> rs.getString(1), module.table()).stream()
                    .filter(ModuleReadService::safeColumn)
                    .filter(column -> column.matches(".*(NAME|PHONE|EMAIL|CODE|TABLE_NUMBER|AREA).*"))
                    .limit(4).toList();
            String reservationCustomerSearch = "reservations".equals(module.key()) && !search.isBlank()
                    ? "EXISTS (SELECT 1 FROM CUSTOMERS c WHERE c.CUSTOMER_ID = RESERVATIONS.CUSTOMER_ID "
                      + "AND (UPPER(c.FULL_NAME) LIKE ? OR UPPER(c.PHONE) LIKE ?))" : "";
            String tableNumberSearch = "tables".equals(module.key()) && !search.isBlank()
                    ? "TO_CHAR(TABLE_NUMBER) LIKE ?" : "";
            List<String> predicates = new ArrayList<>(searchable.stream()
                    .map(column -> "UPPER(" + column + ") LIKE ?").toList());
            if (!reservationCustomerSearch.isEmpty()) predicates.add(reservationCustomerSearch);
            if (!tableNumberSearch.isEmpty()) predicates.add(tableNumberSearch);
            List<String> filters = new ArrayList<>();
            if (!search.isBlank()) filters.add(predicates.isEmpty() ? "1=0" : "(" + String.join(" OR ", predicates) + ")");
            if (!area.isBlank()) filters.add("AREA = ?");
            String where = filters.isEmpty() ? "" : " WHERE " + String.join(" AND ", filters);
            List<Object> args = new ArrayList<>();
            if (!search.isBlank()) for (int i = 0; i < searchable.size(); i++) args.add("%" + search.toUpperCase(Locale.ROOT) + "%");
            if (!reservationCustomerSearch.isEmpty()) {
                args.add("%" + search.toUpperCase(Locale.ROOT) + "%");
                args.add("%" + search.toUpperCase(Locale.ROOT) + "%");
            }
            if (!tableNumberSearch.isEmpty()) args.add("%" + search + "%");
            if (!area.isBlank()) args.add(area);
            Long count = jdbc.queryForObject("SELECT COUNT(*) FROM " + module.table() + where, Long.class, args.toArray());
            int pages = Math.max(1, (int) Math.ceil(count / 25.0));
            int page = Math.max(1, Math.min(requestedPage, pages));
            List<Object> pageArgs = new ArrayList<>(args);
            pageArgs.add((page - 1) * 25);
            pageArgs.add(25);
            String orderColumn = switch (module.key()) {
                case "categories" -> "CATEGORY_ID";
                case "menu-items" -> "ITEM_ID";
                case "tables" -> "TABLE_ID";
                case "customers" -> "CUSTOMER_ID";
                case "employees" -> "EMPLOYEE_ID";
                case "users" -> "USER_ID";
                case "reservations" -> "RESERVATION_ID";
                case "sessions" -> "SESSION_ID";
                case "orders" -> "ORDER_ID";
                case "bills" -> "BILL_ID";
                case "reports" -> "PAYMENT_ID";
                default -> throw new IllegalArgumentException("Unknown module");
            };
            List<Map<String, Object>> data = jdbc.queryForList("SELECT " + String.join(", ", columns)
                    + " FROM " + module.table() + where + " ORDER BY " + orderColumn
                    + " DESC OFFSET ? ROWS FETCH NEXT ? ROWS ONLY", pageArgs.toArray());
            List<Map<String, String>> rows = new ArrayList<>();
            for (Map<String, Object> source : data) {
                Map<String, String> row = new LinkedHashMap<>();
                for (String column : columns) row.put(column, display(column, source.get(column)));
                rows.add(row);
            }
            return new Snapshot(columns, rows, count, null, page, pages, search);
        } catch (DataAccessException ex) {
            return new Snapshot(List.of(), List.of(), null,
                    "Không thể đọc dữ liệu Oracle. Kiểm tra kết nối và quyền truy cập bảng.", 1, 1, search);
        }
    }

    private static boolean safeColumn(String column) {
        return column.matches("[A-Z][A-Z0-9_]*")
                && !column.matches(".*(PASSWORD|HASH|SALT|TOKEN|SECRET|SALARY|CREDENTIAL|AUTH_KEY|OTP|RESET|RECOVERY|PIN|API_KEY|CARD|CVV|IBAN|ACCOUNT_NUMBER|BANK_ACCOUNT|EXPIRY).*");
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
