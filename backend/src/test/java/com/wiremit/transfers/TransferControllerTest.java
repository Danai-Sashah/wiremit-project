package com.wiremit.transfers;

import com.wiremit.transfers.repositories.CustomerRepository;
import com.wiremit.transfers.repositories.RecipientRepository;
import com.wiremit.transfers.repositories.TransferRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.temporal.ChronoUnit;

import static org.hamcrest.Matchers.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * End-to-end tests of the HTTP API (controller + service + repository + DB).
 * Each test runs in a transaction that is rolled back, so tests don't affect each other.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class TransferControllerTest {

    @Autowired MockMvc mockMvc;
    @Autowired CustomerRepository customers;
    @Autowired RecipientRepository recipients;
    @Autowired TransferRepository transfers;

    Customer alice;
    Customer bob;
    Recipient alicesRecipient;
    Recipient bobsRecipient;

    @BeforeEach
    void seed() {
        alice = customers.save(customer("Alice Test", "alice@example.com"));
        bob = customers.save(customer("Bob Test", "bob@example.com"));
        alicesRecipient = recipients.save(recipient(alice, "Alice's Mum"));
        bobsRecipient = recipients.save(recipient(bob, "Bob's Brother"));
    }

    // ---------- GET /health ----------

    @Test
    void healthReturnsOk() throws Exception {
        mockMvc.perform(get("/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ok"));
    }

    // ---------- Swagger / OpenAPI ----------

    @Test
    void openApiDocsListAllEndpoints() throws Exception {
        mockMvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.info.title").value("Wiremit Transfers API"))
                .andExpect(jsonPath("$.paths['/health']").exists())
                .andExpect(jsonPath("$.paths['/transfers']").exists())
                .andExpect(jsonPath("$.paths['/transfers/{id}']").exists())
                .andExpect(jsonPath("$.paths['/transfers/{id}/cancel']").exists())
                .andExpect(jsonPath("$.paths['/customers/{id}/transfers']").exists());
    }

    // ---------- GET /customers, GET /customers/{id}/recipients (used by the web page) ----------

    @Test
    void listsCustomers() throws Exception {
        mockMvc.perform(get("/customers"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].fullName", hasItems("Alice Test", "Bob Test")));
    }

    @Test
    void listsOnlyThatCustomersRecipients() throws Exception {
        mockMvc.perform(get("/customers/" + alice.getId() + "/recipients"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].id").value(alicesRecipient.getId()))
                .andExpect(jsonPath("$[0].fullName").value("Alice's Mum"));
    }

    @Test
    void recipientsOfUnknownCustomerReturns404() throws Exception {
        mockMvc.perform(get("/customers/999999/recipients"))
                .andExpect(status().isNotFound());
    }

    @Test
    void corsAllowsLocalDevOriginOnly() throws Exception {
        mockMvc.perform(options("/transfers")
                        .header("Origin", "http://localhost:5500")
                        .header("Access-Control-Request-Method", "POST"))
                .andExpect(status().isOk())
                .andExpect(header().string("Access-Control-Allow-Origin", "http://localhost:5500"));
        mockMvc.perform(options("/transfers")
                        .header("Origin", "https://evil.example.com")
                        .header("Access-Control-Request-Method", "POST"))
                .andExpect(status().isForbidden());
    }

    // ---------- POST /transfers ----------

    @Nested
    class CreateTransfer {

        @Test
        void validTransferReturns201WithFeeTotalAndPendingStatus() throws Exception {
            createTransfer(alice.getId(), alicesRecipient.getId(), "100.00")
                    .andExpect(status().isCreated())
                    .andExpect(header().string("Location", endsWith("/transfers/" + latestTransferId())))
                    .andExpect(jsonPath("$.id").isNumber())
                    .andExpect(jsonPath("$.customerId").value(alice.getId()))
                    .andExpect(jsonPath("$.recipientId").value(alicesRecipient.getId()))
                    .andExpect(jsonPath("$.recipientName").value("Alice's Mum"))
                    .andExpect(jsonPath("$.amount").value(100.00))
                    .andExpect(jsonPath("$.fee").value(3.00))
                    .andExpect(jsonPath("$.total").value(103.00))
                    .andExpect(jsonPath("$.currency").value("USD"))
                    .andExpect(jsonPath("$.status").value("PENDING"))
                    .andExpect(jsonPath("$.createdAt").isNotEmpty());
        }

        @Test
        void smallTransferGetsMinimumFee() throws Exception {
            createTransfer(alice.getId(), alicesRecipient.getId(), "10")
                    .andExpect(status().isCreated())
                    .andExpect(jsonPath("$.fee").value(2.00))
                    .andExpect(jsonPath("$.total").value(12.00));
        }

        @Test
        void boundaryAmountsAreAccepted() throws Exception {
            createTransfer(alice.getId(), alicesRecipient.getId(), "10.00").andExpect(status().isCreated());
            createTransfer(alice.getId(), alicesRecipient.getId(), "1000.00")
                    .andExpect(status().isCreated())
                    .andExpect(jsonPath("$.fee").value(30.00))
                    .andExpect(jsonPath("$.total").value(1030.00));
        }

        @Test
        void transferIsSavedAndCanBeFetched() throws Exception {
            createTransfer(alice.getId(), alicesRecipient.getId(), "250.00").andExpect(status().isCreated());
            mockMvc.perform(get("/transfers/" + latestTransferId()))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.amount").value(250.00))
                    .andExpect(jsonPath("$.fee").value(7.50))
                    .andExpect(jsonPath("$.status").value("PENDING"));
        }

        @ParameterizedTest(name = "amount {0} is rejected")
        @ValueSource(strings = {"9.99", "5", "0", "-10", "1000.01", "5000"})
        void amountOutOfRangeReturns400(String amount) throws Exception {
            createTransfer(alice.getId(), alicesRecipient.getId(), amount)
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.message").value("Invalid transfer request"))
                    .andExpect(jsonPath("$.details[0]", containsString("amount must be")));
            assertNoTransfersSaved();
        }

        @Test
        void amountWithMoreThanTwoDecimalsReturns400() throws Exception {
            createTransfer(alice.getId(), alicesRecipient.getId(), "10.005")
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.details[0]").value("amount can have at most 2 decimal places"));
        }

        @Test
        void missingFieldsReturn400ListingEachProblem() throws Exception {
            mockMvc.perform(post("/transfers").contentType(MediaType.APPLICATION_JSON).content("{}"))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.details", containsInAnyOrder(
                            "amount is required", "customerId is required", "recipientId is required")));
        }

        @Test
        void malformedJsonReturns400() throws Exception {
            mockMvc.perform(post("/transfers").contentType(MediaType.APPLICATION_JSON).content("{not json"))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.message", containsString("not valid JSON")));
        }

        @Test
        void wrongTypeReturns400() throws Exception {
            mockMvc.perform(post("/transfers").contentType(MediaType.APPLICATION_JSON)
                            .content("{\"customerId\":1,\"recipientId\":1,\"amount\":\"ten\"}"))
                    .andExpect(status().isBadRequest());
        }

        @Test
        void unknownCustomerReturns400() throws Exception {
            createTransfer(999_999L, alicesRecipient.getId(), "50")
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.message").value("Customer 999999 does not exist"));
        }

        @Test
        void unknownRecipientReturns400() throws Exception {
            createTransfer(alice.getId(), 999_999L, "50")
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.message").value("Recipient 999999 does not exist"));
        }

        @Test
        void recipientOfAnotherCustomerReturns400() throws Exception {
            createTransfer(alice.getId(), bobsRecipient.getId(), "50")
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.message").value(
                            "Recipient " + bobsRecipient.getId() + " does not belong to customer " + alice.getId()));
            assertNoTransfersSaved();
        }
    }

    // ---------- GET /transfers/{id} ----------

    @Test
    void getNonExistentTransferReturns404() throws Exception {
        mockMvc.perform(get("/transfers/999999"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("Transfer 999999 not found"));
    }

    @Test
    void getTransferWithNonNumericIdReturns400() throws Exception {
        mockMvc.perform(get("/transfers/abc"))
                .andExpect(status().isBadRequest());
    }

    // ---------- PATCH /transfers/{id}/cancel ----------

    @Nested
    class CancelTransfer {

        @Test
        void cancellingPendingTransferReturns200AndCancelledStatus() throws Exception {
            Transfer t = saveTransfer(alice, alicesRecipient, TransferStatus.PENDING, Instant.now());
            mockMvc.perform(patch("/transfers/" + t.getId() + "/cancel"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.status").value("CANCELLED"));

            mockMvc.perform(get("/transfers/" + t.getId()))
                    .andExpect(jsonPath("$.status").value("CANCELLED"));
        }

        @Test
        void cancellingTwiceReturns409() throws Exception {
            Transfer t = saveTransfer(alice, alicesRecipient, TransferStatus.PENDING, Instant.now());
            mockMvc.perform(patch("/transfers/" + t.getId() + "/cancel")).andExpect(status().isOk());
            mockMvc.perform(patch("/transfers/" + t.getId() + "/cancel"))
                    .andExpect(status().isConflict())
                    .andExpect(jsonPath("$.message", containsString("is CANCELLED")));
        }

        @ParameterizedTest(name = "cancelling a {0} transfer returns 409")
        @ValueSource(strings = {"PAID", "FAILED", "CANCELLED"})
        void cancellingNonPendingTransferReturns409(String status) throws Exception {
            Transfer t = saveTransfer(alice, alicesRecipient, TransferStatus.valueOf(status), Instant.now());
            mockMvc.perform(patch("/transfers/" + t.getId() + "/cancel"))
                    .andExpect(status().isConflict());
            mockMvc.perform(get("/transfers/" + t.getId()))
                    .andExpect(jsonPath("$.status").value(status));
        }

        @Test
        void cancellingUnknownTransferReturns404() throws Exception {
            mockMvc.perform(patch("/transfers/999999/cancel"))
                    .andExpect(status().isNotFound());
        }
    }

    // ---------- GET /customers/{id}/transfers ----------

    @Nested
    class ListCustomerTransfers {

        Transfer oldest, middle, newest;

        @BeforeEach
        void seedTransfers() {
            Instant now = Instant.now();
            oldest = saveTransfer(alice, alicesRecipient, TransferStatus.PAID, now.minus(3, ChronoUnit.DAYS));
            newest = saveTransfer(alice, alicesRecipient, TransferStatus.PENDING, now.minus(1, ChronoUnit.HOURS));
            middle = saveTransfer(alice, alicesRecipient, TransferStatus.PENDING, now.minus(1, ChronoUnit.DAYS));
            saveTransfer(bob, bobsRecipient, TransferStatus.PENDING, now); // must not show up for Alice
        }

        @Test
        void listsOnlyThisCustomersTransfersNewestFirst() throws Exception {
            mockMvc.perform(get("/customers/" + alice.getId() + "/transfers"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$", hasSize(3)))
                    .andExpect(jsonPath("$[*].id", contains(
                            newest.getId().intValue(), middle.getId().intValue(), oldest.getId().intValue())));
        }

        @Test
        void filtersByStatusCaseInsensitive() throws Exception {
            mockMvc.perform(get("/customers/" + alice.getId() + "/transfers").param("status", "pending"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$", hasSize(2)))
                    .andExpect(jsonPath("$[*].status", everyItem(is("PENDING"))))
                    .andExpect(jsonPath("$[*].id", contains(newest.getId().intValue(), middle.getId().intValue())));
        }

        @Test
        void statusWithNoMatchesReturnsEmptyList() throws Exception {
            mockMvc.perform(get("/customers/" + alice.getId() + "/transfers").param("status", "FAILED"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$", hasSize(0)));
        }

        @Test
        void invalidStatusReturns400() throws Exception {
            mockMvc.perform(get("/customers/" + alice.getId() + "/transfers").param("status", "DONE"))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.message", containsString("Allowed values: PENDING, PAID, FAILED, CANCELLED")));
        }

        @Test
        void unknownCustomerReturns404() throws Exception {
            mockMvc.perform(get("/customers/999999/transfers"))
                    .andExpect(status().isNotFound());
        }
    }

    // ---------- helpers ----------

    private ResultActions createTransfer(Long customerId, Long recipientId, String amount) throws Exception {
        String body = "{\"customerId\":" + customerId + ",\"recipientId\":" + recipientId + ",\"amount\":" + amount + "}";
        return mockMvc.perform(post("/transfers").contentType(MediaType.APPLICATION_JSON).content(body));
    }

    private Long latestTransferId() {
        return transfers.findAll().stream().map(Transfer::getId).max(Long::compare).orElseThrow();
    }

    private void assertNoTransfersSaved() {
        org.junit.jupiter.api.Assertions.assertEquals(0, transfers.count());
    }

    private Transfer saveTransfer(Customer c, Recipient r, TransferStatus status, Instant createdAt) {
        Transfer t = new Transfer();
        t.setCustomer(c);
        t.setRecipient(r);
        t.setAmount(new BigDecimal("100.00"));
        t.setFee(new BigDecimal("3.00"));
        t.setTotal(new BigDecimal("103.00"));
        t.setStatus(status);
        t.setCreatedAt(createdAt);
        return transfers.save(t);
    }

    private static Customer customer(String name, String email) {
        Customer c = new Customer();
        c.setFullName(name);
        c.setEmail(email);
        return c;
    }

    private static Recipient recipient(Customer owner, String name) {
        Recipient r = new Recipient();
        r.setCustomer(owner);
        r.setFullName(name);
        r.setAccountNumber("ACC-" + name.hashCode());
        return r;
    }
}
