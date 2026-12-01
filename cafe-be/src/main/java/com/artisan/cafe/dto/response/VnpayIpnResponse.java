package com.artisan.cafe.dto.response;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Getter;

@Getter
@AllArgsConstructor
public class VnpayIpnResponse {

    @JsonProperty("RspCode")
    private final String rspCode;

    @JsonProperty("Message")
    private final String message;
}
