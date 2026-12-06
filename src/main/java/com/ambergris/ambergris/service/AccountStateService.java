package com.ambergris.ambergris.service;

import java.util.List;
import java.util.Map;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.stereotype.Service;

@Service
public class AccountStateService {
    private final JdbcTemplate jdbc;
    public AccountStateService(JdbcTemplate jdbc) { this.jdbc = jdbc; }
    public boolean matches(Authentication authentication) {
        if (authentication == null || !authentication.isAuthenticated()) return false;
        if (!(authentication.getPrincipal() instanceof UserDetails user)) return false;
        try {
            List<Map<String,Object>> rows = jdbc.queryForList("SELECT u.APP_ROLE,u.PASSWORD_HASH,u.IS_ACTIVE USER_ACTIVE,e.IS_ACTIVE EMPLOYEE_ACTIVE "
                    + "FROM APP_USERS u JOIN EMPLOYEES e ON e.EMPLOYEE_ID=u.EMPLOYEE_ID WHERE UPPER(u.USERNAME)=UPPER(?)",
                    authentication.getName());
            if (rows.size() != 1) return false;
            Map<String,Object> row = rows.getFirst();
            if (((Number) row.get("USER_ACTIVE")).intValue() != 1 || ((Number) row.get("EMPLOYEE_ACTIVE")).intValue() != 1) return false;
            if (!String.valueOf(row.get("PASSWORD_HASH")).equals(user.getPassword())) return false;
            String authority = "ROLE_" + row.get("APP_ROLE");
            return authentication.getAuthorities().stream().anyMatch(role -> authority.equals(role.getAuthority()));
        } catch (DataAccessException ex) { return false; }
    }
}
