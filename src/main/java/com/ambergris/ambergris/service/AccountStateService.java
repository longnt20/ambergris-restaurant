package com.ambergris.ambergris.service;

import com.ambergris.ambergris.repository.AccountAuthRepository;
import org.springframework.dao.DataAccessException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.stereotype.Service;

@Service
public class AccountStateService {
    private final AccountAuthRepository accounts;
    public AccountStateService(AccountAuthRepository accounts) { this.accounts = accounts; }
    public boolean matches(Authentication authentication) {
        if (authentication == null || !authentication.isAuthenticated()) return false;
        if (!(authentication.getPrincipal() instanceof UserDetails user)) return false;
        try {
            var rows = accounts.state(authentication.getName());
            if (rows.size() != 1) return false;
            var row = rows.getFirst();
            if (row.userActive() != 1 || row.employeeActive() != 1) return false;
            if (!String.valueOf(row.hash()).equals(user.getPassword())) return false;
            String authority = "ROLE_" + row.role();
            return authentication.getAuthorities().stream().anyMatch(role -> authority.equals(role.getAuthority()));
        } catch (DataAccessException ex) { return false; }
    }
}
