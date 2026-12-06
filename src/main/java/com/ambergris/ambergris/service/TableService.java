package com.ambergris.ambergris.service;

import com.ambergris.ambergris.dto.TableForm;
import com.ambergris.ambergris.repository.TableRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import java.util.List;

@Service
public class TableService {
    public static class TableConflictException extends RuntimeException {
        private final String field;
        public TableConflictException(String field, String message) { super(message); this.field = field; }
        public String field() { return field; }
    }
    private final TableRepository tables;
    public TableService(TableRepository tables) { this.tables = tables; }

    public TableForm find(long id) {
        var row = tables.find(id).orElseThrow(
                () -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy bàn."));
        TableForm form = new TableForm();
        form.setTableNumber(row.number());
        form.setCapacity(row.capacity());
        form.setArea(row.area());
        form.setTableShape(row.shape());
        return form;
    }

    @Transactional
    public void create(TableForm form) {
        checkNumber(form.getTableNumber(), null);
        tables.create(form.getTableNumber(), form.getCapacity(), form.getArea().trim(), form.getTableShape());
    }

    @Transactional
    public void update(long id, TableForm form) {
        lock(id);
        checkNumber(form.getTableNumber(), id);
        int changed = tables.update(id, form.getTableNumber(), form.getCapacity(), form.getArea().trim(),
                form.getTableShape());
        if (changed == 0) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy bàn.");
    }

    @Transactional
    public void setStatus(long id, String status) {
        if (!List.of("ACTIVE", "DISABLED").contains(status)) throw new IllegalArgumentException("Trạng thái bàn không hợp lệ.");
        lock(id);
        if ("DISABLED".equals(status)) {
            Long active = tables.countActiveSessions(id);
            if (active != null && active > 0) throw new TableConflictException("status", "Bàn đang có phiên phục vụ; hãy hoàn tất phiên trước khi ngừng bàn.");
            Long future = tables.countFutureReservations(id);
            if (future != null && future > 0) throw new TableConflictException("status", "Bàn còn lịch đặt sắp tới; hãy chuyển hoặc hủy lịch trước khi ngừng bàn.");
        }
        tables.setStatus(id, status);
    }

    private void lock(long id) {
        if (!tables.lock(id))
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy bàn.");
    }
    private void checkNumber(Integer number, Long excludedId) {
        Long count = tables.countByNumber(number, excludedId);
        if (count != null && count > 0) throw new TableConflictException("tableNumber", "Số bàn đã tồn tại.");
    }
}
