package com.artisan.cafe.dto.response;

import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class CodeSentResponse {
    private boolean sent;
    private int expiresInSeconds;
    private String maskedEmail;
}
