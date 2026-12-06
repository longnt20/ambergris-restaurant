package com.ambergris.ambergris.service;

import com.ambergris.ambergris.dto.OrderForm;
import com.ambergris.ambergris.dto.OrderLineForm;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.PreparedStatement;
import java.sql.Timestamp;
import java.text.NumberFormat;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class OrderService {
    public static class OrderConflictException extends RuntimeException {
        public OrderConflictException(String message) { super(message); }
    }

    public record CategoryOption(long id, String name) {}
    public record MenuOption(long id, long categoryId, String name, String description,
                             BigDecimal price, String unit) {
        public String priceText() { return money(price); }
    }
    public record OrderedLine(long id, String name, BigDecimal quantity, BigDecimal unitPrice,
                              String unit, String note, String status, BigDecimal total) {
        public String priceText() { return money(unitPrice); }
        public String totalText() { return money(total); }
    }
    public record Round(long id, String time, String status, String note,
                        List<OrderedLine> items, BigDecimal total, boolean cancelable) {
        public String totalText() { return money(total); }
    }
    public record View(Map<String, Object> session, List<CategoryOption> categories,
                       List<MenuOption> menu, List<Round> rounds, BigDecimal previousTotal,
                       boolean canSubmit, boolean canKitchen, boolean canServe) {
        public String previousTotalText() { return money(previousTotal); }
    }
    public record PlacedOrder(long id, BigDecimal total) {}

    private static final DateTimeFormatter DATE_TIME = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");
    private static final BigDecimal MAX_QUANTITY = new BigDecimal("9999999.999");
    private final JdbcTemplate jdbc;
    private final SessionService sessions;

    public OrderService(JdbcTemplate jdbc, SessionService sessions) {
        this.jdbc = jdbc;
        this.sessions = sessions;
    }

    public View view(long sessionId, String query, Long categoryId, Authentication authentication) {
        Map<String, Object> session = session(sessionId, false);
        String search = query == null ? "" : query.trim();
        if (search.length() > 80) search = search.substring(0, 80);
        List<CategoryOption> categories = jdbc.query("SELECT CATEGORY_ID, CATEGORY_NAME FROM MENU_CATEGORIES "
                + "WHERE IS_ACTIVE=1 ORDER BY CATEGORY_NAME",
                (rs, row) -> new CategoryOption(rs.getLong(1), rs.getString(2)));
        StringBuilder sql = new StringBuilder("SELECT m.ITEM_ID, m.CATEGORY_ID, m.ITEM_NAME, m.DESCRIPTION, "
                + "m.CURRENT_PRICE, m.SELLING_UNIT FROM MENU_ITEMS m JOIN MENU_CATEGORIES c "
                + "ON c.CATEGORY_ID=m.CATEGORY_ID WHERE m.IS_ACTIVE=1 AND m.IS_AVAILABLE=1 AND c.IS_ACTIVE=1");
        List<Object> args = new ArrayList<>();
        if (categoryId != null) { sql.append(" AND m.CATEGORY_ID=?"); args.add(categoryId); }
        if (!search.isBlank()) { sql.append(" AND UPPER(m.ITEM_NAME) LIKE ?"); args.add("%" + search.toUpperCase(Locale.ROOT) + "%"); }
        sql.append(" ORDER BY m.ITEM_NAME");
        List<MenuOption> menu = jdbc.query(sql.toString(), (rs, row) -> new MenuOption(rs.getLong("ITEM_ID"),
                rs.getLong("CATEGORY_ID"), rs.getString("ITEM_NAME"), rs.getString("DESCRIPTION"),
                rs.getBigDecimal("CURRENT_PRICE"), rs.getString("SELLING_UNIT")), args.toArray());

        List<Round> rounds = new ArrayList<>();
        BigDecimal previousTotal = BigDecimal.ZERO;
        List<Map<String, Object>> orders = jdbc.queryForList("SELECT ORDER_ID, ORDER_TIME, STATUS, NOTE FROM ORDERS "
                + "WHERE SESSION_ID=? ORDER BY ORDER_ID DESC", sessionId);
        for (Map<String, Object> order : orders) {
            long orderId = ((Number) order.get("ORDER_ID")).longValue();
            List<OrderedLine> lines = jdbc.query("SELECT ORDER_ITEM_ID, ITEM_NAME_SNAPSHOT, QUANTITY, UNIT_PRICE, "
                    + "UNIT_NAME, NOTE, STATUS FROM ORDER_ITEMS WHERE ORDER_ID=? ORDER BY ORDER_ITEM_ID",
                    (rs, row) -> {
                        BigDecimal quantity = rs.getBigDecimal("QUANTITY");
                        BigDecimal unitPrice = rs.getBigDecimal("UNIT_PRICE");
                        String status = rs.getString("STATUS");
                        return new OrderedLine(rs.getLong("ORDER_ITEM_ID"), rs.getString("ITEM_NAME_SNAPSHOT"),
                                quantity, unitPrice, rs.getString("UNIT_NAME"), rs.getString("NOTE"), status,
                                "CANCELLED".equals(status) ? BigDecimal.ZERO : lineTotal(unitPrice, quantity));
                    }, orderId);
            BigDecimal total = lines.stream().map(OrderedLine::total).reduce(BigDecimal.ZERO, BigDecimal::add);
            previousTotal = previousTotal.add(total);
            boolean cancelable = Set.of("PENDING", "CONFIRMED").contains(order.get("STATUS"))
                    && !lines.isEmpty() && lines.stream().allMatch(line -> "WAITING".equals(line.status()));
            rounds.add(new Round(orderId, DATE_TIME.format(((Timestamp) order.get("ORDER_TIME")).toLocalDateTime()),
                    (String) order.get("STATUS"), (String) order.get("NOTE"), lines, total, cancelable));
        }
        boolean elevated = hasRole(authentication, "ROLE_ADMIN", "ROLE_MANAGER");
        boolean own = hasRole(authentication, "ROLE_WAITER")
                && ((Number) session.get("EMPLOYEE_ID")).longValue() == sessions.currentEmployeeId(authentication);
        boolean open = "ACTIVE".equals(session.get("STATUS"))
                && (session.get("BILL_STATUS") == null || ("DRAFT".equals(session.get("BILL_STATUS"))
                    && "UNPAID".equals(session.get("PAYMENT_STATUS"))));
        return new View(session, categories, menu, rounds, previousTotal, open && (elevated || own),
                open && hasRole(authentication, "ROLE_ADMIN", "ROLE_MANAGER", "ROLE_KITCHEN"),
                open && (elevated || own));
    }

    @Transactional
    public PlacedOrder submit(long sessionId, OrderForm form, Authentication authentication) {
        Map<String, Object> session = session(sessionId, true);
        requireOpen(session);
        requireAssignedWaiterOrManager(session, authentication);
        if (form == null || form.getItems() == null || form.getItems().isEmpty() || form.getItems().size() > 50)
            throw new OrderConflictException("Chọn từ 1 đến 50 món trước khi gửi bếp.");
        String note = optional(form.getNote());
        if (note != null && note.length() > 500) throw new OrderConflictException("Ghi chú đợt gọi món tối đa 500 ký tự.");
        long employeeId = sessions.currentEmployeeId(authentication);
        GeneratedKeyHolder key = new GeneratedKeyHolder();
        jdbc.update(connection -> {
            PreparedStatement statement = connection.prepareStatement("INSERT INTO ORDERS "
                    + "(SESSION_ID, EMPLOYEE_ID, STATUS, NOTE) VALUES (?, ?, 'CONFIRMED', ?)",
                    new String[] {"ORDER_ID"});
            statement.setLong(1, sessionId);
            statement.setLong(2, employeeId);
            statement.setString(3, note);
            return statement;
        }, key);
        Number orderId = key.getKey();
        if (orderId == null) throw new IllegalStateException("Oracle không trả về mã order.");
        BigDecimal total = BigDecimal.ZERO;
        for (OrderLineForm line : form.getItems()) {
            if (line == null || line.getItemId() == null || line.getItemId() < 1)
                throw new OrderConflictException("Có món không hợp lệ trong phiếu gọi.");
            BigDecimal quantity = validQuantity(line.getQuantity());
            String lineNote = optional(line.getNote());
            if (lineNote != null && lineNote.length() > 500)
                throw new OrderConflictException("Ghi chú món tối đa 500 ký tự.");
            List<Map<String, Object>> items = jdbc.queryForList("SELECT m.ITEM_NAME, m.CURRENT_PRICE, m.SELLING_UNIT, "
                    + "m.IS_ACTIVE, m.IS_AVAILABLE, c.IS_ACTIVE CATEGORY_ACTIVE FROM MENU_ITEMS m "
                    + "JOIN MENU_CATEGORIES c ON c.CATEGORY_ID=m.CATEGORY_ID WHERE m.ITEM_ID=? FOR UPDATE", line.getItemId());
            if (items.size() != 1 || ((Number) items.getFirst().get("IS_ACTIVE")).intValue() != 1
                    || ((Number) items.getFirst().get("IS_AVAILABLE")).intValue() != 1
                    || ((Number) items.getFirst().get("CATEGORY_ACTIVE")).intValue() != 1)
                throw new OrderConflictException("Món đã ngừng bán hoặc không tồn tại. Vui lòng tải lại thực đơn.");
            Map<String, Object> item = items.getFirst();
            String unit = (String) item.get("SELLING_UNIT");
            if (!"KG".equals(unit) && quantity.stripTrailingZeros().scale() > 0)
                throw new OrderConflictException("Món bán theo suất hoặc đơn vị chỉ nhận số lượng nguyên.");
            BigDecimal price = (BigDecimal) item.get("CURRENT_PRICE");
            total = total.add(lineTotal(price, quantity));
            jdbc.update("INSERT INTO ORDER_ITEMS (ORDER_ID, ITEM_ID, ITEM_NAME_SNAPSHOT, QUANTITY, "
                    + "UNIT_PRICE, UNIT_NAME, NOTE, STATUS) VALUES (?, ?, ?, ?, ?, ?, ?, 'WAITING')",
                    orderId.longValue(), line.getItemId(), item.get("ITEM_NAME"), quantity, price, unit, lineNote);
        }
        return new PlacedOrder(orderId.longValue(), total);
    }

    @Transactional
    public void transitionItem(long sessionId, long orderId, long itemId, String target, Authentication authentication) {
        Map<String, Object> session = session(sessionId, true);
        requireOpen(session);
        if (Set.of("PREPARING", "READY").contains(target)) requireKitchen(authentication);
        else if (Set.of("SERVED", "CANCELLED").contains(target)) requireAssignedWaiterOrManager(session, authentication);
        else throw new OrderConflictException("Trạng thái món không hợp lệ.");
        List<Map<String, Object>> orders = jdbc.queryForList("SELECT STATUS FROM ORDERS WHERE ORDER_ID=? "
                + "AND SESSION_ID=? FOR UPDATE", orderId, sessionId);
        if (orders.isEmpty()) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy lượt gọi món.");
        if ("CANCELLED".equals(orders.getFirst().get("STATUS")))
            throw new OrderConflictException("Lượt gọi món đã hủy.");
        List<String> current = jdbc.queryForList("SELECT STATUS FROM ORDER_ITEMS WHERE ORDER_ITEM_ID=? "
                + "AND ORDER_ID=? FOR UPDATE", String.class, itemId, orderId);
        if (current.isEmpty()) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy món đã gọi.");
        boolean allowed = switch (target) {
            case "PREPARING", "CANCELLED" -> "WAITING".equals(current.getFirst());
            case "READY" -> "PREPARING".equals(current.getFirst());
            case "SERVED" -> "READY".equals(current.getFirst());
            default -> false;
        };
        if (!allowed) throw new OrderConflictException("Không thể chuyển món từ trạng thái hiện tại.");
        jdbc.update("UPDATE ORDER_ITEMS SET STATUS=? WHERE ORDER_ITEM_ID=?", target, itemId);
        refreshOrderStatus(orderId);
    }

    @Transactional
    public void cancelOrder(long sessionId, long orderId, Authentication authentication) {
        Map<String, Object> session = session(sessionId, true);
        requireOpen(session);
        requireAssignedWaiterOrManager(session, authentication);
        List<Map<String, Object>> orders = jdbc.queryForList("SELECT STATUS FROM ORDERS WHERE ORDER_ID=? "
                + "AND SESSION_ID=? FOR UPDATE", orderId, sessionId);
        if (orders.isEmpty()) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy lượt gọi món.");
        if (!Set.of("PENDING", "CONFIRMED").contains(orders.getFirst().get("STATUS")))
            throw new OrderConflictException("Lượt gọi món đã được chế biến hoặc đã hủy.");
        List<String> statuses = jdbc.queryForList("SELECT STATUS FROM ORDER_ITEMS WHERE ORDER_ID=? FOR UPDATE", String.class, orderId);
        if (statuses.isEmpty() || statuses.stream().anyMatch(status -> !"WAITING".equals(status)))
            throw new OrderConflictException("Chỉ hủy toàn bộ lượt khi các món còn đang chờ bếp.");
        jdbc.update("UPDATE ORDER_ITEMS SET STATUS='CANCELLED' WHERE ORDER_ID=?", orderId);
        jdbc.update("UPDATE ORDERS SET STATUS='CANCELLED' WHERE ORDER_ID=?", orderId);
    }

    private void refreshOrderStatus(long orderId) {
        List<String> statuses = jdbc.queryForList("SELECT STATUS FROM ORDER_ITEMS WHERE ORDER_ID=?", String.class, orderId);
        String status;
        if (statuses.stream().allMatch("CANCELLED"::equals)) status = "CANCELLED";
        else if (statuses.stream().allMatch(value -> Set.of("SERVED", "CANCELLED").contains(value))) status = "SERVED";
        else if (statuses.stream().anyMatch(value -> Set.of("PREPARING", "READY", "SERVED").contains(value))) status = "PREPARING";
        else status = "CONFIRMED";
        jdbc.update("UPDATE ORDERS SET STATUS=? WHERE ORDER_ID=?", status, orderId);
    }

    private Map<String, Object> session(long id, boolean lock) {
        List<Map<String, Object>> rows = jdbc.queryForList("SELECT s.SESSION_ID, s.STATUS, s.EMPLOYEE_ID, "
                + "s.NUMBER_OF_PEOPLE, e.FULL_NAME EMPLOYEE_NAME, "
                + "(SELECT LISTAGG(t.TABLE_NUMBER, ', ') WITHIN GROUP (ORDER BY t.TABLE_NUMBER) FROM SESSION_TABLES st "
                + "JOIN RESTAURANT_TABLES t ON t.TABLE_ID=st.TABLE_ID WHERE st.SESSION_ID=s.SESSION_ID) TABLE_NAMES, "
                + "b.STATUS BILL_STATUS, b.PAYMENT_STATUS FROM SERVICE_SESSIONS s "
                + "JOIN EMPLOYEES e ON e.EMPLOYEE_ID=s.EMPLOYEE_ID "
                + "LEFT JOIN BILLS b ON b.SESSION_ID=s.SESSION_ID WHERE s.SESSION_ID=?"
                + (lock ? " FOR UPDATE OF s.STATUS" : ""), id);
        if (rows.isEmpty()) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy phiên phục vụ.");
        return rows.getFirst();
    }

    private static void requireOpen(Map<String, Object> session) {
        if (!"ACTIVE".equals(session.get("STATUS")))
            throw new OrderConflictException("Phiên đã đóng; không thể cập nhật món.");
        Object billStatus = session.get("BILL_STATUS");
        if (billStatus != null && (!"DRAFT".equals(billStatus) || !"UNPAID".equals(session.get("PAYMENT_STATUS"))))
            throw new OrderConflictException("Hóa đơn đã chốt hoặc bắt đầu thanh toán; không thể cập nhật món.");
    }

    private void requireAssignedWaiterOrManager(Map<String, Object> session, Authentication authentication) {
        if (hasRole(authentication, "ROLE_ADMIN", "ROLE_MANAGER")) return;
        if (!hasRole(authentication, "ROLE_WAITER")
                || ((Number) session.get("EMPLOYEE_ID")).longValue() != sessions.currentEmployeeId(authentication))
            throw new OrderConflictException("Chỉ nhân viên phụ trách phiên hoặc quản lý được thao tác gọi món.");
    }

    private static void requireKitchen(Authentication authentication) {
        if (!hasRole(authentication, "ROLE_ADMIN", "ROLE_MANAGER", "ROLE_KITCHEN"))
            throw new OrderConflictException("Chỉ bếp hoặc quản lý được cập nhật chế biến.");
    }

    private static boolean hasRole(Authentication authentication, String... roles) {
        return authentication != null && authentication.getAuthorities().stream()
                .anyMatch(authority -> Set.of(roles).contains(authority.getAuthority()));
    }

    private static BigDecimal validQuantity(BigDecimal raw) {
        if (raw == null || raw.compareTo(BigDecimal.ZERO) <= 0 || raw.compareTo(MAX_QUANTITY) > 0
                || raw.stripTrailingZeros().scale() > 3)
            throw new OrderConflictException("Số lượng phải dương, tối đa 3 chữ số thập phân.");
        return raw.stripTrailingZeros();
    }

    private static BigDecimal lineTotal(BigDecimal price, BigDecimal quantity) {
        return price.multiply(quantity).setScale(2, RoundingMode.HALF_UP);
    }

    private static String optional(String value) { return value == null || value.isBlank() ? null : value.trim(); }

    private static String money(BigDecimal amount) {
        return NumberFormat.getNumberInstance(Locale.forLanguageTag("vi-VN")).format(amount) + " ₫";
    }
}
