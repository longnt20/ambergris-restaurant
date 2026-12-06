package com.ambergris.ambergris.service;

import com.ambergris.ambergris.dto.TableForm;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import java.util.List;
import java.util.Map;

@Service
public class TableService {
    public static class TableConflictException extends RuntimeException {
        private final String field;
        public TableConflictException(String field, String message) { super(message); this.field = field; }
        public String field() { return field; }
    }
    private final JdbcTemplate jdbc;
    public TableService(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    public TableForm find(long id) {
        List<Map<String,Object>> rows = jdbc.queryForList("SELECT TABLE_NUMBER,CAPACITY,AREA,TABLE_SHAPE FROM RESTAURANT_TABLES WHERE TABLE_ID=?", id);
        if (rows.isEmpty()) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy bàn.");
        Map<String,Object> row = rows.getFirst();
        TableForm form = new TableForm();
        form.setTableNumber(((Number) row.get("TABLE_NUMBER")).intValue());
        form.setCapacity(((Number) row.get("CAPACITY")).intValue());
        form.setArea((String) row.get("AREA"));
        form.setTableShape((String) row.get("TABLE_SHAPE"));
        return form;
    }

    @Transactional
    public void create(TableForm form) {
        checkNumber(form.getTableNumber(), null);
        jdbc.update("INSERT INTO RESTAURANT_TABLES (TABLE_NUMBER,CAPACITY,AREA,TABLE_SHAPE) VALUES (?,?,?,?)",
                form.getTableNumber(), form.getCapacity(), form.getArea().trim(), form.getTableShape());
    }

    @Transactional
    public void update(long id, TableForm form) {
        lock(id);
        checkNumber(form.getTableNumber(), id);
        int changed = jdbc.update("UPDATE RESTAURANT_TABLES SET TABLE_NUMBER=?,CAPACITY=?,AREA=?,TABLE_SHAPE=? WHERE TABLE_ID=?",
                form.getTableNumber(), form.getCapacity(), form.getArea().trim(), form.getTableShape(), id);
        if (changed == 0) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy bàn.");
    }

    @Transactional
    public void setStatus(long id, String status) {
        if (!List.of("ACTIVE", "DISABLED").contains(status)) throw new IllegalArgumentException("Trạng thái bàn không hợp lệ.");
        lock(id);
        if ("DISABLED".equals(status)) {
            Long active = jdbc.queryForObject("SELECT COUNT(*) FROM SESSION_TABLES st JOIN SERVICE_SESSIONS s ON s.SESSION_ID=st.SESSION_ID WHERE st.TABLE_ID=? AND s.STATUS='ACTIVE'", Long.class, id);
            if (active != null && active > 0) throw new TableConflictException("status", "Bàn đang có phiên phục vụ; hãy hoàn tất phiên trước khi ngừng bàn.");
            Long future = jdbc.queryForObject("SELECT COUNT(*) FROM RESERVATION_TABLES rt JOIN RESERVATIONS r ON r.RESERVATION_ID=rt.RESERVATION_ID WHERE rt.TABLE_ID=? AND r.STATUS IN ('PENDING','CONFIRMED') AND r.EXPECTED_END_TIME>SYSTIMESTAMP", Long.class, id);
            if (future != null && future > 0) throw new TableConflictException("status", "Bàn còn lịch đặt sắp tới; hãy chuyển hoặc hủy lịch trước khi ngừng bàn.");
        }
        jdbc.update("UPDATE RESTAURANT_TABLES SET OPERATIONAL_STATUS=? WHERE TABLE_ID=?", status, id);
    }

    private void lock(long id) {
        if (jdbc.queryForList("SELECT TABLE_ID FROM RESTAURANT_TABLES WHERE TABLE_ID=? FOR UPDATE", Long.class, id).isEmpty())
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy bàn.");
    }
    private void checkNumber(Integer number, Long excludedId) {
        Long count = excludedId == null
                ? jdbc.queryForObject("SELECT COUNT(*) FROM RESTAURANT_TABLES WHERE TABLE_NUMBER=?", Long.class, number)
                : jdbc.queryForObject("SELECT COUNT(*) FROM RESTAURANT_TABLES WHERE TABLE_NUMBER=? AND TABLE_ID<>?", Long.class, number, excludedId);
        if (count != null && count > 0) throw new TableConflictException("tableNumber", "Số bàn đã tồn tại.");
    }
}
