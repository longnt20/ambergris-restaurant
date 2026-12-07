package com.ambergris.ambergris.controller;

import com.ambergris.ambergris.dto.MenuItemForm;
import com.ambergris.ambergris.service.MenuItemService;
import com.ambergris.ambergris.service.MenuImageStorage;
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
import org.springframework.security.core.Authentication;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
public class MenuItemController {
    private final MenuItemService items;

    public MenuItemController(MenuItemService items) { this.items = items; }

    @ModelAttribute("categoryOptions")
    public Object categoryOptions() { return items.categories(); }

    @GetMapping("/menu-items")
    public String index(@RequestParam(defaultValue = "") String q, @RequestParam(required = false) Long categoryId,
                        @RequestParam(defaultValue = "") String status, @RequestParam(defaultValue = "1") int page,
                        Authentication authentication, Model model) {
        model.addAttribute("title", "Thực đơn hải sản");
        model.addAttribute("items", items.list(q, categoryId, status, page));
        model.addAttribute("query", q);
        model.addAttribute("selectedCategoryId", categoryId);
        model.addAttribute("status", status);
        model.addAttribute("editable", GlobalViewModel.canManage(authentication));
        return "menu/index";
    }

    @GetMapping("/menu-items/new")
    public String createForm(Model model) {
        model.addAttribute("title", "Thêm món ăn");
        model.addAttribute("form", new MenuItemForm());
        return "menu/form";
    }

    @PostMapping("/menu-items")
    public String create(@Valid @ModelAttribute("form") MenuItemForm form, BindingResult errors,
                         Model model, RedirectAttributes redirect) {
        if (!errors.hasErrors()) {
            try {
                items.create(form);
                redirect.addFlashAttribute("successMessage", "Đã thêm món ăn.");
                return "redirect:/menu-items";
            } catch (IllegalArgumentException ex) {
                errors.rejectValue("categoryId", "category", ex.getMessage());
            } catch (MenuImageStorage.ImageUploadException ex) {
                errors.rejectValue("imageFile", "image", ex.getMessage());
            } catch (DataIntegrityViolationException ex) {
                errors.reject("database", "Dữ liệu món ăn không hợp lệ theo ràng buộc Oracle.");
            }
        }
        form.setImageUrl(null);
        model.addAttribute("title", "Thêm món ăn");
        return "menu/form";
    }

    @GetMapping("/menu-items/{id}/edit")
    public String editForm(@PathVariable long id, Model model) {
        model.addAttribute("title", "Sửa món ăn");
        model.addAttribute("itemId", id);
        model.addAttribute("form", items.find(id));
        return "menu/form";
    }

    @PostMapping("/menu-items/{id}")
    public String update(@PathVariable long id, @Valid @ModelAttribute("form") MenuItemForm form,
                         BindingResult errors, Model model, RedirectAttributes redirect) {
        if (!errors.hasErrors()) {
            try {
                items.update(id, form);
                redirect.addFlashAttribute("successMessage", "Đã cập nhật món ăn.");
                return "redirect:/menu-items";
            } catch (IllegalArgumentException ex) {
                errors.rejectValue("categoryId", "category", ex.getMessage());
            } catch (MenuImageStorage.ImageUploadException ex) {
                errors.rejectValue("imageFile", "image", ex.getMessage());
            } catch (DataIntegrityViolationException ex) {
                errors.reject("database", "Dữ liệu món ăn không hợp lệ theo ràng buộc Oracle.");
            }
        }
        form.setImageUrl(items.imageUrl(id));
        model.addAttribute("title", "Sửa món ăn");
        model.addAttribute("itemId", id);
        return "menu/form";
    }

    @PostMapping("/menu-items/{id}/deactivate")
    public String deactivate(@PathVariable long id, RedirectAttributes redirect) {
        items.setActive(id, false);
        redirect.addFlashAttribute("successMessage", "Đã ngừng kinh doanh món ăn.");
        return "redirect:/menu-items";
    }

    @PostMapping("/menu-items/{id}/activate")
    public String activate(@PathVariable long id, RedirectAttributes redirect) {
        items.setActive(id, true);
        redirect.addFlashAttribute("successMessage", "Đã kích hoạt món ăn.");
        return "redirect:/menu-items";
    }
}
