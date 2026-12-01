package com.artisan.cafe.dto.response;

import java.time.OffsetDateTime;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class NotificationResponse {

    private Long id;
    private String kind;
    private String title;
    private String body;
    private String link;
    private OffsetDateTime readAt;
    private OffsetDateTime createdAt;
}
