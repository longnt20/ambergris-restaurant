package com.ambergris.ambergris;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.ambergris.ambergris.service.AccountService;
import com.ambergris.ambergris.service.AccountStateService;
import com.ambergris.ambergris.service.EmployeeService;
import com.ambergris.ambergris.service.ReportService;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest
@AutoConfigureMockMvc
@EnabledIfSystemProperty(named = "ambergris.visual.preview", matches = "true")
class P1VisualPreviewTest {
    @Autowired MockMvc mvc;
    @MockitoBean AccountStateService accountState;
    @MockitoBean AccountService accounts;
    @MockitoBean EmployeeService employees;
    @MockitoBean ReportService reports;

    @Test
    void renderP1Screens() throws Exception {
        when(accountState.matches(any())).thenReturn(true);
        when(employees.list("", "", "", 1)).thenReturn(new EmployeeService.EmployeePage(List.of(
                new EmployeeService.EmployeeRow(1, "Nguyễn Minh Quân", "0901112233", "MANAGER", LocalDate.of(2025,1,5),
                        new BigDecimal("28000000"), "quan.nguyen", "ADMIN", true),
                new EmployeeService.EmployeeRow(8, "Trần Hải Đăng", "0908445566", "WAITER", LocalDate.of(2025,4,12),
                        new BigDecimal("11500000"), "dang.tran", "WAITER", true),
                new EmployeeService.EmployeeRow(12, "Nguyễn Lan Anh", "0912778899", "CASHIER", LocalDate.of(2025,6,20),
                        new BigDecimal("13000000"), "lananh.nguyen", "CASHIER", true)
        ),3,1,1));
        when(accounts.list("", "", "", 1)).thenReturn(new AccountService.AccountPage(List.of(
                new AccountService.AccountRow(1,"quan.nguyen",1,"Nguyễn Minh Quân","ADMIN",true),
                new AccountService.AccountRow(2,"dang.tran",8,"Trần Hải Đăng","WAITER",true),
                new AccountService.AccountRow(3,"lananh.nguyen",12,"Nguyễn Lan Anh","CASHIER",true)
        ),3,1,1));
        when(accounts.unassignedEmployees()).thenReturn(List.of(new AccountService.EmployeeOption(19,"Lê Văn Hùng","WAITER")));
        when(accounts.preview("preview-token")).thenReturn(new AccountService.InvitePreview(20,19,"hung.le","Lê Văn Hùng",
                "hung@example.invalid","0901234567","WAITER"));
        when(reports.calculate(any(),any())).thenReturn(new ReportService.Report(new BigDecimal("1245800000"),312,348,
                new BigDecimal("3992948"), List.of(
                        Map.of("REPORT_DATE","01/12/2026","TOTAL",new BigDecimal("120000000")),
                        Map.of("REPORT_DATE","02/12/2026","TOTAL",new BigDecimal("190000000")),
                        Map.of("REPORT_DATE","03/12/2026","TOTAL",new BigDecimal("210000000")),
                        Map.of("REPORT_DATE","04/12/2026","TOTAL",new BigDecimal("160000000")),
                        Map.of("REPORT_DATE","05/12/2026","TOTAL",new BigDecimal("245800000")),
                        Map.of("REPORT_DATE","06/12/2026","TOTAL",new BigDecimal("320000000"))),
                List.of(Map.of("METHOD","BANK_TRANSFER","TOTAL",new BigDecimal("800000000")),
                        Map.of("METHOD","CASH","TOTAL",new BigDecimal("445800000"))),
                List.of(Map.of("ITEM_NAME","Tôm hùm bông nướng bơ","QUANTITY",new BigDecimal("64.5"),
                        "GROSS_AMOUNT",new BigDecimal("183825000"))),
                List.of(Map.of("AREA","Sảnh chính","TABLES",12,"SESSIONS",36),
                        Map.of("AREA","Tầng 2","TABLES",8,"SESSIONS",18)),null));
        write("/employees", "p1-employees-preview.html", "ADMIN");
        write("/users", "p1-accounts-preview.html", "ADMIN");
        write("/reports", "p1-reports-preview.html", "ADMIN");
        write("/register?invite=preview-token", "p1-register-preview.html", null);
    }

    private void write(String route, String name, String role) throws Exception {
        var request = get(route);
        if (role != null) request.with(user("admin01").roles(role));
        String html = mvc.perform(request).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        String root = Path.of("src/main/resources/static").toAbsolutePath().toUri().toString();
        for (String directory : List.of("css", "js", "images", "vendor"))
            html = html.replace("=\"/" + directory + "/", "=\"" + root + directory + "/");
        Path target = Path.of("target/visual-qa", name);
        Files.createDirectories(target.getParent()); Files.writeString(target, html);
    }
}
