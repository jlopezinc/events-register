package org.jlopezinc.model;

import io.quarkus.runtime.annotations.RegisterForReflection;
import lombok.Data;

import java.math.BigDecimal;

@Data
@RegisterForReflection
public class ConfirmPaymentResponse {
    private String status;             // CONFIRMED | FAILED | ALREADY_CONFIRMED | PENDING_REVIEW
    private String email;
    private String transferId;
    private BigDecimal amount;
    private String message;
}
