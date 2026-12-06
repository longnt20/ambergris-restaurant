package com.ambergris.ambergris.service;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

@Service
public class ReportService {
    public record Report(BigDecimal revenue, long invoices, long payments, BigDecimal averageInvoice,
                         List<Map<String, Object>> daily, List<Map<String, Object>> methods,
                         List<Map<String, Object>> bestSellers, List<Map<String, Object>> areas, String error) {}
    private final JdbcTemplate jdbc;
    public ReportService(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    public Report calculate(LocalDate from, LocalDate through) {
        if (from == null || through == null || from.isAfter(through) || through.isAfter(from.plusDays(366)))
            throw new IllegalArgumentException("Khoảng ngày không hợp lệ hoặc dài hơn 366 ngày.");
        Timestamp start = Timestamp.valueOf(from.atStartOfDay());
        Timestamp end = Timestamp.valueOf(through.plusDays(1).atStartOfDay());
        String paid = " FROM PAYMENTS p WHERE p.PAYMENT_STATUS='SUCCESS' AND p.PAID_AT >= ? AND p.PAID_AT < ?";
        try {
            Map<String, Object> summary = jdbc.queryForMap("SELECT NVL(SUM(p.AMOUNT),0) REVENUE, COUNT(*) PAYMENTS, COUNT(DISTINCT p.BILL_ID) INVOICES" + paid, start, end);
            BigDecimal revenue = (BigDecimal) summary.get("REVENUE");
            long invoices = ((Number) summary.get("INVOICES")).longValue();
            long payments = ((Number) summary.get("PAYMENTS")).longValue();
            BigDecimal average = invoices == 0 ? BigDecimal.ZERO
                    : revenue.divide(BigDecimal.valueOf(invoices), 0, java.math.RoundingMode.HALF_UP);
            List<Map<String, Object>> daily = jdbc.queryForList(
                    "SELECT TO_CHAR(d.REPORT_DATE,'DD/MM/YYYY') REPORT_DATE, NVL(SUM(p.AMOUNT),0) TOTAL "
                    + "FROM (SELECT TRUNC(?) + LEVEL - 1 REPORT_DATE FROM DUAL CONNECT BY LEVEL <= ?) d "
                    + "LEFT JOIN PAYMENTS p ON p.PAID_AT >= d.REPORT_DATE AND p.PAID_AT < d.REPORT_DATE + 1 "
                    + "AND p.PAYMENT_STATUS='SUCCESS' GROUP BY d.REPORT_DATE ORDER BY d.REPORT_DATE",
                    java.sql.Date.valueOf(from), java.time.temporal.ChronoUnit.DAYS.between(from, through) + 1);
            List<Map<String, Object>> methods = jdbc.queryForList(
                    "SELECT p.PAYMENT_METHOD METHOD, SUM(p.AMOUNT) TOTAL" + paid
                    + " GROUP BY p.PAYMENT_METHOD ORDER BY TOTAL DESC", start, end);
            List<Map<String, Object>> bestSellers = jdbc.queryForList(
                    "SELECT oi.ITEM_NAME_SNAPSHOT ITEM_NAME, SUM(oi.QUANTITY) QUANTITY, "
                    + "SUM(oi.QUANTITY * oi.UNIT_PRICE) GROSS_AMOUNT "
                    + "FROM ORDER_ITEMS oi JOIN ORDERS o ON o.ORDER_ID=oi.ORDER_ID "
                    + "WHERE o.ORDER_TIME >= ? AND o.ORDER_TIME < ? "
                    + "AND o.STATUS <> 'CANCELLED' AND oi.STATUS <> 'CANCELLED' "
                    + "GROUP BY oi.ITEM_NAME_SNAPSHOT ORDER BY GROSS_AMOUNT DESC FETCH FIRST 5 ROWS ONLY", start, end);
            List<Map<String, Object>> areas = jdbc.queryForList(
                    "SELECT t.AREA, COUNT(DISTINCT t.TABLE_ID) TABLES, COUNT(DISTINCT s.SESSION_ID) SESSIONS "
                    + "FROM RESTAURANT_TABLES t LEFT JOIN SESSION_TABLES st ON st.TABLE_ID=t.TABLE_ID "
                    + "LEFT JOIN SERVICE_SESSIONS s ON s.SESSION_ID=st.SESSION_ID AND s.STATUS<>'CANCELLED' "
                    + "AND s.START_TIME < ? AND NVL(s.END_TIME,SYSTIMESTAMP) >= ? "
                    + "GROUP BY t.AREA ORDER BY t.AREA", end, start);
            return new Report(revenue, invoices, payments, average, daily, methods, bestSellers, areas, null);
        } catch (DataAccessException ex) {
            return new Report(BigDecimal.ZERO, 0, 0, BigDecimal.ZERO, List.of(), List.of(), List.of(), List.of(),
                    "Không thể đọc báo cáo Oracle. Kiểm tra kết nối và quyền truy cập dữ liệu.");
        }
    }
}
