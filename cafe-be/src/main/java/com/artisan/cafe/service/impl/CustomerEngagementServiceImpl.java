package com.artisan.cafe.service.impl;

import com.artisan.cafe.common.enums.ErrorCode;
import com.artisan.cafe.dto.request.CreateReviewRequest;
import com.artisan.cafe.dto.request.MarkNotificationsReadRequest;
import com.artisan.cafe.dto.response.FavoriteProductResponse;
import com.artisan.cafe.dto.response.NotificationResponse;
import com.artisan.cafe.dto.response.ProductReviewResponse;
import com.artisan.cafe.exception.AppException;
import com.artisan.cafe.exception.NotFoundException;
import com.artisan.cafe.repository.CustomerEngagementReader;
import com.artisan.cafe.service.CustomerEngagementService;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class CustomerEngagementServiceImpl implements CustomerEngagementService {

    private final CustomerEngagementReader reader;

    @Override
    public List<FavoriteProductResponse> listFavorites(long customerId) {
        return reader.listFavorites(customerId);
    }

    @Override
    @Transactional
    public void addFavorite(long customerId, long productId) {
        if (!reader.productExists(productId)) {
            throw new NotFoundException("Không tìm thấy sản phẩm");
        }
        reader.addFavorite(customerId, productId);
    }

    @Override
    @Transactional
    public void removeFavorite(long customerId, long productId) {
        reader.removeFavorite(customerId, productId);
    }

    @Override
    public List<NotificationResponse> listNotifications(long customerId) {
        return reader.listNotifications(customerId);
    }

    @Override
    @Transactional
    public void markNotificationsRead(long customerId, MarkNotificationsReadRequest request) {
        reader.markNotificationsRead(customerId, request == null ? null : request.getIds());
    }

    @Override
    @Transactional
    public ProductReviewResponse createReview(long customerId, CreateReviewRequest request) {
        if (!reader.canReviewProductInOrder(customerId, request.getOrderId(), request.getProductId())) {
            throw new AppException(ErrorCode.REVIEW_NOT_ELIGIBLE,
                    "Chỉ được đánh giá món trong đơn hàng đã hoàn thành của bạn");
        }
        String comment = request.getComment() == null || request.getComment().isBlank()
                ? null : request.getComment().trim();
        return reader.insertReview(customerId, request.getProductId(), request.getOrderId(),
                request.getRating(), comment);
    }
}
