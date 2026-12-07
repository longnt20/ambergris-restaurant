package com.ambergris.ambergris.service;

import java.util.Collection;
import java.util.List;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;

/** Stores only the BCrypt hash needed to revoke sessions after a password change. */
public record AccountPrincipal(String username, String displayName, String passwordHash,
                               List<? extends GrantedAuthority> authorities)
        implements UserDetails {
    private static final long serialVersionUID = 1L;

    public AccountPrincipal {
        authorities = List.copyOf(authorities);
    }

    @Override public String getUsername() { return username; }
    @Override public String getPassword() { return passwordHash; }
    @Override public Collection<? extends GrantedAuthority> getAuthorities() { return authorities; }
    @Override public String toString() { return "AccountPrincipal[username=" + username + ", authorities=" + authorities + "]"; }
}
