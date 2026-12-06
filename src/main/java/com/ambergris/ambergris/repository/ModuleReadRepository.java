package com.ambergris.ambergris.repository;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class ModuleReadRepository {
    public record PageData(List<String> columns, List<Map<String, Object>> rows, Long count, int page, int pages) {}
    private final JdbcTemplate jdbc;
    public ModuleReadRepository(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    public List<String> tableAreas() {
        return jdbc.queryForList("SELECT DISTINCT AREA FROM RESTAURANT_TABLES WHERE AREA IS NOT NULL ORDER BY AREA",
                String.class);
    }

    public PageData read(String key, String search, int requestedPage, String area) {
        String table = switch (key) {
            case "categories" -> "MENU_CATEGORIES";
            case "menu-items" -> "MENU_ITEMS";
            case "tables" -> "RESTAURANT_TABLES";
            case "customers" -> "CUSTOMERS";
            case "employees" -> "EMPLOYEES";
            case "users" -> "APP_USERS";
            case "reservations" -> "RESERVATIONS";
            case "sessions" -> "SERVICE_SESSIONS";
            case "orders" -> "ORDERS";
            case "bills" -> "BILLS";
            case "reports" -> "PAYMENTS";
            default -> throw new IllegalArgumentException("Unknown module");
        };
        List<String> availableColumns = jdbc.queryForList(
                    "SELECT column_name FROM user_tab_columns WHERE table_name = ? "
                    + "AND (data_type IN ('VARCHAR2','NVARCHAR2','CHAR','NCHAR','NUMBER','DATE') "
                    + "OR data_type LIKE 'TIMESTAMP%') ORDER BY column_id",
                    String.class, table).stream().filter(ModuleReadRepository::safeColumn).toList();
            List<String> columns = "customers".equals(key)
                    ? List.of("CUSTOMER_ID", "FULL_NAME", "PHONE", "EMAIL", "LOYALTY_POINTS", "IS_ACTIVE").stream()
                        .filter(availableColumns::contains).toList()
                    : availableColumns.stream().limit("tables".equals(key) ? 12 : 8).toList();
            if (columns.isEmpty()) return new PageData(List.of(), List.of(), null, 1, 1);
            List<String> searchable = jdbc.query("SELECT column_name FROM user_tab_columns WHERE table_name = ? "
                    + "AND data_type IN ('VARCHAR2','NVARCHAR2','CHAR','NCHAR') ORDER BY column_id",
                    (rs, index) -> rs.getString(1), table).stream()
                    .filter(ModuleReadRepository::safeColumn)
                    .filter(column -> column.matches(".*(NAME|PHONE|EMAIL|CODE|TABLE_NUMBER|AREA).*"))
                    .limit(4).toList();
            String reservationCustomerSearch = "reservations".equals(key) && !search.isBlank()
                    ? "EXISTS (SELECT 1 FROM CUSTOMERS c WHERE c.CUSTOMER_ID = RESERVATIONS.CUSTOMER_ID "
                      + "AND (UPPER(c.FULL_NAME) LIKE ? OR UPPER(c.PHONE) LIKE ?))" : "";
            String tableNumberSearch = "tables".equals(key) && !search.isBlank()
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
            Long count = jdbc.queryForObject("SELECT COUNT(*) FROM " + table + where, Long.class, args.toArray());
            int pages = Math.max(1, (int) Math.ceil(count / 25.0));
            int page = Math.max(1, Math.min(requestedPage, pages));
            List<Object> pageArgs = new ArrayList<>(args);
            pageArgs.add((page - 1) * 25);
            pageArgs.add(25);
            String orderColumn = switch (key) {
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
                    + " FROM " + table + where + " ORDER BY " + orderColumn
                    + " DESC OFFSET ? ROWS FETCH NEXT ? ROWS ONLY", pageArgs.toArray());
        return new PageData(columns, data, count, page, pages);
    }

    private static boolean safeColumn(String column) {
        return column.matches("[A-Z][A-Z0-9_]*")
                && !column.matches(".*(PASSWORD|HASH|SALT|TOKEN|SECRET|SALARY|CREDENTIAL|AUTH_KEY|OTP|RESET|RECOVERY|PIN|API_KEY|CARD|CVV|IBAN|ACCOUNT_NUMBER|BANK_ACCOUNT|EXPIRY).*");
    }
}
