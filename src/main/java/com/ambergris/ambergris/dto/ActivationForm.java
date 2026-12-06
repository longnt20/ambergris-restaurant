package com.ambergris.ambergris.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public class ActivationForm {
    @NotBlank private String invite;
    @NotBlank(message = "Vui lòng nhập mật khẩu.")
    @Size(min = 12, max = 128, message = "Mật khẩu phải dài từ 12 đến 128 ký tự.")
    private String password;
    @NotBlank(message = "Vui lòng xác nhận mật khẩu.") private String confirmPassword;
    public String getInvite() { return invite; }
    public void setInvite(String value) { invite = value; }
    public String getPassword() { return password; }
    public void setPassword(String value) { password = value; }
    public String getConfirmPassword() { return confirmPassword; }
    public void setConfirmPassword(String value) { confirmPassword = value; }
}
