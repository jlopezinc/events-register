package org.jlopezinc;

import jakarta.enterprise.context.ApplicationScoped;
import org.jlopezinc.model.BankTransferBlock;
import org.jlopezinc.model.MatchingCandidate;
import org.jlopezinc.model.UserModel;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/**
 * Motor de matching com pesos:
 *  - condutor: weight 1.0, score 100
 *  - titular alternativo: weight 0.9, score 80
 *  - passageiros: weight 0.6, score 60
 *  - comprovativo (OCR): weight 0.85, score 85
 *
 * Threshold: 60. Níveis de confiança:
 *  - ALTA (score>=90 + valor exato) -> auto-confirmar
 *  - MEDIA_AUTO (score 60-89, valor exato, único candidato por valor+nome) -> auto-confirmar
 *  - MEDIA_REVISAO / AMBIGUO / VALOR_DIFERENTE / SEM_MATCH -> revisão manual
 */
@ApplicationScoped
public class MatchingService {

    private static final int THRESHOLD = 60;
    private static final int SCORE_DRIVER_EXACT = 100;
    private static final int SCORE_DRIVER_APPROX = 80;
    private static final int SCORE_ALTERNATIVE_HOLDER = 80;
    private static final int SCORE_PASSENGER = 60;
    private static final int SCORE_RECEIPT_OCR = 85;

    /**
     * Calcula candidatos de matching para um bloco de transferência contra uma lista de inscrições.
     * Apenas considerar inscrições não confirmadas (paid=false).
     */
    public List<MatchingCandidate> findCandidates(BankTransferBlock block, List<UserModel> inscriptions) {
        List<MatchingCandidate> candidates = new ArrayList<>();

        for (UserModel inscription : inscriptions) {
            if (inscription == null || inscription.isPaid()) {
                continue; // já confirmado -> ignorar (JA_CONFIRMADO)
            }

            int score = 0;
            MatchingCandidate.MatchFactor bestFactor = null;

            // 1. Condutor (weight 1.0)
            String driverName = getDriverName(inscription);
            if (driverName != null && namesMatch(driverName, block.getNomeOrdenante())) {
                score = SCORE_DRIVER_EXACT;
                bestFactor = MatchingCandidate.MatchFactor.DRIVER;
            } else if (driverName != null && namesApproxMatch(driverName, block.getNomeOrdenante())) {
                score = SCORE_DRIVER_APPROX;
                if (bestFactor == null) bestFactor = MatchingCandidate.MatchFactor.DRIVER;
            }

            // 2. Titular alternativo (weight 0.9)
            if (inscription.getAlternativeHolder() != null
                    && "true".equalsIgnoreCase(inscription.getAlternativeHolder())) {
                String altEmail = inscription.getOriginalEmail();
                if (altEmail != null && namesMatch(altEmail, block.getNomeOrdenante())) {
                    if (SCORE_ALTERNATIVE_HOLDER > score) {
                        score = SCORE_ALTERNATIVE_HOLDER;
                        bestFactor = MatchingCandidate.MatchFactor.ALTERNATIVE_HOLDER;
                    }
                }
            }

            // 3. Passageiros (weight 0.6)
            int passengerScore = passengerMatchScore(inscription, block.getNomeOrdenante());
            if (passengerScore > score) {
                score = passengerScore;
                bestFactor = MatchingCandidate.MatchFactor.PASSENGER;
            }

            // 4. Comprovativo OCR (weight 0.85)
            if (inscription.getMetadata() != null && inscription.getMetadata().getReceiptOcr() != null) {
                String ocrName = inscription.getMetadata().getReceiptOcr().getExtractedName();
                if (ocrName != null && namesMatch(ocrName, block.getNomeOrdenante())) {
                    if (SCORE_RECEIPT_OCR > score) {
                        score = SCORE_RECEIPT_OCR;
                        bestFactor = MatchingCandidate.MatchFactor.RECEIPT_OCR;
                    }
                }
            }

            if (score >= THRESHOLD) {
                MatchingCandidate candidate = new MatchingCandidate();
                candidate.setEmail(inscription.getUserEmail());
                candidate.setDriverName(driverName);
                candidate.setExpectedAmount(calculateExpectedValue(inscription));
                candidate.setScore(score);
                candidate.setMatchFactor(bestFactor);
                candidate.setAutoConfirmable(isAutoConfirmable(score, block, inscription));
                candidate.setConfidenceLevel(classifyConfidence(score, block, inscription));
                candidates.add(candidate);
            }
        }

        // Ordenar por score desc
        candidates.sort(Comparator.comparingInt(MatchingCandidate::getScore).reversed());
        return candidates;
    }

    /**
     * Regra de negócio: data da transferência >= data da inscrição.
     */
    public boolean transferDateAfterRegistration(BankTransferBlock block, UserModel inscription) {
        if (block == null || block.getData() == null || inscription == null || inscription.getMetadata() == null
                || inscription.getMetadata().getRegisteredAt() == null) {
            return true; // sem data -> permitir
        }
        return !block.getData().before(inscription.getMetadata().getRegisteredAt());
    }

    private String getDriverName(UserModel inscription) {
        if (inscription.getMetadata() != null && inscription.getMetadata().getPeople() != null
                && !inscription.getMetadata().getPeople().isEmpty()) {
            return inscription.getMetadata().getPeople().get(0).getName();
        }
        return null;
    }

    private boolean namesMatch(String name1, String name2) {
        if (name1 == null || name2 == null) return false;
        String n1 = normalize(name1);
        String n2 = normalize(name2);
        return n1.equals(n2) || n1.contains(n2) || n2.contains(n1);
    }

    private boolean namesApproxMatch(String name1, String name2) {
        if (name1 == null || name2 == null) return false;
        String n1 = normalize(name1);
        String n2 = normalize(name2);
        if (n1.isEmpty() || n2.isEmpty()) return false;
        return n1.charAt(0) == n2.charAt(0)
                && Math.abs(n1.length() - n2.length()) <= 3;
    }

    private int passengerMatchScore(UserModel inscription, String ordenanteName) {
        if (ordenanteName == null || inscription.getMetadata() == null
                || inscription.getMetadata().getPeople() == null) {
            return 0;
        }
        int matches = 0;
        for (var person : inscription.getMetadata().getPeople()) {
            if ("guest".equalsIgnoreCase(person.getType()) && person.getName() != null) {
                if (namesMatch(person.getName(), ordenanteName)) {
                    matches++;
                }
            }
        }
        return matches > 0 ? SCORE_PASSENGER : 0;
    }

    private BigDecimal calculateExpectedValue(UserModel inscription) {
        // Base 35€ por pessoa; J corrigido: J=0 quando K vazio; J=len(passageiros) quando divergente
        int participantCount = 1;
        if (inscription.getMetadata() != null && inscription.getMetadata().getPeople() != null) {
            participantCount = inscription.getMetadata().getPeople().size();
        }
        if (participantCount <= 0) {
            participantCount = 1; // pelo menos o condutor
        }
        return new BigDecimal("35.00").multiply(new BigDecimal(participantCount));
    }

    private boolean isAutoConfirmable(int score, BankTransferBlock block, UserModel inscription) {
        BigDecimal expected = calculateExpectedValue(inscription);
        boolean valorExato = block.getMontante() != null && block.getMontante().compareTo(expected) == 0;
        return score >= 90 && valorExato; // ALTA -> auto-confirmar
    }

    private String classifyConfidence(int score, BankTransferBlock block, UserModel inscription) {
        if (inscription.isPaid()) {
            return "JA_CONFIRMADO";
        }
        boolean valorExato = block.getMontante() != null
                && block.getMontante().compareTo(calculateExpectedValue(inscription)) == 0;
        if (score >= 90 && valorExato) {
            return "ALTA";
        }
        if (score >= 60 && score <= 89 && valorExato) {
            return "MEDIA_AUTO";
        }
        if (score >= 60 && !valorExato) {
            return "VALOR_DIFERENTE";
        }
        if (score >= 60) {
            return "MEDIA_REVISAO";
        }
        return "SEM_MATCH";
    }

    private String normalize(String s) {
        if (s == null) return "";
        String n = s.toLowerCase(Locale.ROOT)
                .replace("á", "a").replace("à", "a").replace("â", "a").replace("ã", "a")
                .replace("é", "e").replace("ê", "e")
                .replace("í", "i")
                .replace("ó", "o").replace("ô", "o").replace("õ", "o")
                .replace("ú", "u")
                .replace("ç", "c");
        n = n.replaceAll("[^a-z0-9 ]", "");
        return n.trim();
    }
}
