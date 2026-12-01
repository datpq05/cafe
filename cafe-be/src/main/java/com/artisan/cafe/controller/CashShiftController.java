package com.artisan.cafe.controller;

import com.artisan.cafe.configuration.IdempotencyRequest;
import com.artisan.cafe.dto.request.CloseCashShiftRequest;
import com.artisan.cafe.dto.request.OpenCashShiftRequest;
import com.artisan.cafe.dto.response.CashShiftResponse;
import com.artisan.cafe.service.CashShiftService;
import com.artisan.cafe.service.IdempotencyService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/pos/cash-shifts")
@RequiredArgsConstructor
public class CashShiftController {

    private final CashShiftService service;
    private final IdempotencyService idempotency;

    @GetMapping("/current")
    public CashShiftResponse current(@RequestParam(required = false) String register) {
        return service.current(register);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public CashShiftResponse open(@Valid @RequestBody OpenCashShiftRequest request) {
        return service.open(request);
    }

    /** Bắt buộc Idempotency-Key. */
    @PostMapping("/{id}/close")
    public ResponseEntity<?> close(IdempotencyRequest key, @PathVariable long id,
                                   @Valid @RequestBody CloseCashShiftRequest request) throws Throwable {
        return idempotency.execute(key, service::requireCashShift,
                () -> ResponseEntity.ok(service.close(id, request)));
    }

    @PostMapping("/{id}/approve")
    public CashShiftResponse approve(@PathVariable long id) {
        return service.approve(id);
    }
}
