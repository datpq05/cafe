package com.artisan.cafe.controller;

import com.artisan.cafe.configuration.IdempotencyRequest;
import com.artisan.cafe.dto.request.SupplierPaymentRequest;
import com.artisan.cafe.dto.request.SupplierRequest;
import com.artisan.cafe.dto.response.SupplierDebtResponse;
import com.artisan.cafe.dto.response.SupplierResponse;
import com.artisan.cafe.service.IdempotencyService;
import com.artisan.cafe.service.SupplierService;
import jakarta.validation.Valid;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/admin/suppliers")
@RequiredArgsConstructor
public class SupplierController {

    private final SupplierService service;
    private final IdempotencyService idempotency;

    @GetMapping
    public List<SupplierResponse> list() {
        return service.list();
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public SupplierResponse create(@Valid @RequestBody SupplierRequest request) {
        return service.create(request);
    }

    @PutMapping("/{id}")
    public SupplierResponse update(@PathVariable long id, @Valid @RequestBody SupplierRequest request) {
        return service.update(id, request);
    }

    @GetMapping("/debts")
    public List<SupplierDebtResponse> debts() {
        return service.debts();
    }

    /** Bắt buộc Idempotency-Key. */
    @PostMapping("/{id}/payments")
    public ResponseEntity<?> pay(IdempotencyRequest key, @PathVariable long id,
                                 @Valid @RequestBody SupplierPaymentRequest request) throws Throwable {
        return idempotency.execute(key, service::requireManage,
                () -> ResponseEntity.status(HttpStatus.CREATED).body(service.pay(id, request)));
    }
}
