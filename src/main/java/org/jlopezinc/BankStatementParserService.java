package org.jlopezinc;

import io.quarkus.logging.Log;
import jakarta.enterprise.context.ApplicationScoped;
import org.jlopezinc.model.BankTransferBlock;

import java.math.BigDecimal;
import java.text.ParseException;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Parser de extrato bancário.
 *
 * Cada transferência no extrato é um "bloco" com:
 *  - uma linha de dados (data, descrição, montante, D/C)
 *  - seguida de linhas auxiliares: 'Nome Ordenante', 'NIB/IBAN/Conta Ordenante',
 *    'Nome do Beneficiário', 'Referência'
 *
 * Regras:
 *  - Identificar blocos pela linha de dados ser numérica na coluna Data
 *  - Ignorar linhas de fração (ex.: 0,70 € da mesma pessoa) - não contar como bloco separado
 *  - Detetar duplicados exatos (mesma data + valor + descrição)
 */
@ApplicationScoped
public class BankStatementParserService {

    private static final String[] DATE_PATTERNS = {
            "dd/MM/yyyy", "d/M/yyyy", "dd-MM-yyyy", "yyyy-MM-dd", "dd/MM/yy"
    };

    /**
     * Faz parse do conteúdo CSV do extrato e devolve a lista de blocos de transferência.
     */
    public List<BankTransferBlock> parseCsv(String content) {
        List<BankTransferBlock> blocks = new ArrayList<>();
        if (content == null || content.isBlank()) {
            return blocks;
        }

        String[] lines = content.split("\\r?\\n");
        BankTransferBlock current = null;

        for (String rawLine : lines) {
            if (rawLine == null || rawLine.isBlank()) {
                continue;
            }
            String line = rawLine.trim();

            // Linha auxiliar?
            String lower = line.toLowerCase(Locale.ROOT);
            if (lower.startsWith("nome ordenante") || lower.startsWith("nib") || lower.startsWith("iban")
                    || lower.startsWith("conta ordenante") || lower.startsWith("nome do benefici")
                    || lower.startsWith("nome benefici") || lower.startsWith("refer")) {
                if (current != null) {
                    applyAuxiliaryLine(current, line);
                }
                continue;
            }

            // Linha de dados: verificar se tem uma data na primeira coluna
            String[] cols = line.split("[;\\t]");
            if (cols.length < 2) {
                cols = line.split(",");
            }
            if (cols.length >= 2 && parseDate(cols[0].trim()) != null) {
                // nova linha de dados -> novo bloco
                current = new BankTransferBlock();
                current.setData(parseDate(cols[0].trim()));
                current.setDescricao(cols.length > 1 ? cols[1].trim() : "");
                current.setMontante(extractAmount(cols));
                current.setDc(extractDc(cols));
                blocks.add(current);
            } else {
                Log.debug("Linha ignorada no extrato: " + line);
            }
        }

        markDuplicates(blocks);
        groupFractionLines(blocks);
        return blocks;
    }

    private void applyAuxiliaryLine(BankTransferBlock block, String line) {
        String[] parts = line.split("[:;\\t]", 2);
        String label = parts[0].trim().toLowerCase(Locale.ROOT);
        String value = parts.length > 1 ? parts[1].trim() : "";

        if (label.startsWith("nome ordenante")) {
            block.setNomeOrdenante(value);
        } else if (label.startsWith("nib") || label.startsWith("iban")) {
            block.setNibIbanContaOrdenante(value);
        } else if (label.startsWith("nome do benefici") || label.startsWith("nome benefici")) {
            block.setNomeBeneficiario(value);
        } else if (label.startsWith("refer")) {
            block.setReferencia(value);
        }
    }

    private Date parseDate(String s) {
        if (s == null) return null;
        String v = s.replace("\"", "").trim();
        // apenas aceitar se parecer uma data
        if (!v.matches("\\d{1,4}[/\\-]\\d{1,2}[/\\-]\\d{1,4}")) {
            return null;
        }
        for (String pattern : DATE_PATTERNS) {
            try {
                SimpleDateFormat sdf = new SimpleDateFormat(pattern, Locale.ROOT);
                sdf.setLenient(false);
                return sdf.parse(v);
            } catch (ParseException ignored) {
            }
        }
        return null;
    }

    private BigDecimal extractAmount(String[] cols) {
        for (int i = cols.length - 1; i >= 0; i--) {
            String c = cols[i].trim().replace("\"", "").replace("€", "").replace(" ", "");
            if (c.isEmpty()) continue;
            // formato português (1.234,56) ou internacional (1234.56)
            String normalized = c;
            if (c.contains(",") && c.contains(".")) {
                normalized = c.replace(".", "").replace(",", ".");
            } else if (c.contains(",")) {
                normalized = c.replace(",", ".");
            }
            try {
                return new BigDecimal(normalized);
            } catch (NumberFormatException ignored) {
            }
        }
        return null;
    }

    private String extractDc(String[] cols) {
        for (String c : cols) {
            String v = c.trim().replace("\"", "").toUpperCase(Locale.ROOT);
            if ("D".equals(v) || "C".equals(v)) {
                return v;
            }
        }
        return null;
    }

    /**
     * Marca duplicados exatos: mesma data + valor + descrição.
     */
    public void markDuplicates(List<BankTransferBlock> blocks) {
        Set<String> seen = new HashSet<>();
        for (BankTransferBlock b : blocks) {
            String key = b.getData() + "|" + b.getMontante() + "|" + b.getDescricao();
            if (seen.contains(key)) {
                b.setIsDuplicate(true);
            } else {
                seen.add(key);
            }
        }
    }

    /**
     * Deteta linhas de fração (ex.: 0,70 € da mesma pessoa) e agrupa-as ao bloco principal.
     * Linhas de fração são montantes muito pequenos (< 5 €) que não constituem um pagamento
     * autónomo e partilham o mesmo nome ordenante de outro bloco.
     */
    public void groupFractionLines(List<BankTransferBlock> blocks) {
        if (blocks == null || blocks.isEmpty()) return;
        BigDecimal threshold = new BigDecimal("5.00");
        for (BankTransferBlock b : blocks) {
            if (b.getMontante() == null) continue;
            if (b.getMontante().abs().compareTo(threshold) >= 0) continue;
            // procurar um bloco "principal" com o mesmo nome ordenante e montante maior
            for (BankTransferBlock main : blocks) {
                if (main == b || main.getMontante() == null) continue;
                if (main.getMontante().abs().compareTo(threshold) < 0) continue;
                boolean samePerson = b.getNomeOrdenante() != null && main.getNomeOrdenante() != null
                        && b.getNomeOrdenante().equalsIgnoreCase(main.getNomeOrdenante());
                if (samePerson) {
                    b.setIsFractionLine(true);
                    if (main.getFractionLines() == null) {
                        main.setFractionLines(new ArrayList<>());
                    }
                    main.getFractionLines().add(b);
                    break;
                }
            }
        }
    }
}
