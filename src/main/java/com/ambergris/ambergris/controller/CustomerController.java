package com.ambergris.ambergris.controller;

import java.util.Locale;

import com.ambergris.ambergris.dto.CustomerForm;
import com.ambergris.ambergris.service.CustomerService;
import jakarta.validation.Valid;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
public class CustomerController {
    private final CustomerService customers;
    public CustomerController(CustomerService customers) { this.customers = customers; }

    @GetMapping("/customers/new")
    public String createForm(Model model) {
        model.addAttribute("title", "Thêm khách hàng");
        model.addAttribute("form", new CustomerForm());
        return "customers/form";
    }

    @PostMapping("/customers")
    public String create(@Valid @ModelAttribute("form") CustomerForm form, BindingResult errors,
                         Model model, RedirectAttributes redirect) {
        if (!errors.hasErrors()) {
            try {
                customers.create(form);
                redirect.addFlashAttribute("successMessage", "Đã thêm khách hàng.");
                return "redirect:/customers";
            } catch (CustomerService.DuplicateContactException ex) {
                duplicate(errors, ex.field());
            } catch (DataIntegrityViolationException ex) {
                databaseError(errors, ex);
            }
        }
        model.addAttribute("title", "Thêm khách hàng");
        return "customers/form";
    }

    @GetMapping("/customers/{id}/edit")
    public String editForm(@PathVariable long id, Model model) {
        model.addAttribute("title", "Sửa khách hàng");
        model.addAttribute("customerId", id);
        model.addAttribute("form", customers.find(id));
        return "customers/form";
    }

    @PostMapping("/customers/{id}")
    public String update(@PathVariable long id, @Valid @ModelAttribute("form") CustomerForm form,
                         BindingResult errors, Model model, RedirectAttributes redirect) {
        if (!errors.hasErrors()) {
            try {
                customers.update(id, form);
                redirect.addFlashAttribute("successMessage", "Đã cập nhật khách hàng.");
                return "redirect:/customers";
            } catch (CustomerService.DuplicateContactException ex) {
                duplicate(errors, ex.field());
            } catch (DataIntegrityViolationException ex) {
                databaseError(errors, ex);
            }
        }
        model.addAttribute("title", "Sửa khách hàng");
        model.addAttribute("customerId", id);
        return "customers/form";
    }

    @PostMapping("/customers/{id}/deactivate")
    public String deactivate(@PathVariable long id, RedirectAttributes redirect) {
        customers.setActive(id, false);
        redirect.addFlashAttribute("successMessage", "Đã ngừng hoạt động khách hàng.");
        return "redirect:/customers";
    }

    @PostMapping("/customers/{id}/activate")
    public String activate(@PathVariable long id, RedirectAttributes redirect) {
        customers.setActive(id, true);
        redirect.addFlashAttribute("successMessage", "Đã kích hoạt khách hàng.");
        return "redirect:/customers";
    }

    private static void duplicate(BindingResult errors, String field) {
        errors.rejectValue(field, "duplicate", "phone".equals(field)
                ? "Số điện thoại đã được sử dụng." : "Email đã được sử dụng.");
    }

    private static void databaseError(BindingResult errors, DataIntegrityViolationException ex) {
        String message = ex.getMostSpecificCause().getMessage().toUpperCase(Locale.ROOT);
        if (message.contains("UQ_CUSTOMERS_PHONE")) duplicate(errors, "phone");
        else if (message.contains("UQ_CUSTOMERS_EMAIL")) duplicate(errors, "email");
        else errors.reject("database", "Không thể lưu khách hàng do ràng buộc dữ liệu.");
    }
}
