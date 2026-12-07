package com.ambergris.ambergris.service;

import com.ambergris.ambergris.exception.ResourceNotFoundException;
import com.ambergris.ambergris.exception.BusinessConflictException;
import com.ambergris.ambergris.exception.OracleConstraint;
import com.ambergris.ambergris.dto.BillForm;
import com.ambergris.ambergris.dto.PaymentForm;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Timestamp;
import java.text.NumberFormat;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import com.ambergris.ambergris.repository.BillRepository;
import com.ambergris.ambergris.repository.PaymentRepository;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class BillService {
    public static class BillConflictException extends BusinessConflictException {
        public BillConflictException(String message) { super("bill.conflict", null, message); }
        public BillConflictException(String code, String message) { super(code, null, message); }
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
    private final BillRepository bills;
    private final PaymentRepository payments;
    private final SessionService sessions;

    public BillService(BillRepository bills, PaymentRepository payments, SessionService sessions) {
        this.bills = bills;
        this.payments = payments;
        this.sessions = sessions;
    }

    public List<Summary> recent() {
        return bills.recent().stream().map(row -> new Summary(row.id(), row.sessionId(), row.tables(),
                row.amount(), row.status(), row.paymentStatus(), dateTime(row.issuedAt()))).toList();
    }

    public List<Map<String, Object>> awaitingBills() { return bills.awaitingBills(); }

    public Preview preview(long sessionId) {
        Map<String, Object> session = session(sessionId, false);
        List<Long> existingBills = bills.billIds(sessionId);
        List<Line> lines = lines(sessionId);
        return new Preview(session, lines, subtotal(lines), existingBills.isEmpty() ? null : existingBills.getFirst(),
                !lines.isEmpty() && lines.stream().allMatch(line -> "SERVED".equals(line.status())));
    }

    @Transactional
    public long issue(long sessionId, BillForm form, Authentication authentication) {
        requireCashier(authentication);
        if (form == null) throw new BillConflictException("Vui lòng nhập thông tin hóa đơn.");
        Map<String, Object> session = session(sessionId, true);
        if (!"ACTIVE".equals(session.get("STATUS"))) throw new BillConflictException("Phiên đã đóng.");
        if (bills.countForSession(sessionId) > 0) throw new BillConflictException("Phiên đã có hóa đơn; không thể lập thêm.");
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
        Long id;
        try {
            id = bills.create(sessionId, employeeId, subtotal, discount, tax, charge, total,
                    total.signum() == 0 ? "PAID" : "UNPAID");
        } catch (DataIntegrityViolationException ex) {
            if (OracleConstraint.unique(ex, "UQ_BILL_SESSION"))
                throw new BillConflictException("bill.session_exists", "Phiên đã có hóa đơn; không thể lập thêm.");
            throw ex;
        }
        if (id == null) throw new IllegalStateException("Oracle không trả về mã hóa đơn.");
        if (total.signum() == 0) sessions.close(sessionId);
        return id;
    }

    public Detail detail(long billId) {
        Map<String, Object> bill = bills.detail(billId).orElseThrow(() -> billNotFound());
        List<Payment> successful = payments.successful(billId).stream()
                .map(row -> new Payment(row.id(), row.amount(), row.method(), row.reference(),
                        dateTime(row.paidAt()))).toList();
        BigDecimal paid = successful.stream().map(Payment::amount).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal remaining = ((BigDecimal) bill.get("FINAL_AMOUNT")).subtract(paid).max(BigDecimal.ZERO);
        return new Detail(bill, lines(((Number) bill.get("SESSION_ID")).longValue()), successful, paid, remaining);
    }

    @Transactional
    public void pay(long billId, PaymentForm form, Authentication authentication) {
        requireCashier(authentication);
        long sessionId = bills.sessionId(billId).orElseThrow(() -> billNotFound());
        Map<String, Object> session = session(sessionId, true);
        if (!"ACTIVE".equals(session.get("STATUS")))
            throw new BillConflictException("Phiên đã đóng; không thể thu thêm tiền.");
        Map<String, Object> bill = bills.lockForPayment(billId, sessionId).orElseThrow(() -> billNotFound());
        if (!"ISSUED".equals(bill.get("STATUS")) || "PAID".equals(bill.get("PAYMENT_STATUS")))
            throw new BillConflictException("Hóa đơn không còn ở trạng thái cho phép thu tiền.");
        BigDecimal amount = positive(form == null ? null : form.getAmount());
        String method = form.getPaymentMethod();
        if (method == null || !Set.of("CASH", "BANK_TRANSFER").contains(method))
            throw new BillConflictException("Phương thức thanh toán không hợp lệ.");
        BigDecimal received = payments.received(billId);
        BigDecimal due = (BigDecimal) bill.get("FINAL_AMOUNT");
        BigDecimal remaining = due.subtract(received == null ? BigDecimal.ZERO : received);
        if (remaining.signum() <= 0 || amount.compareTo(remaining) > 0)
            throw new BillConflictException("Số tiền thu vượt số còn lại của hóa đơn.");
        String reference = reference(form, method);
        if (payments.countReference(reference) > 0)
            throw new BillConflictException("Giao dịch này đã được ghi nhận.");
        try {
            payments.create(billId, amount, method, reference);
        } catch (DataIntegrityViolationException ex) {
            if (OracleConstraint.unique(ex, "UQ_PAYMENT_TRANSACTION"))
                throw new BillConflictException("payment.reference_used", "Giao dịch này đã được ghi nhận.");
            throw ex;
        }
        boolean complete = amount.compareTo(remaining) == 0;
        bills.setPaymentStatus(billId, complete ? "PAID" : "PARTIALLY_PAID");
        if (complete) sessions.close(sessionId);
    }

    private Map<String, Object> session(long id, boolean lock) {
        return bills.session(id, lock).orElseThrow(() ->
                new ResourceNotFoundException("Không tìm thấy phiên phục vụ."));
    }

    private static ResourceNotFoundException billNotFound() {
        return new ResourceNotFoundException("Không tìm thấy hóa đơn.");
    }

    private List<Line> lines(long sessionId) {
        return bills.lines(sessionId).stream().map(row -> new Line(row.name(), row.quantity(), row.unit(),
                row.price(), row.price().multiply(row.quantity()).setScale(2, RoundingMode.HALF_UP),
                row.status())).toList();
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
