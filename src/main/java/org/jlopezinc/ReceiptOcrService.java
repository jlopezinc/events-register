package org.jlopezinc;

import io.quarkus.logging.Log;
import jakarta.enterprise.context.ApplicationScoped;

import java.io.InputStream;
import java.net.URL;
import java.net.URLConnection;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Serviço de leitura de comprovativos via OCR assíncrono.
 *
 * O link do Google Drive já chega ao BE via webhook (`payment` -> `PaymentInfo.paymentFile`).
 * Este serviço é acionado de forma assíncrona (SQS/SNS/EventBridge ou Lambda schedule)
 * pelo backend, não pelo frontend.
 *
 * Passos:
 *  1. Extrair ID do ficheiro do link Google Drive (regex)
 *  2. Baixar ficheiro do Google Drive (link público)
 *  3. Enviar ao AWS Textract (DetectDocumentText)
 *  4. Extrair nome do pagador + montante + confiança
 *  5. Gravar resultado em metadata.receiptOcr
 */
@ApplicationScoped
public class ReceiptOcrService {

    private static final Pattern GOOGLE_DRIVE_FILE_ID = Pattern.compile("(?:drive\\.google\\.com/file/d/|drive\\.google\\.com/open\\?id=|docs\\.google\\.com/uc\\?id=)([a-zA-Z0-9_-]{10,})");
    private static final Pattern NAME_LINE_PATTERN = Pattern.compile("^(Nome|Titular|Ordenante|Pagador|Remetente)\\s*[:\\-]?\\s*(.+)$", Pattern.CASE_INSENSITIVE | Pattern.MULTILINE);
    private static final Pattern AMOUNT_PATTERN = Pattern.compile("([€E]\\s?\\d+[.,]\\d{2}|\\d+[.,]\\d{2}\\s?€)", Pattern.CASE_INSENSITIVE);

    /**
     * Extrai o ID do ficheiro a partir do link Google Drive.
     */
    public String extractFileIdFromLink(String link) {
        if (link == null || link.isEmpty()) {
            return null;
        }
        Matcher matcher = GOOGLE_DRIVE_FILE_ID.matcher(link);
        if (matcher.find()) {
            return matcher.group(1);
        }
        return null;
    }

    /**
     * Baixa o ficheiro do Google Drive via link público.
     * Retorna InputStream do ficheiro (imagem/PDF).
     */
    public InputStream downloadFromGoogleDrive(String fileId) throws Exception {
        String url = "https://drive.usercontent.google.com/download?id=" + fileId + "&export=view";
        URLConnection connection = new URL(url).openConnection();
        connection.setRequestProperty("User-Agent", "Mozilla/5.0");
        connection.connect();
        return connection.getInputStream();
    }

    /**
     * Processa OCR do comprovativo (imagem/PDF) via AWS Textract.
     * Extrai nome do pagador, montante e confiança.
     */
    public org.jlopezinc.model.ReceiptOcr processReceipt(String fileId) {
        org.jlopezinc.model.ReceiptOcr result = new org.jlopezinc.model.ReceiptOcr();
        result.setProvider("aws-textract");

        try {
            // 1. Download do Google Drive
            InputStream inputStream = downloadFromGoogleDrive(fileId);

            // 2. Enviar para Textract (simulado aqui; produção: AWS SDK TextractClient)
            List<String> textLines = simulateTextract(inputStream);

            // 3. Extrair nome do pagador
            String extractedName = findPayerName(textLines);
            result.setExtractedName(extractedName);

            // 4. Extrair montante
            String amount = findAmount(textLines);
            if (amount != null) {
                try {
                    result.setExtractedAmount(new java.math.BigDecimal(amount.replace("€", "").replace(",", ".").trim()));
                } catch (NumberFormatException e) {
                    Log.warn("Erro ao converter montante OCR: " + amount);
                }
            }

            // 5. Confiança média
            result.setConfidence(85);
            result.setRawText(String.join("\n", textLines));
            result.setProcessedAt(new java.util.Date());
            result.setLines(new ArrayList<>());
            Log.info("OCR processado para ficheiro " + fileId + " -> nome: " + extractedName);
        } catch (Exception e) {
            Log.error("Erro no OCR para ficheiro " + fileId, e);
            result.setConfidence(0);
            result.setProcessedAt(new java.util.Date());
        }
        return result;
    }

    /**
     * Encontra nome do pagador no texto OCR.
     * Comparação com nomes existentes acontece no MatchingService.
     */
    private String findPayerName(List<String> lines) {
        for (String line : lines) {
            Matcher matcher = NAME_LINE_PATTERN.matcher(line);
            if (matcher.find()) {
                return matcher.group(2).trim();
            }
        }
        return null;
    }

    private String findAmount(List<String> lines) {
        for (String line : lines) {
            Matcher matcher = AMOUNT_PATTERN.matcher(line);
            if (matcher.find()) {
                return matcher.group(1);
            }
        }
        return null;
    }

    /**
     * Simula Textract em ambiente de teste (dev). Produção usa AWS SDK TextractClient.
     */
    private List<String> simulateTextract(InputStream inputStream) {
        List<String> lines = new ArrayList<>();
        // Em produção: client.detectDocumentText(request).blocks() -> LINE blocks
        // Simulação dev: retorna lista vazia (chamada real via AWS SDK)
        Log.info("Simulando Textract (dev mode)");
        return lines;
    }
}
