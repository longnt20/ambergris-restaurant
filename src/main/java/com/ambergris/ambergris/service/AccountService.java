package com.ambergris.ambergris.service;

import com.ambergris.ambergris.exception.ResourceNotFoundException;
import com.ambergris.ambergris.exception.BusinessConflictException;
import com.ambergris.ambergris.exception.OracleConstraint;
import com.ambergris.ambergris.dto.InvitationForm;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.Base64;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.beans.factory.annotation.Value;
import com.ambergris.ambergris.repository.AccountRepository;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AccountService {
    private static final Set<String> ROLES = Set.of("ADMIN", "MANAGER", "WAITER", "CASHIER", "KITCHEN");
    private static final long INVITE_SECONDS = 24 * 60 * 60;
    public record AccountRow(long id, String username, long employeeId, String employee, String role, boolean active) {}
    public record AccountPage(List<AccountRow> rows, long count, int page, int pages) {}
    public record EmployeeOption(long id, String name, String position) {}
    public record Invitation(String token, String username) {}
    public record InvitePreview(long userId, long employeeId, String username, String employee, String email, String phone, String role) {}
    public static class AccountConflictException extends BusinessConflictException {
        public AccountConflictException(String field, String message) {
            super("account.conflict", field, message);
        }
        public AccountConflictException(String code, String field, String message) {
            super(code, field, message);
        }
    }
    public static class InvalidInviteException extends BusinessConflictException {
        public InvalidInviteException() {
            super("account.invalid_invite", null, "Liên kết mời không hợp lệ hoặc đã hết hạn. Hãy yêu cầu quản trị viên cấp lại.");
        }
    }

    private final AccountRepository accounts;
    private final PasswordEncoder encoder;
    private final byte[] signingKey;
    public AccountService(AccountRepository accounts, PasswordEncoder encoder,
                          @Value("${ambergris.invite-secret:}") String secret) {
        this.accounts = accounts; this.encoder = encoder;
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
        long count = accounts.count(search, selectedRole, state);
        int pages = Math.max(1, (int) Math.ceil(count / 25.0));
        int page = Math.max(1, Math.min(requestedPage, pages));
        List<AccountRow> rows = accounts.page(search, selectedRole, state, page).stream()
                .map(row -> new AccountRow(row.id(), row.username(), row.employeeId(), row.employee(),
                        row.role(), row.active())).toList();
        return new AccountPage(rows, count, page, pages);
    }

    public List<EmployeeOption> unassignedEmployees() {
        return accounts.unassignedEmployees().stream()
                .map(row -> new EmployeeOption(row.id(), row.name(), row.position())).toList();
    }

    @Transactional
    public Invitation invite(InvitationForm form) {
        if (form.getEmployeeId() == null || form.getUsername() == null || form.getRole() == null || !ROLES.contains(form.getRole()))
            throw new AccountConflictException("role", "Thông tin cấp tài khoản không hợp lệ.");
        String username = form.getUsername().trim().toLowerCase(Locale.ROOT);
        if (!accounts.lockActiveEmployee(form.getEmployeeId()))
            throw new AccountConflictException("employeeId", "Nhân viên không còn hoạt động.");
        if (accounts.countByEmployee(form.getEmployeeId()) > 0)
            throw new AccountConflictException("employeeId", "Nhân viên đã có tài khoản.");
        if (accounts.countByUsername(username) > 0)
            throw new AccountConflictException("username", "Tên đăng nhập đã tồn tại.");
        String placeholder = placeholderHash();
        Long id;
        try {
            id = accounts.create(form.getEmployeeId(), username, placeholder, form.getRole());
        } catch (DataIntegrityViolationException ex) {
            if (OracleConstraint.unique(ex, "UQ_APP_USERS_USERNAME"))
                throw new AccountConflictException("account.username_taken", "username", "Tên đăng nhập đã tồn tại.");
            if (OracleConstraint.unique(ex, "UQ_APP_USERS_EMPLOYEE"))
                throw new AccountConflictException("account.employee_assigned", "employeeId", "Nhân viên đã có tài khoản.");
            throw ex;
        }
        if (id == null) throw new IllegalStateException("Oracle không trả về mã tài khoản.");
        return new Invitation(sign(id, placeholder), username);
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
        accounts.reissue(id, placeholder);
        return new Invitation(sign(id, placeholder), String.valueOf(account.get("USERNAME")));
    }

    public InvitePreview preview(String token) {
        Token parts = parse(token);
        Map<String,Object> row = accounts.invitePreview(parts.id()).orElseThrow(InvalidInviteException::new);
        valid(parts, row);
        return new InvitePreview(parts.id(), ((Number) row.get("EMPLOYEE_ID")).longValue(), String.valueOf(row.get("USERNAME")), String.valueOf(row.get("FULL_NAME")),
                (String) row.get("EMAIL"), (String) row.get("PHONE"), String.valueOf(row.get("APP_ROLE")));
    }

    @Transactional
    public void activate(String token, String password) {
        if (password == null || password.length() < 12 || password.length() > 128)
            throw new IllegalArgumentException("Mật khẩu phải dài từ 12 đến 128 ký tự.");
        Token parts = parse(token);
        Map<String,Object> row = accounts.lockActivation(parts.id()).orElseThrow(InvalidInviteException::new);
        valid(parts, row);
        int updated = accounts.activate(parts.id(), String.valueOf(row.get("PASSWORD_HASH")), encoder.encode(password));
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
        accounts.changeRole(id, role);
    }

    @Transactional
    public void lock(long id, String actor) {
        lockAdminAccounts();
        Map<String,Object> account = locked(id);
        if (String.valueOf(account.get("USERNAME")).equalsIgnoreCase(actor))
            throw new AccountConflictException("status", "Không thể khóa tài khoản đang sử dụng.");
        if ("ADMIN".equals(account.get("APP_ROLE")) && ((Number) account.get("IS_ACTIVE")).intValue() == 1 && activeAdminCount() <= 1)
            throw new AccountConflictException("status", "Cần giữ ít nhất một quản trị viên đang hoạt động.");
        accounts.lock(id);
    }

    private Map<String,Object> locked(long id) {
        return accounts.lockAccount(id).orElseThrow(() ->
                new ResourceNotFoundException("Không tìm thấy tài khoản."));
    }
    private long activeAdminCount() { return accounts.activeAdminCount(); }
    private void lockAdminAccounts() { accounts.lockAdminAccounts(); }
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
