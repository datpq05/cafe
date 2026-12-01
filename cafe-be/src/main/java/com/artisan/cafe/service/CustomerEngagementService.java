package com.artisan.cafe.service;

import com.artisan.cafe.dto.request.CreateReviewRequest;
import com.artisan.cafe.dto.request.MarkNotificationsReadRequest;
import com.artisan.cafe.dto.response.FavoriteProductResponse;
import com.artisan.cafe.dto.response.NotificationResponse;
import com.artisan.cafe.dto.response.ProductReviewResponse;
import java.util.List;

public interface CustomerEngagementService {

    List<FavoriteProductResponse> listFavorites(long customerId);

    void addFavorite(long customerId, long productId);

    void removeFavorite(long customerId, long productId);

    List<NotificationResponse> listNotifications(long customerId);

    void markNotificationsRead(long customerId, MarkNotificationsReadRequest request);

    ProductReviewResponse createReview(long customerId, CreateReviewRequest request);
}
