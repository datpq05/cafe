package com.artisan.cafe.dto.response;

import java.util.List;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class ApproveDayResponse {

    private int approvedCount;
    private List<MissingCheckOutResponse> missingCheckOut;
}
