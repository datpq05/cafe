package com.artisan.cafe.dto.response;

import java.util.UUID;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class ApprovalResponse {

    private UUID approvalToken;
}
