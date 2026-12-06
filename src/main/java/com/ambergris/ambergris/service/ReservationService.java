package com.ambergris.ambergris.service;

import java.sql.PreparedStatement;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.ArrayList;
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
    public record ReservationRow(long id, String customer, String phone, LocalDateTime arrival,
                                 int people, String tables, String status) {}
    public record ReservationPage(List<ReservationRow> rows, int page, int pages, long count) {}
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

    public ReservationPage list(LocalDate date, String status, int requestedPage) {
        String state = status == null ? "" : status.trim().toUpperCase(java.util.Locale.ROOT);
        if (!List.of("", "PENDING", "CONFIRMED", "CHECKED_IN", "COMPLETED", "CANCELLED", "NO_SHOW").contains(state)) state = "";
        StringBuilder where = new StringBuilder(" WHERE 1=1");
        List<Object> args = new ArrayList<>();
        if (date != null) { where.append(" AND r.ARRIVAL_TIME>=? AND r.ARRIVAL_TIME<?"); args.add(Timestamp.valueOf(date.atStartOfDay())); args.add(Timestamp.valueOf(date.plusDays(1).atStartOfDay())); }
        if (!state.isBlank()) { where.append(" AND r.STATUS=?"); args.add(state); }
        String from = " FROM RESERVATIONS r JOIN CUSTOMERS c ON c.CUSTOMER_ID=r.CUSTOMER_ID";
        Long total = jdbc.queryForObject("SELECT COUNT(*)" + from + where, Long.class, args.toArray());
        long count = total == null ? 0 : total;
        int pages = Math.max(1, (int) Math.ceil(count / 25.0));
        int page = Math.max(1, Math.min(requestedPage, pages));
        args.add((page - 1) * 25); args.add(25);
        List<ReservationRow> rows = jdbc.query("SELECT r.RESERVATION_ID,c.FULL_NAME,c.PHONE,r.ARRIVAL_TIME,r.NUMBER_OF_PEOPLE,"
                        + "(SELECT LISTAGG(t.TABLE_NUMBER, ', ') WITHIN GROUP (ORDER BY t.TABLE_NUMBER) FROM RESERVATION_TABLES rt JOIN RESTAURANT_TABLES t ON t.TABLE_ID=rt.TABLE_ID WHERE rt.RESERVATION_ID=r.RESERVATION_ID) TABLES,r.STATUS"
                        + from + where + " ORDER BY r.ARRIVAL_TIME DESC,r.RESERVATION_ID DESC OFFSET ? ROWS FETCH NEXT ? ROWS ONLY",
                (rs, n) -> new ReservationRow(rs.getLong(1), rs.getString(2), rs.getString(3),
                        rs.getTimestamp(4).toLocalDateTime(), rs.getInt(5), rs.getString(6), rs.getString(7)), args.toArray());
        return new ReservationPage(rows, page, pages, count);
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
                "SELECT TABLE_ID, TABLE_NUMBER, CAPACITY, OPERATIONAL_STATUS FROM RESTAURANT_TABLES WHERE TABLE_ID IN (" + placeholders + ") ORDER BY TABLE_ID FOR UPDATE", tableArgs.toArray());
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
                throw new ReservationConflictException("Bàn " + tableNumber(selected, tableId) + " đã có đặt chỗ trong khoảng thời gian này. Vui lòng chọn bàn hoặc giờ khác.");
            Long activeSessions = jdbc.queryForObject("SELECT COUNT(*) FROM SESSION_TABLES st JOIN SERVICE_SESSIONS s ON s.SESSION_ID=st.SESSION_ID "
                    + "WHERE st.TABLE_ID=? AND s.STATUS='ACTIVE'", Long.class, tableId);
            if (activeSessions != null && activeSessions > 0)
                throw new ReservationConflictException("Bàn " + tableNumber(selected, tableId) + " đang phục vụ. Vui lòng chọn bàn khác.");
        }
    }

    private static int tableNumber(List<Map<String, Object>> rows, Long id) {
        return rows.stream().filter(row -> ((Number) row.get("TABLE_ID")).longValue() == id)
                .map(row -> ((Number) row.get("TABLE_NUMBER")).intValue()).findFirst().orElse(id.intValue());
    }
}
