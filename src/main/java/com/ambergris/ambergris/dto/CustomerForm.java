package com.ambergris.ambergris.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public class CustomerForm {
    @NotBlank(message = "Vui lòng nhập họ tên khách hàng.")
    @Size(max = 100, message = "Họ tên tối đa 100 ký tự.")
    private String fullName;
    @Size(max = 20, message = "Số điện thoại tối đa 20 ký tự.")
    private String phone;
    @Email(message = "Email không hợp lệ.")
    @Size(max = 100, message = "Email tối đa 100 ký tự.")
    private String email;

    public String getFullName() { return fullName; }
    public void setFullName(String fullName) { this.fullName = fullName; }
    public String getPhone() { return phone; }
    public void setPhone(String phone) { this.phone = phone; }
    public String getEmail() { return email; }
    public void setEmail(String email) { this.email = email; }
}
