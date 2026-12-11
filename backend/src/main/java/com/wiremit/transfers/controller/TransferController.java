package com.wiremit.transfers.controller;

import com.wiremit.transfers.dto.CreateTransferRequest;
import com.wiremit.transfers.dto.TransferResponse;
import com.wiremit.transfers.service.TransferService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.net.URI;
import java.util.List;

@RestController
public class TransferController {

    private final TransferService service;

    public TransferController(TransferService service) {
        this.service = service;
    }

    @PostMapping("/transfers")
    public ResponseEntity<TransferResponse> create(@Valid @RequestBody CreateTransferRequest req) {
        TransferResponse created = service.createTransfer(req.customerId(), req.recipientId(), req.amount());
        URI location = ServletUriComponentsBuilder.fromCurrentContextPath()
                .path("/transfers/{id}").buildAndExpand(created.id()).toUri();
        return ResponseEntity.created(location).body(created);
    }

    @GetMapping("/transfers/{id}")
    public TransferResponse getById(@PathVariable Long id) {
        return service.getById(id);
    }

    @PatchMapping("/transfers/{id}/cancel")
    public TransferResponse cancel(@PathVariable Long id) {
        return service.cancel(id);
    }

    @GetMapping("/customers/{id}/transfers")
    public List<TransferResponse> listForCustomer(@PathVariable("id") Long customerId,
                                                  @RequestParam(required = false) String status) {
        return service.listForCustomer(customerId, status);
    }
}
