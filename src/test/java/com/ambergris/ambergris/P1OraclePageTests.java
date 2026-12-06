package com.ambergris.ambergris;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.hamcrest.Matchers.containsString;

import com.ambergris.ambergris.service.OracleUserDetailsService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest
@AutoConfigureMockMvc
@EnabledIfSystemProperty(named = "ambergris.oracle.it", matches = "true")
class P1OraclePageTests {
    @Autowired MockMvc mvc;
    @Autowired OracleUserDetailsService users;

    @Test
    void adminPagesRenderWithRealOracleRows() throws Exception {
        UserDetails admin = users.loadUserByUsername("admin01");
        mvc.perform(get("/employees").with(user(admin)))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Quản lý nhân viên")));
        mvc.perform(get("/users").with(user(admin)))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Tài khoản và phân quyền")));
        mvc.perform(get("/reports").with(user(admin)))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Doanh thu đã thu")));
    }
}
