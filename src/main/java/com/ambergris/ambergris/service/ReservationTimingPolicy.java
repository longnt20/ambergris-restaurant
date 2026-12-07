package com.ambergris.ambergris.service;

import java.time.LocalDateTime;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
public class ReservationTimingPolicy {
    private final int turnoverMinutes;

    public ReservationTimingPolicy(@Value("${ambergris.reservation.turnover-minutes:20}") int turnoverMinutes) {
        if (turnoverMinutes < 0 || turnoverMinutes > 120)
            throw new IllegalArgumentException("Reservation turnover must be between 0 and 120 minutes");
        this.turnoverMinutes = turnoverMinutes;
    }

    public int turnoverMinutes() { return turnoverMinutes; }
    public LocalDateTime protectedStart(LocalDateTime arrival) { return arrival.minusMinutes(turnoverMinutes); }
    public LocalDateTime protectedEnd(LocalDateTime end) { return end.plusMinutes(turnoverMinutes); }
}
