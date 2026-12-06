package com.ambergris.ambergris.controller;

import com.ambergris.ambergris.dto.BillForm;
import com.ambergris.ambergris.dto.PaymentForm;
import com.ambergris.ambergris.service.BillService;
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
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
public class BillController {
    private final BillService bills;

    public BillController(BillService bills) { this.bills = bills; }

    @GetMapping("/bills")
    public String index(Model model) {
        model.addAttribute("title", "Hóa đơn và thanh toán");
        model.addAttribute("bills", bills.recent());
        model.addAttribute("awaiting", bills.awaitingBills());
        return "bills/index";
    }

    @GetMapping("/sessions/{sessionId}/bill/new")
    public String newBill(@PathVariable long sessionId, Model model) {
        model.addAttribute("form", new BillForm());
        fillPreview(model, sessionId);
        return "bills/new";
    }

    @PostMapping("/sessions/{sessionId}/bill")
    public String issue(@PathVariable long sessionId, @Valid @ModelAttribute("form") BillForm form,
                        BindingResult errors, Model model, Authentication authentication,
                        RedirectAttributes redirect) {
        if (!errors.hasErrors()) {
            try {
                long id = bills.issue(sessionId, form, authentication);
                redirect.addFlashAttribute("successMessage", "Đã lập hóa đơn #" + id + ".");
                return "redirect:/bills/" + id;
            } catch (BillService.BillConflictException | SessionService.SessionConflictException ex) {
                errors.reject("conflict", ex.getMessage());
            } catch (DataIntegrityViolationException ex) {
                errors.reject("database", "Không thể lập hóa đơn do ràng buộc dữ liệu. Vui lòng tải lại phiên.");
            }
        }
        fillPreview(model, sessionId);
        return "bills/new";
    }

    @GetMapping("/bills/{id}")
    public String detail(@PathVariable long id, Model model) {
        PaymentForm form = new PaymentForm();
        BillService.Detail detail = bills.detail(id);
        form.setAmount(detail.remaining());
        model.addAttribute("paymentForm", form);
        fillDetail(model, id, detail);
        return "bills/detail";
    }

    @GetMapping("/bills/{id}/print")
    public String print(@PathVariable long id, Model model) {
        model.addAttribute("title", "In hóa đơn #" + id);
        model.addAttribute("detail", bills.detail(id));
        return "bills/print";
    }

    @PostMapping("/bills/{id}/payments")
    public String pay(@PathVariable long id, @Valid @ModelAttribute("paymentForm") PaymentForm form,
                      BindingResult errors, Model model, Authentication authentication,
                      RedirectAttributes redirect) {
        if (!errors.hasErrors()) {
            try {
                bills.pay(id, form, authentication);
                redirect.addFlashAttribute("successMessage", "Đã ghi nhận thanh toán thành công.");
                return "redirect:/bills/" + id;
            } catch (BillService.BillConflictException | SessionService.SessionConflictException ex) {
                errors.reject("conflict", ex.getMessage());
            } catch (DataIntegrityViolationException ex) {
                errors.reject("database", "Giao dịch đã tồn tại hoặc không thể lưu. Vui lòng kiểm tra lịch sử thanh toán.");
            }
        }
        fillDetail(model, id, bills.detail(id));
        return "bills/detail";
    }

    private void fillPreview(Model model, long sessionId) {
        model.addAttribute("title", "Lập hóa đơn · Phiên #" + sessionId);
        model.addAttribute("sessionId", sessionId);
        model.addAttribute("preview", bills.preview(sessionId));
    }

    private void fillDetail(Model model, long id, BillService.Detail detail) {
        model.addAttribute("title", "Hóa đơn #" + id);
        model.addAttribute("detail", detail);
    }
}
