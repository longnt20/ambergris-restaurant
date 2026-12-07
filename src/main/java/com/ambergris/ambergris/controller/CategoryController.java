package com.ambergris.ambergris.controller;

import com.ambergris.ambergris.dto.CategoryForm;
import com.ambergris.ambergris.service.CategoryService;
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
public class CategoryController {
    private final CategoryService categories;

    public CategoryController(CategoryService categories) { this.categories = categories; }

    @GetMapping("/categories/new")
    public String createForm(Model model) {
        model.addAttribute("title", "Thêm danh mục");
        model.addAttribute("form", new CategoryForm());
        return "categories/form";
    }

    @PostMapping("/categories")
    public String create(@Valid @ModelAttribute("form") CategoryForm form, BindingResult errors,
                         Model model, RedirectAttributes redirect) {
        if (!errors.hasErrors()) {
            try {
                categories.create(form);
                redirect.addFlashAttribute("successMessage", "Đã thêm danh mục.");
                return "redirect:/categories";
            } catch (CategoryService.CategoryConflictException ex) {
                errors.rejectValue(ex.field(), ex.code(), ex.getMessage());
            } catch (DataIntegrityViolationException ex) {
                errors.rejectValue("categoryName", "duplicate", "Tên danh mục đã tồn tại hoặc không hợp lệ.");
            }
        }
        model.addAttribute("title", "Thêm danh mục");
        return "categories/form";
    }

    @GetMapping("/categories/{id}/edit")
    public String editForm(@PathVariable long id, Model model) {
        model.addAttribute("title", "Sửa danh mục");
        model.addAttribute("categoryId", id);
        model.addAttribute("form", categories.find(id));
        return "categories/form";
    }

    @PostMapping("/categories/{id}")
    public String update(@PathVariable long id, @Valid @ModelAttribute("form") CategoryForm form,
                         BindingResult errors, Model model, RedirectAttributes redirect) {
        if (!errors.hasErrors()) {
            try {
                categories.update(id, form);
                redirect.addFlashAttribute("successMessage", "Đã cập nhật danh mục.");
                return "redirect:/categories";
            } catch (CategoryService.CategoryConflictException ex) {
                errors.rejectValue(ex.field(), ex.code(), ex.getMessage());
            } catch (DataIntegrityViolationException ex) {
                errors.rejectValue("categoryName", "duplicate", "Tên danh mục đã tồn tại hoặc không hợp lệ.");
            }
        }
        model.addAttribute("title", "Sửa danh mục");
        model.addAttribute("categoryId", id);
        return "categories/form";
    }

    @PostMapping("/categories/{id}/deactivate")
    public String deactivate(@PathVariable long id, RedirectAttributes redirect) {
        try {
            categories.setActive(id, false);
            redirect.addFlashAttribute("successMessage", "Đã ngừng danh mục.");
        } catch (CategoryService.CategoryConflictException ex) {
            redirect.addFlashAttribute("errorMessage", ex.getMessage());
        }
        return "redirect:/categories";
    }

    @PostMapping("/categories/{id}/activate")
    public String activate(@PathVariable long id, RedirectAttributes redirect) {
        categories.setActive(id, true);
        redirect.addFlashAttribute("successMessage", "Đã kích hoạt danh mục.");
        return "redirect:/categories";
    }
}
