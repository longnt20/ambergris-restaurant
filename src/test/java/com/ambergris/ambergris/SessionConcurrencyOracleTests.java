package com.ambergris.ambergris;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.ambergris.ambergris.dto.SessionForm;
import com.ambergris.ambergris.service.SessionService;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;

/** Writes a temporary table and session to the development Oracle schema, then removes them. */
@SpringBootTest
@EnabledIfSystemProperty(named = "ambergris.oracle.it", matches = "true")
class SessionConcurrencyOracleTests {
    @Autowired JdbcTemplate jdbc;
    @Autowired SessionService sessions;

    @Test
    void twoConcurrentWalkInsCannotTakeTheSameTable() throws Exception {
        int tableNumber = 100000000 + Math.floorMod(UUID.randomUUID().hashCode(), 800000000);
        jdbc.update("INSERT INTO RESTAURANT_TABLES (TABLE_NUMBER, CAPACITY, AREA) VALUES (?, 4, 'IT')", tableNumber);
        long tableId = jdbc.queryForObject("SELECT TABLE_ID FROM RESTAURANT_TABLES WHERE TABLE_NUMBER=?", Long.class, tableNumber);
        var pool = Executors.newFixedThreadPool(2);
        try {
            String username = jdbc.queryForObject("SELECT u.USERNAME FROM APP_USERS u JOIN EMPLOYEES e ON e.EMPLOYEE_ID=u.EMPLOYEE_ID "
                    + "WHERE u.APP_ROLE='WAITER' AND u.IS_ACTIVE=1 AND e.IS_ACTIVE=1 FETCH FIRST 1 ROWS ONLY", String.class);
            var auth = new UsernamePasswordAuthenticationToken(username, "", List.of(new SimpleGrantedAuthority("ROLE_WAITER")));
            long employeeId = sessions.currentEmployeeId(auth);
            CountDownLatch ready = new CountDownLatch(2);
            CountDownLatch start = new CountDownLatch(1);
            var tasks = java.util.stream.IntStream.range(0, 2).mapToObj(index -> CompletableFuture.supplyAsync(() -> {
                SessionForm form = new SessionForm();
                form.setEmployeeId(employeeId);
                form.setNumberOfPeople(2);
                form.setExpectedEndTime(LocalDateTime.now().plusHours(2));
                form.setTableIds(List.of(tableId));
                ready.countDown();
                try {
                    if (!start.await(10, TimeUnit.SECONDS)) throw new IllegalStateException("Workers did not start together");
                    sessions.open(form, auth);
                    return "opened";
                } catch (SessionService.SessionConflictException ex) {
                    return "occupied";
                } catch (InterruptedException ex) {
                    Thread.currentThread().interrupt();
                    throw new IllegalStateException(ex);
                }
            }, pool)).toList();
            assertTrue(ready.await(10, TimeUnit.SECONDS));
            start.countDown();
            List<String> results = tasks.stream().map(future -> {
                try { return future.get(20, TimeUnit.SECONDS); }
                catch (Exception ex) { throw new IllegalStateException(ex); }
            }).toList();
            assertEquals(1, results.stream().filter("opened"::equals).count());
            assertEquals(1, results.stream().filter("occupied"::equals).count());
            assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM SESSION_TABLES st JOIN SERVICE_SESSIONS s "
                    + "ON s.SESSION_ID=st.SESSION_ID WHERE st.TABLE_ID=? AND s.STATUS='ACTIVE'", Long.class, tableId));
        } finally {
            pool.shutdownNow();
            List<Long> createdSessionIds = jdbc.queryForList("SELECT SESSION_ID FROM SESSION_TABLES WHERE TABLE_ID=?", Long.class, tableId);
            jdbc.update("DELETE FROM SESSION_TABLES WHERE TABLE_ID=?", tableId);
            for (long sessionId : createdSessionIds)
                jdbc.update("DELETE FROM SERVICE_SESSIONS WHERE SESSION_ID=?", sessionId);
            jdbc.update("DELETE FROM RESTAURANT_TABLES WHERE TABLE_ID=?", tableId);
        }
    }
}
