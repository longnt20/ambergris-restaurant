package com.ambergris.ambergris.controller;

import org.springframework.security.core.Authentication;

import com.ambergris.ambergris.service.ModuleReadService;
import com.ambergris.ambergris.service.TableStatusService;
import com.ambergris.ambergris.service.ReportService;
import com.ambergris.ambergris.service.DashboardService;
import com.ambergris.ambergris.service.RoleDashboardService;
import java.time.LocalDate;
import java.time.ZoneId;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.security.access.AccessDeniedException;

@Controller
public class AdminPageController {
    private final ModuleReadService modules;
    private final TableStatusService tableStatus;
    private final ReportService reports;
    private final DashboardService dashboard;
    private final RoleDashboardService roleDashboard;

    public AdminPageController(ModuleReadService modules, TableStatusService tableStatus, ReportService reports,
                               DashboardService dashboard, RoleDashboardService roleDashboard) {
        this.modules = modules;
        this.tableStatus = tableStatus;
        this.reports = reports;
        this.dashboard = dashboard;
        this.roleDashboard = roleDashboard;
    }

    @GetMapping("/")
    public String home() { return "redirect:/dashboard"; }

    @GetMapping("/dashboard")
    public String dashboard(Model model, Authentication authentication, @RequestParam(required = false) LocalDate date) {
        if (hasRole(authentication, "ROLE_KITCHEN")) return "redirect:/kitchen";
        if (hasRole(authentication, "ROLE_WAITER")) {
            model.addAttribute("title", "Công việc hôm nay");
            model.addAttribute("work", roleDashboard.waiter(authentication));
            return "dashboard/waiter";
        }
        if (hasRole(authentication, "ROLE_CASHIER")) {
            model.addAttribute("title", "Thanh toán hôm nay");
            model.addAttribute("cashier", roleDashboard.cashier());
            return "dashboard/cashier";
        }
        if (!GlobalViewModel.canManage(authentication)) throw new AccessDeniedException("Dashboard role not supported");
        LocalDate reportDate = date == null ? LocalDate.now(ZoneId.of("Asia/Ho_Chi_Minh")) : date;
        model.addAttribute("title", "Tổng quan nhà hàng");
        model.addAttribute("reportDate", reportDate);
        model.addAttribute("canBook", GlobalViewModel.canManage(authentication) || authentication.getAuthorities()
                .stream().anyMatch(role -> "ROLE_WAITER".equals(role.getAuthority())));
        model.addAttribute("dashboard", dashboard.load(reportDate));
        return "dashboard/index";
    }

    private boolean hasRole(Authentication authentication, String role) {
        return authentication != null && authentication.getAuthorities().stream()
                .anyMatch(authority -> role.equals(authority.getAuthority()));
    }

    @GetMapping({"/categories", "/tables", "/customers", "/orders"})
    public String module(HttpServletRequest request, Model model, Authentication authentication,
                         @RequestParam(defaultValue = "") String q,
                         @RequestParam(defaultValue = "") String area,
                         @RequestParam(defaultValue = "1") int page) {
        String key = request.getRequestURI().substring(request.getContextPath().length() + 1);
        var definition = modules.module(key);
        model.addAttribute("title", definition.title());
        model.addAttribute("module", definition);
        String selectedArea = "tables".equals(key) ? area.trim() : "";
        if (selectedArea.length() > 50) selectedArea = selectedArea.substring(0, 50);
        var snapshot = "tables".equals(key) && !selectedArea.isEmpty()
                ? modules.snapshot(definition, q, page, selectedArea)
                : modules.snapshot(definition, q, page);
        model.addAttribute("snapshot", snapshot);
        if ("tables".equals(key)) {
            model.addAttribute("selectedArea", selectedArea);
            model.addAttribute("tableAreas", modules.tableAreas());
            if (snapshot.error() == null) model.addAttribute("tableStates", tableStatus.current());
        }
        model.addAttribute("editable", java.util.Set.of("categories", "customers").contains(key)
                && GlobalViewModel.canManage(authentication));
        model.addAttribute("canManageTables", "tables".equals(key) && GlobalViewModel.canManage(authentication));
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
