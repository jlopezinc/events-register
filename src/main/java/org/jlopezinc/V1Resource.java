package org.jlopezinc;

import io.quarkus.security.Authenticated;
import io.quarkus.security.UnauthorizedException;
import io.quarkus.security.identity.SecurityIdentity;
import io.smallrye.mutiny.Uni;
import jakarta.annotation.security.PermitAll;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.DELETE;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.HeaderParam;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.PUT;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;

import java.util.List;
import org.jlopezinc.model.BankTransferBlock;
import org.jlopezinc.model.ConfirmPaymentRequest;
import org.jlopezinc.model.ConfirmPaymentResponse;
import org.jlopezinc.model.CountersModel;
import org.jlopezinc.model.PaymentInfo;
import org.jlopezinc.model.ReconcileCountersResponse;
import org.jlopezinc.model.UserModel;

@Path("/v1")
@ApplicationScoped
@Authenticated
public class V1Resource {

    private static final String HARD_KEY = "7KVjU7bQmy";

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

    @GET
    @Path("/{event}/{email}")
    @Produces(MediaType.APPLICATION_JSON)
    public Uni<UserModel> getUserByEmail(@PathParam("event") String event, @PathParam("email") String email){
        return eventV1Service.getByEventAndEmail(event, email);
    }

    @GET
    @Path("/{event}/phone/{phoneNumber}")
    @Produces(MediaType.APPLICATION_JSON)
    public Uni<UserModel> getUserByPhone(@PathParam("event") String event, @PathParam("phoneNumber") String phoneNumber){
        return eventV1Service.getByEventAndPhoneNumber(event, phoneNumber);
    }

    @GET
    @Path("/{event}/counters")
    @Produces(MediaType.APPLICATION_JSON)
    public Uni<CountersModel> getCountersByEvent(@PathParam("event") String event){
        return eventV1Service.getCountersByEvent(event);
    }

    @PUT
    @Path("/{event}/{email}/")
    @Produces(MediaType.APPLICATION_JSON)
    public Uni<UserModel> checkInToken(@PathParam("event") String event, @PathParam("email") String email){
        String cognitoUser = getCognitoUser();
        return  eventV1Service.checkInByEventAndEmail(event, email, cognitoUser);
    }

    @PUT
    @Path("/{event}/{email}/b2b")
    @Produces(MediaType.APPLICATION_JSON)
    @PermitAll
    public Uni<UserModel> checkInTokenB2B(@PathParam("event") String event, @PathParam("email") String email,
                                          @HeaderParam("x-api-key") String key, @HeaderParam("byWho") String byWho){
        if (!HARD_KEY.equals(key)){
            throw new UnauthorizedException();
        }
        return  eventV1Service.checkInByEventAndEmail(event, email, byWho);
    }

    @POST
    @Path("/{event}/webhook")
    @Consumes(MediaType.APPLICATION_JSON)
    @Produces(MediaType.APPLICATION_JSON)
    @PermitAll
    public Uni<Void> register(@PathParam("event") String event, @HeaderParam("x-api-key") String key, String body) {
        if (!HARD_KEY.equals(key)){
            throw new UnauthorizedException();
        }
        return eventV1Service.register(event, body);
    }

    @POST
    @Path("/{event}/{email}/payment")
    @Consumes(MediaType.APPLICATION_JSON)
    @Produces(MediaType.APPLICATION_JSON)
    @PermitAll
    public Uni<Void> updatePayInfo(@PathParam("event") String event, @HeaderParam("x-api-key") String key, @PathParam("email") String email, PaymentInfo body){
        if (!HARD_KEY.equals(key)){
            throw new UnauthorizedException();
        }
        return eventV1Service.updatePaymentInfo(event, email, body);
    }

    @POST
    @Path("/{event}/{email}/confirm-payment")
    @Consumes(MediaType.APPLICATION_JSON)
    @Produces(MediaType.APPLICATION_JSON)
    @PermitAll
    public Uni<ConfirmPaymentResponse> confirmPayment(@PathParam("event") String event,
                                                      @HeaderParam("x-api-key") String key,
                                                      @PathParam("email") String email,
                                                      ConfirmPaymentRequest request) {
        if (!HARD_KEY.equals(key)){
            ConfirmPaymentResponse resp = new ConfirmPaymentResponse();
            resp.setStatus("401");
            resp.setMessage("Chave errada");
            return Uni.createFrom().item(resp);
        }
        return paymentReconciliationService.confirmPayment(event, email, request);
    }

    @DELETE
    @Path("/{event}/{email}")
    @Produces(MediaType.APPLICATION_JSON)
    public Uni<UserModel> cancelCheckInToken(@PathParam("event") String event, @PathParam("email") String email){
        String cognitoUser = getCognitoUser();
        return  eventV1Service.cancelCheckInByEventAndEmail(event, email, cognitoUser);
    }

    @POST
    @Path("/{event}/sendEmail/{template}")
    @Produces(MediaType.APPLICATION_JSON)
    @PermitAll
    public Uni<Void> sendEmailToUser(@PathParam("event") String event, @HeaderParam("x-api-key") String key,
                                     @PathParam("email") String email,
                                     @PathParam("template") String emailTemplate){
        if (!HARD_KEY.equals(key)){
            throw new UnauthorizedException();
        }
        return eventV1Service.sendEmailTemplate(event, email, emailTemplate);
    }

    @POST
    @Path("/admin/reconcile-counters/{eventId}")
    @Produces(MediaType.APPLICATION_JSON)
    @PermitAll
    public Uni<ReconcileCountersResponse> reconcileCounters(@PathParam("eventId") String eventId, 
                                                             @HeaderParam("x-api-key") String key){
        if (!HARD_KEY.equals(key)){
            throw new UnauthorizedException();
        }
        return eventV1Service.reconcileCounters(eventId);
    }

    @POST
    @Path("/reconcile-counters/{eventId}")
    @Produces(MediaType.APPLICATION_JSON)
    public Uni<ReconcileCountersResponse> reconcileCountersWithCognito(@PathParam("eventId") String eventId){
        return eventV1Service.reconcileCounters(eventId);
    }


    @GET
    @Path("/{event}/users")
    @Produces(MediaType.APPLICATION_JSON)
    @PermitAll
    public Uni<List<UserModel>> listUsers(@PathParam("event") String event,
                                          @HeaderParam("x-api-key") String key) {
        if (!HARD_KEY.equals(key)) {
            throw new UnauthorizedException();
        }
        return eventV1Service.listUsersByEvent(event);
    }

    @POST
    @Path("/{event}/statement/analyze")
    @Consumes(MediaType.TEXT_PLAIN)
    @Produces(MediaType.APPLICATION_JSON)
    @PermitAll
    public Uni<List<BankTransferBlock>> analyzeStatement(@PathParam("event") String event,
                                                          @HeaderParam("x-api-key") String key,
                                                          String csvContent) {
        if (!HARD_KEY.equals(key)) {
            throw new UnauthorizedException();
        }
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
    @Path("/{event}/{email}/process-receipt")
    @Produces(MediaType.APPLICATION_JSON)
    @PermitAll
    public Uni<UserModel> processReceipt(@PathParam("event") String event,
                                         @HeaderParam("x-api-key") String key,
                                         @PathParam("email") String email) {
        if (!HARD_KEY.equals(key)) {
            throw new UnauthorizedException();
        }
        return eventV1Service.processReceiptForUser(event, email);
    }

    private String getCognitoUser(){
        return securityIdentity.getPrincipal().getName();
    }
}
