package com.ambergris.ambergris.service;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AccountPasswordResetService {
    private final JdbcTemplate jdbc;
    private final PasswordEncoder encoder;

    public AccountPasswordResetService(JdbcTemplate jdbc, PasswordEncoder encoder) {
        this.jdbc = jdbc;
        this.encoder = encoder;
    }

    @Transactional
    public void resetExistingActiveAccount(String username, String newPassword) {
        if (username == null || username.isBlank() || username.length() > 100) {
            throw new IllegalArgumentException("Tên đăng nhập không hợp lệ.");
        }
        if (newPassword == null || newPassword.length() < 12 || newPassword.length() > 128) {
            throw new IllegalArgumentException("Mật khẩu mới phải dài từ 12 đến 128 ký tự.");
        }
        int updated = jdbc.update("UPDATE APP_USERS u SET PASSWORD_HASH = ? "
                        + "WHERE UPPER(u.USERNAME) = UPPER(?) AND u.IS_ACTIVE = 1 "
                        + "AND u.APP_ROLE IN ('ADMIN','MANAGER','WAITER','CASHIER') "
                        + "AND EXISTS (SELECT 1 FROM EMPLOYEES e "
                        + "WHERE e.EMPLOYEE_ID = u.EMPLOYEE_ID AND e.IS_ACTIVE = 1)",
                encoder.encode(newPassword), username.trim());
        if (updated != 1) {
            throw new IllegalArgumentException("Không tìm thấy tài khoản và nhân viên đang hoạt động.");
        }
    }
}
