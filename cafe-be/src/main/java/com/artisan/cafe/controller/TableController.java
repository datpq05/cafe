package com.artisan.cafe.controller;

import com.artisan.cafe.common.enums.ReservationStatus;
import com.artisan.cafe.dto.request.CreateReservationRequest;
import com.artisan.cafe.dto.request.UpdateReservationRequest;
import com.artisan.cafe.dto.response.PageResponse;
import com.artisan.cafe.dto.response.ReservationResponse;
import com.artisan.cafe.dto.response.TableStatusResponse;
import com.artisan.cafe.service.TableService;
import jakarta.validation.Valid;
import java.time.LocalDate;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/pos")
@RequiredArgsConstructor
public class TableController {

    private final TableService service;

    @GetMapping("/tables")
    public List<TableStatusResponse> tables() {
        return service.list();
    }

    @PostMapping("/tables/{id}/clean")
    public TableStatusResponse clean(@PathVariable long id) {
        return service.clean(id);
    }

    @GetMapping("/reservations")
    public PageResponse<ReservationResponse> reservations(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
            @RequestParam(required = false) ReservationStatus status,
            @RequestParam(required = false) Long tableId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return service.reservations(date, status, tableId, page, size);
    }

    @PostMapping("/reservations")
    @ResponseStatus(HttpStatus.CREATED)
    public ReservationResponse reserve(@Valid @RequestBody CreateReservationRequest request) {
        return service.reserve(request);
    }

    @PatchMapping("/reservations/{id}")
    public ReservationResponse update(@PathVariable long id, @Valid @RequestBody UpdateReservationRequest request) {
        return service.updateReservation(id, request);
    }
}
