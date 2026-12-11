package com.wiremit.transfers.controller;

import com.wiremit.transfers.dto.CustomerResponse;
import com.wiremit.transfers.dto.ErrorResponse;
import com.wiremit.transfers.dto.RecipientResponse;
import com.wiremit.transfers.service.CustomerService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@Tag(name = "Customers")
public class CustomerController {

    private final CustomerService service;

    public CustomerController(CustomerService service) {
        this.service = service;
    }

    @GetMapping("/customers")
    @Operation(summary = "List customers", description = "Used by the web page to pick a customer.")
    public List<CustomerResponse> listCustomers() {
        return service.listCustomers();
    }

    @GetMapping("/customers/{id}/recipients")
    @Operation(summary = "List a customer's saved recipients")
    @ApiResponse(responseCode = "200", description = "Recipients (may be empty)")
    @ApiResponse(responseCode = "404", description = "Customer not found",
            content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    public List<RecipientResponse> listRecipients(@PathVariable Long id) {
        return service.listRecipients(id);
    }
}
