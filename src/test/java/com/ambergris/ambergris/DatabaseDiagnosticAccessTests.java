package com.ambergris.ambergris;

import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.BeforeEach;
import com.ambergris.ambergris.service.AccountStateService;
import static org.mockito.ArgumentMatchers.any;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("demo")
class DatabaseDiagnosticAccessTests {
    @Autowired MockMvc mvc;
    @MockitoBean JdbcTemplate jdbc;
    @MockitoBean AccountStateService accountState;
    @BeforeEach void activeMockAccounts() { when(accountState.matches(any())).thenReturn(true); }

    @Test
    void diagnosticRequiresManagerAndDemoProfile() throws Exception {
        when(jdbc.queryForObject("SELECT USER FROM DUAL", String.class)).thenReturn("NHHS_USER");
        when(jdbc.queryForObject("SELECT COUNT(*) FROM USER_TABLES", Integer.class)).thenReturn(12);
        when(jdbc.queryForObject("SELECT COUNT(*) FROM MENU_ITEMS", Integer.class)).thenReturn(2);

        mvc.perform(get("/api/test-db")).andExpect(status().is3xxRedirection());
        mvc.perform(get("/api/test-db").with(user("waiter").roles("WAITER")))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/test-db").with(user("manager").roles("MANAGER")))
                .andExpect(status().isOk());
    }

    @Test
    void diagnosticFailureKeepsJsonResponse() throws Exception {
        when(jdbc.queryForObject("SELECT USER FROM DUAL", String.class))
                .thenThrow(new DataAccessResourceFailureException("Oracle unavailable"));
        mvc.perform(get("/api/test-db").accept(MediaType.APPLICATION_JSON)
                        .with(user("manager").roles("MANAGER")))
                .andExpect(status().isInternalServerError())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON));
    }
}
