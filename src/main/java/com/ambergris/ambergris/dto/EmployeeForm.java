package com.ambergris.ambergris.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PastOrPresent;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import org.springframework.format.annotation.DateTimeFormat;

public class EmployeeForm {
    @NotBlank(message = "Vui lòng nhập họ tên.") @Size(max = 100, message = "Họ tên tối đa 100 ký tự.")
    private String fullName;
    @Size(max = 20, message = "Số điện thoại tối đa 20 ký tự.")
    private String phone;
    @Email(message = "Email không hợp lệ.") @Size(max = 100, message = "Email tối đa 100 ký tự.")
    private String email;
    @NotNull(message = "Vui lòng chọn ngày vào làm.") @PastOrPresent(message = "Ngày vào làm không được ở tương lai.")
    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
    private LocalDate hireDate;
    @NotNull(message = "Vui lòng nhập mức lương.") @DecimalMin(value = "0", message = "Mức lương không được âm.")
    @Digits(integer = 12, fraction = 2, message = "Mức lương tối đa 12 chữ số và 2 số lẻ.")
    private BigDecimal salary;
    @NotBlank(message = "Vui lòng chọn chức vụ.")
    @Pattern(regexp = "WAITER|CASHIER|MANAGER|ADMIN|KITCHEN", message = "Chức vụ không hợp lệ.")
    private String position;
    public String getFullName() { return fullName; }
    public void setFullName(String value) { fullName = value; }
    public String getPhone() { return phone; }
    public void setPhone(String value) { phone = value; }
    public String getEmail() { return email; }
    public void setEmail(String value) { email = value; }
    public LocalDate getHireDate() { return hireDate; }
    public void setHireDate(LocalDate value) { hireDate = value; }
    public BigDecimal getSalary() { return salary; }
    public void setSalary(BigDecimal value) { salary = value; }
    public String getPosition() { return position; }
    public void setPosition(String value) { position = value; }
}
