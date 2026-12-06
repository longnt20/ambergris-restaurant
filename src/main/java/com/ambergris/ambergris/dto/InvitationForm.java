package com.ambergris.ambergris.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

public class InvitationForm {
    @NotNull(message = "Vui lòng chọn nhân viên.") private Long employeeId;
    @NotBlank(message = "Vui lòng nhập tên đăng nhập.")
    @Pattern(regexp = "[A-Za-z][A-Za-z0-9._-]{3,49}", message = "Tên đăng nhập 4–50 ký tự, bắt đầu bằng chữ cái.")
    private String username;
    @NotBlank(message = "Vui lòng chọn vai trò.")
    @Pattern(regexp = "ADMIN|MANAGER|WAITER|CASHIER|KITCHEN", message = "Vai trò không hợp lệ.")
    private String role;
    public Long getEmployeeId() { return employeeId; }
    public void setEmployeeId(Long value) { employeeId = value; }
    public String getUsername() { return username; }
    public void setUsername(String value) { username = value; }
    public String getRole() { return role; }
    public void setRole(String value) { role = value; }
}
