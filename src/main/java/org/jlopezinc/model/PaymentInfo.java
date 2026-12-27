package org.jlopezinc.model;

import io.quarkus.runtime.annotations.RegisterForReflection;
import lombok.Data;

import java.math.BigDecimal;
import java.util.Date;

@Data
@RegisterForReflection
public class PaymentInfo {
    BigDecimal amount;
    String byWho;
    Date confirmedAt;
    String paymentFile;
    ReceiptOcr receiptOcr;
    String transferId;
    String alternativeHolder;     // "true" | "false" - donativo feito de conta que não tem o seu nome
    String originalEmail;         // email do titular alternativo quando diferente
    String confirmationConfidence; // ALTA | MEDIA | BAIXA
    Boolean idempotencyProcessed;  // true se (email|transferId) já foi processado
}
