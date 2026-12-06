package com.ambergris.ambergris;

import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

import com.ambergris.ambergris.service.BillService;
import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.LocalDateTime;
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

@SpringBootTest
@AutoConfigureMockMvc
@EnabledIfSystemProperty(named = "ambergris.visual.preview", matches = "true")
class BillVisualPreviewTest {
    @Autowired MockMvc mvc;
    @MockitoBean BillService bills;

    @Test
    void writesRenderedBillPreview() throws Exception {
        var bill = Map.<String, Object>ofEntries(
                Map.entry("BILL_ID", 892L), Map.entry("SESSION_ID", 1042L),
                Map.entry("TABLE_NAMES", "VIP 02"), Map.entry("EMPLOYEE_NAME", "Nguyễn Minh Quân"),
                Map.entry("SESSION_STATUS", "ACTIVE"), Map.entry("STATUS", "ISSUED"),
                Map.entry("PAYMENT_STATUS", "PARTIALLY_PAID"),
                Map.entry("ISSUED_AT", Timestamp.valueOf(LocalDateTime.of(2026, 12, 5, 19, 0))),
                Map.entry("SUBTOTAL_AMOUNT", new BigDecimal("8040000.00")),
                Map.entry("DISCOUNT_AMOUNT", new BigDecimal("402000.00")),
                Map.entry("TAX_AMOUNT", new BigDecimal("611040.00")),
                Map.entry("SERVICE_CHARGE_AMOUNT", BigDecimal.ZERO),
                Map.entry("FINAL_AMOUNT", new BigDecimal("8249040.00")));
        var lines = List.of(
                new BillService.Line("Tôm hùm bông nướng bơ Champagne", new BigDecimal("1.8"), "KG",
                        new BigDecimal("2850000"), new BigDecimal("5130000"), "SERVED"),
                new BillService.Line("Hàu Pháp nướng mỡ hành", new BigDecimal("2"), "PLATE",
                        new BigDecimal("480000"), new BigDecimal("960000"), "SERVED"),
                new BillService.Line("Lẩu hải sản Long Diên Hương", BigDecimal.ONE, "PORTION",
                        new BigDecimal("1950000"), new BigDecimal("1950000"), "SERVED"));
        var payments = List.of(new BillService.Payment(1L, new BigDecimal("2000000"),
                "BANK_TRANSFER", "TX-9012", "05/12/2026 17:40"));
        when(bills.detail(892L)).thenReturn(new BillService.Detail(bill, lines, payments,
                new BigDecimal("2000000"), new BigDecimal("6249040")));
        write("/bills/892", "bill-detail-preview.html");
        write("/bills/892/print", "bill-print-preview.html");
        when(bills.recent()).thenReturn(List.of(new BillService.Summary(892L, 1042L, "VIP 02",
                new BigDecimal("8249040"), "ISSUED", "PARTIALLY_PAID", "05/12/2026 19:00")));
        when(bills.awaitingBills()).thenReturn(List.of(Map.of("SESSION_ID", 1043L,
                "NUMBER_OF_PEOPLE", 4, "TABLE_NAMES", "03")));
        write("/bills", "bill-list-preview.html");
        when(bills.preview(1042L)).thenReturn(new BillService.Preview(Map.of("SESSION_ID", 1042L,
                "STATUS", "ACTIVE", "TABLE_NAMES", "VIP 02", "NUMBER_OF_PEOPLE", 8),
                lines, new BigDecimal("8040000"), null, true));
        write("/sessions/1042/bill/new", "bill-new-preview.html");
    }

    private void write(String route, String filename) throws Exception {
        String html = mvc.perform(get(route).with(user("cashier01").roles("CASHIER")))
                .andReturn().getResponse().getContentAsString();
        String root = Path.of("src/main/resources/static").toAbsolutePath().toUri().toString();
        for (String directory : List.of("css", "js", "images", "vendor"))
            html = html.replace("=\"/" + directory + "/", "=\"" + root + directory + "/");
        Path target = Path.of("target/visual-qa", filename);
        Files.createDirectories(target.getParent());
        Files.writeString(target, html);
    }
}
