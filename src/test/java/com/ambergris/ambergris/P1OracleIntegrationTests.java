package com.ambergris.ambergris;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.ambergris.ambergris.dto.EmployeeForm;
import com.ambergris.ambergris.dto.InvitationForm;
import com.ambergris.ambergris.service.AccountService;
import com.ambergris.ambergris.service.AccountStateService;
import com.ambergris.ambergris.service.EmployeeService;
import com.ambergris.ambergris.service.OracleUserDetailsService;
import com.ambergris.ambergris.service.ReportService;
import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@Transactional
@EnabledIfSystemProperty(named = "ambergris.oracle.it", matches = "true")
class P1OracleIntegrationTests {
    @Autowired JdbcTemplate jdbc;
    @Autowired EmployeeService employees;
    @Autowired AccountService accounts;
    @Autowired AccountStateService accountState;
    @Autowired OracleUserDetailsService userDetails;
    @Autowired PasswordEncoder encoder;
    @Autowired ReportService reports;

    @Test
    void employeeInvitationActivationRoleLockAndResetRollBack() {
        String marker = UUID.randomUUID().toString().substring(0, 8);
        EmployeeForm employee = new EmployeeForm();
        employee.setFullName("IT Nhân viên " + marker); employee.setPhone("09" + Math.abs(UUID.randomUUID().hashCode() % 100000000));
        employee.setEmail("p1-" + marker + "@example.invalid"); employee.setHireDate(LocalDate.now());
        employee.setSalary(new BigDecimal("10000000")); employee.setPosition("WAITER");
        employees.create(employee);
        long employeeId = jdbc.queryForObject("SELECT EMPLOYEE_ID FROM EMPLOYEES WHERE EMAIL=?", Long.class, employee.getEmail());
        assertEquals(1, employees.list(employee.getFullName(), "WAITER", "ACTIVE", 1).count());
        assertThrows(EmployeeService.EmployeeConflictException.class, () -> employees.create(employee));
        InvitationForm form = new InvitationForm(); form.setEmployeeId(employeeId);
        form.setUsername("p1_user_" + marker); form.setRole("WAITER");
        AccountService.Invitation invite = accounts.invite(form);
        long userId = jdbc.queryForObject("SELECT USER_ID FROM APP_USERS WHERE USERNAME=?", Long.class, form.getUsername());
        assertEquals(employeeId, accounts.preview(invite.token()).employeeId());
        assertEquals(0, jdbc.queryForObject("SELECT IS_ACTIVE FROM APP_USERS WHERE USER_ID=?", Integer.class, userId));
        String initialPassword = "Initial-" + UUID.randomUUID();
        accounts.activate(invite.token(), initialPassword);
        var initialDetails = userDetails.loadUserByUsername(form.getUsername());
        assertTrue(encoder.matches(initialPassword, initialDetails.getPassword()));
        var initialSession = new UsernamePasswordAuthenticationToken(initialDetails, "", initialDetails.getAuthorities());
        assertTrue(accountState.matches(initialSession));
        assertThrows(AccountService.InvalidInviteException.class, () -> accounts.preview(invite.token()));
        var waiterAuth = new UsernamePasswordAuthenticationToken(initialDetails, "",
                List.of(new SimpleGrantedAuthority("ROLE_WAITER")));
        assertTrue(accountState.matches(waiterAuth));
        accounts.changeRole(userId, "CASHIER", "admin-it");
        assertFalse(accountState.matches(waiterAuth));
        assertFalse(accountState.matches(initialSession));
        accounts.lock(userId, "admin-it");
        assertThrows(UsernameNotFoundException.class, () -> userDetails.loadUserByUsername(form.getUsername()));
        AccountService.Invitation reset = accounts.reissue(userId, "admin-it");
        String nextPassword = "Changed-" + UUID.randomUUID();
        accounts.activate(reset.token(), nextPassword);
        assertTrue(encoder.matches(nextPassword, userDetails.loadUserByUsername(form.getUsername()).getPassword()));
        employees.setActive(employeeId, false, "admin-it", true);
        assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM EMPLOYEES WHERE EMPLOYEE_ID=?", Long.class, employeeId));
        assertThrows(UsernameNotFoundException.class, () -> userDetails.loadUserByUsername(form.getUsername()));
    }

    @Test
    void reportMatchesDirectPaymentSqlWithoutJoinMultiplication() {
        LocalDate through = LocalDate.now(); LocalDate from = through.minusDays(6);
        ReportService.Report report = reports.calculate(from, through);
        assertEquals(null, report.error());
        Timestamp start = Timestamp.valueOf(from.atStartOfDay());
        Timestamp end = Timestamp.valueOf(through.plusDays(1).atStartOfDay());
        BigDecimal direct = jdbc.queryForObject("SELECT NVL(SUM(AMOUNT),0) FROM PAYMENTS WHERE PAYMENT_STATUS='SUCCESS' AND PAID_AT>=? AND PAID_AT<?",
                BigDecimal.class, start, end);
        assertEquals(0, direct.compareTo(report.revenue()));
        assertEquals(7, report.daily().size());
        BigDecimal byDay = report.daily().stream().map(row -> (BigDecimal) row.get("TOTAL")).reduce(BigDecimal.ZERO, BigDecimal::add);
        assertEquals(0, direct.compareTo(byDay));
        assertFalse(report.areas().isEmpty());
    }
}
