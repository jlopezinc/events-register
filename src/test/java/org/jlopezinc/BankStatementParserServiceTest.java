package org.jlopezinc;

import org.jlopezinc.model.BankTransferBlock;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class BankStatementParserServiceTest {

    private final BankStatementParserService parser = new BankStatementParserService();

    @Test
    void parsesBlocksWithAuxiliaryLines() {
        String csv = String.join("\n",
            "12/12/2025;TRANSFERENCIA RECEBIDA;35,00;D",
            "Nome Ordenante: JOAO SILVA",
            "NIB/IBAN/Conta Ordenante: PT50 0000 0000 0000 0000 0000 0",
            "Nome do Beneficiário: TT AMIGOS",
            "Referência: 123",
            "13/12/2025;TRANSFERENCIA RECEBIDA;70,00;D",
            "Nome Ordenante: MARIA COSTA",
            "Nome do Beneficiário: TT AMIGOS"
        );
        List<BankTransferBlock> blocks = parser.parseCsv(csv);
        assertEquals(2, blocks.size());
        assertEquals("JOAO SILVA", blocks.get(0).getNomeOrdenante());
        assertEquals(0, blocks.get(0).getMontante().compareTo(new java.math.BigDecimal("35.00")));
        assertEquals("D", blocks.get(0).getDc());
        assertEquals("MARIA COSTA", blocks.get(1).getNomeOrdenante());
        assertEquals(0, blocks.get(1).getMontante().compareTo(new java.math.BigDecimal("70.00")));
    }

    @Test
    void detectsExactDuplicates() {
        String csv = String.join("\n",
            "12/12/2025;TRANSFERENCIA;35,00;D",
            "Nome Ordenante: JOAO SILVA",
            "12/12/2025;TRANSFERENCIA;35,00;D",
            "Nome Ordenante: JOAO SILVA"
        );
        List<BankTransferBlock> blocks = parser.parseCsv(csv);
        assertEquals(2, blocks.size());
        assertFalse(Boolean.TRUE.equals(blocks.get(0).getIsDuplicate()));
        assertTrue(Boolean.TRUE.equals(blocks.get(1).getIsDuplicate()));
    }

    @Test
    void groupsFractionLines() {
        String csv = String.join("\n",
            "12/12/2025;TRANSFERENCIA;69,30;D",
            "Nome Ordenante: JOAO SILVA",
            "12/12/2025;TRANSFERENCIA;0,70;D",
            "Nome Ordenante: JOAO SILVA"
        );
        List<BankTransferBlock> blocks = parser.parseCsv(csv);
        assertEquals(2, blocks.size());
        assertTrue(Boolean.TRUE.equals(blocks.get(1).getIsFractionLine()), "0,70 should be flagged fraction");
        assertFalse(Boolean.TRUE.equals(blocks.get(0).getIsFractionLine()));
        assertEquals(1, blocks.get(0).getFractionLines().size());
    }
}
