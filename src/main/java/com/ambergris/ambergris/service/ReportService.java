package com.ambergris.ambergris.service;

import com.ambergris.ambergris.repository.ReportRepository;
import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Service;

@Service
public class ReportService {
    public record Report(BigDecimal revenue, long invoices, long payments, BigDecimal averageInvoice,
                         List<Map<String, Object>> daily, List<Map<String, Object>> methods,
                         List<Map<String, Object>> bestSellers, List<Map<String, Object>> areas, String error) {}
    private final ReportRepository reports;
    public ReportService(ReportRepository reports) { this.reports = reports; }

    public Report calculate(LocalDate from, LocalDate through) {
        if (from == null || through == null || from.isAfter(through) || through.isAfter(from.plusDays(366)))
            throw new IllegalArgumentException("Khoảng ngày không hợp lệ hoặc dài hơn 366 ngày.");
        Timestamp start = Timestamp.valueOf(from.atStartOfDay());
        Timestamp end = Timestamp.valueOf(through.plusDays(1).atStartOfDay());
        long dayCount = java.time.temporal.ChronoUnit.DAYS.between(from, through) + 1;
        try {
            var row = reports.calculate(from, start, end, dayCount);
            BigDecimal average = row.invoices() == 0 ? BigDecimal.ZERO
                    : row.revenue().divide(BigDecimal.valueOf(row.invoices()), 0, java.math.RoundingMode.HALF_UP);
            return new Report(row.revenue(), row.invoices(), row.payments(), average,
                    row.daily(), row.methods(), row.bestSellers(), row.areas(), null);
        } catch (DataAccessException ex) {
            return new Report(BigDecimal.ZERO, 0, 0, BigDecimal.ZERO, List.of(), List.of(), List.of(), List.of(),
                    "Không thể đọc báo cáo Oracle. Kiểm tra kết nối và quyền truy cập dữ liệu.");
        }
    }
}
