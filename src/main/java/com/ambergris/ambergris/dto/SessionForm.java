package com.ambergris.ambergris.dto;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import org.springframework.format.annotation.DateTimeFormat;

public class SessionForm {
    private Long reservationId;
    @NotNull(message = "Vui lòng chọn nhân viên phụ trách.")
    private Long employeeId;
    @Min(value = 1, message = "Số khách phải lớn hơn 0.")
    private int numberOfPeople = 2;
    @NotNull(message = "Vui lòng nhập giờ kết thúc dự kiến.")
    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME)
    private LocalDateTime expectedEndTime;
    private List<Long> tableIds = new ArrayList<>();

    public Long getReservationId() { return reservationId; }
    public void setReservationId(Long reservationId) { this.reservationId = reservationId; }
    public Long getEmployeeId() { return employeeId; }
    public void setEmployeeId(Long employeeId) { this.employeeId = employeeId; }
    public int getNumberOfPeople() { return numberOfPeople; }
    public void setNumberOfPeople(int numberOfPeople) { this.numberOfPeople = numberOfPeople; }
    public LocalDateTime getExpectedEndTime() { return expectedEndTime; }
    public void setExpectedEndTime(LocalDateTime expectedEndTime) { this.expectedEndTime = expectedEndTime; }
    public List<Long> getTableIds() { return tableIds; }
    public void setTableIds(List<Long> tableIds) { this.tableIds = tableIds == null ? new ArrayList<>() : tableIds; }
}
