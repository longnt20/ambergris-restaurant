package com.ambergris.ambergris.controller;

import java.security.Principal;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;

import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ModelAttribute;

@ControllerAdvice
public class GlobalViewModel {
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    @ModelAttribute("today")
    public String today() { return DATE.format(LocalDate.now(ZoneId.of("Asia/Ho_Chi_Minh"))); }

    @ModelAttribute("currentUser")
    public String currentUser(Principal principal) { return principal == null ? "" : principal.getName(); }

    @ModelAttribute("canManage")
    public boolean manage(Authentication authentication) { return canManage(authentication); }

    @ModelAttribute("canManageAccounts")
    public boolean manageAccounts(Authentication authentication) { return hasRole(authentication, "ROLE_ADMIN"); }

    @ModelAttribute("canBills")
    public boolean bills(Authentication authentication) { return canBills(authentication); }

    @ModelAttribute("canKitchen")
    public boolean kitchen(Authentication authentication) {
        return canManage(authentication) || hasRole(authentication, "ROLE_KITCHEN");
    }

    public static boolean canManage(Authentication authentication) {
        return hasRole(authentication, "ROLE_ADMIN") || hasRole(authentication, "ROLE_MANAGER");
    }

    public static boolean canBills(Authentication authentication) {
        return canManage(authentication) || hasRole(authentication, "ROLE_CASHIER");
    }

    private static boolean hasRole(Authentication authentication, String role) {
        return authentication != null && authentication.getAuthorities().stream()
                .anyMatch(authority -> role.equals(authority.getAuthority()));
    }
}
