package com.ambergris.ambergris.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.util.UUID;

public class PaymentForm {
    @NotNull @DecimalMin(value = "0.01") @Digits(integer = 12, fraction = 2)
    private BigDecimal amount;
    @NotBlank @Pattern(regexp = "CASH|BANK_TRANSFER")
    private String paymentMethod = "BANK_TRANSFER";
    @Size(max = 100)
    private String transactionReference;
    @NotBlank
    private String requestKey = UUID.randomUUID().toString();

    public BigDecimal getAmount() { return amount; }
    public void setAmount(BigDecimal value) { amount = value; }
    public String getPaymentMethod() { return paymentMethod; }
    public void setPaymentMethod(String value) { paymentMethod = value; }
    public String getTransactionReference() { return transactionReference; }
    public void setTransactionReference(String value) { transactionReference = value; }
    public String getRequestKey() { return requestKey; }
    public void setRequestKey(String value) { requestKey = value; }
}
