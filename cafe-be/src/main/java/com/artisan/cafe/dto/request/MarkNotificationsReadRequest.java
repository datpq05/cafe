package com.artisan.cafe.dto.request;

import java.util.List;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class MarkNotificationsReadRequest {

    private List<Long> ids;
}
