package com.ambergris.ambergris.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;

public class BillForm {
    @NotNull @DecimalMin("0") @Digits(integer = 12, fraction = 2)
    private BigDecimal discountAmount = BigDecimal.ZERO;
    @NotNull @DecimalMin("0") @Digits(integer = 12, fraction = 2)
    private BigDecimal taxAmount = BigDecimal.ZERO;
    @NotNull @DecimalMin("0") @Digits(integer = 12, fraction = 2)
    private BigDecimal serviceChargeAmount = BigDecimal.ZERO;

    public BigDecimal getDiscountAmount() { return discountAmount; }
    public void setDiscountAmount(BigDecimal value) { discountAmount = value; }
    public BigDecimal getTaxAmount() { return taxAmount; }
    public void setTaxAmount(BigDecimal value) { taxAmount = value; }
    public BigDecimal getServiceChargeAmount() { return serviceChargeAmount; }
    public void setServiceChargeAmount(BigDecimal value) { serviceChargeAmount = value; }
}
