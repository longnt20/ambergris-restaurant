package com.ambergris.ambergris.controller;

import com.ambergris.ambergris.dto.InvitationForm;
import com.ambergris.ambergris.service.AccountService;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import java.util.Locale;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
public class AccountController {
    private final AccountService accounts;
    public AccountController(AccountService accounts) { this.accounts = accounts; }
    @GetMapping("/users")
    public String index(@RequestParam(defaultValue = "") String q, @RequestParam(defaultValue = "") String role,
                        @RequestParam(defaultValue = "") String status, @RequestParam(defaultValue = "1") int page,
                        Model model, HttpServletResponse response) {
        response.setHeader("Cache-Control", "no-store"); response.setHeader("Referrer-Policy", "no-referrer");
        model.addAttribute("title", "Tài khoản và phân quyền"); model.addAttribute("query", q);
        model.addAttribute("role", role); model.addAttribute("status", status);
        model.addAttribute("accounts", accounts.list(q, role, status, page));
        model.addAttribute("employeeOptions", accounts.unassignedEmployees());
        if (!model.containsAttribute("form")) model.addAttribute("form", new InvitationForm());
        return "users/index";
    }

    @PostMapping("/users/invitations")
    public String invite(@Valid @ModelAttribute("form") InvitationForm form, BindingResult errors,
                         Model model, RedirectAttributes redirect, HttpServletResponse response) {
        if (!errors.hasErrors()) try {
            AccountService.Invitation invitation = accounts.invite(form);
            redirect.addFlashAttribute("successMessage", "Đã tạo mã mời. Sao chép liên kết và gửi cho nhân viên qua kênh nội bộ.");
            redirect.addFlashAttribute("invitationLink", "/register?invite=" + invitation.token());
            return "redirect:/users";
        } catch (AccountService.AccountConflictException ex) { errors.rejectValue(ex.field(), "conflict", ex.getMessage()); }
          catch (DataIntegrityViolationException ex) { databaseError(errors, ex); }
        response.setHeader("Cache-Control", "no-store");
        model.addAttribute("title", "Tài khoản và phân quyền"); model.addAttribute("query", "");
        model.addAttribute("role", ""); model.addAttribute("status", "");
        model.addAttribute("accounts", accounts.list("", "", "", 1));
        model.addAttribute("employeeOptions", accounts.unassignedEmployees());
        return "users/index";
    }

    @PostMapping("/users/{id}/role")
    public String changeRole(@PathVariable long id, @RequestParam String role, Authentication auth, RedirectAttributes redirect) {
        try { accounts.changeRole(id, role, auth.getName()); redirect.addFlashAttribute("successMessage", "Đã cập nhật vai trò."); }
        catch (AccountService.AccountConflictException ex) { redirect.addFlashAttribute("errorMessage", ex.getMessage()); }
        return "redirect:/users";
    }
    @PostMapping("/users/{id}/lock")
    public String lock(@PathVariable long id, Authentication auth, RedirectAttributes redirect) {
        try { accounts.lock(id, auth.getName()); redirect.addFlashAttribute("successMessage", "Đã khóa tài khoản."); }
        catch (AccountService.AccountConflictException ex) { redirect.addFlashAttribute("errorMessage", ex.getMessage()); }
        return "redirect:/users";
    }
    @PostMapping("/users/{id}/reissue")
    public String reissue(@PathVariable long id, Authentication auth, RedirectAttributes redirect) {
        try {
            AccountService.Invitation invitation = accounts.reissue(id, auth.getName());
            redirect.addFlashAttribute("successMessage", "Đã cấp liên kết đặt lại mật khẩu. Liên kết cũ hết hiệu lực.");
            redirect.addFlashAttribute("invitationLink", "/register?invite=" + invitation.token());
        } catch (AccountService.AccountConflictException ex) { redirect.addFlashAttribute("errorMessage", ex.getMessage()); }
        return "redirect:/users";
    }
    private static void databaseError(BindingResult errors, DataIntegrityViolationException ex) {
        String cause = ex.getMostSpecificCause().getMessage().toUpperCase(Locale.ROOT);
        if (cause.contains("UQ_APP_USERS_USERNAME")) errors.rejectValue("username", "duplicate", "Tên đăng nhập đã tồn tại.");
        else if (cause.contains("UQ_APP_USERS_EMPLOYEE")) errors.rejectValue("employeeId", "duplicate", "Nhân viên đã có tài khoản.");
        else errors.reject("database", "Không thể cấp tài khoản theo ràng buộc Oracle.");
    }
}
