package com.ambergris.ambergris;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.ambergris.ambergris.service.OracleUserDetailsService;
import java.util.UUID;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

/** The table map reads Oracle areas and renders one visual chair per capacity. */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
@EnabledIfSystemProperty(named = "ambergris.oracle.it", matches = "true")
class TableMapOracleTests {
    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;
    @Autowired OracleUserDetailsService users;

    @Test
    void areaFilterCombinesWithSearchAndSeatCount() throws Exception {
        String marker = UUID.randomUUID().toString().substring(0, 8);
        String chosenArea = "IT-SANH-" + marker;
        String otherArea = "IT-VIP-" + marker;
        int number = 100000000 + Math.floorMod(UUID.randomUUID().hashCode(), 700000000);
        jdbc.update("INSERT INTO RESTAURANT_TABLES (TABLE_NUMBER,CAPACITY,AREA) VALUES (?,6,?)", number, chosenArea);
        jdbc.update("INSERT INTO RESTAURANT_TABLES (TABLE_NUMBER,CAPACITY,AREA) VALUES (?,4,?)", number + 1, otherArea);

        var admin = users.loadUserByUsername("admin01");
        String html = mvc.perform(get("/tables").param("area", chosenArea)
                        .param("q", String.valueOf(number)).with(user(admin)))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();

        assertTrue(html.contains(chosenArea));
        assertTrue(html.contains("Bàn <span>" + number + "</span>"));
        assertFalse(html.contains("Bàn <span>" + (number + 1) + "</span>"));
        assertEquals(6, Pattern.compile("class=\"table-map-seat\"").matcher(html).results().count());
        assertTrue(html.contains("6 chỗ ngồi"));
        assertTrue(html.contains("value=\"" + chosenArea + "\" selected"));
    }

    @Test
    void rectangularTableRendersSeatsAlongBothLongSides() throws Exception {
        String area = "IT-RECT-" + UUID.randomUUID().toString().substring(0, 8);
        int number = 100000000 + Math.floorMod(UUID.randomUUID().hashCode(), 700000000);
        jdbc.update("INSERT INTO RESTAURANT_TABLES (TABLE_NUMBER,CAPACITY,AREA,TABLE_SHAPE) VALUES (?,5,?,'RECTANGULAR')",
                number, area);

        var admin = users.loadUserByUsername("admin01");
        String html = mvc.perform(get("/tables").param("area", area).with(user(admin)))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();

        assertTrue(html.contains("data-shape=\"RECTANGULAR\""));
        assertEquals(5, Pattern.compile("class=\"table-map-rect-seat\"").matcher(html).results().count());
        assertTrue(html.contains("Bàn chữ nhật · 5 chỗ ngồi"));
    }
}
