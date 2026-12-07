package com.ambergris.ambergris.controller;

import com.ambergris.ambergris.dto.SessionForm;
import com.ambergris.ambergris.service.SessionService;
import jakarta.validation.Valid;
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
public class SessionController {
    private final SessionService sessions;

    public SessionController(SessionService sessions) { this.sessions = sessions; }

    @GetMapping("/sessions")
    public String index(@RequestParam(defaultValue = "active") String view, Model model,
                        Authentication authentication) {
        boolean active = !"history".equals(view);
        model.addAttribute("title", "Phiên phục vụ");
        model.addAttribute("view", active ? "active" : "history");
        model.addAttribute("sessions", sessions.recent(active));
        model.addAttribute("canOpen", canOperate(authentication));
        return "sessions/index";
    }

    @GetMapping("/sessions/new")
    public String newForm(@RequestParam(required = false) Long reservationId, Model model,
                          Authentication authentication) {
        try {
            model.addAttribute("form", sessions.newForm(reservationId, authentication));
        } catch (SessionService.SessionConflictException ex) {
            model.addAttribute("formError", ex.getMessage());
            model.addAttribute("form", new SessionForm());
        }
        options(model, authentication);
        model.addAttribute("title", reservationId == null ? "Mở phiên khách vãng lai" : "Nhận khách đặt bàn");
        return "sessions/form";
    }

    @PostMapping("/sessions")
    public String open(@Valid @ModelAttribute("form") SessionForm form, BindingResult errors,
                       Model model, Authentication authentication, RedirectAttributes redirect) {
        if (!errors.hasErrors()) {
            try {
                long id = sessions.open(form, authentication);
                redirect.addFlashAttribute("successMessage", "Đã mở phiên phục vụ #" + id + ".");
                return "redirect:/sessions/" + id;
            } catch (SessionService.SessionConflictException ex) {
                errors.reject("conflict", ex.getMessage());
            } catch (DataIntegrityViolationException ex) {
                errors.reject("database", "Không thể mở phiên do ràng buộc dữ liệu. Vui lòng tải lại bàn và thử lại.");
            }
        }
        model.addAttribute("title", form.getReservationId() == null ? "Mở phiên khách vãng lai" : "Nhận khách đặt bàn");
        options(model, authentication);
        return "sessions/form";
    }

    @GetMapping("/sessions/{id}")
    public String detail(@PathVariable long id, Model model, Authentication authentication) {
        model.addAttribute("title", "Phiên phục vụ #" + id);
        model.addAttribute("detail", sessions.detail(id));
        model.addAttribute("canClose", canOperate(authentication));
        return "sessions/detail";
    }

    @PostMapping("/sessions/{id}/close")
    public String close(@PathVariable long id, RedirectAttributes redirect) {
        try {
            sessions.close(id);
            redirect.addFlashAttribute("successMessage", "Đã xác nhận khách rời bàn. Bàn đang dọn; hãy xác nhận sẵn sàng trên sơ đồ bàn sau khi dọn xong.");
        } catch (SessionService.SessionConflictException ex) {
            redirect.addFlashAttribute("errorMessage", ex.getMessage());
        }
        return "redirect:/sessions/" + id;
    }

    private void options(Model model, Authentication authentication) {
        model.addAttribute("tableOptions", sessions.tables());
        model.addAttribute("employeeOptions", sessions.employees(authentication));
    }

    private boolean canOperate(Authentication authentication) {
        return authentication != null && authentication.getAuthorities().stream().anyMatch(authority ->
                java.util.Set.of("ROLE_ADMIN", "ROLE_MANAGER", "ROLE_WAITER").contains(authority.getAuthority()));
    }
}
