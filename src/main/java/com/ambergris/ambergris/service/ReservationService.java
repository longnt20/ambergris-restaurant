package com.ambergris.ambergris.service;

import java.sql.PreparedStatement;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import com.ambergris.ambergris.dto.ReservationForm;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class ReservationService {
    public static class ReservationConflictException extends RuntimeException {
        public ReservationConflictException(String message) { super(message); }
    }
    private final JdbcTemplate jdbc;
    public ReservationService(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    public List<Map<String, Object>> customers() {
        return jdbc.queryForList("SELECT CUSTOMER_ID, FULL_NAME, PHONE FROM CUSTOMERS WHERE IS_ACTIVE = 1 ORDER BY FULL_NAME");
    }

    public List<Map<String, Object>> tables() {
        return jdbc.queryForList("SELECT TABLE_ID, TABLE_NUMBER, CAPACITY, AREA FROM RESTAURANT_TABLES WHERE OPERATIONAL_STATUS = 'ACTIVE' ORDER BY AREA, TABLE_NUMBER");
    }

    public ReservationForm find(long id) {
        List<Map<String, Object>> rows = jdbc.queryForList("SELECT CUSTOMER_ID, ARRIVAL_TIME, EXPECTED_END_TIME, NUMBER_OF_PEOPLE, NOTE FROM RESERVATIONS WHERE RESERVATION_ID = ?", id);
        if (rows.isEmpty()) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy đặt bàn.");
        Map<String, Object> row = rows.getFirst();
        ReservationForm form = new ReservationForm();
        form.setCustomerId(((Number) row.get("CUSTOMER_ID")).longValue());
        form.setArrivalTime(((Timestamp) row.get("ARRIVAL_TIME")).toLocalDateTime().truncatedTo(ChronoUnit.MINUTES));
        form.setExpectedEndTime(((Timestamp) row.get("EXPECTED_END_TIME")).toLocalDateTime().truncatedTo(ChronoUnit.MINUTES));
        form.setNumberOfPeople(((Number) row.get("NUMBER_OF_PEOPLE")).intValue());
        form.setNote((String) row.get("NOTE"));
        form.setTableIds(jdbc.queryForList("SELECT TABLE_ID FROM RESERVATION_TABLES WHERE RESERVATION_ID = ?", Long.class, id));
        return form;
    }

    @Transactional
    public long create(ReservationForm form) {
        validate(form, null);
        GeneratedKeyHolder key = new GeneratedKeyHolder();
        jdbc.update(connection -> {
            PreparedStatement statement = connection.prepareStatement(
                    "INSERT INTO RESERVATIONS (CUSTOMER_ID, ARRIVAL_TIME, EXPECTED_END_TIME, NUMBER_OF_PEOPLE, STATUS, NOTE) VALUES (?, ?, ?, ?, 'PENDING', ?)",
                    new String[]{"RESERVATION_ID"});
            statement.setLong(1, form.getCustomerId());
            statement.setTimestamp(2, Timestamp.valueOf(form.getArrivalTime()));
            statement.setTimestamp(3, Timestamp.valueOf(form.getExpectedEndTime()));
            statement.setInt(4, form.getNumberOfPeople());
            statement.setString(5, form.getNote());
            return statement;
        }, key);
        Number id = key.getKey();
        if (id == null) throw new IllegalStateException("Oracle không trả về mã đặt bàn.");
        for (Long tableId : form.getTableIds().stream().distinct().toList()) {
            jdbc.update("INSERT INTO RESERVATION_TABLES (RESERVATION_ID, TABLE_ID) VALUES (?, ?)", id.longValue(), tableId);
        }
        return id.longValue();
    }

    @Transactional
    public void update(long id, ReservationForm form) {
        String status = statusForUpdate(id);
        if (!List.of("PENDING", "CONFIRMED").contains(status))
            throw new ReservationConflictException("Chỉ có thể sửa đặt bàn đang chờ hoặc đã xác nhận.");
        validate(form, id);
        jdbc.update("UPDATE RESERVATIONS SET CUSTOMER_ID=?, ARRIVAL_TIME=?, EXPECTED_END_TIME=?, NUMBER_OF_PEOPLE=?, NOTE=?, UPDATED_AT=SYSTIMESTAMP WHERE RESERVATION_ID=?",
                form.getCustomerId(), Timestamp.valueOf(form.getArrivalTime()), Timestamp.valueOf(form.getExpectedEndTime()),
                form.getNumberOfPeople(), form.getNote(), id);
        jdbc.update("DELETE FROM RESERVATION_TABLES WHERE RESERVATION_ID=?", id);
        for (Long tableId : form.getTableIds().stream().distinct().toList())
            jdbc.update("INSERT INTO RESERVATION_TABLES (RESERVATION_ID, TABLE_ID) VALUES (?, ?)", id, tableId);
    }

    @Transactional
    public void changeStatus(long id, String target) {
        String current = statusForUpdate(id);
        boolean allowed = ("PENDING".equals(current) && List.of("CONFIRMED", "CANCELLED").contains(target))
                || ("CONFIRMED".equals(current) && "CANCELLED".equals(target));
        if (!allowed) throw new ReservationConflictException("Không thể chuyển trạng thái đặt bàn này.");
        jdbc.update("UPDATE RESERVATIONS SET STATUS=?, UPDATED_AT=SYSTIMESTAMP WHERE RESERVATION_ID=?", target, id);
    }

    private String statusForUpdate(long id) {
        List<String> statuses = jdbc.queryForList("SELECT STATUS FROM RESERVATIONS WHERE RESERVATION_ID=? FOR UPDATE", String.class, id);
        if (statuses.isEmpty()) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy đặt bàn.");
        return statuses.getFirst();
    }

    private void validate(ReservationForm form, Long excludedId) {
        if (form.getArrivalTime() == null || form.getExpectedEndTime() == null
                || !form.getExpectedEndTime().isAfter(form.getArrivalTime()))
            throw new ReservationConflictException("Giờ kết thúc phải sau giờ đến.");
        if (form.getArrivalTime().isBefore(LocalDateTime.now()))
            throw new ReservationConflictException("Giờ đến phải ở tương lai.");
        if (form.getTableIds() == null || form.getTableIds().isEmpty()
                || form.getTableIds().stream().anyMatch(java.util.Objects::isNull))
            throw new ReservationConflictException("Vui lòng chọn ít nhất một bàn.");
        if (form.getTableIds().stream().distinct().count() != form.getTableIds().size())
            throw new ReservationConflictException("Có bàn được chọn nhiều lần.");
        String placeholders = form.getTableIds().stream().map(value -> "?").collect(Collectors.joining(","));
        List<Object> tableArgs = form.getTableIds().stream().map(id -> (Object) id).toList();
        List<Map<String, Object>> selected = jdbc.queryForList(
                "SELECT TABLE_ID, CAPACITY, OPERATIONAL_STATUS FROM RESTAURANT_TABLES WHERE TABLE_ID IN (" + placeholders + ") ORDER BY TABLE_ID FOR UPDATE", tableArgs.toArray());
        if (selected.size() != form.getTableIds().size() || selected.stream().anyMatch(row -> !"ACTIVE".equals(row.get("OPERATIONAL_STATUS"))))
            throw new ReservationConflictException("Một số bàn không còn hoạt động.");
        int capacity = selected.stream().mapToInt(row -> ((Number) row.get("CAPACITY")).intValue()).sum();
        if (form.getNumberOfPeople() < 1 || capacity < form.getNumberOfPeople())
            throw new ReservationConflictException("Sức chứa các bàn đã chọn không đủ cho số khách.");
        Long customer = jdbc.queryForObject("SELECT COUNT(*) FROM CUSTOMERS WHERE CUSTOMER_ID=? AND IS_ACTIVE=1", Long.class, form.getCustomerId());
        if (customer == null || customer != 1)
            throw new ReservationConflictException("Khách hàng không còn hoạt động.");
        for (Long tableId : form.getTableIds()) {
            String collisionSql = "SELECT COUNT(*) FROM RESERVATION_TABLES rt JOIN RESERVATIONS r ON r.RESERVATION_ID=rt.RESERVATION_ID "
                    + "WHERE rt.TABLE_ID=? AND r.STATUS IN ('PENDING','CONFIRMED','CHECKED_IN') "
                    + "AND r.ARRIVAL_TIME < ? AND r.EXPECTED_END_TIME > ?";
            Long conflicts = excludedId == null
                    ? jdbc.queryForObject(collisionSql, Long.class, tableId, Timestamp.valueOf(form.getExpectedEndTime()), Timestamp.valueOf(form.getArrivalTime()))
                    : jdbc.queryForObject(collisionSql + " AND r.RESERVATION_ID <> ?", Long.class,
                            tableId, Timestamp.valueOf(form.getExpectedEndTime()), Timestamp.valueOf(form.getArrivalTime()), excludedId);
            if (conflicts != null && conflicts > 0)
                throw new ReservationConflictException("Bàn " + tableId + " đã có đặt chỗ trong khoảng thời gian này.");
            Long activeSessions = jdbc.queryForObject("SELECT COUNT(*) FROM SESSION_TABLES st JOIN SERVICE_SESSIONS s ON s.SESSION_ID=st.SESSION_ID "
                    + "WHERE st.TABLE_ID=? AND s.STATUS='ACTIVE'", Long.class, tableId);
            if (activeSessions != null && activeSessions > 0)
                throw new ReservationConflictException("Bàn " + tableId + " đang phục vụ.");
        }
    }
}
