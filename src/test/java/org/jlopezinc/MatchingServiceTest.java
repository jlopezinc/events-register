package org.jlopezinc;

import org.jlopezinc.model.BankTransferBlock;
import org.jlopezinc.model.MatchingCandidate;
import org.jlopezinc.model.UserMetadataModel;
import org.jlopezinc.model.UserModel;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class MatchingServiceTest {

    private final MatchingService matchingService = new MatchingService();

    private UserModel user(String email, String driverName, int guests, boolean paid) {
        UserModel u = new UserModel();
        u.setEventName("evt");
        u.setUserEmail(email);
        u.setPaid(paid);
        UserMetadataModel m = new UserMetadataModel();
        List<UserMetadataModel.People> people = new ArrayList<>();
        UserMetadataModel.People d = new UserMetadataModel.People();
        d.setType("driver");
        d.setName(driverName);
        people.add(d);
        for (int i = 0; i < guests; i++) {
            UserMetadataModel.People g = new UserMetadataModel.People();
            g.setType("guest");
            g.setName("Guest " + i);
            people.add(g);
        }
        m.setPeople(people);
        u.setMetadata(m);
        return u;
    }

    private BankTransferBlock block(String ordenante, String amount) {
        BankTransferBlock b = new BankTransferBlock();
        b.setNomeOrdenante(ordenante);
        b.setMontante(new BigDecimal(amount));
        b.setDescricao("TRANSFER");
        return b;
    }

    @Test
    void driverExactNameMatchGetsScore100() {
        UserModel u = user("a@b.com", "João Silva", 0, false);
        List<MatchingCandidate> candidates = matchingService.findCandidates(block("JOAO SILVA", "35.00"), List.of(u));
        assertEquals(1, candidates.size());
        assertEquals(100, candidates.get(0).getScore());
        assertEquals(MatchingCandidate.MatchFactor.DRIVER, candidates.get(0).getMatchFactor());
        assertEquals("ALTA", candidates.get(0).getConfidenceLevel());
        assertTrue(candidates.get(0).isAutoConfirmable());
    }

    @Test
    void accentAndCaseNormalizationWorks() {
        UserModel u = user("a@b.com", "Álvaro Ação", 0, false);
        List<MatchingCandidate> candidates = matchingService.findCandidates(block("alvaro acao", "35.00"), List.of(u));
        assertEquals(1, candidates.size(), "accent/case normalisation should match");
    }

    @Test
    void passengerMatchGetsScore60() {
        UserModel u = user("a@b.com", "João Silva", 1, false);
        u.getMetadata().getPeople().get(1).setName("Maria Costa");
        List<MatchingCandidate> candidates = matchingService.findCandidates(block("MARIA COSTA", "70.00"), List.of(u));
        assertEquals(1, candidates.size());
        assertEquals(60, candidates.get(0).getScore());
        assertEquals(MatchingCandidate.MatchFactor.PASSENGER, candidates.get(0).getMatchFactor());
    }

    @Test
    void paidUserIsSkipped() {
        UserModel u = user("a@b.com", "João Silva", 0, true);
        assertTrue(matchingService.findCandidates(block("JOÃO SILVA", "35.00"), List.of(u)).isEmpty());
    }

    @Test
    void valueMismatchIsValorDiferente() {
        UserModel u = user("a@b.com", "João Silva", 0, false);
        // expected 35, transfer 50
        List<MatchingCandidate> candidates = matchingService.findCandidates(block("JOÃO SILVA", "50.00"), List.of(u));
        assertEquals(1, candidates.size());
        assertEquals("VALOR_DIFERENTE", candidates.get(0).getConfidenceLevel());
        assertFalse(candidates.get(0).isAutoConfirmable());
    }
}
