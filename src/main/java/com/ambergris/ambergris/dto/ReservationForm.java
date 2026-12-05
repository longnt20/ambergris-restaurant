package com.ambergris.ambergris.dto;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.springframework.format.annotation.DateTimeFormat;

public class ReservationForm {
    @NotNull(message = "Vui lòng chọn khách hàng.")
    private Long customerId;
    @NotNull(message = "Vui lòng chọn giờ đến.")
    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME)
    private LocalDateTime arrivalTime;
    @NotNull(message = "Vui lòng chọn giờ kết thúc dự kiến.")
    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME)
    private LocalDateTime expectedEndTime;
    @Min(value = 1, message = "Số khách phải lớn hơn 0.")
    private int numberOfPeople = 2;
    private List<Long> tableIds = new ArrayList<>();
    @Size(max = 1000, message = "Ghi chú tối đa 1000 ký tự.")
    private String note;

    public Long getCustomerId() { return customerId; }
    public void setCustomerId(Long customerId) { this.customerId = customerId; }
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
