package org.jlopezinc;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.quarkus.logging.Log;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import org.eclipse.microprofile.config.inject.ConfigProperty;
import software.amazon.awssdk.services.sqs.SqsClient;
import software.amazon.awssdk.services.sqs.model.DeleteMessageRequest;
import software.amazon.awssdk.services.sqs.model.Message;
import software.amazon.awssdk.services.sqs.model.ReceiveMessageRequest;
import software.amazon.awssdk.services.sqs.model.SendMessageRequest;

import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Fila SQS para processamento assíncrono do OCR de comprovativos.
 * Mensagem: {"event":"...","email":"...","fileId":"..."}
 */
@ApplicationScoped
public class ReceiptOcrQueue {

    @Inject
    SqsClient sqs;

    @Inject
    ObjectMapper objectMapper;

    @ConfigProperty(name = "receipt.ocr.queue.url")
    Optional<String> queueUrl;

    public boolean isConfigured() {
        return queueUrl.isPresent() && !queueUrl.get().isBlank();
    }

    /**
     * Enfileira um pedido de OCR. Devolve false se a fila não estiver configurada.
     */
    public boolean enqueue(String event, String email, String fileId) {
        if (!isConfigured()) {
            Log.warn("receipt.ocr.queue.url não configurado - não é possível enfileirar OCR para " + email);
            return false;
        }
        try {
            String body = objectMapper.writeValueAsString(Map.of(
                    "event", event,
                    "email", email,
                    "fileId", fileId));
            sqs.sendMessage(SendMessageRequest.builder()
                    .queueUrl(queueUrl.get())
                    .messageBody(body)
                    .build());
            Log.info("OCR enfileirado em SQS para " + email);
            return true;
        } catch (Exception e) {
            Log.error("Falha ao enfileirar OCR para " + email, e);
            return false;
        }
    }

    /**
     * Recebe até maxMessages mensagens (long polling curto).
     */
    public List<Message> receive(int maxMessages, int waitSeconds) {
        if (!isConfigured()) {
            return List.of();
        }
        return sqs.receiveMessage(ReceiveMessageRequest.builder()
                .queueUrl(queueUrl.get())
                .maxNumberOfMessages(maxMessages)
                .waitTimeSeconds(waitSeconds)
                .build()).messages();
    }

    public void delete(Message message) {
        if (!isConfigured()) {
            return;
        }
        sqs.deleteMessage(DeleteMessageRequest.builder()
                .queueUrl(queueUrl.get())
                .receiptHandle(message.receiptHandle())
                .build());
    }
}
