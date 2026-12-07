package com.ambergris.ambergris.service;

import com.ambergris.ambergris.exception.ResourceNotFoundException;
import com.ambergris.ambergris.exception.BusinessConflictException;
import com.ambergris.ambergris.exception.OracleConstraint;
import com.ambergris.ambergris.dto.TableForm;
import com.ambergris.ambergris.repository.TableRepository;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.util.List;

@Service
public class TableService {
    public static class TableConflictException extends BusinessConflictException {
        public TableConflictException(String field, String message) {
            super("table.conflict", field, message);
        }
        public TableConflictException(String code, String field, String message) {
            super(code, field, message);
        }
    }
    private final TableRepository tables;
    public TableService(TableRepository tables) { this.tables = tables; }

    public TableForm find(long id) {
        var row = tables.find(id).orElseThrow(
                () -> new ResourceNotFoundException("Không tìm thấy bàn."));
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
        try {
            tables.create(form.getTableNumber(), form.getCapacity(), form.getArea().trim(), form.getTableShape());
        } catch (DataIntegrityViolationException ex) {
            if (OracleConstraint.unique(ex, "UQ_RESTAURANT_TABLE_NUMBER"))
                throw new TableConflictException("table.number_taken", "tableNumber", "Số bàn đã tồn tại.");
            throw ex;
        }
    }

    @Transactional
    public void update(long id, TableForm form) {
        lock(id);
        checkNumber(form.getTableNumber(), id);
        int changed;
        try {
            changed = tables.update(id, form.getTableNumber(), form.getCapacity(), form.getArea().trim(),
                    form.getTableShape());
        } catch (DataIntegrityViolationException ex) {
            if (OracleConstraint.unique(ex, "UQ_RESTAURANT_TABLE_NUMBER"))
                throw new TableConflictException("table.number_taken", "tableNumber", "Số bàn đã tồn tại.");
            throw ex;
        }
        if (changed == 0) throw new ResourceNotFoundException("Không tìm thấy bàn.");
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

    @Transactional
    public void markReady(long id) {
        lock(id);
        Long active = tables.countActiveSessions(id);
        if (active != null && active > 0)
            throw new TableConflictException("status", "Bàn vẫn đang phục vụ; chưa thể xác nhận sẵn sàng.");
        if (tables.markReady(id) != 1)
            throw new TableConflictException("status", "Bàn không ở trạng thái đang dọn.");
    }

    private void lock(long id) {
        if (!tables.lock(id))
            throw new ResourceNotFoundException("Không tìm thấy bàn.");
    }
    private void checkNumber(Integer number, Long excludedId) {
        Long count = tables.countByNumber(number, excludedId);
        if (count != null && count > 0) throw new TableConflictException("tableNumber", "Số bàn đã tồn tại.");
    }
}
