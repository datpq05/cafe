package com.artisan.cafe.controller;

import com.artisan.cafe.configuration.CurrentUser;
import com.artisan.cafe.dto.request.CreateReviewRequest;
import com.artisan.cafe.dto.request.MarkNotificationsReadRequest;
import com.artisan.cafe.dto.response.FavoriteProductResponse;
import com.artisan.cafe.dto.response.NotificationResponse;
import com.artisan.cafe.dto.response.ProductReviewResponse;
import com.artisan.cafe.service.CustomerEngagementService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/customer")
@RequiredArgsConstructor
@Tag(name = "Yêu thích, Thông báo & Đánh giá")
public class CustomerEngagementController {

    private final CustomerEngagementService service;

    @GetMapping("/favorites")
    @Operation(summary = "Danh sách món yêu thích của khách")
    public List<FavoriteProductResponse> listFavorites() {
        return service.listFavorites(CurrentUser.customerIdRequired());
    }

    @PutMapping("/favorites/{productId}")
    @Operation(summary = "Thêm món vào danh sách yêu thích")
    public void addFavorite(@PathVariable long productId) {
        service.addFavorite(CurrentUser.customerIdRequired(), productId);
    }

    @DeleteMapping("/favorites/{productId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Bỏ món khỏi danh sách yêu thích")
    public void removeFavorite(@PathVariable long productId) {
        service.removeFavorite(CurrentUser.customerIdRequired(), productId);
    }

    @GetMapping("/notifications")
    @Operation(summary = "Danh sách thông báo của khách")
    public List<NotificationResponse> listNotifications() {
        return service.listNotifications(CurrentUser.customerIdRequired());
    }

    @PostMapping("/notifications/read")
    @Operation(summary = "Đánh dấu thông báo đã đọc")
    public void markNotificationsRead(@RequestBody(required = false) MarkNotificationsReadRequest request) {
        service.markNotificationsRead(CurrentUser.customerIdRequired(), request);
    }

    @PostMapping("/reviews")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Đánh giá món sau khi đơn hoàn thành")
    public ProductReviewResponse createReview(@Valid @RequestBody CreateReviewRequest request) {
        return service.createReview(CurrentUser.customerIdRequired(), request);
    }
}
