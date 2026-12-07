package com.ambergris.ambergris.controller;

import com.ambergris.ambergris.dto.OrderForm;
import com.ambergris.ambergris.service.OrderService;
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
public class OrderController {
    private final OrderService orders;

    public OrderController(OrderService orders) { this.orders = orders; }

    @GetMapping("/sessions/{sessionId}/orders")
    public String index(@PathVariable long sessionId, @RequestParam(defaultValue = "") String q,
                        @RequestParam(required = false) Long categoryId, Model model, Authentication authentication) {
        model.addAttribute("form", new OrderForm());
        fill(model, sessionId, q, categoryId, authentication);
        return "orders/pos";
    }

    @GetMapping("/sessions/{sessionId}/orders/rounds")
    public String rounds(@PathVariable long sessionId, Model model, Authentication authentication) {
        fill(model, sessionId, "", null, authentication);
        return "orders/pos :: rounds";
    }

    @PostMapping("/sessions/{sessionId}/orders")
    public String submit(@PathVariable long sessionId, @Valid @ModelAttribute("form") OrderForm form,
                         BindingResult errors, @RequestParam(defaultValue = "") String q,
                         @RequestParam(required = false) Long categoryId, Model model,
                         Authentication authentication, RedirectAttributes redirect) {
        if (!errors.hasErrors()) {
            try {
                OrderService.PlacedOrder placed = orders.submit(sessionId, form, authentication);
                redirect.addFlashAttribute("successMessage", "Đã gửi bếp đợt #" + placed.id() + ".");
                return "redirect:/sessions/" + sessionId + "/orders";
            } catch (OrderService.OrderConflictException ex) {
                errors.reject("conflict", ex.getMessage());
            } catch (DataIntegrityViolationException ex) {
                errors.reject("database", "Không thể lưu lượt gọi món do ràng buộc dữ liệu. Vui lòng tải lại và kiểm tra món.");
            }
        }
        fill(model, sessionId, q, categoryId, authentication);
        return "orders/pos";
    }

    @PostMapping("/sessions/{sessionId}/orders/{orderId}/items/{itemId}/status")
    public String itemStatus(@PathVariable long sessionId, @PathVariable long orderId, @PathVariable long itemId,
                             @RequestParam String target, Authentication authentication, RedirectAttributes redirect) {
        try {
            orders.transitionItem(sessionId, orderId, itemId, target, authentication);
            redirect.addFlashAttribute("successMessage", "Đã cập nhật trạng thái món.");
        } catch (OrderService.OrderConflictException ex) {
            redirect.addFlashAttribute("errorMessage", ex.getMessage());
        }
        return "redirect:/sessions/" + sessionId + "/orders";
    }

    @PostMapping("/sessions/{sessionId}/orders/{orderId}/cancel")
    public String cancel(@PathVariable long sessionId, @PathVariable long orderId,
                         Authentication authentication, RedirectAttributes redirect) {
        try {
            orders.cancelOrder(sessionId, orderId, authentication);
            redirect.addFlashAttribute("successMessage", "Đã hủy lượt gọi món.");
        } catch (OrderService.OrderConflictException ex) {
            redirect.addFlashAttribute("errorMessage", ex.getMessage());
        }
        return "redirect:/sessions/" + sessionId + "/orders";
    }

    private void fill(Model model, long sessionId, String q, Long categoryId, Authentication authentication) {
        model.addAttribute("title", "Gọi món · Phiên #" + sessionId);
        model.addAttribute("sessionId", sessionId);
        model.addAttribute("q", q);
        model.addAttribute("categoryId", categoryId);
        model.addAttribute("pos", orders.view(sessionId, q, categoryId, authentication));
    }
}
