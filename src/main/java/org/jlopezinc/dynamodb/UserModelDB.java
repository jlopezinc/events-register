package org.jlopezinc.dynamodb;

import lombok.Data;
import lombok.experimental.SuperBuilder;
import software.amazon.awssdk.enhanced.dynamodb.mapper.annotations.DynamoDbAttribute;
import software.amazon.awssdk.enhanced.dynamodb.mapper.annotations.DynamoDbBean;

@Data
@DynamoDbBean
@SuperBuilder
public class UserModelDB extends EventsRegisterDb {

    private boolean paid;
    private String vehicleType;
    private String metadata;
    private boolean checkedIn;
    private String phoneNumber;
    private String transferId;
    private String alternativeHolder;
    private String originalEmail;
    private String confirmationConfidence;

    public UserModelDB() {
    }

    @DynamoDbAttribute("paid")
    public boolean isPaid() {
        return paid;
    }

    @DynamoDbAttribute("vehicle_type")
    public String getVehicleType() {
        return vehicleType;
    }

    @DynamoDbAttribute("metadata")
    public String getMetadata() {
        return metadata;
    }

    @DynamoDbAttribute("checkedIn")
    public boolean isCheckedIn() {
        return checkedIn;
    }

    @DynamoDbAttribute("phoneNumber")
    public String getPhoneNumber() {
        return phoneNumber;
    }

    @DynamoDbAttribute("transferId")
    public String getTransferId() {
        return transferId;
    }

    @DynamoDbAttribute("alternativeHolder")
    public String getAlternativeHolder() {
        return alternativeHolder;
    }

    @DynamoDbAttribute("originalEmail")
    public String getOriginalEmail() {
        return originalEmail;
    }

    @DynamoDbAttribute("confirmationConfidence")
    public String getConfirmationConfidence() {
        return confirmationConfidence;
    }
}
