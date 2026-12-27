package org.jlopezinc.model;

import io.quarkus.runtime.annotations.RegisterForReflection;
import lombok.Data;

import java.math.BigDecimal;
import java.util.Date;
import java.util.List;

/**
 * A block in a bank statement import. A block starts with a data line (numeric date column)
 * followed by auxiliary lines: Nome Ordenante, NIB/IBAN/Conta Ordenante, Nome do Beneficiário, Referência.
 */
@Data
@RegisterForReflection
public class BankTransferBlock {
    private Date data;                 // data da transferência
    private String descricao;          // linha de dados
    private BigDecimal montante;       // montante
    private String dc;                 // "D" ou "C"
    private String nomeOrdenante;      // Nome Ordenante
    private String nibIbanContaOrdenante; // NIB/IBAN/Conta Ordenante
    private String nomeBeneficiario;   // Nome do Beneficiário
    private String referencia;         // Referência
    private Boolean isDuplicate;       // true se duplicado exato (mesma data + valor + descrição)
    private Boolean isFractionLine;    // true se linha de fração (ex.: 0,70 € da mesma pessoa)
    private List<BankTransferBlock> fractionLines; // linhas de fração associadas
    private String matchedEmail;       // email da inscrição matchada
    private String matchedTransferId;  // id da transferência já ligada
    private Boolean isUsed;            // true se já ligada a inscrição confirmada
    private Integer confidence;        // confiança do matching (0-100)
    private List<MatchingCandidate> candidates; // candidatos para este bloco
}
