package com.ambergris.ambergris.controller;

import com.ambergris.ambergris.dto.ReservationForm;
import com.ambergris.ambergris.service.ReservationService;
import jakarta.validation.Valid;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import org.springframework.security.core.Authentication;
import java.time.LocalDate;

@Controller
public class ReservationController {
    private final ReservationService reservations;
    public ReservationController(ReservationService reservations) { this.reservations = reservations; }

    @GetMapping("/reservations")
    public String index(@RequestParam(required = false) LocalDate date, @RequestParam(defaultValue = "") String status,
                        @RequestParam(defaultValue = "1") int page, Authentication authentication, Model model) {
        model.addAttribute("form", new ReservationForm());
        return indexView(date, status, page, authentication, model);
    }

    @GetMapping("/reservations/new")
    public String newForm(Model model, Authentication authentication, @RequestParam(required = false) Long tableId) {
        ReservationForm form = new ReservationForm();
        if (tableId != null) form.setTableIds(java.util.List.of(tableId));
        model.addAttribute("form", form);
        model.addAttribute("openReservationModal", true);
        return indexView(null, "", 1, authentication, model);
    }

    @PostMapping("/reservations")
    public String create(@Valid @ModelAttribute("form") ReservationForm form, BindingResult errors,
                         Model model, RedirectAttributes redirect, Authentication authentication) {
        if (!errors.hasErrors()) {
            try {
                long id = reservations.createConfirmed(form);
                redirect.addFlashAttribute("successMessage", "Đã tạo và xác nhận đặt bàn #" + id + ".");
                return "redirect:/reservations";
            } catch (ReservationService.ReservationConflictException ex) {
                if (ex.field() != null) errors.rejectValue(ex.field(), ex.code(), ex.getMessage());
                else errors.reject("conflict", ex.getMessage());
            } catch (DataIntegrityViolationException ex) {
                errors.reject("database", "Không thể lưu đặt bàn do ràng buộc dữ liệu. Vui lòng kiểm tra lại thông tin.");
            }
        }
        model.addAttribute("openReservationModal", true);
        return indexView(null, "", 1, authentication, model);
    }

    @GetMapping("/reservations/{id}/edit")
    public String editForm(@PathVariable long id, Model model) {
        model.addAttribute("title", "Sửa đặt bàn #" + id);
        model.addAttribute("reservationId", id);
        model.addAttribute("form", reservations.find(id));
        options(model);
        return "reservations/form";
    }

    @PostMapping("/reservations/{id}")
    public String update(@PathVariable long id, @Valid @ModelAttribute("form") ReservationForm form,
                         BindingResult errors, Model model, RedirectAttributes redirect) {
        if (!errors.hasErrors()) {
            try {
                reservations.update(id, form);
                redirect.addFlashAttribute("successMessage", "Đã cập nhật đặt bàn #" + id + ".");
                return "redirect:/reservations";
            } catch (ReservationService.ReservationConflictException ex) {
                if (ex.field() != null) errors.rejectValue(ex.field(), ex.code(), ex.getMessage());
                else errors.reject("conflict", ex.getMessage());
            } catch (DataIntegrityViolationException ex) {
                errors.reject("database", "Không thể lưu đặt bàn do ràng buộc dữ liệu. Vui lòng kiểm tra lại thông tin.");
            }
        }
        model.addAttribute("title", "Sửa đặt bàn #" + id);
        model.addAttribute("reservationId", id);
        options(model);
        return "reservations/form";
    }

    @PostMapping("/reservations/{id}/confirm")
    public String confirm(@PathVariable long id, RedirectAttributes redirect) {
        return status(id, "CONFIRMED", "Đã xác nhận đặt bàn.", redirect);
    }

    @PostMapping("/reservations/{id}/cancel")
    public String cancel(@PathVariable long id, RedirectAttributes redirect) {
        return status(id, "CANCELLED", "Đã hủy đặt bàn.", redirect);
    }

    private String status(long id, String target, String message, RedirectAttributes redirect) {
        try {
            reservations.changeStatus(id, target);
            redirect.addFlashAttribute("successMessage", message);
        } catch (ReservationService.ReservationConflictException ex) {
            redirect.addFlashAttribute("errorMessage", ex.getMessage());
        }
        return "redirect:/reservations";
    }

    private void options(Model model) {
        model.addAttribute("customerOptions", reservations.customers());
        model.addAttribute("tableOptions", reservations.tables());
        model.addAttribute("turnoverMinutes", reservations.turnoverMinutes());
    }

    private String indexView(LocalDate date, String status, int page, Authentication authentication, Model model) {
        model.addAttribute("title", "Quản lý đặt bàn");
        model.addAttribute("date", date);
        model.addAttribute("status", status);
        model.addAttribute("reservations", reservations.list(date, status, page));
        boolean canReserve = authentication != null && authentication.getAuthorities().stream().anyMatch(
                authority -> java.util.Set.of("ROLE_ADMIN", "ROLE_MANAGER", "ROLE_WAITER").contains(authority.getAuthority()));
        model.addAttribute("canReserve", canReserve);
        if (canReserve) options(model);
        return "reservations/index";
    }
}
