package com.artisan.cafe.controller;

import com.artisan.cafe.dto.response.KitchenOrderResponse;
import com.artisan.cafe.dto.response.OrderResponse;
import com.artisan.cafe.service.KitchenService;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/pos")
@RequiredArgsConstructor
public class KitchenController {

    private final KitchenService service;

    @PostMapping("/orders/{id}/start")
    public OrderResponse start(@PathVariable long id) {
        return service.start(id);
    }

    @PostMapping("/orders/{id}/ready")
    public OrderResponse ready(@PathVariable long id) {
        return service.ready(id);
    }

    @PostMapping("/orders/{id}/items/{itemId}/start")
    public OrderResponse startItem(@PathVariable long id, @PathVariable long itemId) {
        return service.startItem(id, itemId);
    }

    /** Quầy chỉ để lọc xem. */
    @GetMapping("/kitchen")
    public List<KitchenOrderResponse> queue(@RequestParam(required = false) String station) {
        return service.queue(station);
    }
}
