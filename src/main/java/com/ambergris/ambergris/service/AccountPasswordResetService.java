package com.ambergris.ambergris.service;

import com.ambergris.ambergris.repository.AccountAuthRepository;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AccountPasswordResetService {
    private final AccountAuthRepository accounts;
    private final PasswordEncoder encoder;

    public AccountPasswordResetService(AccountAuthRepository accounts, PasswordEncoder encoder) {
        this.accounts = accounts;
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
        int updated = accounts.resetExistingActiveAccount(username.trim(), encoder.encode(newPassword));
        if (updated != 1) {
            throw new IllegalArgumentException("Không tìm thấy tài khoản và nhân viên đang hoạt động.");
        }
    }
}
