package com.ambergris.ambergris.controller;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import com.ambergris.ambergris.dto.ActivationForm;
import com.ambergris.ambergris.service.AccountService;

@Controller
public class AuthPageController {
    private final AccountService accounts;
    public AuthPageController(AccountService accounts) { this.accounts = accounts; }
    @GetMapping("/login")
    public String login() { return "auth/login"; }

    @GetMapping("/register")
    public String register(@RequestParam(required = false) String invite, Model model, HttpServletResponse response) {
        response.setHeader("Cache-Control", "no-store"); response.setHeader("Referrer-Policy", "no-referrer");
        ActivationForm form = new ActivationForm(); form.setInvite(invite);
        model.addAttribute("form", form);
        if (invite != null && !invite.isBlank()) try { model.addAttribute("invitation", accounts.preview(invite)); }
        catch (AccountService.InvalidInviteException ex) { model.addAttribute("invitationError", ex.getMessage()); }
        return "auth/register";
    }

    @PostMapping("/register")
    public String activate(@Valid @ModelAttribute("form") ActivationForm form, BindingResult errors,
                           Model model, RedirectAttributes redirect, HttpServletResponse response) {
        response.setHeader("Cache-Control", "no-store"); response.setHeader("Referrer-Policy", "no-referrer");
        if (!java.util.Objects.equals(form.getPassword(), form.getConfirmPassword()))
            errors.rejectValue("confirmPassword", "mismatch", "Mật khẩu xác nhận không khớp.");
        try { model.addAttribute("invitation", accounts.preview(form.getInvite())); }
        catch (AccountService.InvalidInviteException ex) { model.addAttribute("invitationError", ex.getMessage()); }
        if (!errors.hasErrors() && !model.containsAttribute("invitationError")) try {
            accounts.activate(form.getInvite(), form.getPassword());
            return "redirect:/login?activated";
        } catch (AccountService.InvalidInviteException ex) { model.addAttribute("invitationError", ex.getMessage()); }
        form.setPassword(null); form.setConfirmPassword(null);
        return "auth/register";
    }
}
