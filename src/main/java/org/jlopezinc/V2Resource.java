package org.jlopezinc;

import io.quarkus.security.Authenticated;
import io.quarkus.security.identity.SecurityIdentity;
import io.smallrye.mutiny.Uni;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.DELETE;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.PUT;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;
import org.jlopezinc.model.BankTransferBlock;
import org.jlopezinc.model.ConfirmPaymentRequest;
import org.jlopezinc.model.ConfirmPaymentResponse;
import org.jlopezinc.model.UserModel;

import java.util.List;

@Path("/v2")
@ApplicationScoped
@Authenticated
public class V2Resource {
    @Inject
    SecurityIdentity securityIdentity;

    @Inject
    EventV1Service eventV1Service;

    @Inject
    PaymentReconciliationService paymentReconciliationService;

    @Inject
    BankStatementParserService bankStatementParserService;

    @Inject
    MatchingService matchingService;

    @Inject
    ReceiptOcrService receiptOcrService;

    @PUT
    @Path("/{event}/{email}")
    @Consumes(MediaType.APPLICATION_JSON)
    @Produces(MediaType.APPLICATION_JSON)
    public Uni<UserModel> updateUserMetadata(@PathParam("event") String event, @PathParam("email") String email, UserModel body){
        return eventV1Service.updateUserMetadata(event, email, body);
    }

    @PUT
    @Path("/{event}/{email}/checkin")
    @Produces(MediaType.APPLICATION_JSON)
    public Uni<UserModel> checkInToken(@PathParam("event") String event, @PathParam("email") String email){
        String cognitoUser = getCognitoUser();
        return  eventV1Service.checkInByEventAndEmail(event, email, cognitoUser);
    }

    @DELETE
    @Path("/{event}/{email}/checkin")
    @Produces(MediaType.APPLICATION_JSON)
    public Uni<UserModel> cancelCheckInToken(@PathParam("event") String event, @PathParam("email") String email){
        String cognitoUser = getCognitoUser();
        return  eventV1Service.cancelCheckInByEventAndEmail(event, email, cognitoUser);
    }

    @GET
    @Path("/{event}/users")
    @Produces(MediaType.APPLICATION_JSON)
    public Uni<List<UserModel>> listUsers(@PathParam("event") String event) {
        return eventV1Service.listUsersByEvent(event);
    }

    @POST
    @Path("/{event}/statement/analyze")
    @Consumes(MediaType.TEXT_PLAIN)
    @Produces(MediaType.APPLICATION_JSON)
    public Uni<List<BankTransferBlock>> analyzeStatement(@PathParam("event") String event, String csvContent) {
        List<BankTransferBlock> blocks = bankStatementParserService.parseCsv(csvContent);
        return eventV1Service.listUsersByEvent(event).map(users -> {
            for (BankTransferBlock block : blocks) {
                if (Boolean.TRUE.equals(block.getIsDuplicate()) || Boolean.TRUE.equals(block.getIsFractionLine())) {
                    continue;
                }
                block.setCandidates(matchingService.findCandidates(block, users));
            }
            return blocks;
        });
    }

    @POST
    @Path("/{event}/{email}/confirm-payment")
    @Consumes(MediaType.APPLICATION_JSON)
    @Produces(MediaType.APPLICATION_JSON)
    public Uni<ConfirmPaymentResponse> confirmPayment(@PathParam("event") String event,
                                                      @PathParam("email") String email,
                                                      ConfirmPaymentRequest request) {
        if (request.getByWho() == null) {
            request.setByWho(getCognitoUser());
        }
        return paymentReconciliationService.confirmPayment(event, email, request);
    }

    @POST
    @Path("/{event}/{email}/process-receipt")
    @Produces(MediaType.APPLICATION_JSON)
    public Uni<UserModel> processReceipt(@PathParam("event") String event, @PathParam("email") String email) {
        return eventV1Service.processReceiptForUser(event, email);
    }

    private String getCognitoUser(){
        return securityIdentity.getPrincipal().getName();
    }
}
