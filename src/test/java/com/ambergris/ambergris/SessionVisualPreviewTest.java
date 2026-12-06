package com.ambergris.ambergris;

import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

import com.ambergris.ambergris.service.SessionService;
import com.ambergris.ambergris.dto.SessionForm;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import static org.mockito.ArgumentMatchers.any;

/** Render the real Thymeleaf session page for optional browser layout review. */
@SpringBootTest
@AutoConfigureMockMvc
@EnabledIfSystemProperty(named = "ambergris.visual.preview", matches = "true")
class SessionVisualPreviewTest {
    @Autowired MockMvc mvc;
    @MockitoBean SessionService sessions;

    @Test
    void writesSessionListPreview() throws Exception {
        when(sessions.recent(true)).thenReturn(List.of(
                Map.of("SESSION_ID", 1042L, "NUMBER_OF_PEOPLE", 8, "STATUS", "ACTIVE",
                        "EMPLOYEE_NAME", "Trần Hải Đăng", "TABLE_NAMES", "VIP 02", "ORDER_COUNT", 3,
                        "PAYMENT_STATUS", "UNPAID"),
                Map.of("SESSION_ID", 1041L, "NUMBER_OF_PEOPLE", 4, "STATUS", "ACTIVE",
                        "EMPLOYEE_NAME", "Nguyễn Lan Anh", "TABLE_NAMES", "08", "ORDER_COUNT", 2,
                        "PAYMENT_STATUS", "PARTIALLY_PAID"),
                Map.of("SESSION_ID", 1039L, "NUMBER_OF_PEOPLE", 6, "STATUS", "ACTIVE",
                        "EMPLOYEE_NAME", "Trần Hải Đăng", "TABLE_NAMES", "03", "ORDER_COUNT", 2,
                        "PAYMENT_STATUS", "PAID")));
        save("session-list-preview.html", mvc.perform(get("/sessions").with(user("waiter01").roles("WAITER")))
                .andReturn().getResponse().getContentAsString());

        SessionForm form = new SessionForm();
        form.setEmployeeId(5L);
        form.setExpectedEndTime(LocalDateTime.now().plusHours(2).truncatedTo(ChronoUnit.MINUTES));
        when(sessions.newForm(org.mockito.ArgumentMatchers.eq(null), any())).thenReturn(form);
        when(sessions.tables()).thenReturn(List.of(Map.of("TABLE_ID", 1L, "TABLE_NUMBER", "01", "CAPACITY", 4, "AREA", "Sảnh Biển"),
                Map.of("TABLE_ID", 2L, "TABLE_NUMBER", "VIP 02", "CAPACITY", 8, "AREA", "Sảnh Biển")));
        when(sessions.employees(any())).thenReturn(List.of(Map.of("EMPLOYEE_ID", 5L, "FULL_NAME", "Trần Hải Đăng", "POSITION", "WAITER")));
        save("session-form-preview.html", mvc.perform(get("/sessions/new").with(user("waiter01").roles("WAITER")))
                .andReturn().getResponse().getContentAsString());

        when(sessions.detail(1042L)).thenReturn(new SessionService.SessionDetail(
                Map.of("SESSION_ID", 1042L, "NUMBER_OF_PEOPLE", 8, "STATUS", "ACTIVE",
                        "EMPLOYEE_NAME", "Trần Hải Đăng", "CUSTOMER_NAME", "Võ Thanh Tùng", "RESERVATION_ID", 408L),
                List.of(Map.of("TABLE_NUMBER", "VIP 02", "AREA", "Sảnh Biển", "CAPACITY", 8)),
                List.of(Map.of("ORDER_ID", 301L, "STATUS", "SERVED")),
                List.of(Map.of("BILL_ID", 202L, "STATUS", "ISSUED", "PAYMENT_STATUS", "PAID"))));
        save("session-detail-preview.html", mvc.perform(get("/sessions/1042").with(user("waiter01").roles("WAITER")))
                .andReturn().getResponse().getContentAsString());
    }

    private void save(String name, String html) throws Exception {
        String root = Path.of("src/main/resources/static").toAbsolutePath().toUri().toString();
        for (String directory : List.of("css", "js", "images", "vendor"))
            html = html.replace("=\"/" + directory + "/", "=\"" + root + directory + "/");
        Path target = Path.of("target/visual-qa", name);
        Files.createDirectories(target.getParent());
        Files.writeString(target, html);
    }
}
