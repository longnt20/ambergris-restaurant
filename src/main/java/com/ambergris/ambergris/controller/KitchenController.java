package com.ambergris.ambergris.controller;

import com.ambergris.ambergris.service.OrderService;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
public class KitchenController {
    private final OrderService orders;

    public KitchenController(OrderService orders) { this.orders = orders; }

    @GetMapping("/kitchen")
    public String index(Model model) {
        model.addAttribute("title", "Màn hình bếp");
        model.addAttribute("board", orders.kitchenBoard());
        return "kitchen/index";
    }

    @GetMapping("/kitchen/board")
    public String board(Model model) {
        model.addAttribute("board", orders.kitchenBoard());
        return "kitchen/index :: board";
    }

    @PostMapping("/kitchen/sessions/{sessionId}/orders/{orderId}/items/{itemId}/status")
    public String update(@PathVariable long sessionId, @PathVariable long orderId, @PathVariable long itemId,
                         @RequestParam String target, Authentication authentication, RedirectAttributes redirect) {
        if (!"PREPARING".equals(target) && !"READY".equals(target)) {
            redirect.addFlashAttribute("errorMessage", "Bếp chỉ có thể bắt đầu chế biến hoặc báo món sẵn sàng.");
            return "redirect:/kitchen";
        }
        try {
            orders.transitionItem(sessionId, orderId, itemId, target, authentication);
            redirect.addFlashAttribute("successMessage", "Đã cập nhật trạng thái món.");
        } catch (OrderService.OrderConflictException ex) {
            redirect.addFlashAttribute("errorMessage", ex.getMessage());
        }
        return "redirect:/kitchen";
    }
}
