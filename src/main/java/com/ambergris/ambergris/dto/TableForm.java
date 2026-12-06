package com.ambergris.ambergris.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public class TableForm {
    @NotNull(message = "Vui lòng nhập số bàn.") @Min(value = 1, message = "Số bàn phải lớn hơn 0.")
    private Integer tableNumber;
    @NotNull(message = "Vui lòng nhập sức chứa.") @Min(value = 1, message = "Sức chứa phải lớn hơn 0.")
    private Integer capacity;
    @NotBlank(message = "Vui lòng nhập khu vực.") @Size(max = 50, message = "Khu vực tối đa 50 ký tự.")
    private String area;
    @NotBlank(message = "Vui lòng chọn kiểu bàn.")
    @Pattern(regexp = "ROUND|RECTANGULAR", message = "Kiểu bàn không hợp lệ.")
    private String tableShape = "ROUND";
    public Integer getTableNumber() { return tableNumber; }
    public void setTableNumber(Integer value) { tableNumber = value; }
    public Integer getCapacity() { return capacity; }
    public void setCapacity(Integer value) { capacity = value; }
    public String getArea() { return area; }
    public void setArea(String value) { area = value; }
    public String getTableShape() { return tableShape; }
    public void setTableShape(String value) { tableShape = value; }
}
