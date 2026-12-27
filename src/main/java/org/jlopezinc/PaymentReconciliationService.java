package org.jlopezinc;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.quarkus.logging.Log;
import io.smallrye.mutiny.Uni;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.ws.rs.core.NoContentException;
import org.jlopezinc.dynamodb.IdempotencyDB;
import org.jlopezinc.model.ChangeHistoryEntry;
import org.jlopezinc.model.ConfirmPaymentRequest;
import org.jlopezinc.model.ConfirmPaymentResponse;
import org.jlopezinc.model.PaymentInfo;
import org.jlopezinc.model.UserMetadataModel;
import org.jlopezinc.model.UserModel;
import software.amazon.awssdk.enhanced.dynamodb.DynamoDbAsyncTable;
import software.amazon.awssdk.enhanced.dynamodb.DynamoDbEnhancedAsyncClient;
import software.amazon.awssdk.enhanced.dynamodb.Key;
import software.amazon.awssdk.enhanced.dynamodb.TableSchema;

import java.time.Instant;
import java.util.Date;
import java.util.UUID;

/**
 * Serviço de confirmação de pagamento com idempotência persistida em DynamoDB
 * (mesma tabela eventsRegister, sort key "idem#<email>|<transferId>").
 *
 * Estados: IN_FLIGHT -> CONFIRMED | FAILED
 */
@ApplicationScoped
public class PaymentReconciliationService {

    private static final String EVENTS_TABLE = "eventsRegister";
    private static final String IDEM_PREFIX = "idem#";

    @Inject
    EventV1Service eventV1Service;

    @Inject
    ObjectMapper objectMapper;

    private final DynamoDbAsyncTable<IdempotencyDB> idempotencyTable;

    @Inject
    PaymentReconciliationService(DynamoDbEnhancedAsyncClient dynamoDbEnhancedAsyncClient) {
        idempotencyTable = dynamoDbEnhancedAsyncClient.table(EVENTS_TABLE, TableSchema.fromClass(IdempotencyDB.class));
    }

    /**
     * Confirma pagamento com idempotência por email|transferId.
     */
    public Uni<ConfirmPaymentResponse> confirmPayment(String event, String email, ConfirmPaymentRequest request) {
        String transferId = request.getTransferId() != null && !request.getTransferId().isBlank()
                ? request.getTransferId() : UUID.randomUUID().toString();

        return getState(event, email, transferId)
                .onItem().transformToUni(existingState -> {
                    if ("IN_FLIGHT".equals(existingState)) {
                        return Uni.createFrom().item(response("IN_FLIGHT", email, transferId, null,
                                "Pagamento já em processamento (idempotência email|transferId IN_FLIGHT)"));
                    }
                    if ("CONFIRMED".equals(existingState) || "FAILED".equals(existingState)) {
                        return Uni.createFrom().item(response(existingState, email, transferId, null,
                                "Pagamento já processado: " + existingState));
                    }
                    // novo -> marcar IN_FLIGHT e processar
                    return putState(event, email, transferId, "IN_FLIGHT")
                            .onItem().transformToUni(v -> doConfirmPayment(event, email, request, transferId));
                });
    }

    private Uni<String> getState(String event, String email, String transferId) {
        Key key = Key.builder().partitionValue(event).sortValue(sortKey(email, transferId)).build();
        return Uni.createFrom().completionStage(() -> idempotencyTable.getItem(key))
                .map(item -> item == null ? null : item.getState());
    }

    private Uni<Void> putState(String event, String email, String transferId, String state) {
        IdempotencyDB item = IdempotencyDB.builder()
                .eventName(event)
                .userEmail(sortKey(email, transferId))
                .state(state)
                .transferId(transferId)
                .email(email)
                .updatedAt(Instant.now().toString())
                .build();
        return Uni.createFrom().completionStage(() -> idempotencyTable.putItem(item))
                .onItem().ignore().andContinueWithNull();
    }

    private String sortKey(String email, String transferId) {
        return IDEM_PREFIX + email + "|" + transferId;
    }

    private Uni<ConfirmPaymentResponse> doConfirmPayment(String event, String email,
                                                          ConfirmPaymentRequest request, String transferId) {
        return eventV1Service.getByEventAndEmail(event, email)
                .onItem().transformToUni(userModel -> {
                    if (userModel == null) {
                        return putState(event, email, transferId, "FAILED")
                                .onItem().transformToUni(v -> Uni.createFrom().failure(
                                        new NoContentException("Registo não existe no backend")));
                    }

                    final boolean alreadyPaid = userModel.isPaid();
                    userModel.setPaid(true);

                    PaymentInfo storedPaymentInfo = userModel.getMetadata().getPaymentInfo();
                    if (storedPaymentInfo == null) {
                        storedPaymentInfo = new PaymentInfo();
                    }
                    storedPaymentInfo.setConfirmedAt(new Date());
                    storedPaymentInfo.setByWho(request.getByWho() != null ? request.getByWho() : "system");
                    storedPaymentInfo.setAmount(request.getAmount());
                    storedPaymentInfo.setTransferId(transferId);
                    storedPaymentInfo.setConfirmationConfidence(request.getConfidence());
                    if (request.getPayment() != null && !request.getPayment().isEmpty()) {
                        storedPaymentInfo.setPaymentFile(request.getPayment());
                    }
                    userModel.getMetadata().setPaymentInfo(storedPaymentInfo);
                    userModel.setTransferId(transferId);
                    userModel.setConfirmationConfidence(request.getConfidence());

                    String amountStr = request.getAmount() != null ? request.getAmount().toString() : "unknown amount";
                    addChangeHistory(userModel.getMetadata(), "PAYMENT_CONFIRMED",
                            "Payment confirmed: " + amountStr + " transferId=" + transferId
                                    + " confidence=" + request.getConfidence());

                    return eventV1Service.saveUserAndCounters(event, userModel, alreadyPaid)
                            .onItem().transformToUni(v ->
                                    putState(event, email, transferId, "CONFIRMED")
                                            .map(s -> response("CONFIRMED", email, transferId, request.getAmount(),
                                                    "Pagamento confirmado com sucesso")))
                            .onFailure().call(failure -> putState(event, email, transferId, "FAILED"))
                            .onFailure().recoverWithItem(failure ->
                                    response("FAILED", email, transferId, request.getAmount(),
                                            "Erro ao confirmar pagamento: " + failure.getMessage()));
                });
    }

    private ConfirmPaymentResponse response(String status, String email, String transferId,
                                            java.math.BigDecimal amount, String message) {
        ConfirmPaymentResponse resp = new ConfirmPaymentResponse();
        resp.setStatus(status);
        resp.setEmail(email);
        resp.setTransferId(transferId);
        resp.setAmount(amount);
        resp.setMessage(message);
        return resp;
    }

    private void addChangeHistory(UserMetadataModel metadata, String action, String description) {
        if (metadata.getChangeHistory() == null) {
            metadata.setChangeHistory(new java.util.ArrayList<>());
        }
        ChangeHistoryEntry entry = new ChangeHistoryEntry(Instant.now().toString(), action, description);
        metadata.getChangeHistory().add(entry);
    }
}
