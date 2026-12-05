package com.ambergris.ambergris.controller;

import org.springframework.security.core.Authentication;

import com.ambergris.ambergris.service.ModuleReadService;
import com.ambergris.ambergris.service.TableStatusService;
import com.ambergris.ambergris.service.ReportService;
import java.time.LocalDate;
import java.time.ZoneId;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;

@Controller
public class AdminPageController {
    private final ModuleReadService modules;
    private final TableStatusService tableStatus;
    private final ReportService reports;

    public AdminPageController(ModuleReadService modules, TableStatusService tableStatus, ReportService reports) {
        this.modules = modules;
        this.tableStatus = tableStatus;
        this.reports = reports;
    }

    @GetMapping("/")
    public String home() { return "redirect:/dashboard"; }

    @GetMapping("/dashboard")
    public String dashboard(Model model, Authentication authentication) {
        model.addAttribute("title", "Tổng quan nhà hàng");
        model.addAttribute("modules", ModuleReadService.MODULES.stream()
                .filter(item -> !java.util.Set.of("users", "employees", "reports").contains(item.key()) || GlobalViewModel.canManage(authentication))
                .filter(item -> !"bills".equals(item.key()) || GlobalViewModel.canBills(authentication))
                .toList());
        model.addAttribute("menu", modules.snapshot(modules.module("menu-items")));
        model.addAttribute("tables", modules.snapshot(modules.module("tables")));
        model.addAttribute("reservations", modules.snapshot(modules.module("reservations")));
        if (GlobalViewModel.canBills(authentication)) model.addAttribute("bills", modules.snapshot(modules.module("bills")));
        return "dashboard/index";
    }

    @GetMapping({"/categories", "/menu-items", "/tables", "/customers", "/employees", "/users",
            "/reservations", "/sessions", "/orders", "/bills"})
    public String module(HttpServletRequest request, Model model, Authentication authentication,
                         @RequestParam(defaultValue = "") String q,
                         @RequestParam(defaultValue = "1") int page) {
        String key = request.getRequestURI().substring(request.getContextPath().length() + 1);
        var definition = modules.module(key);
        model.addAttribute("title", definition.title());
        model.addAttribute("module", definition);
        var snapshot = modules.snapshot(definition, q, page);
        model.addAttribute("snapshot", snapshot);
        if ("tables".equals(key) && snapshot.error() == null) model.addAttribute("tableStates", tableStatus.current());
        model.addAttribute("editable", java.util.Set.of("categories", "menu-items", "customers").contains(key)
                && GlobalViewModel.canManage(authentication));
        model.addAttribute("idColumn", switch (key) {
            case "categories" -> "CATEGORY_ID";
            case "customers" -> "CUSTOMER_ID";
            default -> "ITEM_ID";
        });
        model.addAttribute("canReserve", java.util.Set.of("reservations", "tables").contains(key)
                && authentication != null && authentication.getAuthorities().stream()
                .anyMatch(authority -> java.util.Set.of("ROLE_ADMIN", "ROLE_MANAGER", "ROLE_WAITER").contains(authority.getAuthority())));
        return "tables".equals(key) ? "tables/index" : "module/list";
    }

    @GetMapping("/reports")
    public String reports(Model model, @RequestParam(required = false) LocalDate from,
                          @RequestParam(required = false) LocalDate through) {
        LocalDate today = LocalDate.now(ZoneId.of("Asia/Ho_Chi_Minh"));
        if (through == null) through = today;
        if (from == null) from = through.withDayOfMonth(1);
        model.addAttribute("title", "Báo cáo hoạt động");
        model.addAttribute("from", from);
        model.addAttribute("through", through);
        try { model.addAttribute("report", reports.calculate(from, through)); }
        catch (IllegalArgumentException ex) { model.addAttribute("rangeError", ex.getMessage()); }
        return "reports/index";
    }
}
