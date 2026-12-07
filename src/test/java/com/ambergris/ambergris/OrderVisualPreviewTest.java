package com.ambergris.ambergris;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

import com.ambergris.ambergris.service.OrderService;
import com.ambergris.ambergris.service.AccountStateService;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest
@AutoConfigureMockMvc
@EnabledIfSystemProperty(named = "ambergris.visual.preview", matches = "true")
class OrderVisualPreviewTest {
    @Autowired MockMvc mvc;
    @MockitoBean OrderService orders;
    @MockitoBean AccountStateService accountState;

    @BeforeEach
    void activeMockAccount() { when(accountState.matches(any())).thenReturn(true); }

    @Test
    void writesRenderedPosPreview() throws Exception {
        OrderService.OrderedLine waiting = new OrderService.OrderedLine(77L, "Cua Hoàng Đế hấp gừng",
                new BigDecimal("1.5"), new BigDecimal("2450000.00"), "KG", null,
                "WAITING", new BigDecimal("3675000.00"));
        OrderService.View view = new OrderService.View(
                Map.of("SESSION_ID", 1042L, "STATUS", "ACTIVE", "EMPLOYEE_ID", 5L,
                        "NUMBER_OF_PEOPLE", 8, "EMPLOYEE_NAME", "Trần Hải Đăng", "TABLE_NAMES", "VIP 02"),
                List.of(new OrderService.CategoryOption(1L, "Tôm hùm & Cua"),
                        new OrderService.CategoryOption(2L, "Ốc & Bào ngư"),
                        new OrderService.CategoryOption(3L, "Cá biển")),
                List.of(new OrderService.MenuOption(10L, 1L, "Tôm hùm bông nướng bơ", "Tươi sống tại bể",
                                new BigDecimal("2850000.00"), "KG"),
                        new OrderService.MenuOption(11L, 1L, "Cua Hoàng Đế hấp gừng", "Tươi sống tại bể",
                                new BigDecimal("2450000.00"), "KG"),
                        new OrderService.MenuOption(12L, 2L, "Hàu Pháp nướng mỡ hành", "Đĩa 6 con",
                                new BigDecimal("480000.00"), "PLATE")),
                List.of(new OrderService.Round(302L, LocalDateTime.now().minusMinutes(18), "CONFIRMED", null,
                        List.of(waiting), new BigDecimal("3675000.00"), true)),
                new BigDecimal("3675000.00"), true, false, true);
        when(orders.view(eq(1042L), eq(""), eq(null), any())).thenReturn(view);
        String html = mvc.perform(get("/sessions/1042/orders").with(user("waiter01").roles("WAITER"))
                .flashAttr("successMessage", "Đã gửi bếp đợt #302."))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        String root = Path.of("src/main/resources/static").toAbsolutePath().toUri().toString();
        for (String directory : List.of("css", "js", "images", "vendor"))
            html = html.replace("=\"/" + directory + "/", "=\"" + root + directory + "/");
        Path target = Path.of("target/visual-qa/order-pos-preview.html");
        Files.createDirectories(target.getParent());
        Files.writeString(target, html);
    }

    @Test
    void writesRenderedKitchenPreview() throws Exception {
        LocalDateTime orderedAt = LocalDateTime.now().minusMinutes(18);
        when(orders.kitchenBoard()).thenReturn(new OrderService.KitchenBoard(
                List.of(new OrderService.KitchenTicket(1042L, 302L, 77L, "VIP 02",
                        "Cua Hoàng Đế hấp gừng", BigDecimal.ONE, "KG", "Ít cay",
                        "Ra món nóng trước", "WAITING", orderedAt)),
                List.of(new OrderService.KitchenTicket(1042L, 302L, 78L, "VIP 02",
                        "Hàu Pháp nướng mỡ hành", BigDecimal.valueOf(2), "PLATE", null,
                        null, "PREPARING", orderedAt.plusMinutes(5))),
                List.of(new OrderService.KitchenTicket(1043L, 303L, 79L, "08",
                        "Tôm hùm bông nướng bơ", BigDecimal.ONE, "KG", null,
                        null, "READY", orderedAt.plusMinutes(10)))));
        String html = mvc.perform(get("/kitchen").with(user("chef01").roles("KITCHEN"))
                .flashAttr("errorMessage", "Món đã được cập nhật ở thiết bị khác. Vui lòng tải lại."))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        String root = Path.of("src/main/resources/static").toAbsolutePath().toUri().toString();
        for (String directory : List.of("css", "js", "images", "vendor"))
            html = html.replace("=\"/" + directory + "/", "=\"" + root + directory + "/");
        Path target = Path.of("target/visual-qa/kitchen-preview.html");
        Files.createDirectories(target.getParent());
        Files.writeString(target, html);
    }
}
