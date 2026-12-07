package com.ambergris.ambergris.controller;

import com.ambergris.ambergris.dto.TableForm;
import com.ambergris.ambergris.service.TableService;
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
public class TableController {
    private final TableService tables;
    public TableController(TableService tables) { this.tables = tables; }
    @GetMapping("/tables/new")
    public String newForm(Model model) {
        model.addAttribute("title", "Thêm bàn mới"); model.addAttribute("form", new TableForm());
        return "tables/form";
    }
    @GetMapping("/tables/{id}/edit")
    public String editForm(@PathVariable long id, Model model) {
        model.addAttribute("title", "Sửa bàn"); model.addAttribute("tableId", id);
        model.addAttribute("form", tables.find(id)); return "tables/form";
    }
    @PostMapping("/tables")
    public String create(@Valid @ModelAttribute("form") TableForm form, BindingResult errors, Model model, RedirectAttributes redirect) {
        if (!errors.hasErrors()) try {
            tables.create(form); redirect.addFlashAttribute("successMessage", "Đã thêm bàn mới."); return "redirect:/tables";
        } catch (TableService.TableConflictException ex) { errors.rejectValue(ex.field(), "conflict", ex.getMessage()); }
          catch (DataIntegrityViolationException ex) { errors.rejectValue("tableNumber", "database", "Số bàn đã tồn tại hoặc dữ liệu không hợp lệ."); }
        model.addAttribute("title", "Thêm bàn mới"); return "tables/form";
    }
    @PostMapping("/tables/{id}")
    public String update(@PathVariable long id, @Valid @ModelAttribute("form") TableForm form, BindingResult errors,
                         Model model, RedirectAttributes redirect) {
        if (!errors.hasErrors()) try {
            tables.update(id, form); redirect.addFlashAttribute("successMessage", "Đã cập nhật bàn."); return "redirect:/tables";
        } catch (TableService.TableConflictException ex) { errors.rejectValue(ex.field(), "conflict", ex.getMessage()); }
          catch (DataIntegrityViolationException ex) { errors.rejectValue("tableNumber", "database", "Số bàn đã tồn tại hoặc dữ liệu không hợp lệ."); }
        model.addAttribute("title", "Sửa bàn"); model.addAttribute("tableId", id); return "tables/form";
    }
    @PostMapping("/tables/{id}/deactivate")
    public String deactivate(@PathVariable long id, RedirectAttributes redirect) {
        try { tables.setStatus(id, "DISABLED"); redirect.addFlashAttribute("successMessage", "Đã ngừng sử dụng bàn."); }
        catch (TableService.TableConflictException ex) { redirect.addFlashAttribute("errorMessage", ex.getMessage()); }
        return "redirect:/tables";
    }
    @PostMapping("/tables/{id}/activate")
    public String activate(@PathVariable long id, RedirectAttributes redirect) {
        tables.setStatus(id, "ACTIVE"); redirect.addFlashAttribute("successMessage", "Đã kích hoạt bàn."); return "redirect:/tables";
    }

    @PostMapping("/tables/{id}/ready")
    public String ready(@PathVariable long id, RedirectAttributes redirect) {
        try {
            tables.markReady(id);
            redirect.addFlashAttribute("successMessage", "Bàn đã được dọn và sẵn sàng đón khách.");
        } catch (TableService.TableConflictException ex) {
            redirect.addFlashAttribute("errorMessage", ex.getMessage());
        }
        return "redirect:/tables";
    }
}
