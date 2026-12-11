package com.wiremit.transfers.controller;

import com.wiremit.transfers.dto.CreateTransferRequest;
import com.wiremit.transfers.dto.ErrorResponse;
import com.wiremit.transfers.dto.TransferResponse;
import com.wiremit.transfers.service.TransferService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.net.URI;
import java.util.List;

@RestController
@Tag(name = "Transfers")
public class TransferController {

    private final TransferService service;

    public TransferController(TransferService service) {
        this.service = service;
    }

    @PostMapping("/transfers")
    @Operation(summary = "Create a transfer",
            description = "Checks the customer exists, the recipient belongs to that customer and the amount is "
                    + "between 10 and 1,000. Calculates fee and total and saves the transfer as PENDING.")
    @ApiResponse(responseCode = "201", description = "Transfer created")
    @ApiResponse(responseCode = "400", description = "Invalid input",
            content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    public ResponseEntity<TransferResponse> create(@Valid @RequestBody CreateTransferRequest req) {
        TransferResponse created = service.createTransfer(req.customerId(), req.recipientId(), req.amount());
        URI location = ServletUriComponentsBuilder.fromCurrentContextPath()
                .path("/transfers/{id}").buildAndExpand(created.id()).toUri();
        return ResponseEntity.created(location).body(created);
    }

    @GetMapping("/transfers/{id}")
    @Operation(summary = "Get one transfer")
    @ApiResponse(responseCode = "200", description = "Transfer found")
    @ApiResponse(responseCode = "404", description = "Transfer not found",
            content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    public TransferResponse getById(@PathVariable Long id) {
        return service.getById(id);
    }

    @PatchMapping("/transfers/{id}/cancel")
    @Operation(summary = "Cancel a PENDING transfer")
    @ApiResponse(responseCode = "200", description = "Transfer cancelled")
    @ApiResponse(responseCode = "404", description = "Transfer not found",
            content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    @ApiResponse(responseCode = "409", description = "Transfer is not PENDING",
            content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    public TransferResponse cancel(@PathVariable Long id) {
        return service.cancel(id);
    }

    @GetMapping("/customers/{id}/transfers")
    @Tag(name = "Customers")
    @Operation(summary = "List a customer's transfers, newest first")
    @ApiResponse(responseCode = "200", description = "List of transfers (may be empty)")
    @ApiResponse(responseCode = "400", description = "Invalid status filter",
            content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    @ApiResponse(responseCode = "404", description = "Customer not found",
            content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    public List<TransferResponse> listForCustomer(
            @PathVariable("id") Long customerId,
            @Parameter(description = "Optional filter: PENDING, PAID, FAILED or CANCELLED (case-insensitive)")
            @RequestParam(required = false) String status) {
        return service.listForCustomer(customerId, status);
    }
}
