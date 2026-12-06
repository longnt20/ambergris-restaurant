package com.ambergris.ambergris.service;

import com.ambergris.ambergris.dto.BillForm;
import com.ambergris.ambergris.dto.PaymentForm;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.PreparedStatement;
import java.sql.Timestamp;
import java.text.NumberFormat;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class BillService {
    public static class BillConflictException extends RuntimeException {
        public BillConflictException(String message) { super(message); }
    }

    public record Line(String name, BigDecimal quantity, String unit, BigDecimal unitPrice,
                       BigDecimal total, String status) {
        public String unitPriceText() { return money(unitPrice); }
        public String totalText() { return money(total); }
    }
    public record Payment(long id, BigDecimal amount, String method, String reference, String paidAt) {
        public String amountText() { return money(amount); }
    }
    public record Summary(long id, long sessionId, String tables, BigDecimal finalAmount,
                          String status, String paymentStatus, String issuedAt) {
        public String finalText() { return money(finalAmount); }
    }
    public record Preview(Map<String, Object> session, List<Line> lines, BigDecimal subtotal,
                          Long existingBillId, boolean ready) {
        public String subtotalText() { return money(subtotal); }
    }
    public record Detail(Map<String, Object> bill, List<Line> lines, List<Payment> payments,
                         BigDecimal paid, BigDecimal remaining) {
        public String issuedAtText() { return dateTime((Timestamp) bill.get("ISSUED_AT")); }
        public String subtotalText() { return money((BigDecimal) bill.get("SUBTOTAL_AMOUNT")); }
        public String discountText() { return money((BigDecimal) bill.get("DISCOUNT_AMOUNT")); }
        public String taxText() { return money((BigDecimal) bill.get("TAX_AMOUNT")); }
        public String serviceText() { return money((BigDecimal) bill.get("SERVICE_CHARGE_AMOUNT")); }
        public String finalText() { return money((BigDecimal) bill.get("FINAL_AMOUNT")); }
        public String paidText() { return money(paid); }
        public String remainingText() { return money(remaining); }
        public boolean payable() {
            return "ACTIVE".equals(bill.get("SESSION_STATUS")) && "ISSUED".equals(bill.get("STATUS"))
                    && remaining.signum() > 0;
        }
    }

    private static final DateTimeFormatter DATE_TIME = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");
    private static final BigDecimal MAX_AMOUNT = new BigDecimal("999999999999.99");
    private final JdbcTemplate jdbc;
    private final SessionService sessions;

    public BillService(JdbcTemplate jdbc, SessionService sessions) {
        this.jdbc = jdbc;
        this.sessions = sessions;
    }

    public List<Summary> recent() {
        return jdbc.query("SELECT b.BILL_ID, b.SESSION_ID, b.FINAL_AMOUNT, b.STATUS, b.PAYMENT_STATUS, "
                + "b.ISSUED_AT, (SELECT LISTAGG(t.TABLE_NUMBER, ', ') WITHIN GROUP (ORDER BY t.TABLE_NUMBER) "
                + "FROM SESSION_TABLES st JOIN RESTAURANT_TABLES t ON t.TABLE_ID=st.TABLE_ID "
                + "WHERE st.SESSION_ID=b.SESSION_ID) TABLE_NAMES FROM BILLS b "
                + "ORDER BY b.BILL_ID DESC FETCH FIRST 50 ROWS ONLY",
                (rs, row) -> new Summary(rs.getLong("BILL_ID"), rs.getLong("SESSION_ID"),
                        rs.getString("TABLE_NAMES"), rs.getBigDecimal("FINAL_AMOUNT"),
                        rs.getString("STATUS"), rs.getString("PAYMENT_STATUS"),
                        dateTime(rs.getTimestamp("ISSUED_AT"))));
    }

    public List<Map<String, Object>> awaitingBills() {
        return jdbc.queryForList("SELECT s.SESSION_ID, s.NUMBER_OF_PEOPLE, "
                + "(SELECT LISTAGG(t.TABLE_NUMBER, ', ') WITHIN GROUP (ORDER BY t.TABLE_NUMBER) "
                + "FROM SESSION_TABLES st JOIN RESTAURANT_TABLES t ON t.TABLE_ID=st.TABLE_ID "
                + "WHERE st.SESSION_ID=s.SESSION_ID) TABLE_NAMES FROM SERVICE_SESSIONS s "
                + "WHERE s.STATUS='ACTIVE' AND NOT EXISTS (SELECT 1 FROM BILLS b WHERE b.SESSION_ID=s.SESSION_ID) "
                + "AND EXISTS (SELECT 1 FROM ORDERS o JOIN ORDER_ITEMS oi ON oi.ORDER_ID=o.ORDER_ID "
                + "WHERE o.SESSION_ID=s.SESSION_ID AND o.STATUS<>'CANCELLED' AND oi.STATUS='SERVED') "
                + "AND NOT EXISTS (SELECT 1 FROM ORDERS o JOIN ORDER_ITEMS oi ON oi.ORDER_ID=o.ORDER_ID "
                + "WHERE o.SESSION_ID=s.SESSION_ID AND o.STATUS<>'CANCELLED' "
                + "AND oi.STATUS NOT IN ('SERVED','CANCELLED')) "
                + "ORDER BY s.SESSION_ID DESC FETCH FIRST 30 ROWS ONLY");
    }

    public Preview preview(long sessionId) {
        Map<String, Object> session = session(sessionId, false);
        List<Long> bills = jdbc.queryForList("SELECT BILL_ID FROM BILLS WHERE SESSION_ID=?", Long.class, sessionId);
        List<Line> lines = lines(sessionId);
        return new Preview(session, lines, subtotal(lines), bills.isEmpty() ? null : bills.getFirst(),
                !lines.isEmpty() && lines.stream().allMatch(line -> "SERVED".equals(line.status())));
    }

    @Transactional
    public long issue(long sessionId, BillForm form, Authentication authentication) {
        requireCashier(authentication);
        if (form == null) throw new BillConflictException("Vui lòng nhập thông tin hóa đơn.");
        Map<String, Object> session = session(sessionId, true);
        if (!"ACTIVE".equals(session.get("STATUS"))) throw new BillConflictException("Phiên đã đóng.");
        Long existing = jdbc.queryForObject("SELECT COUNT(*) FROM BILLS WHERE SESSION_ID=?", Long.class, sessionId);
        if (existing != null && existing > 0) throw new BillConflictException("Phiên đã có hóa đơn; không thể lập thêm.");
        List<Line> lines = lines(sessionId);
        if (lines.isEmpty()) throw new BillConflictException("Phiên chưa có món hợp lệ để lập hóa đơn.");
        if (lines.stream().anyMatch(line -> !"SERVED".equals(line.status())))
            throw new BillConflictException("Chỉ lập hóa đơn khi mọi món chưa hủy đã phục vụ.");
        BigDecimal subtotal = subtotal(lines);
        BigDecimal discount = nonNegative(form.getDiscountAmount(), "Giảm giá");
        BigDecimal tax = nonNegative(form.getTaxAmount(), "Thuế");
        BigDecimal charge = nonNegative(form.getServiceChargeAmount(), "Phí phục vụ");
        if (discount.compareTo(subtotal) > 0) throw new BillConflictException("Giảm giá không được vượt tạm tính.");
        BigDecimal total = subtotal.subtract(discount).add(tax).add(charge);
        if (total.compareTo(MAX_AMOUNT) > 0) throw new BillConflictException("Tổng hóa đơn vượt giới hạn Oracle.");
        long employeeId = sessions.currentEmployeeId(authentication);
        GeneratedKeyHolder key = new GeneratedKeyHolder();
        jdbc.update(connection -> {
            PreparedStatement statement = connection.prepareStatement("INSERT INTO BILLS "
                    + "(SESSION_ID, EMPLOYEE_ID, ISSUED_AT, SUBTOTAL_AMOUNT, DISCOUNT_AMOUNT, TAX_AMOUNT, "
                    + "SERVICE_CHARGE_AMOUNT, FINAL_AMOUNT, STATUS, PAYMENT_STATUS) "
                    + "VALUES (?, ?, SYSTIMESTAMP, ?, ?, ?, ?, ?, 'ISSUED', ?)", new String[] {"BILL_ID"});
            statement.setLong(1, sessionId);
            statement.setLong(2, employeeId);
            statement.setBigDecimal(3, subtotal);
            statement.setBigDecimal(4, discount);
            statement.setBigDecimal(5, tax);
            statement.setBigDecimal(6, charge);
            statement.setBigDecimal(7, total);
            statement.setString(8, total.signum() == 0 ? "PAID" : "UNPAID");
            return statement;
        }, key);
        Number id = key.getKey();
        if (id == null) throw new IllegalStateException("Oracle không trả về mã hóa đơn.");
        if (total.signum() == 0) sessions.close(sessionId);
        return id.longValue();
    }

    public Detail detail(long billId) {
        List<Map<String, Object>> rows = jdbc.queryForList("SELECT b.*, s.STATUS SESSION_STATUS, "
                + "s.NUMBER_OF_PEOPLE, e.FULL_NAME EMPLOYEE_NAME, "
                + "(SELECT LISTAGG(t.TABLE_NUMBER, ', ') WITHIN GROUP (ORDER BY t.TABLE_NUMBER) "
                + "FROM SESSION_TABLES st JOIN RESTAURANT_TABLES t ON t.TABLE_ID=st.TABLE_ID "
                + "WHERE st.SESSION_ID=s.SESSION_ID) TABLE_NAMES FROM BILLS b "
                + "JOIN SERVICE_SESSIONS s ON s.SESSION_ID=b.SESSION_ID "
                + "JOIN EMPLOYEES e ON e.EMPLOYEE_ID=b.EMPLOYEE_ID WHERE b.BILL_ID=?", billId);
        if (rows.isEmpty()) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy hóa đơn.");
        Map<String, Object> bill = rows.getFirst();
        List<Payment> payments = jdbc.query("SELECT PAYMENT_ID, AMOUNT, PAYMENT_METHOD, "
                + "TRANSACTION_REFERENCE, PAID_AT FROM PAYMENTS WHERE BILL_ID=? AND PAYMENT_STATUS='SUCCESS' "
                + "ORDER BY PAYMENT_ID DESC", (rs, row) -> new Payment(rs.getLong("PAYMENT_ID"),
                        rs.getBigDecimal("AMOUNT"), rs.getString("PAYMENT_METHOD"),
                        rs.getString("TRANSACTION_REFERENCE"), dateTime(rs.getTimestamp("PAID_AT"))), billId);
        BigDecimal paid = payments.stream().map(Payment::amount).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal remaining = ((BigDecimal) bill.get("FINAL_AMOUNT")).subtract(paid).max(BigDecimal.ZERO);
        return new Detail(bill, lines(((Number) bill.get("SESSION_ID")).longValue()), payments, paid, remaining);
    }

    @Transactional
    public void pay(long billId, PaymentForm form, Authentication authentication) {
        requireCashier(authentication);
        List<Long> ids = jdbc.queryForList("SELECT SESSION_ID FROM BILLS WHERE BILL_ID=?", Long.class, billId);
        if (ids.isEmpty()) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy hóa đơn.");
        long sessionId = ids.getFirst();
        Map<String, Object> session = session(sessionId, true);
        if (!"ACTIVE".equals(session.get("STATUS"))) throw new BillConflictException("Phiên đã đóng; không thể thu thêm tiền.");
        Map<String, Object> bill = jdbc.queryForMap("SELECT FINAL_AMOUNT, STATUS, PAYMENT_STATUS FROM BILLS "
                + "WHERE BILL_ID=? AND SESSION_ID=? FOR UPDATE", billId, sessionId);
        if (!"ISSUED".equals(bill.get("STATUS")) || "PAID".equals(bill.get("PAYMENT_STATUS")))
            throw new BillConflictException("Hóa đơn không còn ở trạng thái cho phép thu tiền.");
        BigDecimal amount = positive(form == null ? null : form.getAmount());
        String method = form.getPaymentMethod();
        if (method == null || !Set.of("CASH", "BANK_TRANSFER").contains(method))
            throw new BillConflictException("Phương thức thanh toán không hợp lệ.");
        BigDecimal received = jdbc.queryForObject("SELECT NVL(SUM(AMOUNT),0) FROM PAYMENTS "
                + "WHERE BILL_ID=? AND PAYMENT_STATUS='SUCCESS'", BigDecimal.class, billId);
        BigDecimal due = (BigDecimal) bill.get("FINAL_AMOUNT");
        BigDecimal remaining = due.subtract(received == null ? BigDecimal.ZERO : received);
        if (remaining.signum() <= 0 || amount.compareTo(remaining) > 0)
            throw new BillConflictException("Số tiền thu vượt số còn lại của hóa đơn.");
        String reference = reference(form, method);
        Long duplicate = jdbc.queryForObject("SELECT COUNT(*) FROM PAYMENTS WHERE TRANSACTION_REFERENCE=?", Long.class, reference);
        if (duplicate != null && duplicate > 0) throw new BillConflictException("Giao dịch này đã được ghi nhận.");
        jdbc.update("INSERT INTO PAYMENTS (BILL_ID, AMOUNT, PAYMENT_METHOD, PAYMENT_STATUS, "
                + "TRANSACTION_REFERENCE, PAID_AT) VALUES (?, ?, ?, 'SUCCESS', ?, SYSTIMESTAMP)",
                billId, amount, method, reference);
        boolean complete = amount.compareTo(remaining) == 0;
        jdbc.update("UPDATE BILLS SET PAYMENT_STATUS=? WHERE BILL_ID=?",
                complete ? "PAID" : "PARTIALLY_PAID", billId);
        if (complete) sessions.close(sessionId);
    }

    private Map<String, Object> session(long id, boolean lock) {
        List<Map<String, Object>> rows = jdbc.queryForList("SELECT s.SESSION_ID, s.STATUS, s.NUMBER_OF_PEOPLE, "
                + "(SELECT LISTAGG(t.TABLE_NUMBER, ', ') WITHIN GROUP (ORDER BY t.TABLE_NUMBER) "
                + "FROM SESSION_TABLES st JOIN RESTAURANT_TABLES t ON t.TABLE_ID=st.TABLE_ID "
                + "WHERE st.SESSION_ID=s.SESSION_ID) TABLE_NAMES FROM SERVICE_SESSIONS s WHERE s.SESSION_ID=?"
                + (lock ? " FOR UPDATE OF s.STATUS" : ""), id);
        if (rows.isEmpty()) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy phiên phục vụ.");
        return rows.getFirst();
    }

    private List<Line> lines(long sessionId) {
        return jdbc.query("SELECT oi.ITEM_NAME_SNAPSHOT, oi.QUANTITY, oi.UNIT_NAME, oi.UNIT_PRICE, oi.STATUS "
                + "FROM ORDERS o JOIN ORDER_ITEMS oi ON oi.ORDER_ID=o.ORDER_ID "
                + "WHERE o.SESSION_ID=? AND o.STATUS<>'CANCELLED' AND oi.STATUS<>'CANCELLED' "
                + "ORDER BY o.ORDER_ID, oi.ORDER_ITEM_ID", (rs, row) -> {
                    BigDecimal quantity = rs.getBigDecimal("QUANTITY");
                    BigDecimal price = rs.getBigDecimal("UNIT_PRICE");
                    return new Line(rs.getString("ITEM_NAME_SNAPSHOT"), quantity, rs.getString("UNIT_NAME"),
                            price, price.multiply(quantity).setScale(2, RoundingMode.HALF_UP), rs.getString("STATUS"));
                }, sessionId);
    }

    private static BigDecimal subtotal(List<Line> lines) {
        return lines.stream().map(Line::total).reduce(BigDecimal.ZERO, BigDecimal::add).setScale(2);
    }
    private static BigDecimal nonNegative(BigDecimal raw, String label) {
        if (raw == null || raw.signum() < 0 || raw.scale() > 2 || raw.compareTo(MAX_AMOUNT) > 0)
            throw new BillConflictException(label + " phải là số tiền không âm, tối đa 2 chữ số thập phân.");
        return raw.setScale(2);
    }
    private static BigDecimal positive(BigDecimal raw) {
        if (raw == null || raw.signum() <= 0 || raw.scale() > 2 || raw.compareTo(MAX_AMOUNT) > 0)
            throw new BillConflictException("Số tiền thu phải dương, tối đa 2 chữ số thập phân.");
        return raw.setScale(2);
    }
    private static String reference(PaymentForm form, String method) {
        if ("BANK_TRANSFER".equals(method)) {
            String reference = form.getTransactionReference() == null ? "" : form.getTransactionReference().trim();
            if (reference.isBlank() || reference.length() > 100)
                throw new BillConflictException("Chuyển khoản cần mã tham chiếu giao dịch, tối đa 100 ký tự.");
            return reference;
        }
        try { return "CASH-" + UUID.fromString(form.getRequestKey()); }
        catch (RuntimeException ex) { throw new BillConflictException("Mã yêu cầu thanh toán không hợp lệ. Vui lòng tải lại trang."); }
    }
    private static void requireCashier(Authentication authentication) {
        if (authentication == null || authentication.getAuthorities().stream()
                .noneMatch(authority -> Set.of("ROLE_ADMIN", "ROLE_MANAGER", "ROLE_CASHIER")
                        .contains(authority.getAuthority())))
            throw new BillConflictException("Chỉ thu ngân hoặc quản lý được thao tác hóa đơn.");
    }
    private static String dateTime(Timestamp value) { return value == null ? "—" : DATE_TIME.format(value.toLocalDateTime()); }
    private static String money(BigDecimal value) {
        return NumberFormat.getNumberInstance(Locale.forLanguageTag("vi-VN")).format(value) + " ₫";
    }
}
