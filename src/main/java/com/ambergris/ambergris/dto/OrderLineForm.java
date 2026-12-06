package com.ambergris.ambergris.dto;

import java.math.BigDecimal;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public class OrderLineForm {
    @NotNull(message = "Vui lòng chọn món.")
    private Long itemId;
    @NotNull(message = "Vui lòng nhập số lượng.")
    @DecimalMin(value = "0.001", message = "Số lượng phải lớn hơn 0.")
    @Digits(integer = 7, fraction = 3, message = "Số lượng vượt giới hạn cho phép.")
    private BigDecimal quantity;
    @Size(max = 500, message = "Ghi chú món tối đa 500 ký tự.")
    private String note;

    public Long getItemId() { return itemId; }
    public void setItemId(Long itemId) { this.itemId = itemId; }
    public BigDecimal getQuantity() { return quantity; }
    public void setQuantity(BigDecimal quantity) { this.quantity = quantity; }
    public String getNote() { return note; }
    public void setNote(String note) { this.note = note; }
}
