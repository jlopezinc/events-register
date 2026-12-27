package org.jlopezinc.model;

import io.quarkus.runtime.annotations.RegisterForReflection;
import lombok.Data;

import java.math.BigDecimal;

/**
 * Request body for confirming a payment.
 */
@Data
@RegisterForReflection
public class ConfirmPaymentRequest {
    private String payment;            // link do comprovativo / id da transferência
    private BigDecimal amount;         // valor total pago
    private String transferId;         // id do bloco de transferência no extrato
    private String confidence;         // ALTA | MEDIA | BAIXA
    private String byWho;              // quem está a confirmar (admin email)
}
