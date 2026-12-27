package org.jlopezinc.dynamodb;

import lombok.Data;
import lombok.experimental.SuperBuilder;
import software.amazon.awssdk.enhanced.dynamodb.mapper.annotations.DynamoDbAttribute;
import software.amazon.awssdk.enhanced.dynamodb.mapper.annotations.DynamoDbBean;

/**
 * Registo de idempotência para confirmações de pagamento.
 * Sort key = "idem#<email>|<transferId>".
 */
@Data
@DynamoDbBean
@SuperBuilder
public class IdempotencyDB extends EventsRegisterDb {

    private String state;       // IN_FLIGHT | CONFIRMED | FAILED
    private String transferId;
    private String email;
    private String updatedAt;

    public IdempotencyDB() {
    }

    @DynamoDbAttribute("state")
    public String getState() {
        return state;
    }

    @DynamoDbAttribute("transferId")
    public String getTransferId() {
        return transferId;
    }

    @DynamoDbAttribute("email")
    public String getEmail() {
        return email;
    }

    @DynamoDbAttribute("updatedAt")
    public String getUpdatedAt() {
        return updatedAt;
    }
}
