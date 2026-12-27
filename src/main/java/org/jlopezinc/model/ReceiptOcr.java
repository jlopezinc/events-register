package org.jlopezinc.model;

import io.quarkus.runtime.annotations.RegisterForReflection;
import lombok.Data;

import java.math.BigDecimal;
import java.util.Date;
import java.util.List;

/**
 * Result of OCR processing on a payment receipt (image/PDF).
 * Populated asynchronously by a worker that reads the Google Drive link
 * stored in PaymentInfo.paymentFile.
 */
@Data
@RegisterForReflection
public class ReceiptOcr {
    private String provider;           // "aws-textract" | "tesseract" | "manual"
    private String extractedName;      // nome do titular/pagador extraído
    private BigDecimal extractedAmount; // montante extraído (validação opcional)
    private String rawText;            // texto bruto OCR
    private Integer confidence;        // confiança da extração (0-100)
    private Date processedAt;          // quando o OCR foi processado
    private List<LineBlock> lines;     // blocos de texto OCR para revisão manual

    @Data
    @RegisterForReflection
    public static class LineBlock {
        private String text;
        private Double confidence;
        private Integer top;           // posição vertical (para alinhamento visual)
        private Integer left;
    }
}
