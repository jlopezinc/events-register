package org.jlopezinc;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.quarkus.logging.Log;
import io.quarkus.scheduler.Scheduled;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import org.eclipse.microprofile.config.inject.ConfigProperty;
import software.amazon.awssdk.services.sqs.model.Message;

import java.util.List;

/**
 * Consumidor SQS do OCR de comprovativos.
 *
 * Corre periodicamente (@Scheduled) quando receipt.ocr.poll-enabled=true.
 * Em deploy Lambda (lambda-http) o scheduler não corre de forma fiável —
 * nesse caso configurar um SQS event source mapping + handler dedicado.
 */
@ApplicationScoped
public class ReceiptOcrSqsPoller {

    @Inject
    ReceiptOcrQueue receiptOcrQueue;

    @Inject
    EventV1Service eventV1Service;

    @Inject
    ObjectMapper objectMapper;

    @ConfigProperty(name = "receipt.ocr.poll-enabled", defaultValue = "false")
    boolean enabled;

    @Scheduled(every = "{receipt.ocr.poll-interval}")
    void poll() {
        if (!enabled || !receiptOcrQueue.isConfigured()) {
            return;
        }
        List<Message> messages = receiptOcrQueue.receive(5, 2);
        for (Message message : messages) {
            try {
                JsonNode n = objectMapper.readTree(message.body());
                String event = n.path("event").asText();
                String email = n.path("email").asText();
                String fileId = n.path("fileId").asText();
                if (event.isBlank() || email.isBlank()) {
                    Log.warn("Mensagem SQS inválida: " + message.body());
                    receiptOcrQueue.delete(message);
                    continue;
                }
                eventV1Service.processReceiptForUser(event, email)
                        .subscribe().with(
                                user -> {
                                    receiptOcrQueue.delete(message);
                                    Log.info("OCR SQS processado para " + email);
                                },
                                err -> Log.error("OCR SQS falhou para " + email, err));
            } catch (Exception e) {
                Log.error("Erro ao processar mensagem SQS: " + message.body(), e);
            }
        }
    }
}
