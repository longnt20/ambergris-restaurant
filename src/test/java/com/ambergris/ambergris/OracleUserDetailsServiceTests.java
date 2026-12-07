package com.ambergris.ambergris;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.startsWith;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Map;

import com.ambergris.ambergris.repository.AccountAuthRepository;
import com.ambergris.ambergris.service.AccountPrincipal;
import com.ambergris.ambergris.service.OracleUserDetailsService;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

class OracleUserDetailsServiceTests {
    @Test
    void acceptsActiveAccountLinkedToEmployee() {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        var users = List.of("USERNAME", "PASSWORD_HASH", "APP_ROLE", "IS_ACTIVE", "EMPLOYEE_ID");
        var employees = List.of("EMPLOYEE_ID", "IS_ACTIVE", "FULL_NAME");
        when(jdbc.queryForList(startsWith("SELECT column_name"), eq(String.class), eq("APP_USERS"))).thenReturn(users);
        when(jdbc.queryForList(startsWith("SELECT column_name"), eq(String.class), eq("EMPLOYEES"))).thenReturn(employees);
        String hash = new BCryptPasswordEncoder().encode("test-password");
        when(jdbc.queryForList(startsWith("SELECT USERNAME"), eq("linh")))
                .thenReturn(List.of(Map.of("USERNAME", "linh", "PASSWORD_HASH", hash, "APP_ROLE", "MANAGER", "IS_ACTIVE", 1, "EMPLOYEE_ID", 7)));
        when(jdbc.queryForList(startsWith("SELECT IS_ACTIVE, FULL_NAME FROM EMPLOYEES"), eq(7)))
                .thenReturn(List.of(Map.of("IS_ACTIVE", 1, "FULL_NAME", "Trần Thị Linh")));

        var account = new OracleUserDetailsService(new AccountAuthRepository(jdbc)).loadUserByUsername("linh");
        assertEquals("linh", account.getUsername());
        assertEquals("Trần Thị Linh", ((AccountPrincipal) account).displayName());
        assertEquals(hash, account.getPassword());
        assertEquals("ROLE_MANAGER", account.getAuthorities().iterator().next().getAuthority());
    }

    @Test
    void rejectsUnknownSchema() {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        when(jdbc.queryForList(startsWith("SELECT column_name"), eq(String.class), eq("APP_USERS")))
                .thenReturn(List.of("USERNAME"));
        assertThrows(UsernameNotFoundException.class,
                () -> new OracleUserDetailsService(new AccountAuthRepository(jdbc)).loadUserByUsername("linh"));
    }
}
