package com.ambergris.ambergris.service;

import com.ambergris.ambergris.dto.InvitationForm;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.sql.PreparedStatement;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class AccountService {
    private static final Set<String> ROLES = Set.of("ADMIN", "MANAGER", "WAITER", "CASHIER", "KITCHEN");
    private static final long INVITE_SECONDS = 24 * 60 * 60;
    public record AccountRow(long id, String username, long employeeId, String employee, String role, boolean active) {}
    public record AccountPage(List<AccountRow> rows, long count, int page, int pages) {}
    public record EmployeeOption(long id, String name, String position) {}
    public record Invitation(String token, String username) {}
    public record InvitePreview(long userId, long employeeId, String username, String employee, String email, String phone, String role) {}
    public static class AccountConflictException extends RuntimeException {
        private final String field;
        public AccountConflictException(String field, String message) { super(message); this.field = field; }
        public String field() { return field; }
    }
    public static class InvalidInviteException extends RuntimeException {
        public InvalidInviteException() { super("Liên kết mời không hợp lệ hoặc đã hết hạn. Hãy yêu cầu quản trị viên cấp lại."); }
    }

    private final JdbcTemplate jdbc;
    private final PasswordEncoder encoder;
    private final byte[] signingKey;
    public AccountService(JdbcTemplate jdbc, PasswordEncoder encoder,
                          @Value("${ambergris.invite-secret:}") String secret) {
        this.jdbc = jdbc; this.encoder = encoder;
        if (secret == null || secret.isBlank()) {
            signingKey = new byte[32]; new SecureRandom().nextBytes(signingKey);
        } else {
            signingKey = secret.getBytes(StandardCharsets.UTF_8);
            if (signingKey.length < 32) throw new IllegalArgumentException("AMBERGRIS_INVITE_SECRET phải dài ít nhất 32 byte.");
        }
    }

    public AccountPage list(String query, String role, String status, int requestedPage) {
        String search = query == null ? "" : query.trim(); if (search.length() > 80) search = search.substring(0, 80);
        String selectedRole = role == null ? "" : role.trim().toUpperCase(Locale.ROOT);
        if (!selectedRole.isBlank() && !ROLES.contains(selectedRole)) selectedRole = "";
        String state = status == null ? "" : status.trim().toUpperCase(Locale.ROOT);
        if (!List.of("", "ACTIVE", "INACTIVE").contains(state)) state = "";
        StringBuilder where = new StringBuilder(" WHERE 1=1"); List<Object> args = new ArrayList<>();
        if (!search.isBlank()) { where.append(" AND (UPPER(u.USERNAME) LIKE ? OR UPPER(e.FULL_NAME) LIKE ?)");
            args.add("%" + search.toUpperCase(Locale.ROOT) + "%"); args.add("%" + search.toUpperCase(Locale.ROOT) + "%"); }
        if (!selectedRole.isBlank()) { where.append(" AND u.APP_ROLE=?"); args.add(selectedRole); }
        if ("ACTIVE".equals(state)) where.append(" AND u.IS_ACTIVE=1");
        if ("INACTIVE".equals(state)) where.append(" AND u.IS_ACTIVE=0");
        String from = " FROM APP_USERS u JOIN EMPLOYEES e ON e.EMPLOYEE_ID=u.EMPLOYEE_ID";
        Long total = jdbc.queryForObject("SELECT COUNT(*)" + from + where, Long.class, args.toArray());
        long count = total == null ? 0 : total;
        int pages = Math.max(1, (int) Math.ceil(count / 25.0)); int page = Math.max(1, Math.min(requestedPage, pages));
        args.add((page - 1) * 25); args.add(25);
        List<AccountRow> rows = jdbc.query("SELECT u.USER_ID,u.USERNAME,u.EMPLOYEE_ID,e.FULL_NAME,u.APP_ROLE,u.IS_ACTIVE"
                + from + where + " ORDER BY u.USER_ID DESC OFFSET ? ROWS FETCH NEXT ? ROWS ONLY",
                (rs,n) -> new AccountRow(rs.getLong(1), rs.getString(2), rs.getLong(3), rs.getString(4), rs.getString(5), rs.getInt(6) == 1), args.toArray());
        return new AccountPage(rows, count, page, pages);
    }

    public List<EmployeeOption> unassignedEmployees() {
        return jdbc.query("SELECT e.EMPLOYEE_ID,e.FULL_NAME,e.POSITION FROM EMPLOYEES e WHERE e.IS_ACTIVE=1 "
                + "AND NOT EXISTS (SELECT 1 FROM APP_USERS u WHERE u.EMPLOYEE_ID=e.EMPLOYEE_ID) ORDER BY e.FULL_NAME",
                (rs,n) -> new EmployeeOption(rs.getLong(1), rs.getString(2), rs.getString(3)));
    }

    @Transactional
    public Invitation invite(InvitationForm form) {
        if (form.getEmployeeId() == null || form.getUsername() == null || form.getRole() == null || !ROLES.contains(form.getRole()))
            throw new AccountConflictException("role", "Thông tin cấp tài khoản không hợp lệ.");
        String username = form.getUsername().trim().toLowerCase(Locale.ROOT);
        List<Long> employees = jdbc.queryForList("SELECT EMPLOYEE_ID FROM EMPLOYEES WHERE EMPLOYEE_ID=? AND IS_ACTIVE=1 FOR UPDATE", Long.class, form.getEmployeeId());
        if (employees.isEmpty()) throw new AccountConflictException("employeeId", "Nhân viên không còn hoạt động.");
        if (count("SELECT COUNT(*) FROM APP_USERS WHERE EMPLOYEE_ID=?", form.getEmployeeId()) > 0)
            throw new AccountConflictException("employeeId", "Nhân viên đã có tài khoản.");
        if (count("SELECT COUNT(*) FROM APP_USERS WHERE UPPER(USERNAME)=UPPER(?)", username) > 0)
            throw new AccountConflictException("username", "Tên đăng nhập đã tồn tại.");
        String placeholder = placeholderHash();
        GeneratedKeyHolder key = new GeneratedKeyHolder();
        jdbc.update(connection -> {
            PreparedStatement statement = connection.prepareStatement("INSERT INTO APP_USERS (EMPLOYEE_ID,USERNAME,PASSWORD_HASH,APP_ROLE,IS_ACTIVE) VALUES (?,?,?,?,0)", new String[]{"USER_ID"});
            statement.setLong(1, form.getEmployeeId()); statement.setString(2, username);
            statement.setString(3, placeholder); statement.setString(4, form.getRole()); return statement;
        }, key);
        Number id = key.getKey(); if (id == null) throw new IllegalStateException("Oracle không trả về mã tài khoản.");
        return new Invitation(sign(id.longValue(), placeholder), username);
    }

    @Transactional
    public Invitation reissue(long id, String actor) {
        lockAdminAccounts();
        Map<String,Object> account = locked(id);
        if (String.valueOf(account.get("USERNAME")).equalsIgnoreCase(actor))
            throw new AccountConflictException("status", "Không thể đặt lại tài khoản đang sử dụng.");
        if ("ADMIN".equals(account.get("APP_ROLE")) && ((Number) account.get("IS_ACTIVE")).intValue() == 1 && activeAdminCount() <= 1)
            throw new AccountConflictException("status", "Cần giữ ít nhất một quản trị viên đang hoạt động.");
        if (((Number) account.get("EMPLOYEE_ACTIVE")).intValue() != 1)
            throw new AccountConflictException("status", "Nhân viên liên kết đã ngừng hoạt động.");
        String placeholder = placeholderHash();
        jdbc.update("UPDATE APP_USERS SET PASSWORD_HASH=?,IS_ACTIVE=0 WHERE USER_ID=?", placeholder, id);
        return new Invitation(sign(id, placeholder), String.valueOf(account.get("USERNAME")));
    }

    public InvitePreview preview(String token) {
        Token parts = parse(token);
        List<Map<String,Object>> rows = jdbc.queryForList("SELECT u.USERNAME,u.PASSWORD_HASH,u.APP_ROLE,u.IS_ACTIVE,e.EMPLOYEE_ID,e.FULL_NAME,e.EMAIL,e.PHONE,e.IS_ACTIVE EMPLOYEE_ACTIVE "
                + "FROM APP_USERS u JOIN EMPLOYEES e ON e.EMPLOYEE_ID=u.EMPLOYEE_ID WHERE u.USER_ID=?", parts.id());
        if (rows.size() != 1) throw new InvalidInviteException();
        Map<String,Object> row = rows.getFirst();
        valid(parts, row);
        return new InvitePreview(parts.id(), ((Number) row.get("EMPLOYEE_ID")).longValue(), String.valueOf(row.get("USERNAME")), String.valueOf(row.get("FULL_NAME")),
                (String) row.get("EMAIL"), (String) row.get("PHONE"), String.valueOf(row.get("APP_ROLE")));
    }

    @Transactional
    public void activate(String token, String password) {
        if (password == null || password.length() < 12 || password.length() > 128)
            throw new IllegalArgumentException("Mật khẩu phải dài từ 12 đến 128 ký tự.");
        Token parts = parse(token);
        List<Map<String,Object>> rows = jdbc.queryForList("SELECT u.PASSWORD_HASH,u.IS_ACTIVE,e.IS_ACTIVE EMPLOYEE_ACTIVE "
                + "FROM APP_USERS u JOIN EMPLOYEES e ON e.EMPLOYEE_ID=u.EMPLOYEE_ID WHERE u.USER_ID=? FOR UPDATE OF u.USER_ID", parts.id());
        if (rows.size() != 1) throw new InvalidInviteException();
        Map<String,Object> row = rows.getFirst(); valid(parts, row);
        int updated = jdbc.update("UPDATE APP_USERS SET PASSWORD_HASH=?,IS_ACTIVE=1 WHERE USER_ID=? AND IS_ACTIVE=0 AND PASSWORD_HASH=?",
                encoder.encode(password), parts.id(), row.get("PASSWORD_HASH"));
        if (updated != 1) throw new InvalidInviteException();
    }

    @Transactional
    public void changeRole(long id, String role, String actor) {
        if (!ROLES.contains(role)) throw new AccountConflictException("role", "Vai trò không hợp lệ.");
        lockAdminAccounts();
        Map<String,Object> account = locked(id);
        if (String.valueOf(account.get("USERNAME")).equalsIgnoreCase(actor))
            throw new AccountConflictException("role", "Không thể thay đổi vai trò của tài khoản đang sử dụng.");
        if ("ADMIN".equals(account.get("APP_ROLE")) && !"ADMIN".equals(role) && ((Number) account.get("IS_ACTIVE")).intValue() == 1 && activeAdminCount() <= 1)
            throw new AccountConflictException("role", "Cần giữ ít nhất một quản trị viên đang hoạt động.");
        jdbc.update("UPDATE APP_USERS SET APP_ROLE=? WHERE USER_ID=?", role, id);
    }

    @Transactional
    public void lock(long id, String actor) {
        lockAdminAccounts();
        Map<String,Object> account = locked(id);
        if (String.valueOf(account.get("USERNAME")).equalsIgnoreCase(actor))
            throw new AccountConflictException("status", "Không thể khóa tài khoản đang sử dụng.");
        if ("ADMIN".equals(account.get("APP_ROLE")) && ((Number) account.get("IS_ACTIVE")).intValue() == 1 && activeAdminCount() <= 1)
            throw new AccountConflictException("status", "Cần giữ ít nhất một quản trị viên đang hoạt động.");
        jdbc.update("UPDATE APP_USERS SET IS_ACTIVE=0 WHERE USER_ID=?", id);
    }

    private Map<String,Object> locked(long id) {
        List<Map<String,Object>> rows = jdbc.queryForList("SELECT u.USERNAME,u.APP_ROLE,u.IS_ACTIVE,e.IS_ACTIVE EMPLOYEE_ACTIVE "
                + "FROM APP_USERS u JOIN EMPLOYEES e ON e.EMPLOYEE_ID=u.EMPLOYEE_ID WHERE u.USER_ID=? FOR UPDATE OF u.USER_ID", id);
        if (rows.isEmpty()) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy tài khoản.");
        return rows.getFirst();
    }
    private long activeAdminCount() { return count("SELECT COUNT(*) FROM APP_USERS u JOIN EMPLOYEES e ON e.EMPLOYEE_ID=u.EMPLOYEE_ID WHERE u.APP_ROLE='ADMIN' AND u.IS_ACTIVE=1 AND e.IS_ACTIVE=1"); }
    private void lockAdminAccounts() {
        jdbc.queryForList("SELECT USER_ID FROM APP_USERS WHERE APP_ROLE='ADMIN' ORDER BY USER_ID FOR UPDATE", Long.class);
    }
    private long count(String sql, Object... args) { Long value = jdbc.queryForObject(sql, Long.class, args); return value == null ? 0 : value; }
    private String placeholderHash() { byte[] bytes = new byte[32]; new SecureRandom().nextBytes(bytes); return encoder.encode(Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)); }
    private String sign(long id, String hash) {
        long expiry = Instant.now().getEpochSecond() + INVITE_SECONDS;
        String payload = id + "." + expiry;
        return payload + "." + Base64.getUrlEncoder().withoutPadding().encodeToString(mac(payload + "." + hash));
    }
    private record Token(long id, long expiry, byte[] signature) { String payload() { return id + "." + expiry; } }
    private static Token parse(String token) {
        if (token == null || token.length() > 200) throw new InvalidInviteException();
        String[] parts = token.split("\\.");
        if (parts.length != 3) throw new InvalidInviteException();
        try {
            long id = Long.parseLong(parts[0]); long expiry = Long.parseLong(parts[1]);
            byte[] signature = Base64.getUrlDecoder().decode(parts[2]);
            if (id < 1 || expiry <= Instant.now().getEpochSecond() || signature.length != 32) throw new InvalidInviteException();
            return new Token(id, expiry, signature);
        } catch (IllegalArgumentException ex) { throw new InvalidInviteException(); }
    }
    private void valid(Token token, Map<String,Object> row) {
        if (((Number) row.get("IS_ACTIVE")).intValue() != 0 || ((Number) row.get("EMPLOYEE_ACTIVE")).intValue() != 1
                || !MessageDigest.isEqual(token.signature(), mac(token.payload() + "." + row.get("PASSWORD_HASH"))))
            throw new InvalidInviteException();
    }
    private byte[] mac(String data) {
        try {
            Mac hmac = Mac.getInstance("HmacSHA256"); hmac.init(new SecretKeySpec(signingKey, "HmacSHA256"));
            return hmac.doFinal(data.getBytes(StandardCharsets.UTF_8));
        } catch (java.security.GeneralSecurityException ex) { throw new IllegalStateException("Không thể ký mã mời.", ex); }
    }
}
