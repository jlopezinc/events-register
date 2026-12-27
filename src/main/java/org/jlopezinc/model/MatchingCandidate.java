package org.jlopezinc.model;

import io.quarkus.runtime.annotations.RegisterForReflection;
import lombok.Data;

import java.math.BigDecimal;

/**
 * A candidate inscription matched to a bank transfer block, with score and confidence level.
 */
@Data
@RegisterForReflection
public class MatchingCandidate {
    private String email;              // email da inscrição candidata
    private String driverName;         // nome do condutor
    private BigDecimal expectedAmount; // valor esperado por pessoa
    private Integer score;             // 0-100
    private String confidenceLevel;    // ALTA | MEDIA_AUTO | MEDIA_REVISAO | AMBIGUO | VALOR_DIFERENTE | SEM_MATCH | JA_CONFIRMADO
    private boolean autoConfirmable;   // true se pode ser confirmado automaticamente
    private MatchFactor matchFactor;   // qual fator deu o melhor match

    public enum MatchFactor {
        DRIVER,           // condutor - peso 1.0
        ALTERNATIVE_HOLDER, // titular alternativo - peso 0.9
        PASSENGER,        // passageiros - peso 0.6
        RECEIPT_OCR       // comprovativo - peso 0.85
    }
}
