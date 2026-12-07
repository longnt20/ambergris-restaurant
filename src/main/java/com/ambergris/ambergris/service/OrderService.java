package com.ambergris.ambergris.service;

import com.ambergris.ambergris.exception.ResourceNotFoundException;
import com.ambergris.ambergris.exception.BusinessConflictException;
import com.ambergris.ambergris.dto.OrderForm;
import com.ambergris.ambergris.dto.OrderLineForm;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Timestamp;
import java.text.NumberFormat;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import com.ambergris.ambergris.repository.OrderRepository;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class OrderService {
    public static class OrderConflictException extends BusinessConflictException {
        public OrderConflictException(String message) { super("order.conflict", null, message); }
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
    public record Round(long id, LocalDateTime orderedAt, String status, String note,
                        List<OrderedLine> items, BigDecimal total, boolean cancelable) {
        public String totalText() { return money(total); }
        public String time() { return DATE_TIME.format(orderedAt); }
        public String orderedAtIso() { return orderedAt.atZone(RESTAURANT_ZONE).toOffsetDateTime().toString(); }
        public long waitMinutes() { return elapsedMinutes(orderedAt); }
    }
    public record KitchenTicket(long sessionId, long orderId, long itemId, String tableNames,
                                String name, BigDecimal quantity, String unit, String note,
                                String orderNote, String status, LocalDateTime orderedAt) {
        public String time() { return DATE_TIME.format(orderedAt); }
        public String orderedAtIso() { return orderedAt.atZone(RESTAURANT_ZONE).toOffsetDateTime().toString(); }
        public long waitMinutes() { return elapsedMinutes(orderedAt); }
    }
    public record KitchenBoard(List<KitchenTicket> waiting, List<KitchenTicket> preparing,
                               List<KitchenTicket> ready) {}
    public record View(Map<String, Object> session, List<CategoryOption> categories,
                       List<MenuOption> menu, List<Round> rounds, BigDecimal previousTotal,
                       boolean canSubmit, boolean canKitchen, boolean canServe) {
        public String previousTotalText() { return money(previousTotal); }
    }
    public record PlacedOrder(long id, BigDecimal total) {}

    private static final DateTimeFormatter DATE_TIME = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");
    private static final ZoneId RESTAURANT_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");
    private static final BigDecimal MAX_QUANTITY = new BigDecimal("9999999.999");
    private final OrderRepository orders;
    private final SessionService sessions;

    public OrderService(OrderRepository orders, SessionService sessions) {
        this.orders = orders;
        this.sessions = sessions;
    }

    public View view(long sessionId, String query, Long categoryId, Authentication authentication) {
        Map<String, Object> session = session(sessionId, false);
        String search = query == null ? "" : query.trim();
        if (search.length() > 80) search = search.substring(0, 80);
        List<CategoryOption> categories = orders.categories().stream()
                .map(row -> new CategoryOption(row.id(), row.name())).toList();
        List<MenuOption> menu = orders.menu(search, categoryId).stream()
                .map(row -> new MenuOption(row.id(), row.categoryId(), row.name(), row.description(),
                        row.price(), row.unit())).toList();

        List<Round> rounds = new ArrayList<>();
        BigDecimal previousTotal = BigDecimal.ZERO;
        for (Map<String, Object> order : orders.orders(sessionId)) {
            long orderId = ((Number) order.get("ORDER_ID")).longValue();
            List<OrderedLine> lines = orders.lines(orderId).stream().map(row ->
                    new OrderedLine(row.id(), row.name(), row.quantity(), row.unitPrice(), row.unit(),
                            row.note(), row.status(), "CANCELLED".equals(row.status()) ? BigDecimal.ZERO
                                    : lineTotal(row.unitPrice(), row.quantity()))).toList();
            BigDecimal total = lines.stream().map(OrderedLine::total).reduce(BigDecimal.ZERO, BigDecimal::add);
            previousTotal = previousTotal.add(total);
            boolean cancelable = Set.of("PENDING", "CONFIRMED").contains(order.get("STATUS"))
                    && !lines.isEmpty() && lines.stream().allMatch(line -> "WAITING".equals(line.status()));
            rounds.add(new Round(orderId, ((Timestamp) order.get("ORDER_TIME")).toLocalDateTime(),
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

    public KitchenBoard kitchenBoard() {
        List<KitchenTicket> waiting = new ArrayList<>();
        List<KitchenTicket> preparing = new ArrayList<>();
        List<KitchenTicket> ready = new ArrayList<>();
        for (OrderRepository.KitchenRow row : orders.kitchenItems()) {
            KitchenTicket ticket = new KitchenTicket(row.sessionId(), row.orderId(), row.itemId(),
                    row.tableNames(), row.name(), row.quantity(), row.unit(), row.note(),
                    row.orderNote(), row.status(), row.orderedAt().toLocalDateTime());
            switch (row.status()) {
                case "WAITING" -> waiting.add(ticket);
                case "PREPARING" -> preparing.add(ticket);
                case "READY" -> ready.add(ticket);
                default -> throw new IllegalStateException("Trạng thái món không hợp lệ trong bảng bếp.");
            }
        }
        LocalDate today = LocalDate.now(RESTAURANT_ZONE);
        Comparator<KitchenTicket> byPriority = Comparator
                .comparing((KitchenTicket ticket) -> !ticket.orderedAt().toLocalDate().equals(today))
                .thenComparing(KitchenTicket::orderedAt).thenComparingLong(KitchenTicket::itemId);
        waiting.sort(byPriority);
        preparing.sort(byPriority);
        ready.sort(byPriority);
        return new KitchenBoard(waiting, preparing, ready);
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
        Long orderId = orders.create(sessionId, employeeId, note);
        if (orderId == null) throw new IllegalStateException("Oracle không trả về mã order.");
        BigDecimal total = BigDecimal.ZERO;
        for (OrderLineForm line : form.getItems()) {
            if (line == null || line.getItemId() == null || line.getItemId() < 1)
                throw new OrderConflictException("Có món không hợp lệ trong phiếu gọi.");
            BigDecimal quantity = validQuantity(line.getQuantity());
            String lineNote = optional(line.getNote());
            if (lineNote != null && lineNote.length() > 500)
                throw new OrderConflictException("Ghi chú món tối đa 500 ký tự.");
            Map<String, Object> item = orders.lockMenuItem(line.getItemId()).orElse(null);
            if (item == null || ((Number) item.get("IS_ACTIVE")).intValue() != 1
                    || ((Number) item.get("IS_AVAILABLE")).intValue() != 1
                    || ((Number) item.get("CATEGORY_ACTIVE")).intValue() != 1)
                throw new OrderConflictException("Món đã ngừng bán hoặc không tồn tại. Vui lòng tải lại thực đơn.");
            String unit = (String) item.get("SELLING_UNIT");
            if (!"KG".equals(unit) && quantity.stripTrailingZeros().scale() > 0)
                throw new OrderConflictException("Món bán theo suất hoặc đơn vị chỉ nhận số lượng nguyên.");
            BigDecimal price = (BigDecimal) item.get("CURRENT_PRICE");
            total = total.add(lineTotal(price, quantity));
            orders.addItem(orderId, line.getItemId(), (String) item.get("ITEM_NAME"),
                    quantity, price, unit, lineNote);
        }
        return new PlacedOrder(orderId, total);
    }

    @Transactional
    public void transitionItem(long sessionId, long orderId, long itemId, String target, Authentication authentication) {
        Map<String, Object> session = session(sessionId, true);
        requireOpen(session);
        if (Set.of("PREPARING", "READY").contains(target)) requireKitchen(authentication);
        else if (Set.of("SERVED", "CANCELLED").contains(target)) requireAssignedWaiterOrManager(session, authentication);
        else throw new OrderConflictException("Trạng thái món không hợp lệ.");
        String orderStatus = orders.lockOrderStatus(sessionId, orderId).orElseThrow(() ->
                new ResourceNotFoundException("Không tìm thấy lượt gọi món."));
        if ("CANCELLED".equals(orderStatus))
            throw new OrderConflictException("Lượt gọi món đã hủy.");
        String current = orders.lockItemStatus(orderId, itemId).orElseThrow(() ->
                new ResourceNotFoundException("Không tìm thấy món đã gọi."));
        boolean allowed = switch (target) {
            case "PREPARING", "CANCELLED" -> "WAITING".equals(current);
            case "READY" -> "PREPARING".equals(current);
            case "SERVED" -> "READY".equals(current);
            default -> false;
        };
        if (!allowed) throw new OrderConflictException("Không thể chuyển món từ trạng thái hiện tại.");
        orders.setItemStatus(itemId, target);
        refreshOrderStatus(orderId);
    }

    @Transactional
    public void cancelOrder(long sessionId, long orderId, Authentication authentication) {
        Map<String, Object> session = session(sessionId, true);
        requireOpen(session);
        requireAssignedWaiterOrManager(session, authentication);
        String status = orders.lockOrderStatus(sessionId, orderId).orElseThrow(() ->
                new ResourceNotFoundException("Không tìm thấy lượt gọi món."));
        if (!Set.of("PENDING", "CONFIRMED").contains(status))
            throw new OrderConflictException("Lượt gọi món đã được chế biến hoặc đã hủy.");
        List<String> statuses = orders.itemStatuses(orderId, true);
        if (statuses.isEmpty() || statuses.stream().anyMatch(value -> !"WAITING".equals(value)))
            throw new OrderConflictException("Chỉ hủy toàn bộ lượt khi các món còn đang chờ bếp.");
        orders.cancelItems(orderId);
        orders.cancelOrder(orderId);
    }

    private void refreshOrderStatus(long orderId) {
        List<String> statuses = orders.itemStatuses(orderId, false);
        String status;
        if (statuses.stream().allMatch("CANCELLED"::equals)) status = "CANCELLED";
        else if (statuses.stream().allMatch(value -> Set.of("SERVED", "CANCELLED").contains(value))) status = "SERVED";
        else if (statuses.stream().anyMatch(value -> Set.of("PREPARING", "READY", "SERVED").contains(value))) status = "PREPARING";
        else status = "CONFIRMED";
        orders.setOrderStatus(orderId, status);
    }

    private Map<String, Object> session(long id, boolean lock) {
        return orders.session(id, lock).orElseThrow(() ->
                new ResourceNotFoundException("Không tìm thấy phiên phục vụ."));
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

    private static long elapsedMinutes(LocalDateTime orderedAt) {
        return Math.max(0, Duration.between(orderedAt, LocalDateTime.now(RESTAURANT_ZONE)).toMinutes());
    }

    private static String money(BigDecimal amount) {
        return NumberFormat.getNumberInstance(Locale.forLanguageTag("vi-VN")).format(amount) + " ₫";
    }
}
