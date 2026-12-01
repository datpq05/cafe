package com.artisan.cafe.dto.response;

import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class OtpSentResponse {

    private boolean sent;
    private int expiresInSeconds;
}
