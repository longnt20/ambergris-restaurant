package com.ambergris.ambergris.dto;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.springframework.format.annotation.DateTimeFormat;

public class ReservationForm {
    private Long customerId;
    private String customerMode = "EXISTING";
    private String newCustomerName;
    private String newCustomerPhone;
    private String newCustomerEmail;
    @NotNull(message = "Vui lòng chọn giờ đến.")
    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME)
    private LocalDateTime arrivalTime;
    @NotNull(message = "Vui lòng chọn giờ kết thúc dự kiến.")
    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME)
    private LocalDateTime expectedEndTime;
    @Min(value = 1, message = "Số khách phải lớn hơn 0.")
    private int numberOfPeople = 2;
    private List<Long> tableIds = new ArrayList<>();
    @Size(max = 500, message = "Ghi chú tối đa 500 ký tự.")
    private String note;

    public Long getCustomerId() { return customerId; }
    public void setCustomerId(Long customerId) { this.customerId = customerId; }
    public String getCustomerMode() { return customerMode; }
    public void setCustomerMode(String customerMode) { this.customerMode = customerMode; }
    public String getNewCustomerName() { return newCustomerName; }
    public void setNewCustomerName(String newCustomerName) { this.newCustomerName = newCustomerName; }
    public String getNewCustomerPhone() { return newCustomerPhone; }
    public void setNewCustomerPhone(String newCustomerPhone) { this.newCustomerPhone = newCustomerPhone; }
    public String getNewCustomerEmail() { return newCustomerEmail; }
    public void setNewCustomerEmail(String newCustomerEmail) { this.newCustomerEmail = newCustomerEmail; }
    public LocalDateTime getArrivalTime() { return arrivalTime; }
    public void setArrivalTime(LocalDateTime arrivalTime) { this.arrivalTime = arrivalTime; }
    public LocalDateTime getExpectedEndTime() { return expectedEndTime; }
    public void setExpectedEndTime(LocalDateTime expectedEndTime) { this.expectedEndTime = expectedEndTime; }
    public int getNumberOfPeople() { return numberOfPeople; }
    public void setNumberOfPeople(int numberOfPeople) { this.numberOfPeople = numberOfPeople; }
    public List<Long> getTableIds() { return tableIds; }
    public void setTableIds(List<Long> tableIds) { this.tableIds = tableIds == null ? new ArrayList<>() : tableIds; }
    public String getNote() { return note; }
    public void setNote(String note) { this.note = note; }
}
