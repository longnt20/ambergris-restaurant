package com.ambergris.ambergris.repository;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.util.List;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class PaymentRepository {
    public record PaymentRow(long id, BigDecimal amount, String method, String reference, Timestamp paidAt) {}

    private final JdbcTemplate jdbc;
    public PaymentRepository(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    public List<PaymentRow> successful(long billId) {
        return jdbc.query("SELECT PAYMENT_ID, AMOUNT, PAYMENT_METHOD, "
                + "TRANSACTION_REFERENCE, PAID_AT FROM PAYMENTS WHERE BILL_ID=? AND PAYMENT_STATUS='SUCCESS' "
                + "ORDER BY PAYMENT_ID DESC", (rs, n) -> new PaymentRow(rs.getLong("PAYMENT_ID"),
                        rs.getBigDecimal("AMOUNT"), rs.getString("PAYMENT_METHOD"),
                        rs.getString("TRANSACTION_REFERENCE"), rs.getTimestamp("PAID_AT")), billId);
    }

    public BigDecimal received(long billId) {
        return jdbc.queryForObject("SELECT NVL(SUM(AMOUNT),0) FROM PAYMENTS "
                + "WHERE BILL_ID=? AND PAYMENT_STATUS='SUCCESS'", BigDecimal.class, billId);
    }

    public long countReference(String reference) {
        Long result = jdbc.queryForObject("SELECT COUNT(*) FROM PAYMENTS WHERE TRANSACTION_REFERENCE=?",
                Long.class, reference);
        return result == null ? 0 : result;
    }

    public void create(long billId, BigDecimal amount, String method, String reference) {
        jdbc.update("INSERT INTO PAYMENTS (BILL_ID, AMOUNT, PAYMENT_METHOD, PAYMENT_STATUS, "
                + "TRANSACTION_REFERENCE, PAID_AT) VALUES (?, ?, ?, 'SUCCESS', ?, SYSTIMESTAMP)",
                billId, amount, method, reference);
    }
}
