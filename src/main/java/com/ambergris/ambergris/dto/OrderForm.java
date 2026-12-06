package com.ambergris.ambergris.dto;

import java.util.ArrayList;
import java.util.List;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Size;

public class OrderForm {
    @Size(max = 500, message = "Ghi chú đợt gọi món tối đa 500 ký tự.")
    private String note;
    @Valid
    private List<OrderLineForm> items = new ArrayList<>();

    public String getNote() { return note; }
    public void setNote(String note) { this.note = note; }
    public List<OrderLineForm> getItems() { return items; }
    public void setItems(List<OrderLineForm> items) { this.items = items == null ? new ArrayList<>() : items; }
}
