package com.ambergris.ambergris.controller;

import com.ambergris.ambergris.dto.EmployeeForm;
import com.ambergris.ambergris.service.EmployeeService;
import jakarta.validation.Valid;
import java.time.LocalDate;
import java.util.Locale;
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
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

@Controller
public class EmployeeController {
    private final EmployeeService employees;
    public EmployeeController(EmployeeService employees) { this.employees = employees; }

    @GetMapping("/employees")
    public String index(@RequestParam(defaultValue = "") String q, @RequestParam(defaultValue = "") String position,
                        @RequestParam(defaultValue = "") String status, @RequestParam(defaultValue = "1") int page, Model model) {
        model.addAttribute("title", "Quản lý nhân viên"); model.addAttribute("query", q);
        model.addAttribute("position", position); model.addAttribute("status", status);
        model.addAttribute("employees", employees.list(q, position, status, page));
        return "employees/index";
    }

    @GetMapping("/employees/new")
    public String newForm(Model model) {
        EmployeeForm form = new EmployeeForm();
        form.setHireDate(LocalDate.now()); form.setSalary(java.math.BigDecimal.ZERO);
        model.addAttribute("title", "Thêm nhân viên"); model.addAttribute("form", form);
        return "employees/form";
    }

    @GetMapping("/employees/{id}/edit")
    public String editForm(@PathVariable long id, Authentication auth, Model model) {
        guardAdminEmployee(id, auth);
        model.addAttribute("title", "Sửa nhân viên"); model.addAttribute("employeeId", id);
        model.addAttribute("form", employees.find(id)); return "employees/form";
    }

    @PostMapping("/employees")
    public String create(@Valid @ModelAttribute("form") EmployeeForm form, BindingResult errors,
                         Authentication auth, Model model, RedirectAttributes redirect) {
        restrictAdminPosition(form, errors, auth);
        if (!errors.hasErrors()) try {
            employees.create(form); redirect.addFlashAttribute("successMessage", "Đã thêm nhân viên."); return "redirect:/employees";
        } catch (EmployeeService.EmployeeConflictException ex) { errors.rejectValue(ex.field(), "duplicate", ex.getMessage()); }
          catch (DataIntegrityViolationException ex) { databaseError(errors, ex); }
        model.addAttribute("title", "Thêm nhân viên"); return "employees/form";
    }

    @PostMapping("/employees/{id}")
    public String update(@PathVariable long id, @Valid @ModelAttribute("form") EmployeeForm form, BindingResult errors,
                         Authentication auth, Model model, RedirectAttributes redirect) {
        guardAdminEmployee(id, auth);
        restrictAdminPosition(form, errors, auth);
        if (!errors.hasErrors()) try {
            employees.update(id, form); redirect.addFlashAttribute("successMessage", "Đã cập nhật nhân viên."); return "redirect:/employees";
        } catch (EmployeeService.EmployeeConflictException ex) { errors.rejectValue(ex.field(), "duplicate", ex.getMessage()); }
          catch (DataIntegrityViolationException ex) { databaseError(errors, ex); }
        model.addAttribute("title", "Sửa nhân viên"); model.addAttribute("employeeId", id); return "employees/form";
    }

    @PostMapping("/employees/{id}/deactivate")
    public String deactivate(@PathVariable long id, Authentication auth, RedirectAttributes redirect) {
        try { employees.setActive(id, false, auth.getName(), isAdmin(auth)); redirect.addFlashAttribute("successMessage", "Đã ngừng nhân viên và khóa tài khoản liên kết."); }
        catch (EmployeeService.EmployeeConflictException ex) { redirect.addFlashAttribute("errorMessage", ex.getMessage()); }
        return "redirect:/employees";
    }

    @PostMapping("/employees/{id}/activate")
    public String activate(@PathVariable long id, Authentication auth, RedirectAttributes redirect) {
        employees.setActive(id, true, auth.getName(), isAdmin(auth));
        redirect.addFlashAttribute("successMessage", "Đã kích hoạt nhân viên. Tài khoản cần được kích hoạt riêng.");
        return "redirect:/employees";
    }

    private static void restrictAdminPosition(EmployeeForm form, BindingResult errors, Authentication auth) {
        if (!isAdmin(auth) && "ADMIN".equals(form.getPosition())) errors.rejectValue("position", "forbidden", "Chỉ ADMIN được gán chức vụ quản trị.");
    }
    private void guardAdminEmployee(long id, Authentication auth) {
        if (!isAdmin(auth) && employees.isAdminAccount(id)) throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Chỉ ADMIN được thay đổi nhân viên quản trị.");
    }
    private static boolean isAdmin(Authentication auth) {
        return auth.getAuthorities().stream().anyMatch(role -> "ROLE_ADMIN".equals(role.getAuthority()));
    }
    private static void databaseError(BindingResult errors, DataIntegrityViolationException ex) {
        String cause = ex.getMostSpecificCause().getMessage().toUpperCase(Locale.ROOT);
        if (cause.contains("UQ_EMPLOYEES_PHONE")) errors.rejectValue("phone", "duplicate", "Số điện thoại đã được sử dụng.");
        else if (cause.contains("UQ_EMPLOYEES_EMAIL")) errors.rejectValue("email", "duplicate", "Email đã được sử dụng.");
        else errors.reject("database", "Không thể lưu nhân viên theo ràng buộc Oracle.");
    }
}
