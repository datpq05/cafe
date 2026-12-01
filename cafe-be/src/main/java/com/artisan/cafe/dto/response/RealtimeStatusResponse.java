package com.artisan.cafe.dto.response;

import lombok.AllArgsConstructor;
import lombok.Getter;

@Getter
@AllArgsConstructor
public class RealtimeStatusResponse {

    private final long id;
    private final String status;
}
