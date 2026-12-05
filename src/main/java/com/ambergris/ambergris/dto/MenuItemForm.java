package com.ambergris.ambergris.dto;

import java.math.BigDecimal;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public class MenuItemForm {
    @NotNull(message = "Vui lòng chọn danh mục.")
    private Long categoryId;
    @NotBlank(message = "Vui lòng nhập tên món.")
    @Size(max = 150, message = "Tên món tối đa 150 ký tự.")
    private String itemName;
    @Size(max = 1000, message = "Mô tả tối đa 1.000 ký tự.")
    private String description;
    @NotNull(message = "Vui lòng nhập giá bán.")
    @DecimalMin(value = "0.00", message = "Giá bán không được âm.")
    @Digits(integer = 12, fraction = 2, message = "Giá bán tối đa 12 chữ số và 2 số lẻ.")
    private BigDecimal currentPrice;
    @NotBlank(message = "Vui lòng chọn đơn vị bán.")
    @Pattern(regexp = "KG|PORTION|PIECE|PLATE|BOTTLE|CAN", message = "Đơn vị bán không hợp lệ.")
    private String sellingUnit;
    private boolean available = true;

    public Long getCategoryId() { return categoryId; }
    public void setCategoryId(Long categoryId) { this.categoryId = categoryId; }
    public String getItemName() { return itemName; }
    public void setItemName(String itemName) { this.itemName = itemName; }
    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }
    public BigDecimal getCurrentPrice() { return currentPrice; }
    public void setCurrentPrice(BigDecimal currentPrice) { this.currentPrice = currentPrice; }
    public String getSellingUnit() { return sellingUnit; }
    public void setSellingUnit(String sellingUnit) { this.sellingUnit = sellingUnit; }
    public boolean isAvailable() { return available; }
    public void setAvailable(boolean available) { this.available = available; }
}
