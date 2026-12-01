package com.artisan.cafe.dto.request;

import jakarta.validation.constraints.NotNull;
import java.util.UUID;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class ClaimOrderRequest {

    @NotNull
    private UUID guestToken;
}
